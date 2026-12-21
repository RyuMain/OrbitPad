package com.example.orbitpad.ui.tour

import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitIconTile
import com.example.orbitpad.ui.components.OrbitMotion
import com.example.orbitpad.ui.components.OrbitSurfaces
import com.example.orbitpad.ui.sidebar.frostedBlurRadius
import com.example.orbitpad.ui.sidebar.frostedRimColor
import com.example.orbitpad.ui.theme.OrbitTheme
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Window-coordinate bounds registry for guided tour spotlight targets. */
@Stable
class TourTargetRegistry {
    private val _targets = mutableStateMapOf<TourTargetId, Rect>()
    val targets: Map<TourTargetId, Rect> get() = _targets

    fun update(id: TourTargetId, rect: Rect) {
        if (_targets[id] != rect) {
            _targets[id] = rect
        }
    }

    fun remove(id: TourTargetId) {
        _targets.remove(id)
    }

    fun rectFor(id: TourTargetId): Rect? = _targets[id]
}

val LocalTourTargets = staticCompositionLocalOf<TourTargetRegistry?> { null }
val LocalActiveTourStop = staticCompositionLocalOf<TourStop?> { null }

private val TourCardShape = RoundedCornerShape(20.dp)

/** Registers this composable's bounds in window coordinates for the guided tour spotlight. */
fun Modifier.tourTarget(
    id: TourTargetId,
    enabled: Boolean = true,
): Modifier = composed {
    val registry = LocalTourTargets.current
    if (registry == null || !enabled) {
        this
    } else {
        DisposableEffect(registry, id) {
            onDispose { registry.remove(id) }
        }
        this.onGloballyPositioned { coords ->
            if (coords.isAttached) {
                val pos = coords.positionInWindow()
                val size = coords.size
                if (size.width > 0 && size.height > 0) {
                    registry.update(
                        id,
                        Rect(
                            left = pos.x,
                            top = pos.y,
                            right = pos.x + size.width,
                            bottom = pos.y + size.height,
                        ),
                    )
                } else {
                    registry.remove(id)
                }
            } else {
                registry.remove(id)
            }
        }
    }
}

/** First-launch invite card shown at the top of the Home overview until accepted or skipped. */
@Composable
fun TourInviteCard(
    onStartTour: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = OrbitSurfaces.panelColor(),
        border = OrbitSurfaces.panelBorder(),
        shadowElevation = OrbitSurfaces.panelShadow(),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OrbitIconTile(size = 38.dp, tint = primary) {
                    OrbitIcon(OrbitGlyph.Satellite, contentDescription = null, size = 19.dp, tint = primary)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Welcome aboard. Take a 1-minute tour?",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "A quick walkthrough with a sample note you can keep or delete.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                TextButton(
                    onClick = onSkip,
                    shape = OrbitSurfaces.ButtonShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Skip")
                }
                Button(
                    onClick = onStartTour,
                    shape = OrbitSurfaces.ButtonShape,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Start tour")
                }
            }
        }
    }
}

/**
 * Full-screen coach-mark overlay with a Canvas spotlight cutout and a compact frosted-glass
 * caption card. Respects system animation scale and TalkBack announcements.
 */
@Composable
fun GuidedTourOverlay(
    phase: GuidedTourPhase,
    currentScreen: TourScreen,
    registry: TourTargetRegistry,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    onComplete: (keepSampleNote: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    backdropLayer: GraphicsLayer? = null,
    backdropSizePx: IntSize = IntSize.Zero,
    onActiveChanged: (Boolean) -> Unit = {},
) {
    val active = phase as? GuidedTourPhase.Active
    val visible = active != null && active.stop.screen == currentScreen

    BackHandler(enabled = active != null) {
        onBack()
    }

    val context = LocalContext.current
    val animationsEnabled = remember(active?.stop) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(if (animationsEnabled) OrbitMotion.enter(durationMillis = 200) else snap()),
        exit = fadeOut(if (animationsEnabled) OrbitMotion.exit(durationMillis = 150) else snap()),
        modifier = modifier.fillMaxSize(),
    ) {
        DisposableEffect(Unit) {
            onActiveChanged(true)
            onDispose { onActiveChanged(false) }
        }

        val stop = active?.stop ?: return@AnimatedVisibility
        val density = LocalDensity.current
        var overlayOriginInWindow by remember { mutableStateOf(Offset.Zero) }
        var overlaySize by remember { mutableStateOf(IntSize.Zero) }
        var cardSize by remember { mutableStateOf(IntSize.Zero) }

        val spotlightPadPx = with(density) { 8.dp.toPx() }
        val spotlightCornerPx = with(density) { 18.dp.toPx() }
        val cardGapPx = with(density) { 14.dp.toPx() }
        val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat()
        val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()

        val smallTargetPx = with(density) { SMALL_TARGET_MAX.toPx() }
        val smallPadPx = with(density) { 4.dp.toPx() }
        val edgeMarginPx = with(density) { 6.dp.toPx() }
        val rawTargets = stop.targetIds.mapNotNull { id ->
            registry.targets[id]?.let { windowRect ->
                spotlightRect(
                    target = windowRect.translate(-overlayOriginInWindow.x, -overlayOriginInWindow.y),
                    bounds = Rect(
                        left = edgeMarginPx,
                        top = statusBarTopPx + edgeMarginPx,
                        right = overlaySize.width - edgeMarginPx,
                        bottom = overlaySize.height - navBarBottomPx - edgeMarginPx,
                    ),
                    padPx = spotlightPadPx,
                    smallTargetPx = smallTargetPx,
                    smallPadPx = smallPadPx,
                )
            }
        }

        // Smoothly animate single-target spotlight transitions when animations are enabled.
        val primaryTarget = rawTargets.firstOrNull()
        val animatedPrimaryRect = remember { Animatable(Rect.Zero, Rect.VectorConverter) }
        var hasAnimatedPrimary by remember { mutableStateOf(false) }

        LaunchedEffect(primaryTarget, stop, animationsEnabled) {
            if (primaryTarget == null) {
                hasAnimatedPrimary = false
            } else if (!hasAnimatedPrimary || !animationsEnabled || rawTargets.size > 1) {
                animatedPrimaryRect.snapTo(primaryTarget)
                hasAnimatedPrimary = true
            } else {
                animatedPrimaryRect.animateTo(
                    targetValue = primaryTarget,
                    animationSpec = OrbitMotion.standard(durationMillis = 220),
                )
            }
        }

        val spotlightRects = when {
            rawTargets.isEmpty() -> emptyList()
            rawTargets.size == 1 && hasAnimatedPrimary -> listOf(animatedPrimaryRect.value)
            else -> rawTargets
        }

        val isDark = OrbitSurfaces.isDark()
        // Keep the scrim light enough that the sample notepad remains legible around the spotlight.
        val scrimColor = if (isDark) Color.Black.copy(alpha = 0.56f) else Color(0xFF0E1322).copy(alpha = 0.44f)
        val accentColor = MaterialTheme.colorScheme.primary

        Box(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    overlayOriginInWindow = coords.positionInWindow()
                    overlaySize = coords.size
                }
                // Consume background taps so underlying controls aren't accidentally triggered.
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
            ) {
                drawRect(color = scrimColor)
                spotlightRects.forEach { rect ->
                    if (rect.width > 0f && rect.height > 0f) {
                        // Small icon targets get a full circle; larger ones a rounded rectangle.
                        val isCircle = max(rect.width, rect.height) <= smallTargetPx + smallPadPx * 2f + 1f &&
                            kotlin.math.abs(rect.width - rect.height) < 1f
                        val radius = if (isCircle) rect.width / 2f else min(spotlightCornerPx, min(rect.width, rect.height) / 2f)
                        drawRoundRect(
                            color = Color.Transparent,
                            topLeft = rect.topLeft,
                            size = rect.size,
                            cornerRadius = CornerRadius(radius, radius),
                            blendMode = BlendMode.Clear,
                        )
                        drawRoundRect(
                            color = accentColor,
                            topLeft = rect.topLeft,
                            size = rect.size,
                            cornerRadius = CornerRadius(radius, radius),
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                }
            }

            if (overlaySize.width > 0 && overlaySize.height > 0) {
                val safeTop = statusBarTopPx + with(density) { 12.dp.toPx() }
                val safeBottom = overlaySize.height.toFloat() - navBarBottomPx - with(density) { 12.dp.toPx() }
                val targetTopY = computeCaptionTopPx(
                    containerHeightPx = overlaySize.height.toFloat(),
                    safeTopPx = safeTop,
                    safeBottomPx = safeBottom,
                    cardHeightPx = cardSize.height.toFloat(),
                    gapPx = cardGapPx,
                    targetRects = rawTargets,
                    centerOnScreen = stop.isEnding,
                )

                val animatedCardY = remember { Animatable(targetTopY) }
                var hasCardY by remember { mutableStateOf(false) }
                LaunchedEffect(targetTopY, animationsEnabled) {
                    if (!hasCardY || !animationsEnabled) {
                        animatedCardY.snapTo(targetTopY)
                        hasCardY = true
                    } else {
                        animatedCardY.animateTo(targetTopY, OrbitMotion.standard(durationMillis = 220))
                    }
                }

                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(0, animatedCardY.value.roundToInt()) }
                        .padding(horizontal = 24.dp),
                ) {
                    TourCaptionCard(
                        stop = stop,
                        backdropLayer = backdropLayer,
                        backdropSizePx = backdropSizePx,
                        cardLeftPx = {
                            if (overlaySize.width > 0 && cardSize.width > 0) {
                                (overlaySize.width - cardSize.width) / 2f
                            } else {
                                0f
                            }
                        },
                        cardTopPx = { animatedCardY.value.roundToInt().toFloat() },
                        onBack = onBack,
                        onNext = onNext,
                        onSkip = onSkip,
                        onComplete = onComplete,
                        modifier = Modifier
                            .widthIn(max = 304.dp)
                            // Never taller than the safe area; the card scrolls on small/landscape screens.
                            .heightIn(max = with(density) { (safeBottom - safeTop).coerceAtLeast(0f).toDp() })
                            .onSizeChanged { cardSize = it },
                    )
                }
            }
        }
    }
}

@Composable
private fun TourCaptionCard(
    stop: TourStop,
    backdropLayer: GraphicsLayer?,
    backdropSizePx: IntSize,
    cardLeftPx: () -> Float,
    cardTopPx: () -> Float,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    onComplete: (keepSampleNote: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = OrbitSurfaces.isDark()
    val gold = OrbitTheme.goldGradients
    val drawerColors = gold?.drawerColors ?: OrbitTheme.colors.drawerColors
    val blurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        backdropLayer != null &&
        backdropSizePx.width > 0 &&
        backdropSizePx.height > 0
    val glassAlpha = when {
        !blurSupported -> 0.90f
        isDark -> 0.68f
        else -> 0.58f
    }
    val frostedColors = remember(drawerColors, glassAlpha) {
        drawerColors.map { it.copy(alpha = glassAlpha) }
    }
    val rimColor = frostedRimColor(gold = gold, isDark = isDark)
    val blurRadiusPx = with(LocalDensity.current) { frostedBlurRadius(isDark).toPx() }
    val backdropBlur = remember(blurRadiusPx) {
        BlurEffect(radiusX = blurRadiusPx, radiusY = blurRadiusPx, edgeTreatment = TileMode.Clamp)
    }

    val primary = MaterialTheme.colorScheme.primary
    val stepLabel = stop.spotlightStepNumber?.let {
        "Step $it of ${TourStop.TOTAL_SPOTLIGHT_STOPS}"
    } ?: "Tour complete"

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(TourCardShape),
    ) {
        if (blurSupported) {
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
                        translationX = -cardLeftPx()
                        translationY = -cardTopPx()
                        renderEffect = backdropBlur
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
                        0.45f to rimColor.copy(alpha = rimColor.alpha * 0.45f),
                        1f to MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.36f else 0.55f),
                    ),
                    shape = TourCardShape,
                ),
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(primary.copy(alpha = 0.14f))
                        .border(0.5.dp, primary.copy(alpha = 0.28f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = stepLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = primary,
                    )
                }
                if (!stop.isEnding) {
                    TextButton(
                        onClick = onSkip,
                        shape = OrbitSurfaces.ButtonShape,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 32.dp),
                    ) {
                        Text(
                            text = "Skip tour",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = "${stop.title}. ${stop.caption}"
                },
            ) {
                Text(
                    text = stop.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stop.caption,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(2.dp))

            if (stop.isEnding) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Button(
                        onClick = { onComplete(true) },
                        shape = OrbitSurfaces.ButtonShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minWidth = 48.dp, minHeight = 38.dp),
                    ) {
                        Text("Keep the sample note", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = { onComplete(false) },
                        shape = OrbitSurfaces.ButtonShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minWidth = 48.dp, minHeight = 38.dp),
                    ) {
                        Text("Delete it", style = MaterialTheme.typography.labelLarge)
                    }
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedButton(
                        onClick = onBack,
                        enabled = !stop.isFirstSpotlight,
                        shape = OrbitSurfaces.ButtonShape,
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(
                                alpha = if (stop.isFirstSpotlight) 0.35f else 0.9f,
                            ),
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 36.dp),
                    ) {
                        Text("Back", style = MaterialTheme.typography.labelLarge)
                    }
                    Button(
                        onClick = onNext,
                        shape = OrbitSurfaces.ButtonShape,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 36.dp),
                    ) {
                        Text("Next", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

/** Targets this size or smaller (icon buttons, the round + button) get a circular spotlight. */
private val SMALL_TARGET_MAX = 60.dp

/**
 * Spotlight shape for [target] (overlay coordinates), kept inside [bounds] so it never runs under
 * the status bar or off a screen edge.
 *
 * - Small targets: a circle around the target's center, shrunk if needed to stay inside [bounds]
 *   (never smaller than the target itself).
 * - Larger targets: the target padded by [padPx], cropped to [bounds].
 */
internal fun spotlightRect(
    target: Rect,
    bounds: Rect,
    padPx: Float,
    smallTargetPx: Float,
    smallPadPx: Float,
): Rect {
    val small = target.width <= smallTargetPx && target.height <= smallTargetPx
    if (small) {
        val c = target.center
        val minRadius = max(target.width, target.height) / 2f
        val roomToEdge = minOf(c.x - bounds.left, bounds.right - c.x, c.y - bounds.top, bounds.bottom - c.y)
        val radius = (minRadius + smallPadPx).coerceAtMost(roomToEdge).coerceAtLeast(minRadius)
        return Rect(center = c, radius = radius)
    }
    return Rect(
        left = max(target.left - padPx, bounds.left),
        top = max(target.top - padPx, bounds.top),
        right = min(target.right + padPx, bounds.right),
        bottom = min(target.bottom + padPx, bounds.bottom),
    )
}

/**
 * Computes a vertical offset for the caption card inside `[safeTopPx, safeBottomPx]` that avoids
 * covering any spotlight [targetRects] when possible.
 */
internal fun computeCaptionTopPx(
    containerHeightPx: Float,
    safeTopPx: Float,
    safeBottomPx: Float,
    cardHeightPx: Float,
    gapPx: Float,
    targetRects: List<Rect>,
    centerOnScreen: Boolean = false,
): Float {
    val maxTop = max(safeTopPx, safeBottomPx - cardHeightPx)
    val centered = ((safeTopPx + safeBottomPx - cardHeightPx) / 2f).coerceIn(safeTopPx, maxTop)
    if (centerOnScreen || cardHeightPx <= 0f || targetRects.isEmpty()) {
        return centered
    }

    val blocked = targetRects
        .map { (it.top - gapPx) to (it.bottom + gapPx) }
        .sortedBy { it.first }

    val clearBands = mutableListOf<Pair<Float, Float>>()
    var cursor = safeTopPx
    for ((blockStart, blockEnd) in blocked) {
        if (blockStart > cursor) {
            clearBands += cursor to min(blockStart, safeBottomPx)
        }
        cursor = max(cursor, blockEnd)
    }
    if (cursor < safeBottomPx) {
        clearBands += cursor to safeBottomPx
    }

    val fittingBands = clearBands.filter { (start, end) -> (end - start) >= cardHeightPx }
    if (fittingBands.isNotEmpty()) {
        if (targetRects.size == 1) {
            val target = targetRects.single()
            // Single bottom target: hug just above it; single top target: hug just below it.
            val candidate = if (target.center.y > containerHeightPx * 0.5f) {
                target.top - gapPx - cardHeightPx
            } else {
                target.bottom + gapPx
            }
            val clamped = candidate.coerceIn(safeTopPx, maxTop)
            val fitsSingleBand = fittingBands.any { (s, e) -> clamped >= s - 1f && clamped + cardHeightPx <= e + 1f }
            if (fitsSingleBand) return clamped
        }
        val bestBand = fittingBands.maxBy { it.second - it.first }
        return ((bestBand.first + bestBand.second - cardHeightPx) / 2f).coerceIn(bestBand.first, bestBand.second - cardHeightPx)
    }

    // Fallback if targets leave no completely clear band: minimize vertical overlap.
    var bestY = centered
    var minOverlap = Float.MAX_VALUE
    val steps = 20
    val span = (maxTop - safeTopPx).coerceAtLeast(0f)
    for (i in 0..steps) {
        val y = safeTopPx + (span * i / steps)
        val overlap = blocked.sumOf { (bStart, bEnd) ->
            max(0f, min(y + cardHeightPx, bEnd) - max(y, bStart)).toDouble()
        }.toFloat()
        if (overlap < minOverlap) {
            minOverlap = overlap
            bestY = y
        }
    }
    return bestY
}
