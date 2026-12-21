package com.example.orbitpad.ui.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

class FillGeometryTest {

    /** A grid with the given cells blocked. */
    private fun grid(w: Int, h: Int, wall: (Int, Int) -> Boolean) = BooleanArray(w * h) { wall(it % w, it / w) }

    /** A 1-cell square outline from (l,t) to (r,b) inclusive. */
    private fun box(l: Int, t: Int, r: Int, b: Int) = { x: Int, y: Int ->
        (x in l..r && (y == t || y == b)) || (y in t..b && (x == l || x == r))
    }

    @Test
    fun `fill stays inside a closed outline`() {
        val w = 40
        val h = 30
        val region = FloodFill.fill(grid(w, h, box(5, 5, 20, 15)), w, h, 10, 10)!!
        // Interior of a 16x11 box with 1-cell walls: 14 x 9.
        assertEquals(14L * 9L, region.pixelCount)
        assertTrue(region.contains(6, 6))
        assertFalse(region.contains(5, 5))
        assertFalse(region.contains(25, 10))
    }

    @Test
    fun `fill outside an outline covers everything else`() {
        val w = 40
        val h = 30
        val walls = grid(w, h, box(5, 5, 20, 15))
        val region = FloodFill.fill(walls, w, h, 0, 0)!!
        val wallCount = walls.count { it }
        assertEquals((w * h - wallCount - 14 * 9).toLong(), region.pixelCount)
        assertFalse(region.contains(10, 10))
    }

    @Test
    fun `a gap lets the fill spill out`() {
        val w = 30
        val h = 30
        val outline = box(5, 5, 20, 20)
        val region = FloodFill.fill(grid(w, h) { x, y -> outline(x, y) && !(x == 20 && y == 12) }, w, h, 10, 10)!!
        assertTrue(region.contains(25, 25))
    }

    @Test
    fun `tapping ink or outside the grid fills nothing`() {
        val walls = grid(20, 20, box(2, 2, 10, 10))
        assertNull(FloodFill.fill(walls, 20, 20, 2, 5))
        assertNull(FloodFill.fill(walls, 20, 20, -1, 5))
        assertNull(FloodFill.fill(walls, 20, 20, 5, 20))
    }

    @Test
    fun `fill ignores diagonal leaks`() {
        // Two cells touching only at a corner must not let 4-connected paint through.
        val w = 12
        val h = 12
        val diagonalWall = grid(w, h) { x, y -> x + y == 11 }
        val region = FloodFill.fill(diagonalWall, w, h, 0, 0)!!
        assertFalse(region.contains(11, 11))
        assertTrue(region.contains(0, 10))
    }

    @Test
    fun `polygon raster matches area`() {
        // A 20x10 rectangle.
        val rect = FloodFill.polygon(floatArrayOf(2f, 3f, 22f, 3f, 22f, 13f, 2f, 13f), 30, 20)
        assertEquals(200L, rect.pixelCount)
        // A right triangle with legs 40: area 800, raster within a row's worth.
        val tri = FloodFill.polygon(floatArrayOf(0f, 0f, 40f, 40f, 0f, 40f), 50, 50)
        assertTrue(tri.pixelCount in 780L..820L)
    }

    @Test
    fun `a convex region is one chain`() {
        val region = FloodFill.polygon(ShapeGeometry.outline(InkShape.CIRCLE, 1f, 1f, 41f, 41f), 44, 44)
        assertEquals(1, FillTracer.chains(region).size)
    }

    @Test
    fun `forks split into separate chains`() {
        // A "U": two legs joined by a bottom bar.
        val w = 30
        val h = 30
        val u = BooleanArray(w * h) { i ->
            val x = i % w
            val y = i / w
            (y in 2..20 && (x in 2..8 || x in 20..26)) || (y in 21..26 && x in 2..26)
        }
        val region = FillRegion.fromMask(u, w, h)
        val chains = FillTracer.chains(region)
        assertEquals(3, chains.size)
        assertEquals(region.pixelCount, chains.sumOf { c -> c.sumOf { (it.x1 - it.x0 + 1).toLong() } })
    }

    @Test
    fun `zig-zag brush covers every filled pixel and barely spills`() {
        val shapes = listOf(InkShape.CIRCLE, InkShape.STAR, InkShape.HEART, InkShape.TRIANGLE)
        for (shape in shapes) {
            val region = FloodFill.polygon(ShapeGeometry.outline(shape, 2f, 2f, 62f, 52f), 66, 56)
            val paths = FillTracer.paths(region)
            val radius = FillTracer.BRUSH_CELLS / 2f
            for (y in 0 until region.height) for (x in 0 until region.width) {
                val d = distanceToPaths(paths, x + 0.5f, y + 0.5f)
                if (region.contains(x, y)) {
                    assertTrue("$shape: ($x,$y) uncovered, distance $d", d <= radius)
                } else if (d <= radius - 0.01f) {
                    // Any spill must hug the region: next to a filled pixel (it tucks under the outline).
                    assertTrue("$shape: ($x,$y) spilled", nearRegion(region, x, y))
                }
            }
        }
    }

    @Test
    fun `bucket walls follow the tapped color`() {
        val clear = 0x00000000
        val faint = 0x40FFFFFF
        val white = 0xFFFFFFFF.toInt()
        val blue = 0xFF4A90E2.toInt()
        val nearBlue = 0xFF5098E8.toInt()
        val pixels = intArrayOf(clear, faint, white, blue, nearBlue)
        // Bare paper: only solid ink walls in.
        assertTrue(InkFill.wallsAround(pixels, clear).contentEquals(booleanArrayOf(false, false, true, true, true)))
        // On an earlier blue fill: everything that isn't (about) that blue is a wall.
        assertTrue(InkFill.wallsAround(pixels, blue).contentEquals(booleanArrayOf(true, true, true, false, false)))
    }

    @Test
    fun `paths never double straight back on themselves`() {
        for (shape in InkShape.entries.filter { it.closed }) {
            val region = FloodFill.polygon(ShapeGeometry.outline(shape, 2f, 2f, 92f, 72f), 96, 76)
            for (p in FillTracer.paths(region)) {
                for (i in 1 until p.size / 2 - 1) {
                    val ax = p[i * 2] - p[i * 2 - 2]
                    val ay = p[i * 2 + 1] - p[i * 2 - 1]
                    val bx = p[i * 2 + 2] - p[i * 2]
                    val by = p[i * 2 + 3] - p[i * 2 + 1]
                    val collinear = ax * by - ay * bx == 0f
                    assertFalse("$shape retraces at point $i", collinear && ax * bx + ay * by < 0f)
                }
            }
        }
    }

    @Test
    fun `zig-zag alternates direction and keeps the last row`() {
        val region = FillRegion(10, 5, Array(5) { intArrayOf(2, 7) })
        val path = FillTracer.paths(region).single()
        // Rows 0, 2, 4 -> three passes, two points each.
        assertEquals(12, path.size)
        // Ends sit 0.75 cells inside the edge pixel centres.
        assertEquals(3.25f, path[0]); assertEquals(6.75f, path[2])
        assertEquals(6.75f, path[4]); assertEquals(3.25f, path[6])
        assertEquals(4.5f, path[11])
    }

    private fun nearRegion(region: FillRegion, x: Int, y: Int, reach: Int = 2): Boolean {
        for (dy in -reach..reach) for (dx in -reach..reach) if (region.contains(x + dx, y + dy)) return true
        return false
    }

    private fun distanceToPaths(paths: List<FloatArray>, px: Float, py: Float): Float {
        var best = Float.MAX_VALUE
        for (p in paths) {
            if (p.size == 2) best = min(best, hypot(px - p[0], py - p[1]))
            for (i in 0 until p.size / 2 - 1) {
                best = min(best, segmentDistance(px, py, p[i * 2], p[i * 2 + 1], p[i * 2 + 2], p[i * 2 + 3]))
            }
        }
        return best
    }

    private fun segmentDistance(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax
        val dy = by - ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0f) 0f else max(0f, min(1f, ((px - ax) * dx + (py - ay) * dy) / len2))
        return hypot(px - (ax + t * dx), py - (ay + t * dy))
    }
}
