package com.example.orbitpad.ui.ink

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Matrix as AndroidMatrix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as ComposeStroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import androidx.ink.authoring.compose.InProgressStrokes
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.compose.composeColor
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import java.util.IdentityHashMap
import kotlin.math.roundToInt

/**
 * One ink surface: dry strokes (rendered via an incremental offscreen bitmap cache) under live
 * wet ink (`InProgressStrokes`), or an eraser touch handler in eraser mode.
 *
 * Caching finalized dry strokes onto a reusable offscreen [Bitmap] keeps per-frame dry-ink work
 * O(1) regardless of stroke count (critical on older GPUs / Android < 14 path renderers), while
 * preserving exact stroke Z-order and `BlendMode.Multiply` highlighter compositing.
 *
 * @param scale screen pixels per stroke unit (`zoom` for a plain canvas; `pageScale * zoom` for annotations).
 * @param offset screen-pixel translation applied after [scale] (pan offset).
 * @param drawingEnabled false shows the ink read-only (e.g. while panning a document).
 * @param themeInk color that adaptive "Ink" strokes are shown in.
 * @param multiplyHighlighter blend highlighters with Multiply (best on light paper).
 * @param onInteractStart invoked immediately when the user touches the canvas to draw or erase.
 */
@Composable
fun InkLayer(
    strokes: List<Stroke>,
    brush: Brush,
    nextBrush: () -> Brush,
    eraserMode: Boolean,
    themeInk: Color,
    onStrokesFinished: (List<Stroke>) -> Unit,
    onEraseStart: () -> Unit,
    onErase: (x: Float, y: Float) -> Unit,
    onEraseEnd: () -> Unit,
    modifier: Modifier = Modifier,
    onEraseCancel: () -> Unit = {},
    readOnly: Boolean = false,
    liveEraser: LiveEraserStroke? = null,
    eraserCursorDiameter: Float = 0f,
    eraserHardness: Float = 1f,
    scale: Float = 1f,
    offset: Offset = Offset.Zero,
    drawingEnabled: Boolean = true,
    multiplyHighlighter: Boolean = false,
    onInteractStart: () -> Unit = {},
) {
    val renderer = remember { CanvasStrokeRenderer.create(InkTextures) }

    // Wet-to-dry hand-off. When a stroke finishes, the ink library clears it from its fast wet
    // layer on the very next frame, so this layer must draw it in that same frame. That frame has
    // to be cheap or it lands late and the stroke blinks out for a frame. So:
    //  - the new stroke goes into [handoff], which is read only while drawing: just this canvas
    //    redraws, with no recomposition of the editor;
    //  - for its first few frames it is drawn directly rather than baked into the dry bitmap cache
    //    (baking re-renders and re-uploads a full-screen bitmap);
    //  - the owner is told (vm commit, undo history, recomposition) one frame later.
    val handoff = remember { InkHandoff() }
    val handoffScope = rememberCoroutineScope()
    val currentOnStrokesFinished by rememberUpdatedState(onStrokesFinished)
    // Leaving the screen mid hand-off cancels the deferred commit: deliver those strokes now.
    DisposableEffect(handoff) {
        onDispose {
            val unsent = handoff.pending
            if (unsent.isNotEmpty()) {
                handoff.pending = emptyList()
                currentOnStrokesFinished(unsent)
            }
        }
    }

    // Re-colored copies of adaptive "Ink" strokes, cached per stroke instance.
    val adapted = remember(themeInk) { IdentityHashMap<Stroke, Stroke>() }

    val strokeToScreen = remember(scale, offset) {
        AndroidMatrix().apply {
            setScale(scale, scale)
            postTranslate(offset.x, offset.y)
        }
    }
    val pointerToWorld = remember(scale, offset) {
        Matrix().apply {
            scale(1f / scale, 1f / scale)
            translate(-offset.x, -offset.y)
        }
    }
    val multiplyPaint = remember { Paint().apply { blendMode = BlendMode.Multiply } }

    val dryCache = remember { DryInkCache(renderer) }
    DisposableEffect(dryCache) {
        onDispose { dryCache.release() }
    }

    val drawingEnabled = !readOnly

    var activeEraserScreenPos by remember { mutableStateOf<Offset?>(null) }
    LaunchedEffect(eraserMode, drawingEnabled) {
        if (!eraserMode || !drawingEnabled) activeEraserScreenPos = null
    }

    val currentOnErase by rememberUpdatedState(onErase)
    val currentOnEraseStart by rememberUpdatedState(onEraseStart)
    val currentOnEraseEnd by rememberUpdatedState(onEraseEnd)
    val currentOnEraseCancel by rememberUpdatedState(onEraseCancel)
    val currentOnInteractStart by rememberUpdatedState(onInteractStart)
    val currentScale by rememberUpdatedState(scale)
    val currentOffset by rememberUpdatedState(offset)

    Box(
        modifier.then(
            if (drawingEnabled) {
                Modifier.pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type == PointerEventType.Press) {
                                currentOnInteractStart()
                            }
                        }
                    }
                }
            } else Modifier,
        ),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            // Draw-phase reads: a hand-off only invalidates this draw, not composition.
            val split = handoff.split(strokes)
            val cachedStrokes = split.first
            val directStrokes = split.second
            drawDryInk(
                dryCache = dryCache,
                renderer = renderer,
                rawStrokes = cachedStrokes,
                adapt = { s -> adapted.getOrPut(s) { s.adaptedTo(themeInk) } },
                scale = scale,
                offsetX = offset.x,
                offsetY = offset.y,
                themeInk = themeInk,
                multiplyHighlighter = multiplyHighlighter,
                strokeToScreen = strokeToScreen,
                multiplyPaint = multiplyPaint,
                liveEraser = liveEraser,
            )
            if (directStrokes.isNotEmpty()) {
                drawIntoCanvas { canvas ->
                    directStrokes.forEach { raw ->
                        val stroke = adapted.getOrPut(raw) { raw.adaptedTo(themeInk) }
                        val multiply = multiplyHighlighter && stroke.brush.family == StockBrushes.highlighter()
                        if (multiply) canvas.saveLayer(size.toRect(), multiplyPaint)
                        canvas.nativeCanvas.withSave {
                            concat(strokeToScreen)
                            renderer.draw(canvas = this, stroke = stroke, strokeToScreenTransform = strokeToScreen)
                        }
                        if (multiply) canvas.restore()
                    }
                }
            }
            val cursorPos = activeEraserScreenPos
            if (eraserMode && drawingEnabled && cursorPos != null && eraserCursorDiameter > 0f) {
                drawEraserCursor(
                    center = cursorPos,
                    diameterScreenPx = eraserCursorDiameter * scale,
                    hardness = eraserHardness,
                    themeInk = themeInk,
                )
            }
        }

        // The pen layer stays mounted and only its brush turns off: taking it off screen and back
        // (pen -> eraser -> pen) rebuilds its drawing surface, which could flash an old,
        // already-erased stroke back until the next stroke was drawn.
        val penActive = drawingEnabled && !eraserMode
        val currentPenActive by rememberUpdatedState(penActive)
        if (drawingEnabled) InProgressStrokes(
            defaultBrush = if (penActive) brush else null,
            nextBrush = { if (currentPenActive) nextBrush() else null },
            pointerEventToWorldTransform = pointerToWorld,
            textureBitmapStore = InkTextures,
            onStrokesFinished = { finished ->
                // Only colors actually drawn with become "Recent" (not every color merely selected).
                finished.forEach { stroke ->
                    val color = stroke.brush.composeColor
                    if (!InkPalette.isAdaptive(color)) InkRecents.remember(color)
                }
                handoff.pending = handoff.pending + finished
                handoff.fresh = handoff.fresh + finished
                // Register the redraw now, not when Compose's posted apply message runs, so the
                // next frame (the one that drops the wet stroke) already draws it here.
                Snapshot.sendApplyNotifications()
                handoffScope.launch {
                    withFrameNanos { }
                    // Skip if already delivered by the dispose flush above.
                    if (handoff.pending.any { p -> finished.any { it === p } }) {
                        handoff.pending = handoff.pending.filter { p -> finished.none { it === p } }
                        currentOnStrokesFinished(finished)
                    }
                    repeat(FRESH_STROKE_FRAMES) { withFrameNanos { } }
                    handoff.fresh = handoff.fresh.filter { f -> finished.none { it === f } }
                }
            },
        )

        // The eraser sits above the pen, so its touches never reach the (idle) pen layer.
        when {
            !drawingEnabled || penActive -> Unit
            else -> Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (down.isConsumed) return@awaitEachGesture
                            activeEraserScreenPos = down.position
                            val startScale = currentScale
                            val startOffset = currentOffset
                            currentOnEraseStart()
                            currentOnErase(
                                (down.position.x - startOffset.x) / startScale,
                                (down.position.y - startOffset.y) / startScale,
                            )
                            down.consume()
                            var cancelled = false
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                // Follow only the pointer that started erasing: a resting palm
                                // (already swallowed upstream) must not stop the pen.
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    activeEraserScreenPos = null
                                    if (!cancelled) currentOnEraseEnd()
                                    if (event.changes.none { it.pressed }) break
                                    cancelled = true
                                    continue
                                }
                                // Consumed upstream = a pinch took over.
                                if (cancelled || change.isConsumed) {
                                    if (!cancelled) {
                                        cancelled = true
                                        activeEraserScreenPos = null
                                        currentOnEraseCancel()
                                    }
                                    continue
                                }
                                activeEraserScreenPos = change.position
                                val s = currentScale
                                val o = currentOffset
                                currentOnErase((change.position.x - o.x) / s, (change.position.y - o.y) / s)
                                change.consume()
                            }
                        }
                    },
            )
        }
    }
}

/** Frames a just-finished stroke is drawn directly before it is baked into the dry cache. */
private const val FRESH_STROKE_FRAMES = 3

/** Strokes in the middle of the wet-to-dry hand-off (see InkLayer). Read in the draw phase. */
private class InkHandoff {
    /** Finished strokes the owner hasn't received yet. */
    var pending by mutableStateOf<List<Stroke>>(emptyList())

    /** Recently finished strokes still drawn directly, outside the bitmap cache. */
    var fresh by mutableStateOf<List<Stroke>>(emptyList())

    /**
     * Everything to draw, split into (cached, direct). Fresh strokes are drawn directly only while
     * they are the newest strokes, so drawing them on top keeps the correct order.
     */
    fun split(strokes: List<Stroke>): Pair<List<Stroke>, List<Stroke>> {
        val pend = pending
        val all = if (pend.isEmpty()) strokes else strokes + pend.filter { p -> strokes.none { it === p } }
        val tail = fresh
        if (tail.isEmpty() || all.size < tail.size) return all to emptyList()
        val start = all.size - tail.size
        for (i in tail.indices) if (all[start + i] !== tail[i]) return all to emptyList()
        return all.subList(0, start) to tail
    }
}

internal fun DrawScope.drawEraserCursor(
    center: Offset,
    diameterScreenPx: Float,
    hardness: Float,
    themeInk: Color,
) {
    val outerRadius = (diameterScreenPx * 0.5f).coerceAtLeast(3.dp.toPx())
    drawCircle(
        color = themeInk.copy(alpha = 0.68f),
        radius = outerRadius,
        center = center,
        style = ComposeStroke(width = 1.25.dp.toPx()),
    )
    if (hardness < 0.95f) {
        val innerRadius = (outerRadius * hardness.coerceAtLeast(0.12f)).coerceAtLeast(1.5.dp.toPx())
        drawCircle(
            color = themeInk.copy(alpha = 0.30f),
            radius = innerRadius,
            center = center,
            style = ComposeStroke(width = 0.9.dp.toPx()),
        )
    }
}

internal inline fun DrawScope.drawDryInk(
    dryCache: DryInkCache,
    renderer: CanvasStrokeRenderer,
    rawStrokes: List<Stroke>,
    crossinline adapt: (Stroke) -> Stroke,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    themeInk: Color,
    multiplyHighlighter: Boolean,
    strokeToScreen: AndroidMatrix,
    multiplyPaint: Paint,
    liveEraser: LiveEraserStroke? = null,
) {
    val bounds = size.toRect()
    val widthPx = size.width.roundToInt()
    val heightPx = size.height.roundToInt()

    drawIntoCanvas { canvas ->
        if (DryInkCache.supportsDimensions(widthPx, heightPx)) {
            dryCache.draw(
                canvas = canvas,
                bounds = bounds,
                widthPx = widthPx,
                heightPx = heightPx,
                rawStrokes = rawStrokes,
                adapt = { adapt(it) },
                scale = scale,
                offsetX = offsetX,
                offsetY = offsetY,
                themeInk = themeInk,
                multiplyHighlighter = multiplyHighlighter,
                strokeToScreen = strokeToScreen,
                multiplyPaint = multiplyPaint,
                liveEraser = liveEraser,
            )
        } else {
            dryCache.release()
            drawDirect(
                canvas = canvas,
                bounds = bounds,
                widthPx = widthPx,
                heightPx = heightPx,
                rawStrokes = rawStrokes,
                adapt = { adapt(it) },
                renderer = renderer,
                scale = scale,
                offsetX = offsetX,
                offsetY = offsetY,
                multiplyHighlighter = multiplyHighlighter,
                strokeToScreen = strokeToScreen,
                multiplyPaint = multiplyPaint,
                liveEraser = liveEraser,
            )
        }
    }
}

private inline fun drawDirect(
    canvas: ComposeCanvas,
    bounds: Rect,
    widthPx: Int,
    heightPx: Int,
    rawStrokes: List<Stroke>,
    adapt: (Stroke) -> Stroke,
    renderer: CanvasStrokeRenderer,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    multiplyHighlighter: Boolean,
    strokeToScreen: AndroidMatrix,
    multiplyPaint: Paint,
    liveEraser: LiveEraserStroke?,
) {
    val safeScale = scale.coerceAtLeast(0.01f)
    val margin = 2f / safeScale
    val worldLeft = -offsetX / safeScale - margin
    val worldTop = -offsetY / safeScale - margin
    val worldRight = (widthPx - offsetX) / safeScale + margin
    val worldBottom = (heightPx - offsetY) / safeScale + margin

    val hasErasers = liveEraser != null || rawStrokes.any { it.isEraser }
    if (!hasErasers) {
        rawStrokes.forEach { raw ->
            val box = raw.shape.computeBoundingBox()
            if (box != null && (box.xMax < worldLeft || box.xMin > worldRight || box.yMax < worldTop || box.yMin > worldBottom)) {
                return@forEach
            }
            val stroke = adapt(raw)
            val draw = {
                canvas.nativeCanvas.withSave {
                    concat(strokeToScreen)
                    renderer.draw(canvas = this, stroke = stroke, strokeToScreenTransform = strokeToScreen)
                }
            }
            if (multiplyHighlighter && stroke.brush.family == StockBrushes.highlighter()) {
                canvas.saveLayer(bounds, multiplyPaint)
                draw()
                canvas.restore()
            } else {
                draw()
            }
        }
        return
    }

    val native = canvas.nativeCanvas
    val erasers = rawStrokes.mapIndexedNotNull { idx, s -> if (s.isEraser) idx to s else null }
    val normalSave = native.saveLayer(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), null)
    val deferredMultiply = mutableListOf<Pair<Int, Stroke>>()
    rawStrokes.forEachIndexed { idx, raw ->
        val box = raw.shape.computeBoundingBox()
        if (box != null && (box.xMax < worldLeft || box.xMin > worldRight || box.yMax < worldTop || box.yMin > worldBottom)) {
            return@forEachIndexed
        }
        if (raw.isEraser) {
            native.withSave {
                concat(strokeToScreen)
                InkEraserRenderer.drawStroke(this, raw, scale)
            }
        } else {
            val stroke = adapt(raw)
            if (multiplyHighlighter && stroke.brush.family == StockBrushes.highlighter()) {
                deferredMultiply += idx to stroke
            } else {
                native.withSave {
                    concat(strokeToScreen)
                    renderer.draw(canvas = this, stroke = stroke, strokeToScreenTransform = strokeToScreen)
                }
            }
        }
    }
    if (liveEraser != null && liveEraser.points.isNotEmpty()) {
        native.withSave {
            concat(strokeToScreen)
            InkEraserRenderer.drawLive(this, liveEraser, scale)
        }
    }
    native.restoreToCount(normalSave)

    deferredMultiply.forEach { [idx, stroke] ->
        val strokeBox = stroke.shape.computeBoundingBox()
        canvas.saveLayer(bounds, multiplyPaint)
        native.withSave {
            concat(strokeToScreen)
            renderer.draw(canvas = this, stroke = stroke, strokeToScreenTransform = strokeToScreen)
            erasers.forEach { [eIdx, eraser] ->
                if (eIdx > idx && boxesOverlap(strokeBox, eraser.shape.computeBoundingBox(), eraser.brush.size * 0.65f + 2f)) {
                    InkEraserRenderer.drawStroke(this, eraser, scale)
                }
            }
            if (liveEraser != null && liveEraser.points.isNotEmpty() && liveEraser.intersectsBox(strokeBox)) {
                InkEraserRenderer.drawLive(this, liveEraser, scale)
            }
        }
        canvas.restore()
    }
}

/**
 * Incrementally caches finalized strokes into reusable offscreen [Bitmap] segments.
 * Appending a new stroke only renders that single stroke into the tail bitmap run, keeping dry-ink
 * redraws O(1) across arbitrarily long drawing sessions without GC allocation churn on undo/erase.
 */
internal class DryInkCache(private val renderer: CanvasStrokeRenderer) {

    private sealed interface Segment {
        class BitmapRun(val bitmap: Bitmap, val canvas: AndroidCanvas) : Segment
        class MultiplyStroke(
            val stroke: Stroke,
            val erasersAfter: MutableList<Stroke> = mutableListOf(),
        ) : Segment
    }

    private var cachedWidth = 0
    private var cachedHeight = 0
    private var cachedScale = Float.NaN
    private var cachedOffsetX = Float.NaN
    private var cachedOffsetY = Float.NaN
    private var cachedThemeInk = Color.Unspecified
    private var cachedMultiply = false

    private val segments = mutableListOf<Segment>()
    private val bitmapPool = mutableListOf<Bitmap>()
    private var cachedRawStrokes: List<Stroke> = emptyList()

    fun draw(
        canvas: ComposeCanvas,
        bounds: Rect,
        widthPx: Int,
        heightPx: Int,
        rawStrokes: List<Stroke>,
        adapt: (Stroke) -> Stroke,
        scale: Float,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        themeInk: Color,
        multiplyHighlighter: Boolean,
        strokeToScreen: AndroidMatrix,
        multiplyPaint: Paint,
        liveEraser: LiveEraserStroke? = null,
    ) {
        val dimensionsChanged = widthPx != cachedWidth || heightPx != cachedHeight
        if (dimensionsChanged) {
            release()
            cachedWidth = widthPx
            cachedHeight = heightPx
        }

        val environmentChanged = dimensionsChanged ||
            scale != cachedScale ||
            offsetX != cachedOffsetX ||
            offsetY != cachedOffsetY ||
            themeInk != cachedThemeInk ||
            multiplyHighlighter != cachedMultiply

        if (environmentChanged) {
            cachedScale = scale
            cachedOffsetX = offsetX
            cachedOffsetY = offsetY
            cachedThemeInk = themeInk
            cachedMultiply = multiplyHighlighter
            rebuildAll(rawStrokes, adapt, scale, offsetX, offsetY, multiplyHighlighter, strokeToScreen)
        } else if (!matchesExact(rawStrokes)) {
            if (isPrefixAppend(cachedRawStrokes, rawStrokes)) {
                appendRange(
                    newStrokes = rawStrokes.subList(cachedRawStrokes.size, rawStrokes.size),
                    adapt = adapt,
                    scale = scale,
                    offsetX = offsetX,
                    offsetY = offsetY,
                    multiplyHighlighter = multiplyHighlighter,
                    strokeToScreen = strokeToScreen,
                )
                cachedRawStrokes = rawStrokes.toList()
            } else {
                rebuildAll(rawStrokes, adapt, scale, offsetX, offsetY, multiplyHighlighter, strokeToScreen)
            }
        }

        val native = canvas.nativeCanvas
        val activeLive = liveEraser?.takeIf { it.points.isNotEmpty() }
        segments.forEach { segment ->
            when (segment) {
                is Segment.BitmapRun -> {
                    if (activeLive == null) {
                        native.drawBitmap(segment.bitmap, 0f, 0f, null)
                    } else {
                        val save = native.saveLayer(0f, 0f, cachedWidth.toFloat(), cachedHeight.toFloat(), null)
                        native.drawBitmap(segment.bitmap, 0f, 0f, null)
                        native.withSave {
                            concat(strokeToScreen)
                            InkEraserRenderer.drawLive(this, activeLive, scale)
                        }
                        native.restoreToCount(save)
                    }
                }
                is Segment.MultiplyStroke -> {
                    val strokeBox = segment.stroke.shape.computeBoundingBox()
                    val liveTouches = activeLive != null && activeLive.intersectsBox(strokeBox)
                    canvas.saveLayer(bounds, multiplyPaint)
                    native.withSave {
                        concat(strokeToScreen)
                        renderer.draw(canvas = this, stroke = segment.stroke, strokeToScreenTransform = strokeToScreen)
                        segment.erasersAfter.forEach { eraser ->
                            InkEraserRenderer.drawStroke(this, eraser, scale)
                        }
                        if (liveTouches) {
                            InkEraserRenderer.drawLive(this, activeLive, scale)
                        }
                    }
                    canvas.restore()
                }
            }
        }
    }

    private fun matchesExact(rawStrokes: List<Stroke>): Boolean {
        if (rawStrokes.size != cachedRawStrokes.size) return false
        for (i in rawStrokes.indices) {
            if (rawStrokes[i] !== cachedRawStrokes[i]) return false
        }
        return true
    }

    private fun isPrefixAppend(prefix: List<Stroke>, full: List<Stroke>): Boolean {
        if (full.size < prefix.size) return false
        for (i in prefix.indices) {
            if (prefix[i] !== full[i]) return false
        }
        return true
    }

    private fun rebuildAll(
        rawStrokes: List<Stroke>,
        adapt: (Stroke) -> Stroke,
        scale: Float,
        offsetX: Float,
        offsetY: Float,
        multiplyHighlighter: Boolean,
        strokeToScreen: AndroidMatrix,
    ) {
        recycleSegmentsToPool()
        if (rawStrokes.isEmpty()) {
            cachedRawStrokes = emptyList()
            return
        }
        appendRange(rawStrokes, adapt, scale, offsetX, offsetY, multiplyHighlighter, strokeToScreen)
        cachedRawStrokes = rawStrokes.toList()
    }

    private fun appendRange(
        newStrokes: List<Stroke>,
        adapt: (Stroke) -> Stroke,
        scale: Float,
        offsetX: Float,
        offsetY: Float,
        multiplyHighlighter: Boolean,
        strokeToScreen: AndroidMatrix,
    ) {
        val safeScale = scale.coerceAtLeast(0.01f)
        val margin = 2f / safeScale
        val worldLeft = -offsetX / safeScale - margin
        val worldTop = -offsetY / safeScale - margin
        val worldRight = (cachedWidth - offsetX) / safeScale + margin
        val worldBottom = (cachedHeight - offsetY) / safeScale + margin

        var dirtyTail: Bitmap? = null
        newStrokes.forEach { raw ->
            val box = raw.shape.computeBoundingBox()
            if (box != null && (box.xMax < worldLeft || box.xMin > worldRight || box.yMax < worldTop || box.yMin > worldBottom)) {
                return@forEach
            }
            if (raw.isEraser) {
                dirtyTail?.prepareToDraw()
                dirtyTail = null
                segments.forEach { seg ->
                    when (seg) {
                        is Segment.BitmapRun -> {
                            seg.canvas.withSave {
                                concat(strokeToScreen)
                                InkEraserRenderer.drawStroke(this, raw, scale)
                            }
                            seg.bitmap.prepareToDraw()
                        }
                        is Segment.MultiplyStroke -> {
                            if (boxesOverlap(seg.stroke.shape.computeBoundingBox(), box, margin = raw.brush.size * 0.65f + 2f)) {
                                seg.erasersAfter.add(raw)
                            }
                        }
                    }
                }
                return@forEach
            }
            val stroke = adapt(raw)
            if (multiplyHighlighter && stroke.brush.family == StockBrushes.highlighter()) {
                dirtyTail?.prepareToDraw()
                dirtyTail = null
                segments.add(Segment.MultiplyStroke(stroke))
            } else {
                val run = (segments.lastOrNull() as? Segment.BitmapRun) ?: obtainBitmapRun().also { segments.add(it) }
                run.canvas.withSave {
                    concat(strokeToScreen)
                    renderer.draw(canvas = this, stroke = stroke, strokeToScreenTransform = strokeToScreen)
                }
                dirtyTail = run.bitmap
            }
        }
        dirtyTail?.prepareToDraw()
    }

    private fun obtainBitmapRun(): Segment.BitmapRun {
        val bitmap = if (bitmapPool.isNotEmpty()) {
            bitmapPool.removeAt(bitmapPool.lastIndex).apply { eraseColor(AndroidColor.TRANSPARENT) }
        } else {
            createBitmap(cachedWidth, cachedHeight)
        }
        return Segment.BitmapRun(bitmap, AndroidCanvas(bitmap))
    }

    private fun recycleSegmentsToPool() {
        segments.forEach { segment ->
            if (segment is Segment.BitmapRun) {
                if (bitmapPool.size < MAX_POOL_SIZE) bitmapPool.add(segment.bitmap)
                else segment.bitmap.recycle()
            }
        }
        segments.clear()
    }

    fun release() {
        segments.forEach { if (it is Segment.BitmapRun) it.bitmap.recycle() }
        segments.clear()
        bitmapPool.forEach { it.recycle() }
        bitmapPool.clear()
        cachedRawStrokes = emptyList()
        cachedWidth = 0
        cachedHeight = 0
    }

    companion object {
        private const val MAX_POOL_SIZE = 3
        private const val MAX_DIMENSION = 4096
        private const val MAX_PIXELS = 8_000_000L

        fun supportsDimensions(widthPx: Int, heightPx: Int): Boolean =
            widthPx in 1..MAX_DIMENSION &&
                heightPx in 1..MAX_DIMENSION &&
                widthPx.toLong() * heightPx <= MAX_PIXELS
    }
}
