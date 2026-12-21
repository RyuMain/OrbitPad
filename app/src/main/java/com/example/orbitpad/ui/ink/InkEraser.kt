package com.example.orbitpad.ui.ink

import android.graphics.BlurMaskFilter
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import androidx.ink.brush.InputToolType
import androidx.ink.geometry.AffineTransform
import androidx.ink.geometry.Box
import androidx.ink.geometry.Intersection.intersects
import androidx.ink.geometry.MutableParallelogram
import androidx.ink.geometry.MutableSegment
import androidx.ink.geometry.MutableVec
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import com.example.orbitpad.domain.content.InkKind
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Computed Android Canvas parameters for an eraser stroke with size, hardness, and opacity. */
data class EraserRenderParams(
    val coreWidth: Float,
    val blurRadius: Float,
    val alphaInt: Int,
    val layerMargin: Float,
)

/**
 * Computes stroke width, Gaussian edge blur radius, and layer opacity for an eraser pass.
 *
 * Hardness `1f` produces a crisp solid edge (`blurRadius = 0f`), while `0f` produces a smooth
 * radial feather across the full radius without self-overlap accumulation.
 */
fun computeEraserRenderParams(
    size: Float,
    hardness: Float,
    opacity: Float,
    scale: Float = 1f,
): EraserRenderParams {
    val diameter = size.coerceAtLeast(0.5f)
    val radius = diameter * 0.5f
    val h = hardness.coerceIn(0f, 1f)
    val alphaInt = (opacity.coerceIn(0.05f, 1f) * 255f).roundToInt().coerceIn(1, 255)
    val coreWidth = (diameter * (0.5f + 0.5f * h)).coerceAtLeast(0.5f)
    val rawBlur = if (h >= 0.99f) 0f else radius * (1f - h) * 0.55f
    val safeScale = scale.coerceAtLeast(0.05f)
    val blurRadius = when {
        rawBlur * safeScale < 0.25f -> 0f
        rawBlur * safeScale > 120f -> 120f / safeScale
        else -> rawBlur
    }
    val layerMargin = coreWidth * 0.5f + blurRadius * 2f + 2f
    return EraserRenderParams(
        coreWidth = coreWidth,
        blurRadius = blurRadius,
        alphaInt = alphaInt,
        layerMargin = layerMargin,
    )
}

/** Immutable snapshot of an in-progress eraser drag in stroke coordinates. */
data class LiveEraserStroke(
    val points: List<Offset>,
    val size: Float,
    val hardness: Float,
    val opacity: Float,
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
) {
    fun intersectsBox(box: Box?): Boolean {
        if (box == null) return false
        val margin = size * 0.65f + 2f
        return maxX + margin >= box.xMin &&
            minX - margin <= box.xMax &&
            maxY + margin >= box.yMin &&
            minY - margin <= box.yMax
    }
}

/**
 * Spatial eraser session: records drag points in stroke coordinates, exposes live previews via
 * [LiveEraserStroke], and commits an immutable [InkKind.ERASER] [Stroke] on [finish] while
 * pruning strokes that were 100% covered by hard full-opacity erasures.
 */
class InkEraser {
    private val points = mutableListOf<Offset>()
    private var size = 16f
    private var hardness = InkTools.DEFAULT_ERASER_HARDNESS
    private var opacity = 1f
    private var minX = 0f
    private var minY = 0f
    private var maxX = 0f
    private var maxY = 0f

    fun start(size: Float, hardness: Float, opacity: Float) {
        points.clear()
        this.size = size.coerceAtLeast(0.5f)
        this.hardness = hardness.coerceIn(0f, 1f)
        this.opacity = opacity.coerceIn(0.05f, 1f)
    }

    fun addPoint(x: Float, y: Float): LiveEraserStroke? {
        if (!x.isFinite() || !y.isFinite()) return snapshotOrNull()
        val last = points.lastOrNull()
        val minStep = max(0.5f, size * 0.08f)
        if (last != null && hypot(x - last.x, y - last.y) < minStep) {
            return snapshotOrNull()
        }
        points += Offset(x, y)
        if (points.size == 1) {
            minX = x; maxX = x; minY = y; maxY = y
        } else {
            minX = min(minX, x); maxX = max(maxX, x)
            minY = min(minY, y); maxY = max(maxY, y)
        }
        return snapshotOrNull()
    }

    fun cancel() {
        points.clear()
    }

    /**
     * Finalizes the current eraser stroke and returns the updated stroke list (or the exact
     * same [strokes] instance if nothing was hit).
     */
    fun finish(strokes: List<Stroke>): List<Stroke> {
        val captured = points.toList()
        points.clear()
        if (captured.isEmpty() || strokes.none { !it.isEraser }) return strokes

        val batch = MutableStrokeInputBatch()
        captured.forEachIndexed { idx, pt ->
            runCatching {
                batch.add(
                    type = InputToolType.TOUCH,
                    x = pt.x,
                    y = pt.y,
                    elapsedTimeMillis = idx * 4L,
                )
            }
        }
        if (batch.isEmpty()) return strokes

        val eraserStroke = Stroke(
            brush = InkTools.eraserBrushFor(sizePx = size, hardness = hardness, opacity = opacity),
            inputs = batch,
        )
        val eraserBox = eraserStroke.shape.computeBoundingBox() ?: return strokes
        val eraserSegments = extractSegments(eraserStroke)
        val eraserRadius = size * 0.5f
        val hitsAnyVisible = strokes.any { stroke ->
            !stroke.isEraser &&
                boxesOverlap(stroke.shape.computeBoundingBox(), eraserBox, margin = 2f) &&
                eraserTouchesStroke(eraserSegments, eraserRadius, stroke)
        }
        if (!hitsAnyVisible) return strokes

        return pruneFullyCoveredStrokes(strokes + eraserStroke)
    }

    private fun snapshotOrNull(): LiveEraserStroke? {
        if (points.isEmpty()) return null
        return LiveEraserStroke(
            points = points.toList(),
            size = size,
            hardness = hardness,
            opacity = opacity,
            minX = minX,
            minY = minY,
            maxX = maxX,
            maxY = maxY,
        )
    }
}

/**
 * Renders finalized and live eraser strokes into an Android [AndroidCanvas] using
 * `PorterDuff.Mode.DST_OUT` inside an isolated `saveLayer` so self-overlapping drags maintain
 * uniform opacity and feathered edges.
 */
object InkEraserRenderer {

    private class PaintScratch {
        val layerPaint = AndroidPaint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        }
        val strokePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.BLACK
            style = AndroidPaint.Style.STROKE
            strokeCap = AndroidPaint.Cap.ROUND
            strokeJoin = AndroidPaint.Join.ROUND
        }
        val fillPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.BLACK
            style = AndroidPaint.Style.FILL
        }
        val path = AndroidPath()
        val rect = RectF()
        val input = StrokeInput()
    }

    private val scratchThreadLocal = ThreadLocal.withInitial { PaintScratch() }

    fun drawStroke(canvas: AndroidCanvas, stroke: Stroke, scale: Float) {
        val count = stroke.inputs.size
        if (count <= 0) return
        val scratch = scratchThreadLocal.get() ?: PaintScratch()
        val params = computeEraserRenderParams(
            size = stroke.brush.size,
            hardness = stroke.eraserHardness,
            opacity = stroke.eraserOpacity,
            scale = scale,
        )

        val box = stroke.shape.computeBoundingBox()
        val rect = scratch.rect
        if (box != null) {
            rect.set(
                box.xMin - params.layerMargin,
                box.yMin - params.layerMargin,
                box.xMax + params.layerMargin,
                box.yMax + params.layerMargin,
            )
        } else {
            var xMin = Float.MAX_VALUE
            var yMin = Float.MAX_VALUE
            var xMax = -Float.MAX_VALUE
            var yMax = -Float.MAX_VALUE
            for (i in 0 until count) {
                stroke.inputs.populate(i, scratch.input)
                xMin = min(xMin, scratch.input.x)
                yMin = min(yMin, scratch.input.y)
                xMax = max(xMax, scratch.input.x)
                yMax = max(yMax, scratch.input.y)
            }
            rect.set(
                xMin - params.layerMargin,
                yMin - params.layerMargin,
                xMax + params.layerMargin,
                yMax + params.layerMargin,
            )
        }

        scratch.layerPaint.alpha = params.alphaInt
        val blur = if (params.blurRadius > 0f) {
            BlurMaskFilter(params.blurRadius, BlurMaskFilter.Blur.NORMAL)
        } else {
            null
        }
        val save = canvas.saveLayer(rect, scratch.layerPaint)
        try {
            if (count == 1) {
                stroke.inputs.populate(0, scratch.input)
                scratch.fillPaint.maskFilter = blur
                canvas.drawCircle(scratch.input.x, scratch.input.y, params.coreWidth * 0.5f, scratch.fillPaint)
                scratch.fillPaint.maskFilter = null
            } else {
                val path = scratch.path
                path.reset()
                stroke.inputs.populate(0, scratch.input)
                var prevX = scratch.input.x
                var prevY = scratch.input.y
                path.moveTo(prevX, prevY)
                for (i in 1 until count - 1) {
                    stroke.inputs.populate(i, scratch.input)
                    val cx = scratch.input.x
                    val cy = scratch.input.y
                    stroke.inputs.populate(i + 1, scratch.input)
                    val nx = scratch.input.x
                    val ny = scratch.input.y
                    path.quadTo(cx, cy, (cx + nx) * 0.5f, (cy + ny) * 0.5f)
                    prevX = cx
                    prevY = cy
                }
                stroke.inputs.populate(count - 1, scratch.input)
                if (count == 2) {
                    path.lineTo(scratch.input.x, scratch.input.y)
                } else {
                    path.quadTo(prevX, prevY, scratch.input.x, scratch.input.y)
                }
                scratch.strokePaint.strokeWidth = params.coreWidth
                scratch.strokePaint.maskFilter = blur
                canvas.drawPath(path, scratch.strokePaint)
                scratch.strokePaint.maskFilter = null
            }
        } finally {
            canvas.restoreToCount(save)
        }
    }

    fun drawLive(canvas: AndroidCanvas, live: LiveEraserStroke, scale: Float) {
        val count = live.points.size
        if (count <= 0) return
        val scratch = scratchThreadLocal.get() ?: PaintScratch()
        val params = computeEraserRenderParams(
            size = live.size,
            hardness = live.hardness,
            opacity = live.opacity,
            scale = scale,
        )
        val rect = scratch.rect
        rect.set(
            live.minX - params.layerMargin,
            live.minY - params.layerMargin,
            live.maxX + params.layerMargin,
            live.maxY + params.layerMargin,
        )
        scratch.layerPaint.alpha = params.alphaInt
        val blur = if (params.blurRadius > 0f) {
            BlurMaskFilter(params.blurRadius, BlurMaskFilter.Blur.NORMAL)
        } else {
            null
        }
        val save = canvas.saveLayer(rect, scratch.layerPaint)
        try {
            if (count == 1) {
                val p = live.points[0]
                scratch.fillPaint.maskFilter = blur
                canvas.drawCircle(p.x, p.y, params.coreWidth * 0.5f, scratch.fillPaint)
                scratch.fillPaint.maskFilter = null
            } else {
                val path = scratch.path
                path.reset()
                path.moveTo(live.points[0].x, live.points[0].y)
                for (i in 1 until count - 1) {
                    val c = live.points[i]
                    val n = live.points[i + 1]
                    path.quadTo(c.x, c.y, (c.x + n.x) * 0.5f, (c.y + n.y) * 0.5f)
                }
                val last = live.points[count - 1]
                path.lineTo(last.x, last.y)
                scratch.strokePaint.strokeWidth = params.coreWidth
                scratch.strokePaint.maskFilter = blur
                canvas.drawPath(path, scratch.strokePaint)
                scratch.strokePaint.maskFilter = null
            }
        } finally {
            canvas.restoreToCount(save)
        }
    }
}

internal fun boxesOverlap(a: Box?, b: Box?, margin: Float = 0f): Boolean {
    if (a == null || b == null) return false
    return a.xMax + margin >= b.xMin &&
        a.xMin - margin <= b.xMax &&
        a.yMax + margin >= b.yMin &&
        a.yMin - margin <= b.yMax
}

private data class SolidEraserInfo(
    val index: Int,
    val box: Box,
    val solidRadiusSq: Float,
    val segments: List<Pair<Offset, Offset>>,
)

/**
 * Removes any visible stroke whose entire rendered outline is conservatively inside the solid
 * opaque core of subsequent full-opacity hard erasers, then removes any erasers that no longer
 * overlap any preceding visible stroke.
 */
internal fun pruneFullyCoveredStrokes(strokes: List<Stroke>): List<Stroke> {
    if (strokes.isEmpty()) return strokes
    val solidErasers = buildList {
        strokes.forEachIndexed { idx, s ->
            if (s.isEraser && s.eraserOpacity >= 0.99f && s.eraserHardness >= 0.85f && s.inputs.size > 0) {
                val box = s.shape.computeBoundingBox() ?: return@forEachIndexed
                val solidRadius = (s.brush.size * 0.5f * s.eraserHardness - 1f).coerceAtLeast(0f)
                if (solidRadius > 0.5f) {
                    add(SolidEraserInfo(idx, box, solidRadius * solidRadius, extractSegments(s)))
                }
            }
        }
    }

    val keep = BooleanArray(strokes.size) { true }
    if (solidErasers.isNotEmpty()) {
        val p0 = MutableVec()
        val p1 = MutableVec()
        for (i in strokes.indices) {
            val s = strokes[i]
            if (s.isEraser) continue
            val box = s.shape.computeBoundingBox() ?: continue
            val candidateErasers = solidErasers.filter { it.index > i && boxesOverlap(box, it.box) }
            if (candidateErasers.isNotEmpty() && isOutlineCoveredByErasers(s, candidateErasers, p0, p1)) {
                keep[i] = false
            }
        }
    }

    // Drop any erasers that now have no intersecting preceding visible strokes.
    val visibleBoxes = mutableListOf<Pair<Stroke, Box>>()
    val result = ArrayList<Stroke>(strokes.size)
    for (i in strokes.indices) {
        if (!keep[i]) continue
        val s = strokes[i]
        val box = s.shape.computeBoundingBox()
        if (!s.isEraser) {
            result += s
            if (box != null) visibleBoxes += s to box
        } else if (box != null) {
            val eraserSegments = extractSegments(s)
            val eraserRadius = s.brush.size * 0.5f
            val hitsRemaining = visibleBoxes.any { [vis, visBox] ->
                boxesOverlap(visBox, box, margin = 2f) &&
                    eraserTouchesStroke(eraserSegments, eraserRadius, vis)
            }
            if (hitsRemaining) result += s
        }
    }
    return result
}

private fun eraserTouchesStroke(
    eraserSegments: List<Pair<Offset, Offset>>,
    eraserRadius: Float,
    stroke: Stroke,
): Boolean {
    val padding = eraserRadius.coerceAtLeast(0.5f)
    val area = MutableParallelogram()
    val segment = MutableSegment()
    for (pair in eraserSegments) {
        segment.start.x = pair.first.x
        segment.start.y = pair.first.y
        segment.end.x = pair.second.x
        segment.end.y = pair.second.y
        area.populateFromSegmentAndPadding(segment, padding)
        if (stroke.shape.intersects(area, AffineTransform.IDENTITY)) return true
    }
    return false
}

private fun extractSegments(eraser: Stroke): List<Pair<Offset, Offset>> {
    val count = eraser.inputs.size
    if (count <= 0) return emptyList()
    val tmp = StrokeInput()
    if (count == 1) {
        eraser.inputs.populate(0, tmp)
        val p = Offset(tmp.x, tmp.y)
        return listOf(p to p)
    }
    val out = ArrayList<Pair<Offset, Offset>>(count - 1)
    eraser.inputs.populate(0, tmp)
    var prev = Offset(tmp.x, tmp.y)
    for (i in 1 until count) {
        eraser.inputs.populate(i, tmp)
        val cur = Offset(tmp.x, tmp.y)
        out += prev to cur
        prev = cur
    }
    return out
}

private fun isOutlineCoveredByErasers(
    stroke: Stroke,
    erasers: List<SolidEraserInfo>,
    p0: MutableVec,
    p1: MutableVec,
): Boolean {
    val mesh = stroke.shape
    val groups = mesh.getRenderGroupCount()
    if (groups == 0) return false
    val minRadius = sqrt(erasers.minOf { it.solidRadiusSq })
    val step = max(2f, minRadius * 0.4f)
    var checkedAny = false

    for (g in 0 until groups) {
        val outlines = mesh.getOutlineCount(g)
        for (o in 0 until outlines) {
            val count = mesh.getOutlineVertexCount(g, o)
            if (count <= 0) continue
            checkedAny = true
            mesh.populateOutlinePosition(g, o, 0, p0)
            if (!isPointInAnyEraser(p0.x, p0.y, erasers)) return false
            for (v in 0 until count) {
                val nextIdx = (v + 1) % count
                mesh.populateOutlinePosition(g, o, v, p0)
                mesh.populateOutlinePosition(g, o, nextIdx, p1)
                val dx = p1.x - p0.x
                val dy = p1.y - p0.y
                val dist = hypot(dx, dy)
                val samples = ceil((dist / step).toDouble()).toInt().coerceAtLeast(1)
                for (k in 1..samples) {
                    val t = k.toFloat() / samples
                    if (!isPointInAnyEraser(p0.x + dx * t, p0.y + dy * t, erasers)) return false
                }
            }
        }
    }
    return checkedAny
}

private fun isPointInAnyEraser(px: Float, py: Float, erasers: List<SolidEraserInfo>): Boolean {
    for (e in erasers) {
        if (px < e.box.xMin || px > e.box.xMax || py < e.box.yMin || py > e.box.yMax) continue
        val rSq = e.solidRadiusSq
        for ((a, b) in e.segments) {
            if (distanceSquaredPointToSegment(px, py, a.x, a.y, b.x, b.y) <= rSq) return true
        }
    }
    return false
}

internal fun distanceSquaredPointToSegment(
    px: Float,
    py: Float,
    ax: Float,
    ay: Float,
    bx: Float,
    by: Float,
): Float {
    val abx = bx - ax
    val aby = by - ay
    val lenSq = abx * abx + aby * aby
    if (lenSq <= 1e-6f) {
        val dx = px - ax
        val dy = py - ay
        return dx * dx + dy * dy
    }
    val t = (((px - ax) * abx + (py - ay) * aby) / lenSq).coerceIn(0f, 1f)
    val projX = ax + t * abx
    val projY = ay + t * aby
    val dx = px - projX
    val dy = py - projY
    return dx * dx + dy * dy
}
