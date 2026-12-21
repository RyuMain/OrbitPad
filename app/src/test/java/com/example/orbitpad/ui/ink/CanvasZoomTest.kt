package com.example.orbitpad.ui.ink

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import com.example.orbitpad.domain.content.InkKind
import com.example.orbitpad.domain.content.PageSize
import com.example.orbitpad.ui.editor.annotation.AnnotationDocumentLayout
import com.example.orbitpad.ui.editor.annotation.quantizedRenderZoom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CanvasZoomTest {

    @Test
    fun `clampCanvasPan locks drawing canvas pan to zero at 1x`() {
        val viewport = IntSize(1000, 1800)
        val clamped = clampCanvasPan(
            zoom = 1f,
            pan = Offset(120f, -240f),
            viewportSize = viewport,
            contentSize = Size(1000f, 1800f),
        )
        assertEquals(Offset.Zero, clamped)
    }

    @Test
    fun `clampCanvasPan constrains zoomed canvas within viewport bounds`() {
        val viewport = IntSize(1000, 2000)
        val clamped = clampCanvasPan(
            zoom = 3f,
            pan = Offset(-2500f, 50f),
            viewportSize = viewport,
            contentSize = Size(1000f, 2000f),
        )
        assertEquals(Offset(-2000f, 0f), clamped)
    }

    @Test
    fun `clampCanvasPan allows vertical scroll of multi-page document at 1x`() {
        val viewport = IntSize(1000, 1800)
        val content = Size(1000f, 4500f)
        val clamped = clampCanvasPan(
            zoom = 1f,
            pan = Offset(40f, -1200f),
            viewportSize = viewport,
            contentSize = content,
        )
        assertEquals(Offset(0f, -1200f), clamped)

        val bottomClamped = clampCanvasPan(
            zoom = 1f,
            pan = Offset(0f, -3500f),
            viewportSize = viewport,
            contentSize = content,
        )
        assertEquals(Offset(0f, 1800f - 4500f), bottomClamped)
    }

    @Test
    fun `zoomAroundPoint keeps focal content point stationary on screen`() {
        val viewport = IntSize(1000, 2000)
        val content = Size(1000f, 2000f)
        val focal = Offset(400f, 700f)
        val startZoom = 1.5f
        val startPan = Offset(-150f, -250f)
        val contentBefore = (focal - startPan) / startZoom

        val zoomRes = zoomAroundPoint(
            currentZoom = startZoom,
            currentPan = startPan,
            targetZoom = 3f,
            focalPoint = focal,
            panDelta = Offset.Zero,
            viewportSize = viewport,
            contentSize = content,
        )
        val nextZoom = zoomRes.first
        val nextPan = zoomRes.second
        val contentAfter = (focal - nextPan) / nextZoom
        assertEquals(3f, nextZoom, 0.0001f)
        assertEquals(contentBefore.x, contentAfter.x, 0.01f)
        assertEquals(contentBefore.y, contentAfter.y, 0.01f)
    }

    @Test
    fun `zoomAroundPoint clamps target zoom to min and max bounds`() {
        val viewport = IntSize(1000, 2000)
        val content = Size(1000f, 2000f)
        val minRes = zoomAroundPoint(2f, Offset.Zero, 0.2f, Offset(500f, 500f), Offset.Zero, viewport, content)
        val maxRes = zoomAroundPoint(2f, Offset.Zero, 12f, Offset(500f, 500f), Offset.Zero, viewport, content)
        assertEquals(CanvasZoomState.DEFAULT_MIN_ZOOM, minRes.first, 0.0001f)
        assertEquals(CanvasZoomState.DEFAULT_MAX_ZOOM, maxRes.first, 0.0001f)
    }

    @Test
    fun `epsilonFor reduces tolerance when zoomed in while remaining positive`() {
        val normal = InkTools.epsilonFor(InkKind.PEN, size = 8f, unitsPerPx = 1f, epsilonScale = 1f)
        val zoomed = InkTools.epsilonFor(InkKind.PEN, size = 8f, unitsPerPx = 1f, epsilonScale = 0.25f)
        assertTrue(zoomed < normal)
        assertTrue(zoomed > 0f)
    }

    @Test
    fun `annotation document layout round-trips doc and page coordinates at zoom`() {
        val layout = AnnotationDocumentLayout(
            pageSizes = listOf(PageSize(600f, 800f), PageSize(600f, 800f)),
            viewportWidthPx = 1000f,
            horizontalPadPx = 50f,
            topPadPx = 20f,
            bottomPadPx = 100f,
            pageGapPx = 30f,
        )
        // pageWidth1x = 900, baseScale = 1.5, pageHeight1x = 1200
        // Page 0: y in 20..1220; Page 1: y in 1250..2450
        assertNull(layout.pageIndexAtDocPoint(10f, 100f))
        assertNull(layout.pageIndexAtDocPoint(200f, 1235f))
        assertEquals(0, layout.pageIndexAtDocPoint(200f, 500f))
        assertEquals(1, layout.pageIndexAtDocPoint(200f, 1500f))
        assertEquals(1, layout.nearestPageIndexForDocY(1240f))

        val zoom = 2.5f
        val pan = Offset(-420f, -900f)
        val pagePoint = layout.docToPage(pageIndex = 1, docX = 350f, docY = 1700f)
        val screenPoint = layout.pageToScreen(pageIndex = 1, pageX = pagePoint.x, pageY = pagePoint.y, zoom = zoom, pan = pan)
        val expectedScreenX = 350f * zoom + pan.x
        val expectedScreenY = 1700f * zoom + pan.y
        assertEquals(expectedScreenX, screenPoint.x, 0.01f)
        assertEquals(expectedScreenY, screenPoint.y, 0.01f)
    }

    @Test
    fun `quantizedRenderZoom steps cleanly across zoom ranges`() {
        assertEquals(1f, quantizedRenderZoom(1f), 0.001f)
        assertEquals(1f, quantizedRenderZoom(1.1f), 0.001f)
        assertEquals(1.5f, quantizedRenderZoom(1.5f), 0.001f)
        assertEquals(2f, quantizedRenderZoom(2.2f), 0.001f)
        assertEquals(3f, quantizedRenderZoom(4.5f), 0.001f)
    }
}
