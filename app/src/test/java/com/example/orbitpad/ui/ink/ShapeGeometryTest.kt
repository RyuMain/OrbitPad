package com.example.orbitpad.ui.ink

import com.example.orbitpad.domain.content.InkKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ShapeGeometryTest {

    @Test
    fun `closed shapes fill their box exactly and close up`() {
        InkShape.entries.filter { it.closed }.forEach { shape ->
            val pts = ShapeGeometry.outline(shape, 10f, 20f, 110f, 70f)
            val xs = pts.filterIndexed { i, _ -> i % 2 == 0 }
            val ys = pts.filterIndexed { i, _ -> i % 2 == 1 }
            assertEquals("$shape left", 10f, xs.min(), 0.01f)
            assertEquals("$shape right", 110f, xs.max(), 0.01f)
            assertEquals("$shape top", 20f, ys.min(), 0.01f)
            assertEquals("$shape bottom", 70f, ys.max(), 0.01f)
            assertEquals("$shape closes", pts[0], pts[pts.size - 2], 0.001f)
            assertEquals("$shape closes", pts[1], pts[pts.size - 1], 0.001f)
        }
    }

    @Test
    fun `dragging up and left gives the same box`() {
        val a = ShapeGeometry.outline(InkShape.STAR, 0f, 0f, 50f, 50f)
        val b = ShapeGeometry.outline(InkShape.STAR, 50f, 50f, 0f, 0f)
        assertTrue(a.contentEquals(b))
    }

    @Test
    fun `star has five points and five dents`() {
        val pts = ShapeGeometry.outline(InkShape.STAR, 0f, 0f, 100f, 100f)
        assertEquals((10 + 1) * 2, pts.size)
        // The first point is the top tip, centred.
        assertEquals(50f, pts[0], 0.01f)
        assertEquals(0f, pts[1], 0.01f)
    }

    @Test
    fun `square and diamond corners`() {
        assertTrue(ShapeGeometry.outline(InkShape.SQUARE, 0f, 0f, 4f, 2f).contentEquals(floatArrayOf(0f, 0f, 4f, 0f, 4f, 2f, 0f, 2f, 0f, 0f)))
        assertTrue(ShapeGeometry.outline(InkShape.DIAMOND, 0f, 0f, 4f, 2f).contentEquals(floatArrayOf(2f, 0f, 4f, 1f, 2f, 2f, 0f, 1f, 2f, 0f)))
    }

    @Test
    fun `line runs point to point and arrow adds two barbs`() {
        assertTrue(ShapeGeometry.outline(InkShape.LINE, 1f, 2f, 30f, 40f).contentEquals(floatArrayOf(1f, 2f, 30f, 40f)))
        val arrow = ShapeGeometry.outline(InkShape.ARROW, 0f, 0f, 100f, 0f, headLength = 20f)
        assertEquals(10, arrow.size)
        // Both barbs sit behind the tip, one on each side.
        assertTrue(arrow[4] < 100f && arrow[8] < 100f)
        assertTrue(arrow[5] * arrow[9] < 0f)
        // The tip is revisited between the barbs so it stays one stroke.
        assertEquals(100f, arrow[6], 0f)
    }

    @Test
    fun `arrow head shrinks on short arrows`() {
        val arrow = ShapeGeometry.outline(InkShape.ARROW, 0f, 0f, 20f, 0f, headLength = 50f)
        assertTrue(20f - arrow[4] <= 20f * 0.45f + 0.01f)
    }

    @Test
    fun `nearly square drags snap square`() {
        val [x, y] = ShapeGeometry.snapEnd(InkShape.CIRCLE, 0f, 0f, 100f, 93f)
        assertEquals(100f, x, 0.001f)
        assertEquals(100f, y, 0.001f)
        val [ux, uy] = ShapeGeometry.snapEnd(InkShape.CIRCLE, 0f, 0f, -100f, -94f)
        assertEquals(-100f, ux, 0.001f)
        assertEquals(-100f, uy, 0.001f)
        // Clearly a rectangle: left alone.
        val [rx, ry] = ShapeGeometry.snapEnd(InkShape.SQUARE, 0f, 0f, 100f, 60f)
        assertEquals(100f, rx, 0f)
        assertEquals(60f, ry, 0f)
    }

    @Test
    fun `lines snap to straight and diagonal`() {
        val [hx, hy] = ShapeGeometry.snapEnd(InkShape.LINE, 0f, 0f, 100f, 6f)
        assertEquals(0f, hy, 0.01f)
        assertTrue(abs(hx - 100.18f) < 0.05f)
        val [dx, dy] = ShapeGeometry.snapEnd(InkShape.ARROW, 0f, 0f, 70f, -66f)
        assertEquals(dx, -dy, 0.01f)
        // 20° is nowhere near a snap angle.
        val [fx, fy] = ShapeGeometry.snapEnd(InkShape.LINE, 0f, 0f, 94f, 34f)
        assertEquals(94f, fx, 0f)
        assertEquals(34f, fy, 0f)
    }

    @Test
    fun `tool modes are exclusive`() {
        val tools = InkTools()
        assertTrue(tools.freehand)
        tools.selectFill()
        assertTrue(tools.fill)
        assertFalse(tools.freehand)
        tools.selectShape(InkShape.HEART)
        assertFalse(tools.fill)
        assertEquals(InkShape.HEART, tools.shape)
        tools.selectEraser()
        assertNull(tools.shape)
        assertTrue(tools.eraser)
        tools.selectShape()
        // Reopening Shapes returns to the last pick.
        assertEquals(InkShape.HEART, tools.shape)
        assertFalse(tools.eraser)
        tools.selectKind(InkKind.MARKER)
        assertTrue(tools.freehand)
        assertNull(tools.shape)
        tools.selectKind(InkKind.ERASER)
        assertTrue(tools.eraser)
        assertFalse(tools.fill)
    }

    @Test
    fun `active shape translation shifts all coordinates equally`() {
        val closed = ActiveShape(InkShape.STAR, 10f, 20f, 110f, 120f).translated(25f, -15f)
        assertEquals(35f, closed.x1, 0.001f)
        assertEquals(5f, closed.y1, 0.001f)
        assertEquals(135f, closed.x2, 0.001f)
        assertEquals(105f, closed.y2, 0.001f)

        val line = ActiveShape(InkShape.ARROW, 0f, 10f, 80f, 50f).translated(-10f, 30f)
        assertEquals(-10f, line.x1, 0.001f)
        assertEquals(40f, line.y1, 0.001f)
        assertEquals(70f, line.x2, 0.001f)
        assertEquals(80f, line.y2, 0.001f)
    }

    @Test
    fun `handle positions omit edge midpoints when box is narrower than minEdgeSpan`() {
        val small = ActiveShape(InkShape.SQUARE, 0f, 0f, 30f, 30f)
        val handlesSmall = ShapeGeometry.handlePositions(small, visualPad = 0f, minEdgeSpan = 56f).map { it.first }
        assertEquals(
            listOf(ShapeHandle.TOP_LEFT, ShapeHandle.TOP_RIGHT, ShapeHandle.BOTTOM_RIGHT, ShapeHandle.BOTTOM_LEFT),
            handlesSmall,
        )

        val wide = ActiveShape(InkShape.SQUARE, 0f, 0f, 100f, 100f)
        val handlesWide = ShapeGeometry.handlePositions(wide, visualPad = 0f, minEdgeSpan = 56f).map { it.first }
        assertEquals(8, handlesWide.size)

        val line = ActiveShape(InkShape.LINE, 10f, 20f, 90f, 40f)
        assertEquals(
            listOf(ShapeHandle.START, ShapeHandle.END),
            ShapeGeometry.handlePositions(line).map { it.first },
        )
    }

    @Test
    fun `hit test prefers handles over body and detects outside`() {
        val box = ActiveShape(InkShape.CIRCLE, 100f, 100f, 200f, 200f)
        assertEquals(
            ShapeHandle.TOP_LEFT,
            ShapeGeometry.hitTestHandle(box, 95f, 96f, handleRadius = 15f, visualPad = 4f),
        )
        assertEquals(
            ShapeHandle.RIGHT,
            ShapeGeometry.hitTestHandle(box, 204f, 150f, handleRadius = 15f, visualPad = 4f, minEdgeSpan = 40f),
        )
        assertNull(ShapeGeometry.hitTestHandle(box, 150f, 150f, handleRadius = 15f, visualPad = 4f))
        assertTrue(ShapeGeometry.hitTestBody(box, 150f, 150f, padding = 10f))
        assertFalse(ShapeGeometry.hitTestBody(box, 230f, 150f, padding = 10f))

        val arrow = ActiveShape(InkShape.ARROW, 50f, 100f, 200f, 100f)
        assertEquals(ShapeHandle.START, ShapeGeometry.hitTestHandle(arrow, 52f, 103f, handleRadius = 15f))
        assertEquals(ShapeHandle.END, ShapeGeometry.hitTestHandle(arrow, 198f, 96f, handleRadius = 15f))
        assertTrue(ShapeGeometry.hitTestBody(arrow, 125f, 108f, padding = 14f))
    }

    @Test
    fun `resizing closed shape anchors opposite side and enforces minimum size`() {
        val start = ActiveShape(InkShape.SQUARE, 100f, 100f, 200f, 200f)

        // Dragging bottom-right corner resizes while keeping top-left anchored.
        val enlarged = ShapeGeometry.resize(start, ShapeHandle.BOTTOM_RIGHT, 260f, 220f, minSize = 14f)
        assertEquals(100f, enlarged.left, 0.001f)
        assertEquals(100f, enlarged.top, 0.001f)
        assertEquals(260f, enlarged.right, 0.001f)
        assertEquals(220f, enlarged.bottom, 0.001f)

        // Dragging top-left nearly square snaps proportions.
        val snapped = ShapeGeometry.resize(start, ShapeHandle.TOP_LEFT, 50f, 54f, minSize = 14f)
        assertEquals(snapped.width, snapped.height, 0.001f)
        assertEquals(200f, snapped.right, 0.001f)
        assertEquals(200f, snapped.bottom, 0.001f)

        // Edge handle stretches only one axis and clamps to minSize.
        val squeezed = ShapeGeometry.resize(start, ShapeHandle.LEFT, 250f, 150f, minSize = 20f)
        assertEquals(180f, squeezed.left, 0.001f)
        assertEquals(200f, squeezed.right, 0.001f)
        assertEquals(100f, squeezed.top, 0.001f)
        assertEquals(200f, squeezed.bottom, 0.001f)
    }

    @Test
    fun `resizing open shape snaps angles and prevents zero length`() {
        val line = ActiveShape(InkShape.LINE, 100f, 100f, 200f, 100f)
        val movedEnd = ShapeGeometry.resize(line, ShapeHandle.END, 200f, 104f, minSize = 14f)
        assertEquals(100f, movedEnd.x1, 0.001f)
        assertEquals(100f, movedEnd.y1, 0.001f)
        assertEquals(100f, movedEnd.y2, 0.01f)

        val collapsed = ShapeGeometry.resize(line, ShapeHandle.START, 200f, 100f, minSize = 20f)
        val len = kotlin.math.hypot(collapsed.x2 - collapsed.x1, collapsed.y2 - collapsed.y1)
        assertEquals(20f, len, 0.01f)
    }
}
