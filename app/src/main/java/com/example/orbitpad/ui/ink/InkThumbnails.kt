package com.example.orbitpad.ui.ink

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import androidx.ink.brush.compose.composeColor
import androidx.ink.geometry.MutableVec
import androidx.ink.strokes.Stroke
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Renders small card previews of a set of strokes, cropped to the ink's bounds.
 *
 * Previews are drawn from each stroke's outline geometry with plain Android Paths, so they
 * work on any (software) canvas and on any thread.
 */
object InkThumbnails {

    /** PNG bytes on a transparent background, or null if there is nothing to draw. */
    fun renderPng(strokes: List<Stroke>, themeInk: Color, maxPx: Int = 480, paddingPx: Float = 24f): ByteArray? {
        val visible = strokes.filterNot { it.isEraser }
        if (visible.isEmpty()) return null
        var xMin = Float.MAX_VALUE
        var yMin = Float.MAX_VALUE
        var xMax = -Float.MAX_VALUE
        var yMax = -Float.MAX_VALUE
        visible.forEach { stroke ->
            val box = stroke.shape.computeBoundingBox() ?: return@forEach
            xMin = min(xMin, box.xMin)
            yMin = min(yMin, box.yMin)
            xMax = max(xMax, box.xMax)
            yMax = max(yMax, box.yMax)
        }
        if (xMin > xMax || yMin > yMax) return null

        val contentW = (xMax - xMin) + paddingPx * 2
        val contentH = (yMax - yMin) + paddingPx * 2
        val scale = min(1f, maxPx / max(contentW, contentH))
        val bitmap = createBitmap((contentW * scale).toInt().coerceAtLeast(1), (contentH * scale).toInt().coerceAtLeast(1))
        val canvas = Canvas(bitmap).apply {
            scale(scale, scale)
            translate(-xMin + paddingPx, -yMin + paddingPx)
        }

        drawStrokes(canvas, strokes, themeInk, scale = scale)

        return ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            bitmap.recycle()
            out.toByteArray()
        }
    }

    /**
     * Draws strokes (in the canvas's current coordinate space) as filled outline paths, applying
     * any [com.example.orbitpad.domain.content.InkKind.ERASER] strokes with `DST_OUT`. Works on software canvases such as Bitmap and
     * isolated offscreen layers.
     */
    fun drawStrokes(canvas: Canvas, strokes: List<Stroke>, themeInk: Color, scale: Float = 1f) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val point = MutableVec()
        strokes.forEach { stroke ->
            if (stroke.isEraser) {
                InkEraserRenderer.drawStroke(canvas, stroke, scale)
                return@forEach
            }
            val color = stroke.brush.composeColor.let { if (InkPalette.isAdaptive(it)) themeInk.copy(alpha = it.alpha) else it }
            val mesh = stroke.shape
            val groups = mesh.getRenderGroupCount()
            for (group in 0 until groups) {
                // Multi-coat brushes (paint) put a soft wash under the main coat: keep it faint here.
                paint.color = (if (group < groups - 1) color.copy(alpha = color.alpha * 0.25f) else color).toArgb()
                val path = Path().apply { fillType = Path.FillType.WINDING }
                for (outline in 0 until mesh.getOutlineCount(group)) {
                    val count = mesh.getOutlineVertexCount(group, outline)
                    for (v in 0 until count) {
                        mesh.populateOutlinePosition(group, outline, v, point)
                        if (v == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
                    }
                    path.close()
                }
                canvas.drawPath(path, paint)
            }
        }
    }
}
