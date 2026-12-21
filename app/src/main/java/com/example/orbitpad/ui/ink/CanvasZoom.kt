package com.example.orbitpad.ui.ink

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitMotion
import com.example.orbitpad.ui.components.OrbitSurfaces
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Zoom and pan camera state for ink canvases and document annotators.
 *
 * Screen coordinates relate to 1x content coordinates via:
 * `screen = content1x * zoom + pan`
 * `content1x = (screen - pan) / zoom`
 */
@Stable
class CanvasZoomState(
    val minZoom: Float = DEFAULT_MIN_ZOOM,
    val maxZoom: Float = DEFAULT_MAX_ZOOM,
) {
    var zoom by mutableFloatStateOf(minZoom)
        private set
    var pan by mutableStateOf(Offset.Zero)
        private set
    var viewportSize by mutableStateOf(IntSize.Zero)
        private set
    var contentSize by mutableStateOf(Size.Zero)
        private set

    fun updateBounds(viewport: IntSize, content: Size = viewport.toSize()) {
        viewportSize = viewport
        contentSize = content
        pan = clampCanvasPan(zoom, pan, viewport, content)
    }

    fun snapTo(targetZoom: Float, targetPan: Offset) {
        val clampedZoom = targetZoom.coerceIn(minZoom, maxZoom)
        zoom = clampedZoom
        pan = clampCanvasPan(clampedZoom, targetPan, viewportSize, contentSize)
    }

    fun zoomBy(zoomChange: Float, panChange: Offset, centroid: Offset) {
        if (viewportSize.width <= 0 || viewportSize.height <= 0) return
        val result = zoomAroundPoint(
            currentZoom = zoom,
            currentPan = pan,
            targetZoom = (zoom * zoomChange).coerceIn(minZoom, maxZoom),
            focalPoint = centroid,
            panDelta = panChange,
            viewportSize = viewportSize,
            contentSize = contentSize,
            minZoom = minZoom,
            maxZoom = maxZoom,
        )
        zoom = result.first
        pan = result.second
    }

    fun panBy(delta: Offset) {
        if (viewportSize.width <= 0 || viewportSize.height <= 0) return
        pan = clampCanvasPan(zoom, pan + delta, viewportSize, contentSize)
    }

    fun reset(keepVerticalScroll: Boolean = true) {
        if (keepVerticalScroll) {
            val center = Offset(viewportSize.width / 2f, viewportSize.height / 2f)
            val result = zoomAroundPoint(
                currentZoom = zoom,
                currentPan = pan,
                targetZoom = minZoom,
                focalPoint = center,
                panDelta = Offset.Zero,
                viewportSize = viewportSize,
                contentSize = contentSize,
                minZoom = minZoom,
                maxZoom = maxZoom,
            )
            zoom = result.first
            pan = result.second
        } else {
            zoom = minZoom
            pan = Offset.Zero
        }
    }

    suspend fun animateZoomTo(
        targetZoom: Float,
        focalPoint: Offset = Offset(viewportSize.width / 2f, viewportSize.height / 2f),
    ) = coroutineScope {
        val clampedTarget = targetZoom.coerceIn(minZoom, maxZoom)
        val startZoom = zoom
        val startPan = pan
        val endPan = zoomAroundPoint(
            currentZoom = startZoom,
            currentPan = startPan,
            targetZoom = clampedTarget,
            focalPoint = focalPoint,
            panDelta = Offset.Zero,
            viewportSize = viewportSize,
            contentSize = contentSize,
            minZoom = minZoom,
            maxZoom = maxZoom,
        ).second
        val progress = Animatable(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = OrbitMotion.standard(durationMillis = 180),
        ) {
            val t = value
            val z = startZoom + (clampedTarget - startZoom) * t
            val p = Offset(
                x = startPan.x + (endPan.x - startPan.x) * t,
                y = startPan.y + (endPan.y - startPan.y) * t,
            )
            snapTo(z, p)
        }
    }

    suspend fun flingWithVelocity(velocity: Offset) = coroutineScope {
        if (viewportSize.width <= 0 || viewportSize.height <= 0) return@coroutineScope
        val decay = exponentialDecay<Float>(frictionMultiplier = 1.15f)
        if (abs(velocity.x) > 10f) {
            launch {
                val animX = Animatable(pan.x)
                animX.animateDecay(velocity.x, decay) {
                    val clamped = clampCanvasPan(zoom, Offset(value, pan.y), viewportSize, contentSize)
                    pan = clamped
                }
            }
        }
        if (abs(velocity.y) > 10f) {
            launch {
                val animY = Animatable(pan.y)
                animY.animateDecay(velocity.y, decay) {
                    val clamped = clampCanvasPan(zoom, Offset(pan.x, value), viewportSize, contentSize)
                    pan = clamped
                }
            }
        }
    }

    companion object {
        const val DEFAULT_MIN_ZOOM = 1f
        const val DEFAULT_MAX_ZOOM = 5f
        const val ZOOM_STEP = 0.5f
    }
}

@Composable
fun rememberCanvasZoomState(
    minZoom: Float = CanvasZoomState.DEFAULT_MIN_ZOOM,
    maxZoom: Float = CanvasZoomState.DEFAULT_MAX_ZOOM,
): CanvasZoomState = remember(minZoom, maxZoom) { CanvasZoomState(minZoom, maxZoom) }

/** Clamps [pan] so 1x [contentSize] scaled by [zoom] stays anchored inside [viewportSize]. */
internal fun clampCanvasPan(
    zoom: Float,
    pan: Offset,
    viewportSize: IntSize,
    contentSize: Size,
): Offset {
    if (viewportSize.width <= 0 || viewportSize.height <= 0) return Offset.Zero
    val scaledW = contentSize.width * zoom
    val scaledH = contentSize.height * zoom
    val clampedX = if (scaledW <= viewportSize.width) {
        ((viewportSize.width - scaledW) / 2f).coerceAtLeast(0f)
    } else {
        pan.x.coerceIn(viewportSize.width - scaledW, 0f)
    }
    val clampedY = if (scaledH <= viewportSize.height) {
        0f
    } else {
        pan.y.coerceIn(viewportSize.height - scaledH, 0f)
    }
    return Offset(clampedX, clampedY)
}

/**
 * Computes `(nextZoom, nextPan)` such that the content point currently under [focalPoint] stays
 * under `focalPoint + panDelta` after zooming to [targetZoom], clamped to bounds.
 */
internal fun zoomAroundPoint(
    currentZoom: Float,
    currentPan: Offset,
    targetZoom: Float,
    focalPoint: Offset,
    panDelta: Offset,
    viewportSize: IntSize,
    contentSize: Size,
    minZoom: Float = CanvasZoomState.DEFAULT_MIN_ZOOM,
    maxZoom: Float = CanvasZoomState.DEFAULT_MAX_ZOOM,
): Pair<Float, Offset> {
    val safeOldZoom = currentZoom.coerceAtLeast(0.01f)
    val clampedZoom = targetZoom.coerceIn(minZoom, maxZoom)
    val contentPoint = (focalPoint - currentPan) / safeOldZoom
    val rawPan = focalPoint + panDelta - contentPoint * clampedZoom
    val clampedPan = clampCanvasPan(clampedZoom, rawPan, viewportSize, contentSize)
    return clampedZoom to clampedPan
}

/**
 * Intercepts two-finger pinch-to-zoom & pan in [PointerEventPass.Initial] across all modes (so
 * two-finger gestures cancel any accidental 1st-finger stroke in `InProgressStrokes` and never
 * leave stray dots). When [allowOneFingerPan] returns true (e.g. Annotation Scroll mode), also pans
 * with 1 finger after exceeding touchSlop and flings smoothly on lift.
 */
@Composable
fun Modifier.canvasTransformGestures(
    state: CanvasZoomState,
    allowOneFingerPan: () -> Boolean,
    scope: CoroutineScope,
    onInteractStart: () -> Unit = {},
): Modifier {
    val currentAllowOneFingerPan by rememberUpdatedState(allowOneFingerPan)
    val currentOnInteractStart by rememberUpdatedState(onInteractStart)
    return this.pointerInput(state, scope) {
        val touchSlop = viewConfiguration.touchSlop
        var flingJob: Job? = null

        awaitPointerEventScope {
            while (true) {
                val firstEvent = awaitPointerEvent(PointerEventPass.Initial)
                if (firstEvent.type != PointerEventType.Press && !firstEvent.changes.any { it.pressed }) {
                    continue
                }
                flingJob?.cancel()
                currentOnInteractStart()

                // Palm rejection: while a stylus is down, finger touches (a resting palm) are
                // swallowed. They never pinch, pan or draw, and the stylus stroke carries on.
                var stylusSession = firstEvent.changes.any { it.pressed && it.type.isStylus }
                if (stylusSession) firstEvent.changes.forEach { if (!it.type.isStylus) it.consume() }
                var isMultiTouch = !stylusSession && firstEvent.changes.count { it.pressed } >= 2
                var isOneFingerPanning = false
                var oneFingerAccum = Offset.Zero
                val velocityTracker = VelocityTracker()

                if (isMultiTouch) {
                    firstEvent.changes.forEach { it.consume() }
                }

                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) {
                        if (isOneFingerPanning && currentAllowOneFingerPan()) {
                            val v = velocityTracker.calculateVelocity()
                            if (v.x != 0f || v.y != 0f) {
                                flingJob = scope.launch {
                                    state.flingWithVelocity(Offset(v.x, v.y))
                                }
                            }
                        }
                        break
                    }

                    if (!stylusSession && pressed.any { it.type.isStylus }) {
                        stylusSession = true
                        isMultiTouch = false
                        isOneFingerPanning = false
                        oneFingerAccum = Offset.Zero
                    }
                    val active = if (stylusSession) {
                        // Until every pointer lifts, so a palm left behind never starts a stroke.
                        event.changes.forEach { if (!it.type.isStylus) it.consume() }
                        pressed.filter { it.type.isStylus }
                    } else {
                        pressed
                    }
                    if (active.isEmpty()) continue

                    if (!stylusSession && active.size >= 2) {
                        isMultiTouch = true
                        isOneFingerPanning = false
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        val centroid = event.calculateCentroid(useCurrent = true)
                        if (zoomChange != 1f || panChange != Offset.Zero) {
                            state.zoomBy(zoomChange, panChange, centroid)
                        }
                        event.changes.forEach { it.consume() }
                    } else if (isMultiTouch) {
                        // Stay consumed until the last finger lifts so lifting one finger of a pinch
                        // never starts a stray stroke or tap.
                        event.changes.forEach { it.consume() }
                    } else if (currentAllowOneFingerPan()) {
                        // One finger, or the pen, scrolls (Annotation Scroll mode).
                        val change = active.first()
                        val delta = change.positionChange()
                        if (!isOneFingerPanning) {
                            oneFingerAccum += delta
                            if (oneFingerAccum.getDistance() > touchSlop) {
                                isOneFingerPanning = true
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                state.panBy(oneFingerAccum)
                                change.consume()
                            }
                        } else {
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            if (delta != Offset.Zero) state.panBy(delta)
                            change.consume()
                        }
                    }
                }
            }
        }
    }
}

/** A pen tip or a pen's eraser end, as opposed to a finger, palm or mouse. */
internal val PointerType.isStylus: Boolean
    get() = this == PointerType.Stylus || this == PointerType.Eraser

/**
 * Compact zoom pill (`-` | `100%` | `+`) with tap-to-reset on the percentage badge.
 */
@Composable
fun ZoomControlsPill(
    state: CanvasZoomState,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val canZoomOut = state.zoom > state.minZoom + 0.01f
    val canZoomIn = state.zoom < state.maxZoom - 0.01f
    val percent = (state.zoom * 100f).roundToInt()
    val shape = RoundedCornerShape(50)

    Surface(
        shape = shape,
        color = OrbitSurfaces.panelColor(),
        border = OrbitSurfaces.panelBorder(),
        shadowElevation = 4.dp,
        modifier = modifier
            .height(38.dp)
            .pointerInput(Unit) {},
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 4.dp),
        ) {
            ZoomIconButton(
                glyph = OrbitGlyph.Minus,
                contentDescription = "Zoom out",
                enabled = canZoomOut,
                onClick = {
                    val target = ((state.zoom - CanvasZoomState.ZOOM_STEP) * 2f).roundToInt() / 2f
                    scope.launch { state.animateZoomTo(target) }
                },
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .defaultMinSize(minWidth = 46.dp)
                    .height(30.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(
                        enabled = canZoomOut,
                        role = Role.Button,
                        onClick = { scope.launch { state.animateZoomTo(state.minZoom) } },
                    )
                    .semantics {
                        contentDescription = if (canZoomOut) "Zoom $percent%, tap to reset to 100%" else "Zoom $percent%"
                    }
                    .padding(horizontal = 6.dp),
            ) {
                Text(
                    text = "$percent%",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (canZoomOut) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            ZoomIconButton(
                glyph = OrbitGlyph.Plus,
                contentDescription = "Zoom in",
                enabled = canZoomIn,
                onClick = {
                    val target = ((state.zoom + CanvasZoomState.ZOOM_STEP) * 2f).roundToInt() / 2f
                    scope.launch { state.animateZoomTo(target) }
                },
            )
        }
    }
}

@Composable
private fun ZoomIconButton(
    glyph: OrbitGlyph,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(50))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
    ) {
        OrbitIcon(
            glyph = glyph,
            contentDescription = null,
            size = 16.dp,
            tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
        )
    }
}
