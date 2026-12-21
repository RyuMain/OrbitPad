package com.example.orbitpad.ui.ink

import android.graphics.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.ink.brush.Brush
import androidx.ink.brush.InputToolType
import androidx.ink.brush.compose.createWithComposeColor
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import com.example.orbitpad.domain.content.InkKind
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Paint bucket and premade shapes, built from ordinary [InkKind.SOLID] strokes so fills and
 * shapes are undoable, erasable, saved, exported and thumbnailed like anything drawn by hand.
 */
object InkFill {

    /** On bare paper, ink at or above this alpha (of 255) walls in a fill; fainter ink (e.g. highlighter) doesn't. */
    const val WALL_ALPHA = 0x60

    /** The fill raster is downsampled above this many pixels to keep the tap snappy. */
    private const val MAX_FILL_PIXELS = 2_600_000f

    /** Above this many separate pieces the area is too fragmented (e.g. spray) to fill. */
    const val MAX_PIECES = 1_500

    sealed interface Result {
        data class Filled(val strokes: List<Stroke>) : Result
        data object NothingToFill : Result
        data object TooComplex : Result
    }

    /**
     * Fills the open area under [tap] (screen px) as the canvas currently shows it: [viewWidth] ×
     * [viewHeight] screen px, strokes drawn at `canvas * zoom + pan`. Heavy; call off the main thread.
     */
    fun fillAt(
        strokes: List<Stroke>,
        themeInk: Color,
        viewWidth: Int,
        viewHeight: Int,
        zoom: Float,
        pan: Offset,
        tap: Offset,
        color: Color,
    ): Result {
        val down = max(1f, sqrt(viewWidth.toFloat() * viewHeight / MAX_FILL_PIXELS))
        val w = ceil(viewWidth / down).toInt().coerceAtLeast(1)
        val h = ceil(viewHeight / down).toInt().coerceAtLeast(1)

        val bitmap = createBitmap(w, h)
        val pixels = IntArray(w * h)
        try {
            Canvas(bitmap).apply {
                scale(1f / down, 1f / down)
                translate(pan.x, pan.y)
                scale(zoom, zoom)
                InkThumbnails.drawStrokes(this, strokes, themeInk, scale = zoom / down)
            }
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        } finally {
            bitmap.recycle()
        }
        val sx = (tap.x / down).toInt().coerceIn(0, w - 1)
        val sy = (tap.y / down).toInt().coerceIn(0, h - 1)
        val walls = wallsAround(pixels, pixels[sy * w + sx])

        val region = FloodFill.fill(walls, w, h, sx, sy) ?: return Result.NothingToFill
        val paths = FillTracer.paths(region)
        if (paths.size > MAX_PIECES) return Result.TooComplex
        // Grid cell -> canvas units.
        val cell = down / zoom
        return Result.Filled(
            paths.map { path ->
                solidStroke(path, color, size = FillTracer.BRUSH_CELLS * cell, originX = -pan.x / zoom, originY = -pan.y / zoom, scale = cell)
            },
        )
    }

    /**
     * Classic bucket rule: everything that doesn't look like the tapped pixel is a wall. On bare
     * paper that's any solid ink; on an earlier fill (or a thick line) it's anything not that
     * color, so tapping a filled shape again recolors it.
     */
    internal fun wallsAround(pixels: IntArray, seed: Int): BooleanArray {
        val seedAlpha = seed ushr 24
        if (seedAlpha < WALL_ALPHA) return BooleanArray(pixels.size) { (pixels[it] ushr 24) >= WALL_ALPHA }
        return BooleanArray(pixels.size) { i ->
            val p = pixels[i]
            (p ushr 24) < WALL_ALPHA || channelGap(p, seed) > COLOR_TOLERANCE
        }
    }

    /** Largest per-channel difference between two colors' RGB. */
    private fun channelGap(a: Int, b: Int): Int = maxOf(
        kotlin.math.abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)),
        kotlin.math.abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)),
        kotlin.math.abs((a and 0xFF) - (b and 0xFF)),
    )

    /** How far (0..255 per channel) a pixel may drift from the tapped color and still be filled. */
    private const val COLOR_TOLERANCE = 40

    /**
     * The strokes for a premade [shape] spanning ([x1],[y1])–([x2],[y2]) in canvas units: its
     * outline [lineWidth] wide, plus (closed shapes, when [filled]) a fill under it.
     * [cell] is the fill's grid resolution in canvas units (about one screen pixel).
     */
    fun shapeStrokes(
        shape: InkShape,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        color: Color,
        lineWidth: Float,
        filled: Boolean,
        cell: Float,
    ): List<Stroke> {
        val outline = ShapeGeometry.outline(shape, x1, y1, x2, y2, headLength = arrowHead(lineWidth, cell))
        val line = solidStroke(outline, color, lineWidth)
        if (!filled || !shape.closed) return listOf(line)

        val left = minOf(x1, x2)
        val top = minOf(y1, y2)
        val w = ceil(kotlin.math.abs(x2 - x1) / cell).toInt() + 1
        val h = ceil(kotlin.math.abs(y2 - y1) / cell).toInt() + 1
        if (w <= 0 || h <= 0 || w.toLong() * h > 16_000_000L) return listOf(line)
        val grid = FloatArray(outline.size) { i -> (outline[i] - if (i % 2 == 0) left else top) / cell }
        val region = FloodFill.polygon(grid, w, h)
        val fills = FillTracer.paths(region).map { path ->
            solidStroke(path, color, FillTracer.BRUSH_CELLS * cell, originX = left, originY = top, scale = cell)
        }
        // Fill first so the outline sits crisply on top of its edge.
        return fills + line
    }

    /** Arrowhead length: grows with the line but stays readable when thin. */
    fun arrowHead(lineWidth: Float, cell: Float): Float = max(lineWidth * 4.5f, 18f * cell)

    /** One uniform round stroke through interleaved x,y [points] (mapped by [scale] and origin). */
    fun solidStroke(
        points: FloatArray,
        color: Color,
        size: Float,
        originX: Float = 0f,
        originY: Float = 0f,
        scale: Float = 1f,
    ): Stroke {
        val inputs = MutableStrokeInputBatch()
        for (i in 0 until points.size / 2) {
            inputs.add(
                type = InputToolType.TOUCH,
                x = originX + points[i * 2] * scale,
                y = originY + points[i * 2 + 1] * scale,
                elapsedTimeMillis = i.toLong(),
            )
        }
        val safeSize = size.coerceAtLeast(0.05f)
        val brush = Brush.createWithComposeColor(
            family = InkKind.SOLID.family(),
            color = color,
            size = safeSize,
            epsilon = (safeSize * 0.12f).coerceIn(0.01f, 0.5f),
        )
        return Stroke(brush, inputs)
    }
}
