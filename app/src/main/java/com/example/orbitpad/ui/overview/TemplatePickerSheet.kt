package com.example.orbitpad.ui.overview

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.example.orbitpad.domain.model.NoteTemplate
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitSurfaces
import com.example.orbitpad.ui.components.staggeredEntrance
import com.example.orbitpad.ui.editor.AvailableEditors
import com.example.orbitpad.ui.sidebar.frostedBlurRadius
import com.example.orbitpad.ui.sidebar.frostedDrawerColors
import com.example.orbitpad.ui.sidebar.frostedRimColor
import com.example.orbitpad.ui.sidebar.frostedScrimColor
import com.example.orbitpad.ui.sidebar.sidebarButtonSurface
import com.example.orbitpad.ui.theme.OrbitTheme
import com.example.orbitpad.ui.theme.ProGold
import com.example.orbitpad.ui.theme.SoftCoral
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.sin

private data class TemplateInfo(val template: NoteTemplate, val glyph: OrbitGlyph, val description: String)

private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

private val TemplateCatalog = listOf(
    TemplateInfo(NoteTemplate.STANDARD, OrbitGlyph.Doc, "Rich text, images and links"),
    TemplateInfo(NoteTemplate.CHECKLIST, OrbitGlyph.ListCheck, "Any list: sections, quick check-off & reusable templates"),
    TemplateInfo(NoteTemplate.DRAWING, OrbitGlyph.Brush, "Sketch with finger or stylus"),
    TemplateInfo(NoteTemplate.AIRLOCK, OrbitGlyph.Shield, "Passwords behind your PIN or fingerprint"),
    TemplateInfo(NoteTemplate.FLIGHT_LOG, OrbitGlyph.Clock, "Plan your day in time blocks"),
    TemplateInfo(NoteTemplate.ANNOTATION, OrbitGlyph.PagePen, "Mark up PDFs and photos"),
    TemplateInfo(NoteTemplate.CODE, OrbitGlyph.Code, "Syntax-highlighted code"),
    TemplateInfo(NoteTemplate.FLASH_CARDS, OrbitGlyph.FlashCards, "Make a styled deck, then study it full screen"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplatePickerSheet(
    visible: Boolean,
    backdropLayer: GraphicsLayer?,
    backdropSizePx: IntSize,
    onActiveChanged: (Boolean) -> Unit,
    onPick: (NoteTemplate) -> Unit,
    onDismiss: () -> Unit,
) {
    var mounted by remember { mutableStateOf(visible) }
    val slideFraction = remember { Animatable(1f) }
    val dragOffsetPx = remember { Animatable(0f) }
    var sheetSizePx by remember { mutableStateOf(IntSize.Zero) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(visible) {
        if (visible) {
            mounted = true
            onActiveChanged(true)
            dragOffsetPx.snapTo(0f)
        } else if (mounted) {
            slideFraction.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 220, easing = FastOutLinearInEasing),
            )
            mounted = false
            onActiveChanged(false)
        }
    }

    LaunchedEffect(visible, sheetSizePx.height > 0) {
        if (visible && sheetSizePx.height > 0) {
            slideFraction.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
            )
        }
    }

    if (!mounted && !visible) return

    BackHandler(enabled = visible, onBack = onDismiss)

    val isDark = OrbitSurfaces.isDark()
    val gold = OrbitTheme.goldGradients
    val drawerColors = gold?.drawerColors ?: OrbitTheme.colors.drawerColors
    val blurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val frostedColors = remember(drawerColors, isDark, blurSupported) {
        frostedDrawerColors(drawerColors, isDark = isDark, blurSupported = blurSupported)
    }
    val rimColor = frostedRimColor(gold = gold, isDark = isDark)
    val scrimColor = frostedScrimColor(isDark)
    val blurRadiusPx = with(LocalDensity.current) { frostedBlurRadius(isDark).toPx() }

    val pairedCount = TemplateCatalog.size - (TemplateCatalog.size % 2)
    val pairedRows = remember { TemplateCatalog.take(pairedCount).chunked(2) }
    val centeredTrailing = remember { if (TemplateCatalog.size % 2 == 1) TemplateCatalog.last() else null }

    fun handleRelease(velocityY: Float) {
        val height = sheetSizePx.height.toFloat().coerceAtLeast(1f)
        val shouldDismiss = dragOffsetPx.value > height * 0.25f || velocityY > 600f
        scope.launch {
            if (shouldDismiss) {
                slideFraction.snapTo((dragOffsetPx.value / height).coerceIn(0f, 1f))
                dragOffsetPx.snapTo(0f)
                onDismiss()
            } else {
                dragOffsetPx.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                )
            }
        }
    }

    val sheetNestedScroll = remember(sheetSizePx.height) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                if (delta < 0f && dragOffsetPx.value > 0f && source == NestedScrollSource.UserInput) {
                    val consumed = delta.coerceAtLeast(-dragOffsetPx.value)
                    scope.launch { dragOffsetPx.snapTo((dragOffsetPx.value + consumed).coerceAtLeast(0f)) }
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                if (delta > 0f && source == NestedScrollSource.UserInput) {
                    scope.launch { dragOffsetPx.snapTo((dragOffsetPx.value + delta).coerceAtLeast(0f)) }
                    return Offset(0f, delta)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragOffsetPx.value > 0f) {
                    handleRelease(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    val currentTranslationY = if (sheetSizePx.height > 0) {
        ((slideFraction.value * sheetSizePx.height) + dragOffsetPx.value).roundToInt().toFloat()
    } else {
        10_000f
    }
    val openFraction = if (sheetSizePx.height > 0) {
        (1f - currentTranslationY / sheetSizePx.height).coerceIn(0f, 1f)
    } else {
        0f
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(scrimColor.copy(alpha = scrimColor.alpha * openFraction))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "Close template picker",
                    onClick = onDismiss,
                ),
        )

        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .statusBarsPadding()
                .padding(top = 24.dp)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .onSizeChanged { sheetSizePx = it }
                .graphicsLayer { translationY = currentTranslationY }
                .clip(SheetShape)
                // Consume taps on empty sheet space so they don't dismiss via the scrim behind.
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .nestedScroll(sheetNestedScroll),
        ) {
            if (
                blurSupported &&
                backdropLayer != null &&
                backdropSizePx.width > 0 &&
                backdropSizePx.height > 0 &&
                sheetSizePx.width > 0 &&
                sheetSizePx.height > 0
            ) {
                Box(
                    Modifier
                        .matchParentSize()
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(
                                Constraints.fixed(backdropSizePx.width, backdropSizePx.height),
                            )
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                placeable.place(0, 0)
                            }
                        }
                        .graphicsLayer {
                            val sheetLeftX = (backdropSizePx.width - sheetSizePx.width) / 2f
                            val sheetTopY = (backdropSizePx.height - sheetSizePx.height) + currentTranslationY
                            translationX = -sheetLeftX
                            translationY = -sheetTopY
                            renderEffect = BlurEffect(
                                radiusX = blurRadiusPx,
                                radiusY = blurRadiusPx,
                                edgeTreatment = TileMode.Clamp,
                            )
                        }
                        .drawBehind {
                            drawLayer(backdropLayer)
                        },
                )
            }
            Box(
                Modifier
                    .matchParentSize()
                    .background(Brush.verticalGradient(frostedColors))
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            0f to rimColor,
                            0.14f to Color.Transparent,
                            1f to Color.Transparent,
                        ),
                        shape = SheetShape,
                    ),
            )
            Column(Modifier.fillMaxWidth()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .draggable(
                            orientation = Orientation.Vertical,
                            state = rememberDraggableState { delta ->
                                scope.launch {
                                    dragOffsetPx.snapTo((dragOffsetPx.value + delta).coerceAtLeast(0f))
                                }
                            },
                            onDragStopped = { velocity -> handleRelease(velocity) },
                        ),
                ) {
                    BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outline)
                }
                Box(Modifier.fillMaxWidth()) {
                    BoxWithConstraints(
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 24.dp)
                            .navigationBarsPadding(),
                    ) {
                        val tileWidth = (maxWidth - 12.dp) / 2
                        Column(Modifier.fillMaxWidth()) {
                            Text("Launch a new note", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(16.dp))
                            pairedRows.forEachIndexed { rowIndex, pair ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Max),
                                ) {
                                    pair.forEachIndexed { colIndex, info ->
                                        val index = rowIndex * 2 + colIndex
                                        TemplateTile(
                                            info = info,
                                            index = index,
                                            available = info.template in AvailableEditors,
                                            onPick = onPick,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight(),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                            }
                            if (centeredTrailing != null) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    TemplateTile(
                                        info = centeredTrailing,
                                        index = TemplateCatalog.lastIndex,
                                        available = centeredTrailing.template in AvailableEditors,
                                        onPick = onPick,
                                        modifier = Modifier.width(tileWidth),
                                    )
                                }
                            }
                        }
                    }
                    RocketLaunchOverlay(modifier = Modifier.matchParentSize())
                }
            }
        }
    }
}

/**
 * Minimalist geometric rocket that ignites and blasts upward along the right edge of the sheet
 * when the template launcher opens, leaving a subtle fading exhaust trail.
 */
@Composable
private fun RocketLaunchOverlay(modifier: Modifier = Modifier) {
    val progress = remember { Animatable(0f) }
    val primary = MaterialTheme.colorScheme.primary
    val trailColor = MaterialTheme.colorScheme.onSurfaceVariant

    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 1050,
                easing = CubicBezierEasing(0.32f, 0.0f, 0.20f, 1.0f),
            ),
        )
    }

    val p = progress.value
    if (p >= 0.995f) return

    Canvas(modifier) {
        val laneX = size.width - 11.dp.toPx()
        val startY = size.height * 0.90f
        val endY = 8.dp.toPx()

        // Brief pre-launch ignition rumble before liftoff, then rapid ascent.
        val ignitionPhase = (p / 0.16f).coerceIn(0f, 1f)
        val climb = ((p - 0.14f) / 0.86f).coerceIn(0f, 1f)
        val easedClimb = climb * climb * (0.45f + 0.55f * climb)

        val rumbleX = if (p < 0.25f) sin(p * 110f) * 1.4.dp.toPx() * (1f - climb) else 0f
        val rocketX = laneX + rumbleX
        val rocketY = startY + (endY - startY) * easedClimb
        val fadeOut = if (p > 0.80f) ((1f - p) / 0.20f).coerceIn(0f, 1f) else 1f
        val fadeIn = (p / 0.10f).coerceIn(0f, 1f)
        val alpha = fadeIn * fadeOut

        // Fading dotted orbital exhaust trail behind the rocket.
        val dotCount = 12
        for (i in 1..dotCount) {
            val dotProgress = (easedClimb - i * 0.045f).coerceIn(0f, 1f)
            if (easedClimb > i * 0.045f) {
                val dotY = startY + (endY - startY) * dotProgress + 16.dp.toPx()
                val trailFade = ((1f - i / dotCount.toFloat()) * alpha * 0.55f).coerceIn(0f, 1f)
                drawCircle(
                    color = trailColor.copy(alpha = trailFade),
                    radius = (2.1f - i * 0.11f).coerceAtLeast(0.7f).dp.toPx(),
                    center = Offset(laneX + sin(i * 1.7f) * 1.2.dp.toPx(), dotY),
                )
            }
        }

        // Thruster flame below the rocket nozzle.
        val flameLen = (10.dp.toPx() + 6.dp.toPx() * ignitionPhase + 3.dp.toPx() * sin(p * 70f)) * alpha
        val flameWidth = 3.2.dp.toPx()
        val nozzleY = rocketY + 9.dp.toPx()
        val flamePath = Path().apply {
            moveTo(rocketX - flameWidth, nozzleY)
            lineTo(rocketX, nozzleY + flameLen)
            lineTo(rocketX + flameWidth, nozzleY)
            close()
        }
        drawPath(flamePath, SoftCoral.copy(alpha = 0.85f * alpha))
        drawCircle(
            color = ProGold.copy(alpha = 0.9f * alpha),
            radius = 2.0.dp.toPx(),
            center = Offset(rocketX, nozzleY + flameLen * 0.28f),
        )

        // Geometric thin-line rocket fuselage + fins.
        val bodyH = 18.dp.toPx()
        val bodyW = 6.5.dp.toPx()
        val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val rocketPath = Path().apply {
            moveTo(rocketX, rocketY - bodyH * 0.55f)
            quadraticTo(rocketX + bodyW * 0.72f, rocketY - bodyH * 0.05f, rocketX + bodyW * 0.45f, nozzleY)
            lineTo(rocketX - bodyW * 0.45f, nozzleY)
            quadraticTo(rocketX - bodyW * 0.72f, rocketY - bodyH * 0.05f, rocketX, rocketY - bodyH * 0.55f)
            close()
        }
        drawPath(rocketPath, primary.copy(alpha = 0.22f * alpha))
        drawPath(rocketPath, primary.copy(alpha = alpha), style = stroke)

        // Left and right swept fins.
        val leftFin = Path().apply {
            moveTo(rocketX - bodyW * 0.42f, rocketY + 3.dp.toPx())
            lineTo(rocketX - bodyW * 0.95f, nozzleY + 1.5.dp.toPx())
            lineTo(rocketX - bodyW * 0.35f, nozzleY)
        }
        val rightFin = Path().apply {
            moveTo(rocketX + bodyW * 0.42f, rocketY + 3.dp.toPx())
            lineTo(rocketX + bodyW * 0.95f, nozzleY + 1.5.dp.toPx())
            lineTo(rocketX + bodyW * 0.35f, nozzleY)
        }
        drawPath(leftFin, primary.copy(alpha = alpha), style = stroke)
        drawPath(rightFin, primary.copy(alpha = alpha), style = stroke)

        // Porthole dot.
        drawCircle(
            color = primary.copy(alpha = alpha),
            radius = 1.4.dp.toPx(),
            center = Offset(rocketX, rocketY - 1.5.dp.toPx()),
        )
    }
}

private val TileShape = RoundedCornerShape(18.dp)

@Composable
private fun TemplateTile(
    info: TemplateInfo,
    index: Int,
    available: Boolean,
    onPick: (NoteTemplate) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .staggeredEntrance(visible = true, index = index)
            .alpha(if (available) 1f else 0.5f)
            .sidebarButtonSurface(cornerRadius = 18f, interactive = available)
            .clip(TileShape)
            .clickable(
                enabled = available,
                role = Role.Button,
                onClick = { onPick(info.template) },
            )
            .semantics { if (!available) stateDescription = "Coming soon" }
            .padding(16.dp),
    ) {
        Column {
            OrbitIcon(
                info.glyph,
                contentDescription = null,
                size = 26.dp,
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(12.dp))
            Text(info.template.displayName, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                info.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                minLines = 2,
                maxLines = 3,
            )
            if (!available) {
                Spacer(Modifier.height(8.dp))
                Text("COMING SOON", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
