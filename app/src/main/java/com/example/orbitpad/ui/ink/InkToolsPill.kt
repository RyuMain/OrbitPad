package com.example.orbitpad.ui.ink

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.orbitpad.domain.content.InkKind
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitDialogTitle
import com.example.orbitpad.ui.components.OrbitMotion
import com.example.orbitpad.ui.components.OrbitSurfaces
import androidx.compose.ui.graphics.TransformOrigin
import com.example.orbitpad.ui.theme.Slate
import com.example.orbitpad.ui.theme.StarWhite
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Collapsed "Toolbox" pill button for ink editors (Freehand Drawing top bar & Annotation overlay).
 */
@Composable
fun InkToolboxButton(
    tools: InkTools,
    themeInk: Color,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shadowElevation: Dp = 0.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
) {
    val current = tools.displayColor(themeInk)
    ToolboxButton(
        expanded = expanded,
        description = if (expanded) "Hide drawing toolbox" else "Show drawing toolbox",
        onClick = onClick,
        modifier = modifier,
        shadowElevation = shadowElevation,
        contentPadding = contentPadding,
    ) {
        if (!tools.eraser) {
            Box(
                Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(current.copy(alpha = tools.opacity.coerceAtLeast(0.3f)))
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
            )
            Spacer(Modifier.width(7.dp))
        } else {
            EraserGlyph(Modifier.size(16.dp, 13.dp))
            Spacer(Modifier.width(6.dp))
        }
    }
}

/** The "Toolbox" pill itself; [leading] shows what the tool currently looks like. */
@Composable
internal fun ToolboxButton(
    expanded: Boolean,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shadowElevation: Dp = 0.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
    leading: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (expanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else OrbitSurfaces.panelColor(),
        border = BorderStroke(
            width = 1.dp,
            color = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        shadowElevation = shadowElevation,
        modifier = modifier.semantics {
            contentDescription = description
            selected = expanded
        },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(contentPadding),
        ) {
            leading()
            Text(
                "Toolbox",
                style = MaterialTheme.typography.labelLarge,
                color = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/**
 * Full ink toolbox panel with Brushes tab (live brush previews, size, opacity) and Color tab
 * (wheel, brightness, presets, recents), a close button, and clear/history actions.
 */
@Composable
fun InkToolsPanel(
    tools: InkTools,
    themeInk: Color,
    onClose: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    showUndoRedo: Boolean = true,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    extraModes: @Composable () -> Unit = {},
    extraFooter: (@Composable () -> Unit)? = null,
    canvasTools: Boolean = false,
) {
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val current = tools.displayColor(themeInk)

    Surface(
        shape = OrbitSurfaces.PanelShape,
        color = OrbitSurfaces.panelColor(),
        border = OrbitSurfaces.panelBorder(),
        shadowElevation = 6.dp,
        modifier = modifier
            .widthIn(max = 340.dp)
            .pointerInput(Unit) {},
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TabToggle(selected = tab, labels = listOf("Brushes", "Color"), onSelect = { tab = it })
                Spacer(Modifier.weight(1f))
                if (tools.eraser) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .border(1.dp, MaterialTheme.colorScheme.primary, CircleShape)
                            .semantics { contentDescription = "Eraser active" },
                    ) {
                        EraserGlyph(Modifier.size(16.dp, 13.dp))
                    }
                } else {
                    Box(
                        Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(current)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            .semantics { contentDescription = "Current color" },
                    )
                }
                IconButton(onClick = onClose) {
                    OrbitIcon(OrbitGlyph.Close, contentDescription = "Close toolbox", size = 18.dp)
                }
            }

            if (tab == 0) {
                BrushesTab(tools, current, extraModes, canvasTools)
            } else {
                ColorTab(tools, themeInk)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showUndoRedo) {
                    IconButton(onClick = onUndo, enabled = canUndo) {
                        OrbitIcon(OrbitGlyph.Undo, contentDescription = "Undo", tint = enabledTint(canUndo))
                    }
                    IconButton(onClick = onRedo, enabled = canRedo) {
                        OrbitIcon(OrbitGlyph.Redo, contentDescription = "Redo", tint = enabledTint(canRedo))
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { confirmClear = true }) {
                    OrbitIcon(OrbitGlyph.Trash, contentDescription = "Clear all ink", tint = MaterialTheme.colorScheme.error)
                }
            }

            if (extraFooter != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                extraFooter()
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = OrbitSurfaces.dialogColor(),
            title = { OrbitDialogTitle("Clear all ink?", glyph = OrbitGlyph.Trash, tint = MaterialTheme.colorScheme.error) },
            text = { Text("You can bring it back with Undo.", color = MaterialTheme.colorScheme.onSurfaceVariant) },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; onClear() }) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

/**
 * Collapsed to a compact "Toolbox" pill by default; expands into [InkToolsPanel].
 * Used by Annotation.
 */
@Composable
fun InkToolsPill(
    tools: InkTools,
    themeInk: Color,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean? = null,
    onExpandedChange: ((Boolean) -> Unit)? = null,
    extraModes: @Composable () -> Unit = {},
) {
    var internalExpanded by rememberSaveable { mutableStateOf(false) }
    val isExpanded = expanded ?: internalExpanded
    val setExpanded: (Boolean) -> Unit = onExpandedChange ?: { internalExpanded = it }

    AnimatedContent(
        targetState = isExpanded,
        transitionSpec = {
            (fadeIn(OrbitMotion.enter(durationMillis = 200)) + scaleIn(OrbitMotion.enter(), initialScale = 0.94f, transformOrigin = TransformOrigin(1f, 0f))) togetherWith
                (fadeOut(OrbitMotion.exit(durationMillis = 120)) + scaleOut(OrbitMotion.exit(), targetScale = 0.96f, transformOrigin = TransformOrigin(1f, 0f)))
        },
        contentAlignment = Alignment.TopEnd,
        label = "inkPill",
        modifier = modifier,
    ) { open ->
        if (!open) {
            InkToolboxButton(
                tools = tools,
                themeInk = themeInk,
                expanded = false,
                onClick = { setExpanded(true) },
            )
        } else {
            InkToolsPanel(
                tools = tools,
                themeInk = themeInk,
                onClose = { setExpanded(false) },
                onClear = onClear,
                showUndoRedo = true,
                canUndo = canUndo,
                canRedo = canRedo,
                onUndo = onUndo,
                onRedo = onRedo,
                extraModes = extraModes,
            )
        }
    }
}

// ── Brushes ──────────────────────────────────────────────────────────────────

@Composable
private fun BrushesTab(
    tools: InkTools,
    color: Color,
    extraModes: @Composable () -> Unit,
    canvasTools: Boolean,
) {
    val tiles: List<InkKind?> = InkKindOrder + null // null = eraser
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.selectableGroup()) {
        tiles.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { kind ->
                    val selected = if (kind == null) tools.eraser else tools.freehand && tools.kind == kind
                    BrushTile(
                        label = kind?.label ?: "Eraser",
                        selected = selected,
                        onClick = { if (kind == null) tools.selectEraser() else tools.selectKind(kind) },
                        modifier = Modifier.weight(1f),
                    ) {
                        if (kind == null) {
                            EraserGlyph(Modifier.size(34.dp, 26.dp))
                        } else {
                            BrushPreview(kind, color, tools.opacity, Modifier.fillMaxWidth().height(28.dp))
                        }
                    }
                }
            }
        }
        if (canvasTools) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BrushTile(
                    label = "Fill",
                    selected = tools.fill,
                    onClick = tools::selectFill,
                    modifier = Modifier.weight(1f),
                ) {
                    BucketGlyph(color.copy(alpha = tools.opacity.coerceAtLeast(0.35f)), Modifier.size(30.dp, 26.dp))
                }
                BrushTile(
                    label = "Shapes",
                    selected = tools.shape != null,
                    onClick = { tools.selectShape() },
                    modifier = Modifier.weight(1f),
                ) {
                    ShapesGlyph(
                        paint = color.copy(alpha = tools.opacity.coerceAtLeast(0.35f)),
                        modifier = Modifier.size(34.dp, 26.dp),
                        filled = tools.shapeFilled,
                    )
                }
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.weight(1f))
            }
        }
    }
    extraModes()
    val shape = tools.shape
    if (tools.fill) {
        ToolHint("Tap inside a closed outline to fill it, or tap a filled area to recolor it. Gaps in the outline let the paint spill out.")
        LabeledSlider(
            label = "Opacity",
            valueLabel = "${(tools.opacity * 100).roundToInt()}%",
            value = tools.opacity,
            range = 0.1f..1f,
            onChange = { tools.opacity = it },
        )
    } else if (shape != null) {
        ShapePicker(selected = shape, color = color, filled = tools.shapeFilled, onPick = tools::selectShape)
        if (shape.closed) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.selectableGroup()) {
                KindChip("Outline", selected = !tools.shapeFilled, onClick = { tools.shapeFilled = false })
                KindChip("Filled", selected = tools.shapeFilled, onClick = { tools.shapeFilled = true })
            }
        }
        ToolHint(
            if (shape.closed) "Drag on the canvas to size it or tap to drop one in, then drag the box or handles to move and resize before placing."
            else "Drag from start to end, then move or adjust the endpoints before placing. Lines snap to straight and 45° angles.",
        )
        LabeledSlider(
            label = "Line size",
            valueLabel = "${tools.girth.roundToInt()}",
            value = tools.girth,
            range = InkTools.MIN_GIRTH..InkTools.MAX_GIRTH,
            onChange = { tools.girth = it },
        )
        LabeledSlider(
            label = "Opacity",
            valueLabel = "${(tools.opacity * 100).roundToInt()}%",
            value = tools.opacity,
            range = 0.1f..1f,
            onChange = { tools.opacity = it },
        )
    } else if (tools.eraser) {
        EraserPreviewStrip(
            eraserSize = tools.eraserSize,
            hardness = tools.eraserHardness,
            opacity = tools.eraserOpacity,
            inkColor = color,
        )
        LabeledSlider(
            label = "Size",
            valueLabel = "${tools.eraserSize.roundToInt()}",
            value = tools.eraserSize,
            range = InkTools.MIN_ERASER_SIZE..InkTools.MAX_ERASER_SIZE,
            onChange = { tools.eraserSize = it },
        )
        LabeledSlider(
            label = "Hardness",
            valueLabel = "${(tools.eraserHardness * 100).roundToInt()}%",
            value = tools.eraserHardness,
            range = 0f..1f,
            onChange = { tools.eraserHardness = it },
        )
        LabeledSlider(
            label = "Opacity",
            valueLabel = "${(tools.eraserOpacity * 100).roundToInt()}%",
            value = tools.eraserOpacity,
            range = InkTools.MIN_ERASER_OPACITY..1f,
            onChange = { tools.eraserOpacity = it },
        )
    } else {
        LabeledSlider(
            label = "Size",
            valueLabel = "${tools.girth.roundToInt()}",
            value = tools.girth,
            range = InkTools.MIN_GIRTH..InkTools.MAX_GIRTH,
            onChange = { tools.girth = it },
        )
        LabeledSlider(
            label = "Opacity",
            valueLabel = "${(tools.opacity * 100).roundToInt()}%",
            value = tools.opacity,
            range = 0.1f..1f,
            onChange = { tools.opacity = it },
        )
    }
}

@Composable
private fun EraserPreviewStrip(
    eraserSize: Float,
    hardness: Float,
    opacity: Float,
    inkColor: Color,
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val ringColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
    val bandPaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    val dstOutPaint = remember {
        android.graphics.Paint().apply {
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT)
        }
    }
    val maskPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            style = android.graphics.Paint.Style.FILL
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
            .semantics {
                contentDescription = "Eraser preview: size ${eraserSize.roundToInt()}, hardness ${(hardness * 100).roundToInt()}%, opacity ${(opacity * 100).roundToInt()}%"
            },
    ) {
        Canvas(Modifier.fillMaxWidth().height(38.dp)) {
            // Subtle checkerboard background so opacity & feathering show clearly.
            val cell = 6.dp.toPx()
            var y = 0f
            var row = 0
            while (y < size.height) {
                var x = if (row % 2 == 0) 0f else cell
                while (x < size.width) {
                    drawRect(gridColor, Offset(x, y), Size(cell, cell))
                    x += cell * 2f
                }
                y += cell
                row++
            }

            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val previewDiameter = (eraserSize * 0.46f).dp.toPx().coerceIn(4.dp.toPx(), size.height * 0.84f)
            val params = computeEraserRenderParams(
                size = previewDiameter,
                hardness = hardness,
                opacity = opacity,
                scale = 1f,
            )

            drawIntoCanvas { composeCanvas ->
                val native = composeCanvas.nativeCanvas
                val outerSave = native.saveLayer(0f, 0f, size.width, size.height, null)
                bandPaint.color = inkColor.toArgb()
                bandPaint.style = android.graphics.Paint.Style.STROKE
                bandPaint.strokeCap = android.graphics.Paint.Cap.ROUND
                bandPaint.strokeWidth = 14.dp.toPx()
                native.drawLine(18.dp.toPx(), cy, size.width - 18.dp.toPx(), cy, bandPaint)

                dstOutPaint.alpha = params.alphaInt
                val eraseSave = native.saveLayer(0f, 0f, size.width, size.height, dstOutPaint)
                maskPaint.maskFilter = if (params.blurRadius > 0f) {
                    android.graphics.BlurMaskFilter(params.blurRadius, android.graphics.BlurMaskFilter.Blur.NORMAL)
                } else {
                    null
                }
                native.drawCircle(cx, cy, params.coreWidth * 0.5f, maskPaint)
                maskPaint.maskFilter = null
                native.restoreToCount(eraseSave)
                native.restoreToCount(outerSave)
            }

            drawCircle(
                color = ringColor,
                radius = previewDiameter * 0.5f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx()),
            )
        }
    }
}

@Composable
private fun BrushTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent)
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape,
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.height(30.dp)) { preview() }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun ToolHint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Grid of premade shapes, each drawn from the same geometry the canvas uses. */
@Composable
private fun ShapePicker(selected: InkShape, color: Color, filled: Boolean, onPick: (InkShape) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.selectableGroup()) {
        InkShape.entries.chunked(5).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { shape ->
                    val isSelected = shape == selected
                    val shapeTint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent)
                            .border(if (isSelected) 2.dp else 1.dp, shapeTint, RoundedCornerShape(10.dp))
                            .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onPick(shape) })
                            .semantics { contentDescription = shape.label },
                    ) {
                        ShapeIcon(shape = shape, color = color, filled = filled, modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
    }
}

/** [shape] outlined (and filled when [filled] & closed) in [color], fitted to the canvas. */
@Composable
internal fun ShapeIcon(
    shape: InkShape,
    color: Color,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    strokeWidth: Dp = 1.8.dp,
) {
    Canvas(modifier) {
        val inset = strokeWidth.toPx()
        val pts = if (shape.closed) {
            ShapeGeometry.outline(shape, inset, inset, size.width - inset, size.height - inset)
        } else {
            ShapeGeometry.outline(
                shape, inset, size.height - inset, size.width - inset, inset,
                headLength = size.minDimension * 0.4f,
            )
        }
        val path = Path().apply {
            moveTo(pts[0], pts[1])
            for (i in 1 until pts.size / 2) lineTo(pts[i * 2], pts[i * 2 + 1])
            if (shape.closed) close()
        }
        if (filled && shape.closed) {
            drawPath(path, color)
        }
        drawPath(path, color, style = Stroke(width = inset, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** A tipped paint bucket pouring a drop of [paint]. */
@Composable
private fun BucketGlyph(paint: Color, modifier: Modifier = Modifier) {
    val body = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier) {
        val s = size.minDimension
        val line = 1.6.dp.toPx()
        rotate(-28f, pivot = Offset(size.width * 0.42f, size.height * 0.5f)) {
            val left = size.width * 0.42f - s * 0.3f
            val top = size.height * 0.5f - s * 0.28f
            val bucket = Path().apply {
                moveTo(left, top)
                lineTo(left + s * 0.6f, top)
                lineTo(left + s * 0.52f, top + s * 0.58f)
                lineTo(left + s * 0.08f, top + s * 0.58f)
                close()
            }
            drawPath(bucket, paint.copy(alpha = paint.alpha * 0.35f))
            drawPath(bucket, body, style = Stroke(width = line, join = StrokeJoin.Round))
            drawArc(
                body, 180f, 180f, useCenter = false,
                topLeft = Offset(left + s * 0.1f, top - s * 0.22f), size = Size(s * 0.4f, s * 0.44f),
                style = Stroke(width = line, cap = StrokeCap.Round),
            )
        }
        // The drop.
        val dx = size.width * 0.84f
        val dy = size.height * 0.66f
        val r = s * 0.12f
        val drop = Path().apply {
            moveTo(dx, dy - r * 2.1f)
            quadraticTo(dx + r * 1.25f, dy - r * 0.2f, dx, dy + r)
            quadraticTo(dx - r * 1.25f, dy - r * 0.2f, dx, dy - r * 2.1f)
            close()
        }
        drawPath(drop, paint)
    }
}

/** An overlapping square and circle: the Shapes tool. */
@Composable
private fun ShapesGlyph(paint: Color, modifier: Modifier = Modifier, filled: Boolean = false) {
    val body = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier) {
        val s = size.minDimension
        val line = 1.6.dp.toPx()
        val sq = s * 0.6f
        val sqLeft = size.width * 0.5f - s * 0.52f
        val sqTop = size.height * 0.5f - s * 0.38f
        if (filled) {
            drawRoundRect(body.copy(alpha = 0.28f), Offset(sqLeft, sqTop), Size(sq, sq), CornerRadius(2.dp.toPx()))
        }
        drawRoundRect(body, Offset(sqLeft, sqTop), Size(sq, sq), CornerRadius(2.dp.toPx()), style = Stroke(width = line))
        val r = s * 0.3f
        val c = Offset(size.width * 0.5f + s * 0.18f, size.height * 0.5f + s * 0.12f)
        drawCircle(if (filled) paint else paint.copy(alpha = paint.alpha * 0.35f), r, c)
        drawCircle(paint, r, c, style = Stroke(width = line))
    }
}

@Composable
private fun EraserGlyph(modifier: Modifier = Modifier) {
    val body = MaterialTheme.colorScheme.onSurfaceVariant
    val tip = MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
    Canvas(modifier) {
        val w = size.width * 0.75f
        val h = size.height * 0.42f
        rotate(-30f) {
            val left = (size.width - w) / 2f
            val top = (size.height - h) / 2f
            drawRoundRect(tip, Offset(left, top), Size(w * 0.38f, h), CornerRadius(4.dp.toPx()))
            drawRoundRect(body, Offset(left + w * 0.34f, top), Size(w * 0.66f, h), CornerRadius(4.dp.toPx()), style = Stroke(1.5.dp.toPx()))
        }
    }
}

// ── Color ────────────────────────────────────────────────────────────────────

@Composable
private fun ColorTab(tools: InkTools, themeInk: Color) {
    val picked = tools.color
    Row(verticalAlignment = Alignment.CenterVertically) {
        ColorWheel(
            hue = tools.hue,
            saturation = if (tools.adaptive) 0f else tools.saturation,
            brightness = if (tools.adaptive) 1f else tools.brightness,
            onChange = tools::setHueSaturation,
            modifier = Modifier.size(150.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(tools.displayColor(themeInk))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp)),
            )
            Text(
                if (picked == null) "Ink" else "#%06X".format(picked.toArgb() and 0xFFFFFF),
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                if (picked == null) "Follows the theme" else "Picked color",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    Column {
        Text("Brightness", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        GradientSlider(
            value = if (tools.adaptive) 1f else tools.brightness,
            colors = listOf(Color.Black, Color.hsv(tools.hue, if (tools.adaptive) 0f else tools.saturation, 1f)),
            thumbColor = tools.displayColor(themeInk),
            label = "Brightness",
            onChange = tools::updateBrightness,
        )
    }

    SwatchRow("Presets", InkPalette.swatches.map { it.name to it.color }, picked, tools::setColor)
    if (InkRecents.colors.isNotEmpty()) {
        SwatchRow("Recent", InkRecents.colors.map { "Recent color" to it }, picked, tools::setColor)
    }
}

@Composable
private fun SwatchRow(title: String, swatches: List<Pair<String, Color?>>, picked: Color?, onPick: (Color?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // Wraps so the full palette (Ink + nine colours) fits narrow phones.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.selectableGroup(),
        ) {
            swatches.forEach { (name, color) ->
                val selected = if (color == null) picked == null else picked != null && sameColor(picked, color)
                ColorDot(name = name, color = color, selected = selected, onClick = { onPick(color) })
            }
        }
    }
}

/** Equal within rounding (HSV round-trips can be off by one per channel). */
private fun sameColor(a: Color, b: Color): Boolean =
    abs(a.red - b.red) < 0.01f && abs(a.green - b.green) < 0.01f && abs(a.blue - b.blue) < 0.01f

@Composable
private fun ColorDot(name: String, color: Color?, selected: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = CircleShape,
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = name
                if (color == null) stateDescription = "Adapts to the theme"
            },
    ) {
        Canvas(Modifier.size(20.dp)) {
            if (color == null) {
                // "Ink": half star-white, half slate, so it reads as theme-adaptive.
                drawArc(StarWhite, 90f, 180f, useCenter = true)
                drawArc(Slate, 270f, 180f, useCenter = true)
            } else {
                drawCircle(color)
            }
        }
    }
}

// ── Shared bits ──────────────────────────────────────────────────────────────

@Composable
internal fun TabToggle(selected: Int, labels: List<String>, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .selectableGroup(),
    ) {
        labels.forEachIndexed { index, label ->
            val isSelected = index == selected
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .selectable(selected = isSelected, role = Role.Tab) { onSelect(index) }
                    .background(if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }
}

@Composable
internal fun enabledTint(enabled: Boolean) =
    if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)

/** Brush-kind chip, also used by the Annotation editor for its own modes. */
@Composable
fun KindChip(label: String, selected: Boolean, onClick: () -> Unit) {
    // Selected = filled accent capsule, matching the Airlock's Boxes/Text switch.
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(valueLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp),
        )
    }
}
