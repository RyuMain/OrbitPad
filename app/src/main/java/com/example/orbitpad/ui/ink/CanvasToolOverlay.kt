package com.example.orbitpad.ui.ink

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke as ComposeStroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitSurfaces
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** A shape being dragged out, in canvas units. */
private data class ShapeDraft(val shape: InkShape, val x1: Float, val y1: Float, val x2: Float, val y2: Float)

/**
 * Touch & selection overlay for the paint bucket and premade shapes, placed over the ink while
 * either tool is active. A tap fills (bucket); a drag sizes a shape with a live preview and a
 * tap drops a default-sized one into an editable outline box where it can be moved and resized
 * before being placed onto the canvas. Two-finger pinches (handled upstream) cancel the gesture.
 *
 * @param onFill tap position in screen px plus this layer's size.
 */
@Composable
fun CanvasToolOverlay(
    tools: InkTools,
    themeInk: Color,
    zoom: Float,
    pan: Offset,
    activeShape: ActiveShape?,
    onActiveShapeChange: (ActiveShape?) -> Unit,
    onCommitActiveShape: () -> Unit,
    onDiscardActiveShape: () -> Unit,
    onFill: (tap: Offset, viewSize: IntSize) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    var draft by remember { mutableStateOf<ShapeDraft?>(null) }
    var isManipulating by remember { mutableStateOf(false) }
    var overlaySize by remember { mutableStateOf(IntSize.Zero) }
    var pillSize by remember { mutableStateOf(IntSize.Zero) }

    val currentZoom by rememberUpdatedState(zoom)
    val currentPan by rememberUpdatedState(pan)
    val currentActiveShape by rememberUpdatedState(activeShape)
    val currentOnActiveShapeChange by rememberUpdatedState(onActiveShapeChange)
    val currentOnCommitActiveShape by rememberUpdatedState(onCommitActiveShape)
    val currentOnFill by rememberUpdatedState(onFill)

    val color = tools.displayColor(themeInk).let { it.copy(alpha = it.alpha * tools.opacity) }
    // Same canvas-unit width as a pen stroke at this size.
    val lineWidth = tools.girth * density
    val currentLineWidth by rememberUpdatedState(lineWidth)
    val accentColor = MaterialTheme.colorScheme.primary
    val handleFillColor = MaterialTheme.colorScheme.surface
    val boxHaloColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)

    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged { overlaySize = it },
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (down.isConsumed) return@awaitEachGesture
                        val startScreen = down.position
                        var dragged = false
                        var cancelled = false
                        down.consume()

                        fun toCanvas(p: Offset) = Offset(
                            (p.x - currentPan.x) / currentZoom,
                            (p.y - currentPan.y) / currentZoom,
                        )

                        val startCanvas = toCanvas(startScreen)
                        val initialActive = currentActiveShape

                        if (tools.fill) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (!cancelled && (event.changes.count { it.pressed } > 1 || change?.isConsumed == true)) {
                                    cancelled = true
                                }
                                if (change == null || !change.pressed) break
                                if (cancelled) continue
                                if (!dragged && (change.position - startScreen).getDistance() > viewConfiguration.touchSlop) {
                                    dragged = true
                                }
                                change.consume()
                            }
                            if (!cancelled && !dragged) currentOnFill(startScreen, size)
                            return@awaitEachGesture
                        }

                        val shapeTool = tools.shape ?: return@awaitEachGesture
                        val safeZoom = currentZoom.coerceAtLeast(0.01f)
                        val minShapeSize = MIN_SHAPE_SIZE_DP * density / safeZoom

                        if (initialActive != null) {
                            val handleRadius = HANDLE_HIT_DP * density / safeZoom
                            val minEdgeSpan = EDGE_HANDLE_MIN_SPAN_DP * density / safeZoom
                            val visualPad = visualBoxPadCanvas(initialActive.shape, currentLineWidth, density, safeZoom)
                            val bodyPad = bodyHitPadCanvas(initialActive.shape, currentLineWidth, density, safeZoom)
                            val hitHandle = ShapeGeometry.hitTestHandle(
                                active = initialActive,
                                px = startCanvas.x,
                                py = startCanvas.y,
                                handleRadius = handleRadius,
                                visualPad = visualPad,
                                minEdgeSpan = minEdgeSpan,
                            )

                            when {
                                hitHandle != null -> {
                                    isManipulating = true
                                    val [handleX, handleY] = ShapeGeometry.geometryHandlePosition(initialActive, hitHandle)
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (!cancelled && (event.changes.count { it.pressed } > 1 || change?.isConsumed == true)) {
                                            cancelled = true
                                            currentOnActiveShapeChange(initialActive)
                                        }
                                        if (change == null || !change.pressed) break
                                        if (cancelled) continue
                                        val curCanvas = toCanvas(change.position)
                                        val targetX = handleX + (curCanvas.x - startCanvas.x)
                                        val targetY = handleY + (curCanvas.y - startCanvas.y)
                                        currentOnActiveShapeChange(
                                            ShapeGeometry.resize(initialActive, hitHandle, targetX, targetY, minShapeSize),
                                        )
                                        change.consume()
                                    }
                                    isManipulating = false
                                    return@awaitEachGesture
                                }

                                ShapeGeometry.hitTestBody(initialActive, startCanvas.x, startCanvas.y, bodyPad) -> {
                                    isManipulating = true
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (!cancelled && (event.changes.count { it.pressed } > 1 || change?.isConsumed == true)) {
                                            cancelled = true
                                            currentOnActiveShapeChange(initialActive)
                                        }
                                        if (change == null || !change.pressed) break
                                        if (cancelled) continue
                                        if (!dragged && (change.position - startScreen).getDistance() > viewConfiguration.touchSlop) {
                                            dragged = true
                                        }
                                        if (dragged) {
                                            val curCanvas = toCanvas(change.position)
                                            currentOnActiveShapeChange(
                                                initialActive.translated(curCanvas.x - startCanvas.x, curCanvas.y - startCanvas.y),
                                            )
                                        }
                                        change.consume()
                                    }
                                    isManipulating = false
                                    return@awaitEachGesture
                                }

                                else -> {
                                    // Outside the current shape: a tap commits & deselects; a drag commits
                                    // the previous shape and draws a new one right away.
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (!cancelled && (event.changes.count { it.pressed } > 1 || change?.isConsumed == true)) {
                                            cancelled = true
                                            draft = null
                                        }
                                        if (change == null || !change.pressed) break
                                        if (cancelled) continue
                                        if (!dragged && (change.position - startScreen).getDistance() > viewConfiguration.touchSlop) {
                                            dragged = true
                                            currentOnCommitActiveShape()
                                        }
                                        if (dragged) {
                                            val b = toCanvas(change.position)
                                            val [ex, ey] = ShapeGeometry.snapEnd(shapeTool, startCanvas.x, startCanvas.y, b.x, b.y)
                                            draft = ShapeDraft(shapeTool, startCanvas.x, startCanvas.y, ex, ey)
                                        }
                                        change.consume()
                                    }
                                    if (cancelled) return@awaitEachGesture
                                    if (!dragged) {
                                        currentOnCommitActiveShape()
                                    } else {
                                        val placed = draft?.let { enforceMinimumSize(it, minShapeSize) }
                                        draft = null
                                        if (placed != null) {
                                            currentOnActiveShapeChange(
                                                ActiveShape(placed.shape, placed.x1, placed.y1, placed.x2, placed.y2).normalized(),
                                            )
                                        }
                                    }
                                    return@awaitEachGesture
                                }
                            }
                        }

                        // No active shape yet: drag sizes one with preview, tap drops a default-sized one.
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (!cancelled && (event.changes.count { it.pressed } > 1 || change?.isConsumed == true)) {
                                cancelled = true
                                draft = null
                            }
                            if (change == null || !change.pressed) break
                            if (cancelled) continue
                            if (!dragged && (change.position - startScreen).getDistance() > viewConfiguration.touchSlop) {
                                dragged = true
                            }
                            if (dragged) {
                                val b = toCanvas(change.position)
                                val [ex, ey] = ShapeGeometry.snapEnd(shapeTool, startCanvas.x, startCanvas.y, b.x, b.y)
                                draft = ShapeDraft(shapeTool, startCanvas.x, startCanvas.y, ex, ey)
                            }
                            change.consume()
                        }
                        if (cancelled) return@awaitEachGesture
                        val placed = if (dragged) {
                            draft?.let { enforceMinimumSize(it, minShapeSize) }
                        } else {
                            quickShape(shapeTool, startCanvas, DEFAULT_SHAPE_DP * density / safeZoom)
                        }
                        draft = null
                        if (placed != null) {
                            currentOnActiveShapeChange(
                                ActiveShape(placed.shape, placed.x1, placed.y1, placed.x2, placed.y2).normalized(),
                            )
                        }
                    }
                },
        ) {
            fun drawPreviewShape(shape: InkShape, x1: Float, y1: Float, x2: Float, y2: Float) {
                val pts = ShapeGeometry.outline(shape, x1, y1, x2, y2, InkFill.arrowHead(lineWidth, 1f / zoom))
                val path = Path().apply {
                    fillType = PathFillType.EvenOdd
                    moveTo(pts[0] * zoom + pan.x, pts[1] * zoom + pan.y)
                    for (i in 1 until pts.size / 2) lineTo(pts[i * 2] * zoom + pan.x, pts[i * 2 + 1] * zoom + pan.y)
                }
                if (tools.shapeFilled && shape.closed) drawPath(path, color)
                drawPath(
                    path,
                    color,
                    style = ComposeStroke(width = lineWidth * zoom, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }

            draft?.let { d ->
                drawPreviewShape(d.shape, d.x1, d.y1, d.x2, d.y2)
            }

            activeShape?.let { active ->
                drawPreviewShape(active.shape, active.x1, active.y1, active.x2, active.y2)

                val safeZoom = zoom.coerceAtLeast(0.01f)
                val visualPadCanvas = visualBoxPadCanvas(active.shape, lineWidth, density, safeZoom)
                val visualPadPx = visualPadCanvas * zoom
                val boxLeft = active.left * zoom + pan.x - visualPadPx
                val boxTop = active.top * zoom + pan.y - visualPadPx
                val boxRight = active.right * zoom + pan.x + visualPadPx
                val boxBottom = active.bottom * zoom + pan.y + visualPadPx
                val boxWidth = boxRight - boxLeft
                val boxHeight = boxBottom - boxTop
                val boxCorner = CornerRadius(6.dp.toPx())
                val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()), 0f)

                drawRoundRect(
                    color = boxHaloColor,
                    topLeft = Offset(boxLeft, boxTop),
                    size = Size(boxWidth, boxHeight),
                    cornerRadius = boxCorner,
                    style = ComposeStroke(width = 3.dp.toPx(), pathEffect = dash),
                )
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(boxLeft, boxTop),
                    size = Size(boxWidth, boxHeight),
                    cornerRadius = boxCorner,
                    style = ComposeStroke(width = 1.6.dp.toPx(), pathEffect = dash),
                )

                val minEdgeSpanCanvas = EDGE_HANDLE_MIN_SPAN_DP * density / safeZoom
                val handles = ShapeGeometry.handlePositions(
                    active = active,
                    visualPad = visualPadCanvas,
                    minEdgeSpan = minEdgeSpanCanvas,
                )
                val cornerRadius = 5.5.dp.toPx()
                val edgeRadius = 4.5.dp.toPx()
                val handleStroke = 2.dp.toPx()

                for ([handle, pos] in handles) {
                    val center = Offset(pos.first * zoom + pan.x, pos.second * zoom + pan.y)
                    val isEdge = handle == ShapeHandle.TOP || handle == ShapeHandle.RIGHT ||
                        handle == ShapeHandle.BOTTOM || handle == ShapeHandle.LEFT
                    val r = if (isEdge) edgeRadius else cornerRadius
                    drawCircle(color = handleFillColor, radius = r, center = center)
                    drawCircle(
                        color = accentColor,
                        radius = r,
                        center = center,
                        style = ComposeStroke(width = handleStroke),
                    )
                }
            }
        }

        val currentActive = activeShape
        if (currentActive != null && !isManipulating && draft == null && overlaySize.width > 0 && overlaySize.height > 0) {
            val safeZoom = zoom.coerceAtLeast(0.01f)
            val visualPadPx = visualBoxPadCanvas(currentActive.shape, lineWidth, density, safeZoom) * zoom
            val boxLeft = currentActive.left * zoom + pan.x - visualPadPx
            val boxTop = currentActive.top * zoom + pan.y - visualPadPx
            val boxRight = currentActive.right * zoom + pan.x + visualPadPx
            val boxBottom = currentActive.bottom * zoom + pan.y + visualPadPx
            val marginPx = 8f * density
            val gapPx = 12f * density

            val pillW = pillSize.width.toFloat()
            val pillH = pillSize.height.toFloat()
            val centeredX = ((boxLeft + boxRight) * 0.5f) - (pillW * 0.5f)
            val maxX = max(marginPx, overlaySize.width - pillW - marginPx)
            val targetX = centeredX.coerceIn(marginPx, maxX)

            val aboveY = boxTop - pillH - gapPx
            val belowY = boxBottom + gapPx
            val maxY = max(marginPx, overlaySize.height - pillH - marginPx)
            val targetY = when {
                aboveY >= marginPx -> aboveY
                belowY + pillH <= overlaySize.height - marginPx -> belowY
                else -> (boxTop + gapPx).coerceIn(marginPx, maxY)
            }

            ShapeActionBar(
                onPlace = onCommitActiveShape,
                onDiscard = onDiscardActiveShape,
                modifier = Modifier
                    .onSizeChanged { pillSize = it }
                    .offset { IntOffset(targetX.roundToInt(), targetY.roundToInt()) },
            )
        }
    }
}

@Composable
private fun ShapeActionBar(
    onPlace: () -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50)
    Surface(
        shape = shape,
        color = OrbitSurfaces.panelColor(),
        border = OrbitSurfaces.panelBorder(),
        shadowElevation = 4.dp,
        modifier = modifier.pointerInput(Unit) {},
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .heightIn(min = 34.dp)
                    .clip(shape)
                    .clickable(role = Role.Button, onClick = onPlace)
                    .semantics { contentDescription = "Place shape" }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                OrbitIcon(
                    glyph = OrbitGlyph.Check,
                    contentDescription = null,
                    size = 15.dp,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    "Place",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .heightIn(min = 34.dp)
                    .clip(shape)
                    .clickable(role = Role.Button, onClick = onDiscard)
                    .semantics { contentDescription = "Discard shape" }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                OrbitIcon(
                    glyph = OrbitGlyph.Trash,
                    contentDescription = null,
                    size = 15.dp,
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

/** On-screen size of a shape dropped with a tap. */
private const val DEFAULT_SHAPE_DP = 120f
private const val MIN_SHAPE_SIZE_DP = 14f
private const val HANDLE_HIT_DP = 24f
private const val EDGE_HANDLE_MIN_SPAN_DP = 56f

private fun visualBoxPadCanvas(shape: InkShape, lineWidth: Float, density: Float, zoom: Float): Float {
    val padDp = if (shape.closed) 6f else 14f
    return lineWidth * 0.5f + padDp * density / zoom
}

private fun bodyHitPadCanvas(shape: InkShape, lineWidth: Float, density: Float, zoom: Float): Float {
    val minPad = if (shape.closed) 10f else 18f
    return lineWidth * 0.5f + minPad * density / zoom
}

private fun enforceMinimumSize(draft: ShapeDraft, minSize: Float): ShapeDraft {
    if (!draft.shape.closed) {
        val dx = draft.x2 - draft.x1
        val dy = draft.y2 - draft.y1
        return if (kotlin.math.hypot(dx, dy) >= minSize) {
            draft
        } else {
            draft.copy(x2 = draft.x1 + minSize, y2 = draft.y1)
        }
    }
    val w = abs(draft.x2 - draft.x1)
    val h = abs(draft.y2 - draft.y1)
    val x2 = if (w >= minSize) draft.x2 else draft.x1 + (if (draft.x2 >= draft.x1) minSize else -minSize)
    val y2 = if (h >= minSize) draft.y2 else draft.y1 + (if (draft.y2 >= draft.y1) minSize else -minSize)
    return draft.copy(x2 = x2, y2 = y2)
}

/** A tap-placed shape centred on [center]: a box [size] wide, or a level line that long. */
private fun quickShape(shape: InkShape, center: Offset, size: Float): ShapeDraft {
    val half = size / 2f
    return if (shape.closed) {
        ShapeDraft(shape, center.x - half, center.y - half, center.x + half, center.y + half)
    } else {
        ShapeDraft(shape, center.x - half, center.y, center.x + half, center.y)
    }
}
