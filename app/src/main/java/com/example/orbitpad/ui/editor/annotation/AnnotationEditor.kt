package com.example.orbitpad.ui.editor.annotation

import android.graphics.Matrix as AndroidMatrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.ink.authoring.compose.InProgressStrokes
import androidx.ink.brush.Brush
import androidx.ink.brush.ExperimentalInkBarrelTwistApi
import androidx.ink.brush.compose.composeColor
import androidx.ink.brush.compose.createWithComposeColor
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import com.example.orbitpad.domain.content.AnnotationSource
import com.example.orbitpad.domain.content.CommentData
import com.example.orbitpad.domain.content.PageSize
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitMotion
import com.example.orbitpad.ui.components.OrbitSurfaces
import com.example.orbitpad.ui.ink.DryInkCache
import com.example.orbitpad.ui.ink.InkPalette
import com.example.orbitpad.ui.ink.InkRecents
import com.example.orbitpad.ui.ink.InkTextures
import com.example.orbitpad.ui.ink.InkToolboxButton
import com.example.orbitpad.ui.ink.InkToolsPanel
import com.example.orbitpad.ui.ink.KindChip
import com.example.orbitpad.ui.ink.ZoomControlsPill
import com.example.orbitpad.ui.ink.adaptedTo
import com.example.orbitpad.ui.ink.canvasTransformGestures
import com.example.orbitpad.ui.ink.drawDryInk
import com.example.orbitpad.ui.ink.drawEraserCursor
import com.example.orbitpad.ui.ink.rememberCanvasZoomState
import com.example.orbitpad.ui.editor.titleFontFamily
import com.example.orbitpad.ui.security.rememberLockManager
import com.example.orbitpad.ui.theme.Slate
import java.util.IdentityHashMap
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Ink on document pages is always slate: pages are white paper in both themes. */
private val PaperInk = Slate
private const val MAX_PAGE_RENDER_PX = 2400
private const val SHARP_TILE_SETTLE_MS = 150L

/** A sharp render of the visible part of a page; bounds in 1x page pixels. */
private class SharpTile(
    val image: ImageBitmap,
    val left1x: Float,
    val top1x: Float,
    val right1x: Float,
    val bottom1x: Float,
)

/** What the note dialog is editing: a new note at a point, or an existing one. */
private data class NoteTarget(val page: Int, val x: Float, val y: Float, val existing: CommentData? = null)

/** Where a pin last landed on screen, before any drag offset. Written during placement. */
private class PinPlacement {
    var x = 0
    var y = 0
    var width = 0
    var height = 0
}

internal data class AnnotationPageMetrics(
    val index: Int,
    val baseScale: Float,
    val top1x: Float,
    val bottom1x: Float,
    val height1x: Float,
)

internal class AnnotationDocumentLayout(
    pageSizes: List<PageSize>,
    viewportWidthPx: Float,
    horizontalPadPx: Float,
    topPadPx: Float,
    bottomPadPx: Float,
    pageGapPx: Float,
) {
    val pageLeft1x: Float = horizontalPadPx
    val pageWidth1x: Float = (viewportWidthPx - horizontalPadPx * 2f).coerceAtLeast(1f)
    val pageRight1x: Float = pageLeft1x + pageWidth1x
    val pages: List<AnnotationPageMetrics>
    val totalHeight1x: Float

    init {
        var y = topPadPx
        pages = pageSizes.mapIndexed { index, size ->
            val safeW = size.width.coerceAtLeast(1f)
            val baseScale = pageWidth1x / safeW
            val height1x = size.height * baseScale
            val top = y
            val bottom = top + height1x
            y = bottom + pageGapPx
            AnnotationPageMetrics(
                index = index,
                baseScale = baseScale,
                top1x = top,
                bottom1x = bottom,
                height1x = height1x,
            )
        }
        totalHeight1x = if (pages.isEmpty()) 0f else pages.last().bottom1x + bottomPadPx
    }

    fun pageIndexAtDocPoint(docX: Float, docY: Float): Int? {
        if (docX < pageLeft1x || docX > pageRight1x) return null
        return pages.firstOrNull { docY in it.top1x..it.bottom1x }?.index
    }

    fun nearestPageIndexForDocY(docY: Float): Int? {
        if (pages.isEmpty()) return null
        pages.firstOrNull { docY in it.top1x..it.bottom1x }?.let { return it.index }
        return pages.minBy { page ->
            when {
                docY < page.top1x -> page.top1x - docY
                docY > page.bottom1x -> docY - page.bottom1x
                else -> 0f
            }
        }.index
    }

    fun docToPage(pageIndex: Int, docX: Float, docY: Float): Offset {
        val page = pages[pageIndex]
        return Offset(
            x = (docX - pageLeft1x) / page.baseScale,
            y = (docY - page.top1x) / page.baseScale,
        )
    }

    fun pageToScreen(pageIndex: Int, pageX: Float, pageY: Float, zoom: Float, pan: Offset): Offset {
        val page = pages[pageIndex]
        val scale = page.baseScale * zoom
        return Offset(
            x = pageLeft1x * zoom + pan.x + pageX * scale,
            y = page.top1x * zoom + pan.y + pageY * scale,
        )
    }
}

internal fun quantizedRenderZoom(zoom: Float): Float = when {
    zoom <= 1.15f -> 1f
    zoom <= 1.75f -> 1.5f
    zoom <= 2.5f -> 2f
    else -> 3f
}

@Composable
fun AnnotationEditor(vm: AnnotationEditorViewModel, contentPadding: PaddingValues, isViewerMode: Boolean = false) {
    if (vm.source == null) {
        ImportState(vm, Modifier.padding(contentPadding), isViewerMode)
        return
    }

    var noteTarget by remember { mutableStateOf<NoteTarget?>(null) }
    var toolboxOpen by rememberSaveable { mutableStateOf(false) }
    // The sticky note being dragged, and how far (screen px). The offset is only read during
    // placement, so a drag moves the note without recomposing the page.
    var draggingNoteId by remember { mutableStateOf<String?>(null) }
    var noteDragOffset by remember { mutableStateOf(Offset.Zero) }
    val haptics = LocalHapticFeedback.current

    val density = LocalDensity.current
    val horizontalPadPx = with(density) { 16.dp.toPx() }
    val topPadPx = with(density) { 12.dp.toPx() }
    val bottomPadPx = with(density) { 140.dp.toPx() }
    val pageGapPx = with(density) { 16.dp.toPx() }
    val cornerRadiusPx = with(density) { 6.dp.toPx() }
    val borderStrokePx = with(density) { 1.dp.toPx() }
    val eraserDocDiameterPx = vm.tools.eraserSize * density.density

    val zoomState = rememberCanvasZoomState()
    val gestureScope = rememberCoroutineScope()

    LaunchedEffect(vm.source) {
        zoomState.reset(keepVerticalScroll = false)
    }

    Box(
        Modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding()),
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .clipToBounds(),
        ) {
            val viewportWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val viewportHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val docLayout = remember(vm.doc.pages, viewportWidthPx, horizontalPadPx, topPadPx, bottomPadPx, pageGapPx) {
                AnnotationDocumentLayout(
                    pageSizes = vm.doc.pages,
                    viewportWidthPx = viewportWidthPx,
                    horizontalPadPx = horizontalPadPx,
                    topPadPx = topPadPx,
                    bottomPadPx = bottomPadPx,
                    pageGapPx = pageGapPx,
                )
            }

            LaunchedEffect(viewportWidthPx, viewportHeightPx, docLayout.totalHeight1x) {
                zoomState.updateBounds(
                    viewport = IntSize(viewportWidthPx.roundToInt(), viewportHeightPx.roundToInt()),
                    content = Size(viewportWidthPx, docLayout.totalHeight1x),
                )
            }

            val zoom = zoomState.zoom
            val pan = zoomState.pan
            val renderWidthPx = (docLayout.pageWidth1x * quantizedRenderZoom(zoom))
                .roundToInt()
                .coerceIn(1, MAX_PAGE_RENDER_PX)

            val pageBitmaps = remember(vm.source) { mutableStateMapOf<Int, ImageBitmap>() }
            val visiblePages = remember(docLayout, zoom, pan, viewportHeightPx) {
                docLayout.pages.filter { page ->
                    val topScreen = page.top1x * zoom + pan.y
                    val bottomScreen = page.bottom1x * zoom + pan.y
                    bottomScreen >= 0f && topScreen <= viewportHeightPx
                }
            }

            visiblePages.forEach { page ->
                key(page.index) {
                    LaunchedEffect(page.index, renderWidthPx, vm.source) {
                        val rendered = vm.renderPage(page.index, renderWidthPx)
                        if (rendered != null) {
                            pageBitmaps[page.index] = rendered.asImageBitmap()
                        }
                    }
                }
            }

            // Full pages are capped at MAX_PAGE_RENDER_PX wide, which goes soft past ~2.4x zoom.
            // Once the view settles there, the visible part of each PDF page is re-rendered at
            // true screen resolution and drawn over the page.
            val sharpTiles = remember(vm.source) { mutableStateMapOf<Int, SharpTile>() }
            LaunchedEffect(vm.source, docLayout, zoom, pan, viewportWidthPx, viewportHeightPx) {
                val pageWidthScreen = docLayout.pageWidth1x * zoom
                if (vm.doc.source != AnnotationSource.PDF || pageWidthScreen <= MAX_PAGE_RENDER_PX * 1.05f) {
                    sharpTiles.clear()
                    return@LaunchedEffect
                }
                delay(SHARP_TILE_SETTLE_MS)
                val pageLeftScreen = docLayout.pageLeft1x * zoom + pan.x
                val shown = visiblePages.map { it.index }.toSet()
                sharpTiles.keys.retainAll(shown)
                visiblePages.forEach { page ->
                    val pageTopScreen = page.top1x * zoom + pan.y
                    // Visible part of the page, in pixels of the page drawn at this zoom.
                    val left = (-pageLeftScreen).coerceAtLeast(0f).toInt()
                    val top = (-pageTopScreen).coerceAtLeast(0f).toInt()
                    val right = (viewportWidthPx - pageLeftScreen).coerceAtMost(pageWidthScreen).toInt()
                    val bottom = (viewportHeightPx - pageTopScreen).coerceAtMost(page.height1x * zoom).toInt()
                    if (right <= left || bottom <= top) return@forEach
                    val bitmap = vm.renderPageRegion(page.index, pageWidthScreen.roundToInt(), left, top, right - left, bottom - top)
                        ?: return@forEach
                    sharpTiles[page.index] = SharpTile(
                        image = bitmap.asImageBitmap(),
                        left1x = left / zoom,
                        top1x = top / zoom,
                        right1x = right / zoom,
                        bottom1x = bottom / zoom,
                    )
                }
            }

            val renderer = remember { CanvasStrokeRenderer.create(InkTextures) }
            val adapted = remember { IdentityHashMap<Stroke, Stroke>() }
            val multiplyPaint = remember { Paint().apply { blendMode = BlendMode.Multiply } }
            val pageCaches = remember(vm.source) { mutableMapOf<Int, DryInkCache>() }
            DisposableEffect(vm.source) {
                onDispose {
                    pageCaches.values.forEach { it.release() }
                    pageCaches.clear()
                }
            }

            var pendingByPage by remember { mutableStateOf<Map<Int, List<Stroke>>>(emptyMap()) }
            SideEffect {
                if (pendingByPage.isNotEmpty()) {
                    val remaining = buildMap<Int, List<Stroke>> {
                        pendingByPage.forEach { (pageIdx, list) ->
                            val current = vm.pages.getOrNull(pageIdx)?.strokes.orEmpty()
                            val unresolved = list.filter { p -> current.none { it === p } }
                            if (unresolved.isNotEmpty()) put(pageIdx, unresolved)
                        }
                    }
                    if (remaining.size != pendingByPage.size || remaining.any { (k, v) -> pendingByPage[k] != v }) {
                        pendingByPage = remaining
                    }
                }
            }

            val pointerToDoc = remember(zoom, pan) {
                Matrix().apply {
                    scale(1f / zoom, 1f / zoom)
                    translate(-pan.x, -pan.y)
                }
            }

            val currentDocLayout by rememberUpdatedState(docLayout)
            val currentZoom by rememberUpdatedState(zoom)
            val currentPan by rememberUpdatedState(pan)
            val currentMode by rememberUpdatedState(vm.mode)
            val currentEraser by rememberUpdatedState(vm.tools.eraser)
            val currentEraserDocDiameter by rememberUpdatedState(eraserDocDiameterPx)
            var pointerDownOnPage by remember { mutableStateOf(false) }
            var activeEraserScreenPos by remember { mutableStateOf<Offset?>(null) }
            LaunchedEffect(vm.mode, vm.tools.eraser) {
                if (vm.mode != AnnotationMode.DRAW || !vm.tools.eraser) activeEraserScreenPos = null
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .onSizeChanged { size ->
                        zoomState.updateBounds(size, Size(viewportWidthPx, docLayout.totalHeight1x))
                    }
                    .canvasTransformGestures(
                        state = zoomState,
                        allowOneFingerPan = { (currentMode == AnnotationMode.SCROLL || isViewerMode) && draggingNoteId == null },
                        scope = gestureScope,
                        // In Note mode the toolbox stays up so a note can be tapped and restyled.
                        onInteractStart = { if (toolboxOpen && currentMode != AnnotationMode.NOTE) toolboxOpen = false },
                    )
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.type == PointerEventType.Press && event.changes.count { it.pressed } == 1) {
                                    val pos = event.changes.first().position
                                    val docX = (pos.x - currentPan.x) / currentZoom
                                    val docY = (pos.y - currentPan.y) / currentZoom
                                    pointerDownOnPage = currentDocLayout.pageIndexAtDocPoint(docX, docY) != null
                                }
                            }
                        }
                    },
            ) {
                // Rendered pages + dry ink layer (viewport-sized for O(1) DryInkCache bitmaps).
                Canvas(Modifier.fillMaxSize()) {
                    val pageLeftScreen = docLayout.pageLeft1x * zoom + pan.x
                    val pageWidthScreen = docLayout.pageWidth1x * zoom
                    val multiplyHighlighter = vm.doc.source == AnnotationSource.PDF

                    visiblePages.forEach { page ->
                        val pageTopScreen = page.top1x * zoom + pan.y
                        val pageHeightScreen = page.height1x * zoom
                        val pageRect = Rect(
                            left = pageLeftScreen,
                            top = pageTopScreen,
                            right = pageLeftScreen + pageWidthScreen,
                            bottom = pageTopScreen + pageHeightScreen,
                        )
                        val paperPath = Path().apply {
                            addRoundRect(RoundRect(pageRect, CornerRadius(cornerRadiusPx, cornerRadiusPx)))
                        }

                        drawRoundRect(
                            color = Color.White,
                            topLeft = pageRect.topLeft,
                            size = pageRect.size,
                            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
                        )

                        clipPath(paperPath) {
                            pageBitmaps[page.index]?.let { bmp ->
                                drawImage(
                                    image = bmp,
                                    dstOffset = IntOffset(pageLeftScreen.roundToInt(), pageTopScreen.roundToInt()),
                                    dstSize = IntSize(
                                        pageWidthScreen.roundToInt().coerceAtLeast(1),
                                        pageHeightScreen.roundToInt().coerceAtLeast(1),
                                    ),
                                    filterQuality = FilterQuality.Low,
                                )
                            }
                            sharpTiles[page.index]?.let { tile ->
                                val x = (pageLeftScreen + tile.left1x * zoom).roundToInt()
                                val y = (pageTopScreen + tile.top1x * zoom).roundToInt()
                                drawImage(
                                    image = tile.image,
                                    dstOffset = IntOffset(x, y),
                                    dstSize = IntSize(
                                        ((pageLeftScreen + tile.right1x * zoom).roundToInt() - x).coerceAtLeast(1),
                                        ((pageTopScreen + tile.bottom1x * zoom).roundToInt() - y).coerceAtLeast(1),
                                    ),
                                    filterQuality = FilterQuality.Low,
                                )
                            }

                            val stateStrokes = vm.pages.getOrNull(page.index)?.strokes.orEmpty()
                            val pendingStrokes = pendingByPage[page.index].orEmpty()
                            val rawStrokes = if (pendingStrokes.isEmpty()) {
                                stateStrokes
                            } else {
                                stateStrokes + pendingStrokes.filter { p -> stateStrokes.none { it === p } }
                            }

                            if (rawStrokes.isNotEmpty()) {
                                val pageScale = page.baseScale * zoom
                                val cache = pageCaches.getOrPut(page.index) { DryInkCache(renderer) }
                                val strokeToScreen = AndroidMatrix().apply {
                                    setScale(pageScale, pageScale)
                                    postTranslate(pageLeftScreen, pageTopScreen)
                                }
                                drawDryInk(
                                    dryCache = cache,
                                    renderer = renderer,
                                    rawStrokes = rawStrokes,
                                    adapt = { s -> adapted.getOrPut(s) { s.adaptedTo(PaperInk) } },
                                    scale = pageScale,
                                    offsetX = pageLeftScreen,
                                    offsetY = pageTopScreen,
                                    themeInk = PaperInk,
                                    multiplyHighlighter = multiplyHighlighter,
                                    strokeToScreen = strokeToScreen,
                                    multiplyPaint = multiplyPaint,
                                    liveEraser = if (vm.activePageEraser?.first == page.index) vm.activePageEraser?.second else null,
                                )
                            } else {
                                pageCaches.remove(page.index)?.release()
                            }
                        }

                        drawRoundRect(
                            color = Color.Black.copy(alpha = 0.08f),
                            topLeft = pageRect.topLeft,
                            size = pageRect.size,
                            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
                            style = DrawStroke(width = borderStrokePx),
                        )
                    }
                    val cursorPos = activeEraserScreenPos
                    if (vm.mode == AnnotationMode.DRAW && vm.tools.eraser && cursorPos != null) {
                        drawEraserCursor(
                            center = cursorPos,
                            diameterScreenPx = eraserDocDiameterPx,
                            hardness = vm.tools.eraserHardness,
                            themeInk = PaperInk,
                        )
                    }
                }

                // Wet ink layer. It stays mounted in every mode and only its pen turns off: taking it
                // off screen and back (e.g. pen -> eraser -> pen) rebuilds its drawing surface, which
                // could flash an old, already-erased stroke back until the next stroke was drawn.
                val penActive = vm.mode == AnnotationMode.DRAW && !vm.tools.eraser && !isViewerMode
                run {
                        val docBrush = vm.tools.brush(
                            themeInk = PaperInk,
                            pxPerDp = density.density,
                            unitsPerPx = 1f,
                            epsilonScale = 1f / zoom,
                        )
                        InProgressStrokes(
                            defaultBrush = if (penActive) docBrush else null,
                            nextBrush = {
                                if (!pointerDownOnPage || currentMode != AnnotationMode.DRAW || currentEraser) {
                                    null
                                } else {
                                    vm.tools.brush(
                                        themeInk = PaperInk,
                                        pxPerDp = density.density,
                                        unitsPerPx = 1f,
                                        epsilonScale = 1f / zoomState.zoom,
                                    )
                                }
                            },
                            pointerEventToWorldTransform = pointerToDoc,
                            textureBitmapStore = InkTextures,
                            onStrokesFinished = { finished ->
                                finished.forEach { stroke ->
                                    val color = stroke.brush.composeColor
                                    if (!InkPalette.isAdaptive(color)) InkRecents.remember(color)
                                }
                                val grouped = mutableMapOf<Int, MutableList<Stroke>>()
                                val tmpInput = StrokeInput()
                                finished.forEach { docStroke ->
                                    if (docStroke.inputs.size > 0) {
                                        docStroke.inputs.populate(0, tmpInput)
                                        val targetPageIdx = docLayout.pageIndexAtDocPoint(tmpInput.x, tmpInput.y)
                                            ?: docLayout.nearestPageIndexForDocY(tmpInput.y)
                                        if (targetPageIdx != null) {
                                            val pageMetrics = docLayout.pages[targetPageIdx]
                                            convertDocStrokeToPage(docStroke, pageMetrics, docLayout.pageLeft1x)?.let { pageStroke ->
                                                grouped.getOrPut(targetPageIdx) { mutableListOf() }.add(pageStroke)
                                            }
                                        }
                                    }
                                }
                                if (grouped.isNotEmpty()) {
                                    pendingByPage = pendingByPage.toMutableMap().apply {
                                        grouped.forEach { (idx, list) ->
                                            put(idx, get(idx).orEmpty() + list)
                                        }
                                    }
                                    grouped.forEach { (idx, list) -> vm.onStrokesFinished(idx, list) }
                                }
                                // Hand the new strokes to Compose before the next frame drops the wet
                                // ink, so there's no frame with the stroke drawn nowhere (see InkLayer).
                                Snapshot.sendApplyNotifications()
                            },
                        )
                }

                // Interaction layer above the pen (Eraser / Note placement / Scroll). Each one sits on
                // top so touches never reach the pen layer underneath while it is off.
                // Viewer mode skips both editing layers and falls through to the pen shield below.
                when {
                    !isViewerMode && vm.mode == AnnotationMode.DRAW && vm.tools.eraser -> Box(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    if (down.isConsumed) return@awaitEachGesture
                                    activeEraserScreenPos = down.position
                                    vm.startErase()
                                    eraseAtScreen(vm, currentDocLayout, currentZoom, currentPan, currentEraserDocDiameter, down.position)
                                    down.consume()
                                    var cancelled = false
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        // Follow only the pointer that started erasing: a resting
                                        // palm (already swallowed upstream) must not stop the pen.
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change == null || !change.pressed) {
                                            activeEraserScreenPos = null
                                            if (!cancelled) vm.endErase()
                                            if (event.changes.none { it.pressed }) break
                                            cancelled = true
                                            continue
                                        }
                                        // Consumed upstream = a pinch took over.
                                        if (cancelled || change.isConsumed) {
                                            if (!cancelled) {
                                                cancelled = true
                                                activeEraserScreenPos = null
                                                vm.cancelErase()
                                            }
                                            continue
                                        }
                                        activeEraserScreenPos = change.position
                                        eraseAtScreen(vm, currentDocLayout, currentZoom, currentPan, currentEraserDocDiameter, change.position)
                                        change.consume()
                                    }
                                }
                            },
                    )
                    !isViewerMode && vm.mode == AnnotationMode.NOTE -> Box(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTapGestures { pos ->
                                    vm.selectedNoteId = null
                                    if (toolboxOpen) {
                                        toolboxOpen = false
                                        return@detectTapGestures
                                    }
                                    val docX = (pos.x - currentPan.x) / currentZoom
                                    val docY = (pos.y - currentPan.y) / currentZoom
                                    val pageIdx = currentDocLayout.pageIndexAtDocPoint(docX, docY) ?: return@detectTapGestures
                                    val pt = currentDocLayout.docToPage(pageIdx, docX, docY)
                                    noteTarget = NoteTarget(pageIdx, pt.x, pt.y)
                                }
                            },
                    )
                    // Scroll: only shields the pen layer. Nothing is consumed, so panning and
                    // zooming on the parent keep working.
                    !penActive -> Box(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                awaitPointerEventScope { while (true) awaitPointerEvent() }
                            },
                    )
                }

                // Sticky note pins for visible pages, kept readable at 1x UI scale while anchored to zoomed coordinates.
                visiblePages.forEach { page ->
                    val pageState = vm.pages.getOrNull(page.index) ?: return@forEach
                    val pageLeftScreen = docLayout.pageLeft1x * zoom + pan.x
                    val pageTopScreen = page.top1x * zoom + pan.y
                    val pageWidthScreen = docLayout.pageWidth1x * zoom
                    val pageHeightScreen = page.height1x * zoom
                    val pageScale = page.baseScale * zoom

                    pageState.comments.forEach { comment ->
                        key(page.index, comment.id) {
                            val placement = remember { PinPlacement() }
                            val dragging = draggingNoteId == comment.id
                            // Note mode drags right away; elsewhere hold first, so scrolling or drawing
                            // that happens to start on a note doesn't move it.
                            val dragAtOnce = vm.mode == AnnotationMode.NOTE
                            DisposableEffect(Unit) {
                                onDispose { if (draggingNoteId == comment.id) draggingNoteId = null }
                            }
                            StickyPin(
                                comment = comment,
                                selected = !isViewerMode && vm.noteTools && vm.selectedNoteId == comment.id,
                                lifted = dragging,
                                onClick = {
                                    if (isViewerMode) {
                                        // Read-only peek at the note; nothing is selected or editable.
                                        noteTarget = NoteTarget(page.index, comment.x, comment.y, comment)
                                        return@StickyPin
                                    }
                                    vm.selectedNoteId = comment.id
                                    // With the note toolbox up, a tap picks the note to restyle.
                                    if (!(toolboxOpen && vm.mode == AnnotationMode.NOTE)) {
                                        noteTarget = NoteTarget(page.index, comment.x, comment.y, comment)
                                    }
                                },
                                dragModifier = if (isViewerMode) Modifier else Modifier.pointerInput(dragAtOnce) {
                                    val start: (Offset) -> Unit = {
                                        if (!dragAtOnce) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        vm.selectedNoteId = comment.id
                                        noteDragOffset = Offset.Zero
                                        draggingNoteId = comment.id
                                    }
                                    val move: (PointerInputChange, Offset) -> Unit = { change, amount ->
                                        change.consume()
                                        noteDragOffset += amount
                                    }
                                    val drop: () -> Unit = {
                                        if (draggingNoteId == comment.id && noteDragOffset != Offset.Zero) {
                                            dropNote(
                                                vm, currentDocLayout, currentZoom, currentPan, comment.id, placement, noteDragOffset,
                                            )
                                        }
                                        draggingNoteId = null
                                    }
                                    val cancel: () -> Unit = { draggingNoteId = null }
                                    if (dragAtOnce) {
                                        detectDragGestures(onDragStart = start, onDragEnd = drop, onDragCancel = cancel, onDrag = move)
                                    } else {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = start, onDragEnd = drop, onDragCancel = cancel, onDrag = move,
                                        )
                                    }
                                },
                                modifier = Modifier.zIndex(if (dragging) 1f else 0f).layout { measurable, constraints ->
                                    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                                    layout(0, 0) {
                                        val localX = (comment.x * pageScale).roundToInt()
                                            .coerceIn(0, (pageWidthScreen.roundToInt() - placeable.width).coerceAtLeast(0))
                                        val localY = (comment.y * pageScale).roundToInt()
                                            .coerceIn(0, (pageHeightScreen.roundToInt() - placeable.height).coerceAtLeast(0))
                                        val screenX = pageLeftScreen.roundToInt() + localX
                                        val screenY = pageTopScreen.roundToInt() + localY
                                        placement.x = screenX
                                        placement.y = screenY
                                        placement.width = placeable.width
                                        placement.height = placeable.height
                                        if (dragging) {
                                            placeable.place(
                                                screenX + noteDragOffset.x.roundToInt(),
                                                screenY + noteDragOffset.y.roundToInt(),
                                            )
                                        } else if (screenX + placeable.width >= 0 &&
                                            screenX <= constraints.maxWidth &&
                                            screenY + placeable.height >= 0 &&
                                            screenY <= constraints.maxHeight
                                        ) {
                                            placeable.place(screenX, screenY)
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        // Zoom pill only while navigating (Scroll mode, or viewer mode, which pans like Scroll),
        // centred at the top so it stays clear of drawing and note placement.
        AnimatedVisibility(
            visible = vm.mode == AnnotationMode.SCROLL || isViewerMode,
            enter = fadeIn(OrbitMotion.enter(durationMillis = 180)),
            exit = fadeOut(OrbitMotion.exit(durationMillis = 120)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 10.dp),
        ) {
            ZoomControlsPill(state = zoomState)
        }

        // Mode bar + toolbox are all editing; viewer mode shows only the document and zoom.
        if (!isViewerMode) Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 16.dp),
        ) {
            AnimatedVisibility(
                visible = toolboxOpen,
                // Scrolls inside on short screens instead of pushing the mode bar off.
                modifier = Modifier.weight(1f, fill = false),
                enter = fadeIn(OrbitMotion.enter(durationMillis = 200)) +
                    scaleIn(OrbitMotion.enter(), initialScale = 0.94f, transformOrigin = TransformOrigin(0.5f, 1f)),
                exit = fadeOut(OrbitMotion.exit(durationMillis = 120)) +
                    scaleOut(OrbitMotion.exit(), targetScale = 0.96f, transformOrigin = TransformOrigin(0.5f, 1f)),
            ) {
                val isPdf = vm.doc.source == AnnotationSource.PDF
                val removeFooter: @Composable () -> Unit = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button) {
                                toolboxOpen = false
                                vm.showRemoveDialog = true
                            }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        OrbitIcon(
                            OrbitGlyph.Trash,
                            contentDescription = null,
                            size = 18.dp,
                            tint = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = if (isPdf) "Remove PDF" else "Remove photo",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                // Follows the Draw / Note buttons, even while it's open.
                AnimatedContent(
                    targetState = vm.noteTools,
                    transitionSpec = {
                        fadeIn(OrbitMotion.enter(durationMillis = 200)) togetherWith fadeOut(OrbitMotion.exit(durationMillis = 120))
                    },
                    contentAlignment = Alignment.BottomCenter,
                    label = "annotationToolbox",
                ) { notes ->
                    if (notes) {
                        NoteToolsPanel(
                            style = vm.activeNoteStyle,
                            selected = vm.selectedNote,
                            onStyle = vm::applyNoteStyle,
                            onEdit = { note ->
                                val pageIdx = vm.pages.indexOfFirst { p -> p.comments.any { it.id == note.id } }
                                if (pageIdx >= 0) noteTarget = NoteTarget(pageIdx, note.x, note.y, note)
                            },
                            onDelete = { note ->
                                val pageIdx = vm.pages.indexOfFirst { p -> p.comments.any { it.id == note.id } }
                                if (pageIdx >= 0) vm.deleteComment(pageIdx, note.id)
                            },
                            onClose = { toolboxOpen = false },
                            canUndo = vm.history.canUndo,
                            canRedo = vm.history.canRedo,
                            onUndo = vm::undo,
                            onRedo = vm::redo,
                            footer = removeFooter,
                        )
                    } else {
                        InkToolsPanel(
                            tools = vm.tools,
                            themeInk = PaperInk,
                            onClose = { toolboxOpen = false },
                            onClear = vm::clearInk,
                            showUndoRedo = true,
                            canUndo = vm.history.canUndo,
                            canRedo = vm.history.canRedo,
                            onUndo = vm::undo,
                            onRedo = vm::redo,
                            extraFooter = removeFooter,
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ModeBar(
                    mode = vm.mode,
                    onModeChange = vm::selectMode,
                )
                val buttonPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp)
                if (vm.noteTools) {
                    NoteToolboxButton(
                        style = vm.activeNoteStyle,
                        expanded = toolboxOpen,
                        onClick = { toolboxOpen = !toolboxOpen },
                        shadowElevation = 4.dp,
                        contentPadding = buttonPadding,
                    )
                } else {
                    InkToolboxButton(
                        tools = vm.tools,
                        themeInk = PaperInk,
                        expanded = toolboxOpen,
                        onClick = { toolboxOpen = !toolboxOpen },
                        shadowElevation = 4.dp,
                        contentPadding = buttonPadding,
                    )
                }
            }
        }
    }

    noteTarget?.let { target ->
        StickyNoteDialog(
            initial = target.existing?.text.orEmpty(),
            isNew = target.existing == null,
            readOnly = isViewerMode,
            onSave = { text ->
                if (target.existing == null) vm.addComment(target.page, target.x, target.y, text)
                else vm.updateComment(target.page, target.existing.id, text)
                noteTarget = null
            },
            onDelete = {
                target.existing?.let { vm.deleteComment(target.page, it.id) }
                noteTarget = null
            },
            onDismiss = { noteTarget = null },
        )
    }

    if (vm.showRemoveDialog) {
        RemoveSourceDialog(
            isPdf = vm.doc.source == AnnotationSource.PDF,
            hasAnnotations = vm.hasAnnotations,
            onConfirm = {
                toolboxOpen = false
                vm.clearSource()
            },
            onDismiss = { vm.showRemoveDialog = false },
        )
    }
}

/** Pins a dragged note where it was let go, on whichever page is under it, fully on the paper. */
private fun dropNote(
    vm: AnnotationEditorViewModel,
    layout: AnnotationDocumentLayout,
    zoom: Float,
    pan: Offset,
    noteId: String,
    placement: PinPlacement,
    dragOffset: Offset,
) {
    val docX = (placement.x + dragOffset.x - pan.x) / zoom
    val docY = (placement.y + dragOffset.y - pan.y) / zoom
    val pageIdx = layout.nearestPageIndexForDocY(docY + placement.height / 2f / zoom) ?: return
    val pageSize = vm.doc.pages.getOrNull(pageIdx) ?: return
    val scale = layout.pages[pageIdx].baseScale * zoom
    val pt = layout.docToPage(pageIdx, docX, docY)
    vm.moveComment(
        id = noteId,
        toPage = pageIdx,
        x = pt.x.coerceIn(0f, (pageSize.width - placement.width / scale).coerceAtLeast(0f)),
        y = pt.y.coerceIn(0f, (pageSize.height - placement.height / scale).coerceAtLeast(0f)),
    )
}

private fun eraseAtScreen(
    vm: AnnotationEditorViewModel,
    layout: AnnotationDocumentLayout,
    zoom: Float,
    pan: Offset,
    eraserDocDiameterPx: Float,
    screenPos: Offset,
) {
    val docX = (screenPos.x - pan.x) / zoom
    val docY = (screenPos.y - pan.y) / zoom
    val pageIdx = layout.pageIndexAtDocPoint(docX, docY) ?: return
    val page = layout.pages[pageIdx]
    val pt = layout.docToPage(pageIdx, docX, docY)
    // The slider size is on-screen: zooming in makes the eraser finer on the page, like the
    // cursor ring shows, instead of growing with the document.
    val pageDiameter = eraserDocDiameterPx / (page.baseScale * zoom)
    vm.erase(pageIdx, pt.x, pt.y, pageDiameter)
}

@OptIn(ExperimentalInkBarrelTwistApi::class)
internal fun convertDocStrokeToPage(
    stroke: Stroke,
    pageMetrics: AnnotationPageMetrics,
    pageLeft1x: Float,
): Stroke? {
    val count = stroke.inputs.size
    if (count == 0) return null
    val tmp = StrokeInput()
    val batch = MutableStrokeInputBatch()
    val baseScale = pageMetrics.baseScale
    for (i in 0 until count) {
        stroke.inputs.populate(i, tmp)
        val pageX = (tmp.x - pageLeft1x) / baseScale
        val pageY = (tmp.y - pageMetrics.top1x) / baseScale
        val unitCm = if (tmp.strokeUnitLengthCm > 0f) tmp.strokeUnitLengthCm * baseScale else tmp.strokeUnitLengthCm
        runCatching {
            batch.add(
                tmp.toolType,
                pageX,
                pageY,
                tmp.elapsedTimeMillis,
                unitCm,
                tmp.pressure,
                tmp.tiltRadians,
                tmp.orientationRadians,
                tmp.getBarrelTwistRadians(),
            )
        }
    }
    if (batch.size == 0) return null
    val pageBrushSize = (stroke.brush.size / baseScale).coerceAtLeast(0.05f)
    val pageBrushEpsilon = (stroke.brush.epsilon / baseScale)
        .coerceIn(0.01f.coerceAtMost(pageBrushSize), pageBrushSize)
    val pageBrush = Brush.createWithComposeColor(
        family = stroke.brush.family,
        color = stroke.brush.composeColor,
        size = pageBrushSize,
        epsilon = pageBrushEpsilon,
    )
    return Stroke(brush = pageBrush, inputs = batch)
}

@Composable
private fun RemoveSourceDialog(
    isPdf: Boolean,
    hasAnnotations: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val label = if (isPdf) "PDF" else "photo"
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OrbitSurfaces.dialogColor(),
        title = { Text("Remove $label?") },
        text = {
            Text(
                if (hasAnnotations) {
                    "This removes the $label along with any drawings and sticky notes on it so you can import a new file."
                } else {
                    "This removes the $label from this note so you can pick another one."
                },
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Remove", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun StickyPin(
    comment: CommentData,
    selected: Boolean,
    lifted: Boolean,
    onClick: () -> Unit,
    dragModifier: Modifier,
    modifier: Modifier = Modifier,
) {
    val style = comment.style
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = style.paper,
        contentColor = style.ink,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        shadowElevation = if (lifted) 8.dp else 2.dp,
        modifier = modifier.widthIn(max = 150.dp),
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            // The drag sits inside the click so it sees events first: a drag never counts as a tap.
            modifier = Modifier
                .clickable(onClickLabel = "Edit note", role = Role.Button, onClick = onClick)
                .then(dragModifier)
                .defaultMinSize(minWidth = 44.dp, minHeight = 36.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Text(
                comment.text,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = style.font.titleFontFamily()),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ModeBar(mode: AnnotationMode, onModeChange: (AnnotationMode) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 4.dp,
        modifier = modifier.pointerInput(Unit) {},
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(5.dp)) {
            KindChip("Scroll", selected = mode == AnnotationMode.SCROLL) { onModeChange(AnnotationMode.SCROLL) }
            KindChip("Draw", selected = mode == AnnotationMode.DRAW) { onModeChange(AnnotationMode.DRAW) }
            KindChip("Note", selected = mode == AnnotationMode.NOTE) { onModeChange(AnnotationMode.NOTE) }
        }
    }
}

@Composable
private fun StickyNoteDialog(
    initial: String,
    isNew: Boolean,
    onSave: (String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    readOnly: Boolean = false,
) {
    if (readOnly) {
        // Viewer mode: just read the note. No text field, Save or Delete.
        AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = OrbitSurfaces.dialogColor(),
            title = { Text("Note") },
            text = { Text(initial, style = MaterialTheme.typography.bodyLarge) },
            confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        )
        return
    }
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        // A stray tap outside shouldn't throw away a half-written note.
        properties = DialogProperties(dismissOnClickOutside = false),
        containerColor = OrbitSurfaces.dialogColor(),
        title = { Text(if (isNew) "Pin a note" else "Edit note") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(500) },
                placeholder = { Text("Write a comment") },
                minLines = 3,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(onClick = { onSave(text) }, enabled = text.isNotBlank(), shape = RoundedCornerShape(14.dp)) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (!isNew) TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun ImportState(vm: AnnotationEditorViewModel, modifier: Modifier = Modifier, isViewerMode: Boolean = false) {
    val locks = rememberLockManager()
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.import(uri, AnnotationSource.PDF)
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.import(uri, AnnotationSource.IMAGE)
    }

    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(40.dp),
        ) {
            OrbitIcon(OrbitGlyph.PagePen, contentDescription = null, size = 56.dp, tint = MaterialTheme.colorScheme.primary)
            Text("Bring a document aboard", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(
                "Import a PDF or a photo, then draw on it and pin notes.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            if (vm.importing) {
                CircularProgressIndicator()
            } else if (!isViewerMode) {
                Button(
                    onClick = {
                        locks.allowExternalActivity()
                        pdfPicker.launch(arrayOf("application/pdf"))
                    },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Import PDF", fontWeight = FontWeight.SemiBold) }
                OutlinedButton(
                    onClick = {
                        locks.allowExternalActivity()
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Import photo") }
            }
            vm.importError?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            }
        }
    }
}
