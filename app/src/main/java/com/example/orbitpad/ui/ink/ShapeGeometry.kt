package com.example.orbitpad.ui.ink

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Premade shapes offered by the Freehand Drawing toolbox, in picker order. */
enum class InkShape(val label: String) {
    LINE("Line"),
    ARROW("Arrow"),
    SQUARE("Square"),
    CIRCLE("Circle"),
    TRIANGLE("Triangle"),
    DIAMOND("Diamond"),
    PENTAGON("Pentagon"),
    HEXAGON("Hexagon"),
    STAR("Star"),
    HEART("Heart"),
    ;

    /** Line and arrow go from point to point; the rest fill a box and can be filled in. */
    val closed: Boolean get() = this != LINE && this != ARROW
}

/** Handles shown on an active shape's selection box for resizing or moving endpoints. */
enum class ShapeHandle {
    TOP_LEFT,
    TOP,
    TOP_RIGHT,
    RIGHT,
    BOTTOM_RIGHT,
    BOTTOM,
    BOTTOM_LEFT,
    LEFT,
    START,
    END,
}

/**
 * A shape currently placed on the canvas in its editable outline box before being committed
 * to permanent ink strokes. All coordinates are in canvas units.
 */
data class ActiveShape(
    val shape: InkShape,
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
) {
    val left: Float get() = min(x1, x2)
    val top: Float get() = min(y1, y2)
    val right: Float get() = max(x1, x2)
    val bottom: Float get() = max(y1, y2)
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun normalized(): ActiveShape =
        if (shape.closed) ActiveShape(shape, left, top, right, bottom) else this

    fun translated(dx: Float, dy: Float): ActiveShape =
        copy(x1 = x1 + dx, y1 = y1 + dy, x2 = x2 + dx, y2 = y2 + dy)
}

/**
 * Outlines and interactive transforms for [InkShape]s. Closed shapes repeat their first point
 * at the end so a single stroke draws the whole outline. Pure Kotlin for unit tests.
 */
object ShapeGeometry {

    /** Boxes within this ratio of square snap to exactly square (or circle, star, ...). */
    const val SQUARE_SNAP = 0.12f

    /** Lines within this many degrees of a multiple of 45° snap onto it. */
    const val ANGLE_SNAP_DEGREES = 6.0

    /**
     * The drag end point after snapping: closed shapes snap to equal width and height when
     * nearly square; lines and arrows snap to horizontal, vertical and diagonal.
     */
    fun snapEnd(shape: InkShape, startX: Float, startY: Float, endX: Float, endY: Float): Pair<Float, Float> {
        val dx = endX - startX
        val dy = endY - startY
        if (shape.closed) {
            val w = abs(dx)
            val h = abs(dy)
            val big = max(w, h)
            if (big <= 0f || abs(w - h) / big > SQUARE_SNAP) return endX to endY
            return (startX + big * sign(dx)) to (startY + big * sign(dy))
        }
        val length = hypot(dx, dy)
        if (length <= 0f) return endX to endY
        val degrees = Math.toDegrees(atan2(dy, dx).toDouble())
        val nearest = (degrees / 45.0).roundToInt() * 45.0
        if (abs(degrees - nearest) > ANGLE_SNAP_DEGREES) return endX to endY
        val rad = Math.toRadians(nearest)
        return (startX + (length * cos(rad)).toFloat()) to (startY + (length * sin(rad)).toFloat())
    }

    /**
     * The outline of [shape]. Closed shapes fit the box spanned by the two points; line and arrow
     * run from the first point to the second, the arrow with a head [headLength] long.
     */
    fun outline(shape: InkShape, x1: Float, y1: Float, x2: Float, y2: Float, headLength: Float = 0f): FloatArray {
        if (!shape.closed) return openPath(shape, x1, y1, x2, y2, headLength)
        val unit = unitOutline(shape)
        val left = min(x1, x2)
        val top = min(y1, y2)
        val w = abs(x2 - x1)
        val h = abs(y2 - y1)
        val out = FloatArray(unit.size + 2)
        for (i in 0 until unit.size / 2) {
            out[i * 2] = left + unit[i * 2] * w
            out[i * 2 + 1] = top + unit[i * 2 + 1] * h
        }
        out[unit.size] = out[0]
        out[unit.size + 1] = out[1]
        return out
    }

    private fun openPath(shape: InkShape, x1: Float, y1: Float, x2: Float, y2: Float, headLength: Float): FloatArray {
        if (shape == InkShape.LINE || headLength <= 0f) return floatArrayOf(x1, y1, x2, y2)
        val angle = atan2(y2 - y1, x2 - x1)
        val spread = (PI / 6.5).toFloat()
        val head = min(headLength, hypot(x2 - x1, y2 - y1) * 0.45f)
        val ax = x2 - head * cos(angle - spread)
        val ay = y2 - head * sin(angle - spread)
        val bx = x2 - head * cos(angle + spread)
        val by = y2 - head * sin(angle + spread)
        // One continuous stroke: shaft, one barb, back to the tip, the other barb.
        return floatArrayOf(x1, y1, x2, y2, ax, ay, x2, y2, bx, by)
    }

    /** The shape's outline in a 0..1 box, touching all four sides, without the closing point. */
    internal fun unitOutline(shape: InkShape): FloatArray = when (shape) {
        InkShape.SQUARE -> floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)
        InkShape.TRIANGLE -> floatArrayOf(0.5f, 0f, 1f, 1f, 0f, 1f)
        InkShape.DIAMOND -> floatArrayOf(0.5f, 0f, 1f, 0.5f, 0.5f, 1f, 0f, 0.5f)
        InkShape.CIRCLE -> normalize(polar(CIRCLE_POINTS) { 1f })
        InkShape.PENTAGON -> normalize(polar(5) { 1f })
        InkShape.HEXAGON -> normalize(polar(6, startDegrees = 0.0) { 1f })
        InkShape.STAR -> normalize(polar(10) { i -> if (i % 2 == 0) 1f else STAR_INNER })
        InkShape.HEART -> normalize(heart())
        InkShape.LINE, InkShape.ARROW -> error("${shape.label} is not a closed shape")
    }

    private const val CIRCLE_POINTS = 120
    private const val HEART_POINTS = 120

    /** Inner radius of a regular five-pointed star. */
    private val STAR_INNER = (sin(PI / 10) / sin(7 * PI / 10)).toFloat()

    /** Regular polygon points; the first at [startDegrees] (-90 = straight up). */
    private inline fun polar(count: Int, startDegrees: Double = -90.0, radius: (Int) -> Float): FloatArray {
        val out = FloatArray(count * 2)
        for (i in 0 until count) {
            val a = Math.toRadians(startDegrees + 360.0 * i / count)
            out[i * 2] = (radius(i) * cos(a)).toFloat()
            out[i * 2 + 1] = (radius(i) * sin(a)).toFloat()
        }
        return out
    }

    /** The classic heart curve, starting at the dip between the lobes. */
    private fun heart(): FloatArray {
        val out = FloatArray(HEART_POINTS * 2)
        for (i in 0 until HEART_POINTS) {
            val t = 2 * PI * i / HEART_POINTS
            out[i * 2] = (16 * sin(t).pow(3)).toFloat()
            out[i * 2 + 1] = -(13 * cos(t) - 5 * cos(2 * t) - 2 * cos(3 * t) - cos(4 * t)).toFloat()
        }
        return out
    }

    /** Scales points to fill the 0..1 box exactly. */
    private fun normalize(points: FloatArray): FloatArray {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (i in 0 until points.size / 2) {
            minX = min(minX, points[i * 2]); maxX = max(maxX, points[i * 2])
            minY = min(minY, points[i * 2 + 1]); maxY = max(maxY, points[i * 2 + 1])
        }
        val w = (maxX - minX).coerceAtLeast(1e-6f)
        val h = (maxY - minY).coerceAtLeast(1e-6f)
        return FloatArray(points.size) { i -> if (i % 2 == 0) (points[i] - minX) / w else (points[i] - minY) / h }
    }

    private fun sign(v: Float) = if (v < 0f) -1f else 1f

    /**
     * Positions of all active handles for [active] in canvas units.
     * Closed shapes offset outward by [visualPad] so handles sit on the drawn outline box;
     * open shapes place [ShapeHandle.START] and [ShapeHandle.END] directly on the endpoints.
     * Edge midpoint handles are omitted along edges narrower than [minEdgeSpan].
     */
    fun handlePositions(
        active: ActiveShape,
        visualPad: Float = 0f,
        minEdgeSpan: Float = 0f,
    ): List<Pair<ShapeHandle, Pair<Float, Float>>> {
        if (!active.shape.closed) {
            return listOf(
                ShapeHandle.START to (active.x1 to active.y1),
                ShapeHandle.END to (active.x2 to active.y2),
            )
        }
        val l = active.left - visualPad
        val t = active.top - visualPad
        val r = active.right + visualPad
        val b = active.bottom + visualPad
        val cx = (l + r) * 0.5f
        val cy = (t + b) * 0.5f
        val out = ArrayList<Pair<ShapeHandle, Pair<Float, Float>>>(8)
        out += ShapeHandle.TOP_LEFT to (l to t)
        out += ShapeHandle.TOP_RIGHT to (r to t)
        out += ShapeHandle.BOTTOM_RIGHT to (r to b)
        out += ShapeHandle.BOTTOM_LEFT to (l to b)
        if (active.width + visualPad * 2f >= minEdgeSpan) {
            out += ShapeHandle.TOP to (cx to t)
            out += ShapeHandle.BOTTOM to (cx to b)
        }
        if (active.height + visualPad * 2f >= minEdgeSpan) {
            out += ShapeHandle.LEFT to (l to cy)
            out += ShapeHandle.RIGHT to (r to cy)
        }
        return out
    }

    /** Geometry-space position (unpadded) of [handle] for delta-based resizing. */
    fun geometryHandlePosition(active: ActiveShape, handle: ShapeHandle): Pair<Float, Float> {
        val l = active.left
        val t = active.top
        val r = active.right
        val b = active.bottom
        val cx = (l + r) * 0.5f
        val cy = (t + b) * 0.5f
        return when (handle) {
            ShapeHandle.TOP_LEFT -> l to t
            ShapeHandle.TOP -> cx to t
            ShapeHandle.TOP_RIGHT -> r to t
            ShapeHandle.RIGHT -> r to cy
            ShapeHandle.BOTTOM_RIGHT -> r to b
            ShapeHandle.BOTTOM -> cx to b
            ShapeHandle.BOTTOM_LEFT -> l to b
            ShapeHandle.LEFT -> l to cy
            ShapeHandle.START -> active.x1 to active.y1
            ShapeHandle.END -> active.x2 to active.y2
        }
    }

    /**
     * Returns the closest handle within [handleRadius] of ([px], [py]), preferring corners /
     * endpoints over edge midpoint handles.
     */
    fun hitTestHandle(
        active: ActiveShape,
        px: Float,
        py: Float,
        handleRadius: Float,
        visualPad: Float = 0f,
        minEdgeSpan: Float = 0f,
    ): ShapeHandle? {
        val handles = handlePositions(active, visualPad = visualPad, minEdgeSpan = minEdgeSpan)
        fun bestIn(isPrimary: Boolean): ShapeHandle? {
            var best: ShapeHandle? = null
            var bestDist = handleRadius
            for ([handle, pos] in handles) {
                val primary = handle != ShapeHandle.TOP && handle != ShapeHandle.RIGHT &&
                    handle != ShapeHandle.BOTTOM && handle != ShapeHandle.LEFT
                if (primary != isPrimary) continue
                val d = hypot(px - pos.first, py - pos.second)
                if (d <= bestDist) {
                    bestDist = d
                    best = handle
                }
            }
            return best
        }
        return bestIn(isPrimary = true) ?: bestIn(isPrimary = false)
    }

    /** True if ([px], [py]) falls inside [active]'s padded bounding box. */
    fun hitTestBody(active: ActiveShape, px: Float, py: Float, padding: Float): Boolean =
        px in (active.left - padding)..(active.right + padding) &&
            py in (active.top - padding)..(active.bottom + padding)

    /**
     * Resizes [active] by moving [handle] to ([px], [py]) in canvas units, enforcing [minSize]
     * and applying the same square/angle snap as initial placement.
     */
    fun resize(
        active: ActiveShape,
        handle: ShapeHandle,
        px: Float,
        py: Float,
        minSize: Float,
    ): ActiveShape {
        val safeMin = minSize.coerceAtLeast(1f)
        if (!active.shape.closed) {
            return when (handle) {
                ShapeHandle.START -> {
                    val [sx, sy] = snapEnd(active.shape, active.x2, active.y2, px, py)
                    val (nx, ny) = clampMinLength(active.x2, active.y2, sx, sy, active.x1, active.y1, safeMin)
                    active.copy(x1 = nx, y1 = ny)
                }
                ShapeHandle.END -> {
                    val [sx, sy] = snapEnd(active.shape, active.x1, active.y1, px, py)
                    val (nx, ny) = clampMinLength(active.x1, active.y1, sx, sy, active.x2, active.y2, safeMin)
                    active.copy(x2 = nx, y2 = ny)
                }
                else -> active
            }
        }
        val l = active.left
        val t = active.top
        val r = active.right
        val b = active.bottom
        return when (handle) {
            ShapeHandle.TOP_LEFT -> {
                val cx = min(px, r - safeMin)
                val cy = min(py, b - safeMin)
                val [nx, ny] = snapEnd(active.shape, r, b, cx, cy)
                ActiveShape(active.shape, min(nx, r - safeMin), min(ny, b - safeMin), r, b)
            }
            ShapeHandle.TOP_RIGHT -> {
                val cx = max(px, l + safeMin)
                val cy = min(py, b - safeMin)
                val [nx, ny] = snapEnd(active.shape, l, b, cx, cy)
                ActiveShape(active.shape, l, min(ny, b - safeMin), max(nx, l + safeMin), b)
            }
            ShapeHandle.BOTTOM_RIGHT -> {
                val cx = max(px, l + safeMin)
                val cy = max(py, t + safeMin)
                val [nx, ny] = snapEnd(active.shape, l, t, cx, cy)
                ActiveShape(active.shape, l, t, max(nx, l + safeMin), max(ny, t + safeMin))
            }
            ShapeHandle.BOTTOM_LEFT -> {
                val cx = min(px, r - safeMin)
                val cy = max(py, t + safeMin)
                val [nx, ny] = snapEnd(active.shape, r, t, cx, cy)
                ActiveShape(active.shape, min(nx, r - safeMin), t, r, max(ny, t + safeMin))
            }
            ShapeHandle.LEFT -> ActiveShape(active.shape, min(px, r - safeMin), t, r, b)
            ShapeHandle.RIGHT -> ActiveShape(active.shape, l, t, max(px, l + safeMin), b)
            ShapeHandle.TOP -> ActiveShape(active.shape, l, min(py, b - safeMin), r, b)
            ShapeHandle.BOTTOM -> ActiveShape(active.shape, l, t, r, max(py, t + safeMin))
            ShapeHandle.START, ShapeHandle.END -> active
        }
    }

    private fun clampMinLength(
        anchorX: Float,
        anchorY: Float,
        x: Float,
        y: Float,
        fallbackX: Float,
        fallbackY: Float,
        minLength: Float,
    ): Pair<Float, Float> {
        val dx = x - anchorX
        val dy = y - anchorY
        val dist = hypot(dx, dy)
        if (dist >= minLength) return x to y
        val (ux, uy) = if (dist > 1e-3f) {
            (dx / dist) to (dy / dist)
        } else {
            val fdx = fallbackX - anchorX
            val fdy = fallbackY - anchorY
            val fdist = hypot(fdx, fdy)
            if (fdist > 1e-3f) (fdx / fdist) to (fdy / fdist) else 1f to 0f
        }
        return (anchorX + ux * minLength) to (anchorY + uy * minLength)
    }
}
