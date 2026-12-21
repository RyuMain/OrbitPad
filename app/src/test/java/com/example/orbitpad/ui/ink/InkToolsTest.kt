package com.example.orbitpad.ui.ink

import com.example.orbitpad.domain.content.InkKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InkToolsTest {

    @Test
    fun `epsilonFor stays within valid ink bounds for all kinds and scales`() {
        val sizes = listOf(0.05f, 1f, 8f, 40f, 200f)
        val scales = listOf(0.2f, 0.5f, 1f, 2f)
        for (kind in InkKind.entries) {
            for (size in sizes) {
                for (unitsPerPx in scales) {
                    val epsilon = InkTools.epsilonFor(kind, size, unitsPerPx)
                    assertTrue("epsilon $epsilon must be > 0 for $kind size=$size", epsilon > 0f)
                    assertTrue("epsilon $epsilon must be <= size $size for $kind", epsilon <= size)
                }
            }
        }
    }

    @Test
    fun `epsilonFor uses tuned pixel tolerances on 1x canvas`() {
        assertEquals(0.5f, InkTools.epsilonFor(InkKind.MARKER, size = 12f, unitsPerPx = 1f), 0.0001f)
        assertEquals(0.5f, InkTools.epsilonFor(InkKind.PAINT, size = 24f, unitsPerPx = 1f), 0.0001f)
        assertEquals(1.0f, InkTools.epsilonFor(InkKind.SPRAY, size = 40f, unitsPerPx = 1f), 0.0001f)
    }

    @Test
    fun `epsilonFor scales proportionally for zoomed-in PDF coordinates`() {
        val markerScaled = InkTools.epsilonFor(InkKind.MARKER, size = 4f, unitsPerPx = 0.5f)
        assertEquals(0.25f, markerScaled, 0.0001f)
    }

    @Test
    fun `eraser tool parameters remain independent from drawing brush girth and opacity`() {
        val tools = InkTools()
        tools.girth = 5f
        tools.opacity = 0.7f
        tools.selectKind(InkKind.ERASER)
        assertTrue(tools.eraser)

        tools.eraserSize = 36f
        tools.eraserHardness = 0.4f
        tools.eraserOpacity = 0.55f

        tools.selectKind(InkKind.PENCIL)
        assertEquals(false, tools.eraser)
        assertEquals(5f, tools.girth, 0.0001f)
        assertEquals(0.7f, tools.opacity, 0.0001f)

        tools.selectKind(InkKind.ERASER)
        assertTrue(tools.eraser)
        assertEquals(36f, tools.eraserSize, 0.0001f)
        assertEquals(0.4f, tools.eraserHardness, 0.0001f)
        assertEquals(0.55f, tools.eraserOpacity, 0.0001f)
    }

    @Test
    fun `computeEraserRenderParams produces crisp hard edge vs soft feathered edge and scaled blur`() {
        val hard = computeEraserRenderParams(size = 24f, hardness = 1f, opacity = 1f, scale = 1f)
        assertEquals(24f, hard.coreWidth, 0.001f)
        assertEquals(0f, hard.blurRadius, 0.001f)
        assertEquals(255, hard.alphaInt)

        val soft = computeEraserRenderParams(size = 24f, hardness = 0f, opacity = 0.5f, scale = 1f)
        assertEquals(12f, soft.coreWidth, 0.001f)
        assertTrue(soft.blurRadius > 5f)
        assertEquals(128, soft.alphaInt)

        val zoomed = computeEraserRenderParams(size = 72f, hardness = 0f, opacity = 1f, scale = 8f)
        assertTrue(zoomed.blurRadius * 8f <= 120.01f)
    }

    @Test
    fun `InkEraser deduplicates tiny jitter, tracks bounds, and resets on cancel`() {
        val eraser = InkEraser()
        eraser.start(size = 20f, hardness = 0.8f, opacity = 0.9f)
        val first = eraser.addPoint(100f, 200f)!!
        assertEquals(1, first.points.size)

        // Sub-threshold move (< 20 * 0.08 = 1.6) should not bloat point list.
        val jitter = eraser.addPoint(100.5f, 200.4f)!!
        assertEquals(1, jitter.points.size)

        val moved = eraser.addPoint(140f, 230f)!!
        assertEquals(2, moved.points.size)
        assertEquals(100f, moved.minX, 0.001f)
        assertEquals(140f, moved.maxX, 0.001f)
        assertEquals(200f, moved.minY, 0.001f)
        assertEquals(230f, moved.maxY, 0.001f)
        assertEquals(0.8f, moved.hardness, 0.001f)
        assertEquals(0.9f, moved.opacity, 0.001f)

        eraser.cancel()
        assertEquals(emptyList<androidx.ink.strokes.Stroke>(), eraser.finish(emptyList()))
    }

    @Test
    fun `distanceSquaredPointToSegment measures exact perpendicular and endpoint distances`() {
        assertEquals(25f, distanceSquaredPointToSegment(5f, 5f, 0f, 0f, 10f, 0f), 0.001f)
        assertEquals(25f, distanceSquaredPointToSegment(-3f, 4f, 0f, 0f, 10f, 0f), 0.001f)
        assertEquals(16f, distanceSquaredPointToSegment(2f, 6f, 2f, 2f, 2f, 2f), 0.001f)
    }
}
