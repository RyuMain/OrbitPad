package com.example.orbitpad.ui.ink

import kotlin.math.ceil
import kotlin.math.floor

/**
 * A filled area on a pixel grid, as horizontal spans: `rows[y]` holds inclusive `[x0, x1]`
 * pairs, sorted left to right. Pure Kotlin so the paint bucket can be unit tested.
 */
class FillRegion(val width: Int, val height: Int, val rows: Array<IntArray>) {
    val pixelCount: Long
        get() = rows.sumOf { row -> (row.indices step 2).sumOf { (row[it + 1] - row[it] + 1).toLong() } }

    val isEmpty: Boolean get() = rows.all { it.isEmpty() }

    fun contains(x: Int, y: Int): Boolean {
        if (y !in 0 until height) return false
        val row = rows[y]
        for (i in row.indices step 2) if (x in row[i]..row[i + 1]) return true
        return false
    }

    companion object {
        fun fromMask(mask: BooleanArray, width: Int, height: Int): FillRegion {
            val spans = IntArray(width + 1)
            val rows = Array(height) { y ->
                var n = 0
                var x = 0
                val base = y * width
                while (x < width) {
                    if (mask[base + x]) {
                        val start = x
                        while (x + 1 < width && mask[base + x + 1]) x++
                        spans[n++] = start
                        spans[n++] = x
                    }
                    x++
                }
                spans.copyOf(n)
            }
            return FillRegion(width, height, rows)
        }
    }
}

object FloodFill {

    /**
     * The 4-connected open area around ([seedX], [seedY]) on a `width × height` grid, where
     * [blocked] marks ink. Null if the seed is outside the grid or on ink.
     */
    fun fill(blocked: BooleanArray, width: Int, height: Int, seedX: Int, seedY: Int): FillRegion? {
        if (seedX !in 0 until width || seedY !in 0 until height) return null
        if (blocked[seedY * width + seedX]) return null
        val filled = BooleanArray(width * height)
        var stack = IntArray(256)
        var top = 0
        fun push(x: Int, y: Int) {
            if (top + 2 > stack.size) stack = stack.copyOf(stack.size * 2)
            stack[top++] = x
            stack[top++] = y
        }
        fun open(i: Int) = !blocked[i] && !filled[i]

        push(seedX, seedY)
        while (top > 0) {
            val y = stack[--top]
            val x = stack[--top]
            val base = y * width
            if (!open(base + x)) continue
            var left = x
            while (left > 0 && open(base + left - 1)) left--
            var right = x
            while (right < width - 1 && open(base + right + 1)) right++
            for (i in left..right) filled[base + i] = true
            // Seed one point per open stretch directly above and below this span.
            for (ny in intArrayOf(y - 1, y + 1)) {
                if (ny !in 0 until height) continue
                val nb = ny * width
                var i = left
                while (i <= right) {
                    if (open(nb + i) && (i == left || !open(nb + i - 1))) push(i, ny)
                    i++
                }
            }
        }
        return FillRegion.fromMask(filled, width, height)
    }

    /**
     * Rasterizes a closed polygon (interleaved x,y in grid units) with the even-odd rule:
     * a pixel is in when its centre is.
     */
    fun polygon(points: FloatArray, width: Int, height: Int): FillRegion {
        val n = points.size / 2
        val crossings = FloatArray(n)
        val spans = ArrayList<Int>()
        val rows = Array(height) { y ->
            val cy = y + 0.5f
            var count = 0
            for (i in 0 until n) {
                val j = (i + 1) % n
                val y1 = points[i * 2 + 1]
                val y2 = points[j * 2 + 1]
                if ((y1 <= cy) == (y2 <= cy)) continue
                val x1 = points[i * 2]
                val x2 = points[j * 2]
                crossings[count++] = x1 + (cy - y1) / (y2 - y1) * (x2 - x1)
            }
            crossings.sort(0, count)
            spans.clear()
            var k = 0
            while (k + 1 < count) {
                val x0 = ceil(crossings[k] - 0.5f).toInt().coerceAtLeast(0)
                val x1 = floor(crossings[k + 1] - 0.5f).toInt().coerceAtMost(width - 1)
                if (x0 <= x1) {
                    if (spans.isNotEmpty() && spans[spans.size - 1] >= x0 - 1) {
                        spans[spans.size - 1] = maxOf(spans[spans.size - 1], x1)
                    } else {
                        spans += x0
                        spans += x1
                    }
                }
                k += 2
            }
            spans.toIntArray()
        }
        return FillRegion(width, height, rows)
    }
}

/**
 * Turns a [FillRegion] into zig-zag paths that a round brush can trace to cover it.
 *
 * The region is split into vertical "chains" (one span per row, no branching), and each chain
 * becomes one back-and-forth path. Its turns walk down the region's edge row by row, so a round
 * brush [BRUSH_CELLS] wide covers every pixel and reaches the outline without crossing it.
 */
object FillTracer {
    /** Rows between passes of the zig-zag. */
    const val ROW_STEP = 2

    /**
     * Brush diameter in grid cells. Well over [ROW_STEP]: with only a sliver of overlap, Ink's
     * antialiasing leaves faint hairlines between neighbouring passes.
     */
    const val BRUSH_CELLS = 4.5f

    /** Pass ends stop this far inside the edge pixels so the fill reaches about a cell past them. */
    private const val EDGE_INSET = BRUSH_CELLS / 2f - 1.5f

    /** A span of one row: [y], inclusive [x0]..[x1]. */
    data class Span(val y: Int, val x0: Int, val x1: Int)

    /** Splits a region into chains of vertically stacked spans with no forks or joins. */
    fun chains(region: FillRegion): List<List<Span>> {
        val done = ArrayList<List<Span>>()
        var prevSpans = emptyList<Span>()
        var prevChains = emptyList<MutableList<Span>>()
        for (y in 0 until region.height) {
            val row = region.rows[y]
            val spans = (row.indices step 2).map { Span(y, row[it], row[it + 1]) }
            // How many spans each previous span touches below, and vice versa.
            val below = IntArray(prevSpans.size)
            val above = IntArray(spans.size)
            val link = IntArray(spans.size) { -1 }
            spans.forEachIndexed { i, s ->
                prevSpans.forEachIndexed { j, p ->
                    if (p.x0 <= s.x1 && s.x0 <= p.x1) {
                        below[j]++
                        above[i]++
                        link[i] = j
                    }
                }
            }
            val continued = BooleanArray(prevSpans.size)
            val chainsNow = spans.mapIndexed { i, s ->
                val j = link[i]
                if (above[i] == 1 && below[j] == 1) {
                    continued[j] = true
                    prevChains[j].also { it += s }
                } else {
                    mutableListOf(s)
                }
            }
            prevChains.forEachIndexed { j, chain -> if (!continued[j]) done += chain }
            prevSpans = spans
            prevChains = chainsNow
        }
        done += prevChains
        return done
    }

    /** Zig-zag paths covering the region: interleaved x,y at pixel centres, in grid units. */
    fun paths(region: FillRegion): List<FloatArray> = chains(region).flatMap(::zigZag)

    /**
     * Usually one path per chain. It's split wherever it would double straight back on itself:
     * Ink's mesh leaves hairline cracks along an exact 180° retrace.
     */
    internal fun zigZag(chain: List<Span>): List<FloatArray> {
        val picks = ArrayList<Int>(chain.size / ROW_STEP + 2)
        var i = 0
        while (i < chain.size) {
            picks += i
            i += ROW_STEP
        }
        if (picks.last() != chain.lastIndex) picks += chain.lastIndex

        val out = PathBuilder(chain.size * 4)
        // Pass ends, pulled in from the edge pixels (never past the span's middle).
        fun left(s: Span) = minOf(s.x0 + 0.5f + EDGE_INSET, (s.x0 + s.x1) / 2f + 0.5f)
        fun right(s: Span) = maxOf(s.x1 + 0.5f - EDGE_INSET, (s.x0 + s.x1) / 2f + 0.5f)
        picks.forEachIndexed { k, row ->
            val s = chain[row]
            val y = s.y + 0.5f
            val leftToRight = k % 2 == 0
            if (k == 0) out.add(if (leftToRight) left(s) else right(s), y)
            out.add(if (leftToRight) right(s) else left(s), y)
            val next = picks.getOrNull(k + 1) ?: return@forEachIndexed
            // Turn down to the next pass along the edge, one row at a time. Each step runs along
            // the wider row to the narrower one's end, then straight down, so it never leaves the
            // region (a diagonal shortcut would cut across the outline at inward corners).
            for (r in row until next) {
                val a = chain[r]
                val b = chain[r + 1]
                val ya = a.y + 0.5f
                val yb = b.y + 0.5f
                if (leftToRight) {
                    val m = minOf(right(a), right(b))
                    out.add(m, ya)
                    out.add(m, yb)
                    out.add(right(b), yb)
                } else {
                    val m = maxOf(left(a), left(b))
                    out.add(m, ya)
                    out.add(m, yb)
                    out.add(left(b), yb)
                }
            }
        }
        return out.finish()
    }

    /**
     * Interleaved x,y points. Drops repeats, merges straight runs that keep going the same way,
     * and starts a new path (from the last point) where the path would turn straight back.
     */
    private class PathBuilder(capacity: Int) {
        private val done = ArrayList<FloatArray>(1)
        private var data = FloatArray(maxOf(capacity, 8))
        private var size = 0

        fun add(x: Float, y: Float) {
            if (size >= 2 && data[size - 2] == x && data[size - 1] == y) return
            if (size >= 4) {
                val px = data[size - 4]
                val py = data[size - 3]
                val lx = data[size - 2]
                val ly = data[size - 1]
                val inColumn = px == lx && lx == x
                val inRow = py == ly && ly == y
                if (inColumn || inRow) {
                    val onward = (lx - px) * (x - lx) + (ly - py) * (y - ly) > 0f
                    if (onward) {
                        data[size - 2] = x
                        data[size - 1] = y
                    } else {
                        done += data.copyOf(size)
                        size = 0
                        push(lx, ly)
                        push(x, y)
                    }
                    return
                }
            }
            push(x, y)
        }

        private fun push(x: Float, y: Float) {
            if (size + 2 > data.size) data = data.copyOf(data.size * 2)
            data[size++] = x
            data[size++] = y
        }

        fun finish(): List<FloatArray> {
            if (size > 0) done += data.copyOf(size)
            return done
        }
    }
}
