package com.example.orbitpad.ui.sidebar

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerDefaults
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.orbitpad.ui.AppViewModel
import com.example.orbitpad.ui.components.OrbitSurfaces
import com.example.orbitpad.ui.theme.OrbitGoldGradients
import com.example.orbitpad.ui.theme.OrbitTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val DrawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp)
private val DrawerDarkBlurRadius = 18.dp
private val DrawerLightBlurRadius = 13.dp

internal fun frostedBlurRadius(isDark: Boolean): Dp =
    if (isDark) DrawerDarkBlurRadius else DrawerLightBlurRadius

internal fun frostedScrimColor(isDark: Boolean): Color =
    Color.Black.copy(alpha = if (isDark) 0.44f else 0.34f)

internal fun frostedRimColor(
    gold: OrbitGoldGradients?,
    isDark: Boolean,
): Color = when {
    (gold != null) && isDark -> gold.cardBorderColors.first().copy(alpha = 0.35f)
    gold != null -> gold.cardBorderColors.first().copy(alpha = 0.48f)
    isDark -> Color.White.copy(alpha = 0.14f)
    else -> Color.White.copy(alpha = 0.72f)
}

internal fun frostedDrawerColors(
    baseColors: List<Color>,
    isDark: Boolean,
    blurSupported: Boolean,
): List<Color> {
    val alpha = when {
        !blurSupported -> 0.94f
        isDark -> 0.80f
        else -> 0.56f
    }
    return baseColors.map { it.copy(alpha = alpha) }
}

/**
 * The OrbitPad sidebar, wrapped around a screen. Used by both the Overview (with search) and
 * every editor (with [noteControls] for the open note).
 */
@Composable
fun OrbitDrawer(
    appViewModel: AppViewModel,
    drawerState: DrawerState,
    modifier: Modifier = Modifier,
    gesturesEnabled: Boolean = true,
    searchQuery: String? = null,
    onSearchChange: (String) -> Unit = {},
    onNavigateHome: (() -> Unit)? = null,
    onStartTour: (() -> Unit)? = null,
    noteControls: (@Composable (sidebarVisible: Boolean) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val state by appViewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val isDark = OrbitSurfaces.isDark()
    val gold = OrbitTheme.goldGradients
    val drawerColors = gold?.drawerColors ?: OrbitTheme.colors.drawerColors
    val blurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val frostedColors = remember(drawerColors, isDark, blurSupported) {
        frostedDrawerColors(drawerColors, isDark = isDark, blurSupported = blurSupported)
    }
    val rimColor = frostedRimColor(gold = gold, isDark = isDark)
    val blurRadiusPx = with(LocalDensity.current) { frostedBlurRadius(isDark).toPx() }
    val backdropLayer = rememberGraphicsLayer()
    var contentSizePx by remember { mutableStateOf(IntSize.Zero) }
    var drawerWidthPx by remember { mutableIntStateOf(0) }
    val drawerVisible by remember(drawerState) {
        derivedStateOf {
            val offset = drawerState.currentOffset
            drawerState.isOpen ||
                drawerState.targetValue == DrawerValue.Open ||
                drawerState.isAnimationRunning ||
                (!offset.isNaN() && drawerWidthPx > 0 && offset > -drawerWidthPx + 0.5f)
        }
    }

    // 0 = fully closed, 1 = fully open. Only read while drawing, so dragging never recomposes rows.
    val openFraction: () -> Float = remember(drawerState) {
        {
            val offset = drawerState.currentOffset
            if (offset.isNaN() || drawerWidthPx == 0) {
                if (drawerState.isOpen) 1f else 0f
            } else {
                (1f + offset / drawerWidthPx).coerceIn(0f, 1f)
            }
        }
    }
    val backdropBlur = remember(blurRadiusPx) {
        BlurEffect(radiusX = blurRadiusPx, radiusY = blurRadiusPx, edgeTreatment = TileMode.Clamp)
    }

    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }

    ModalNavigationDrawer(
        drawerState = drawerState,
        modifier = modifier,
        gesturesEnabled = gesturesEnabled || drawerState.isOpen,
        scrimColor = frostedScrimColor(isDark),
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = Color.Transparent,
                drawerContentColor = MaterialTheme.colorScheme.onSurface,
                drawerTonalElevation = 0.dp,
                drawerShape = DrawerShape,
                windowInsets = WindowInsets(0),
                modifier = Modifier
                    .widthIn(max = 340.dp)
                    .onSizeChanged { drawerWidthPx = it.width },
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(DrawerShape),
                ) {
                    // Stays composed while closed (it just draws nothing), so opening doesn't spend its
                    // first frame building and measuring the frosted backdrop.
                    if (blurSupported && contentSizePx.width > 0 && contentSizePx.height > 0) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .layout { measurable, constraints ->
                                    val placeable = measurable.measure(
                                        Constraints.fixed(contentSizePx.width, contentSizePx.height),
                                    )
                                    layout(constraints.maxWidth, constraints.maxHeight) {
                                        placeable.place(0, 0)
                                    }
                                }
                                .graphicsLayer {
                                    val offset = drawerState.currentOffset
                                    val offsetX = when {
                                        !offset.isNaN() -> offset.roundToInt().toFloat()
                                        drawerState.isOpen -> 0f
                                        else -> -drawerWidthPx.toFloat()
                                    }
                                    translationX = -offsetX
                                    renderEffect = if (drawerVisible) backdropBlur else null
                                }
                                .drawBehind {
                                    if (drawerVisible) drawLayer(backdropLayer)
                                },
                        )
                    }
                    Box(
                        Modifier
                            .matchParentSize()
                            .background(Brush.verticalGradient(frostedColors))
                            .border(
                                width = 1.dp,
                                brush = Brush.horizontalGradient(
                                    0f to Color.Transparent,
                                    0.9f to Color.Transparent,
                                    1f to rimColor,
                                ),
                                shape = DrawerShape,
                            ),
                    )
                    CompositionLocalProvider(LocalSidebarOpenFraction provides openFraction) {
                    SidebarContent(
                        state = state,
                        isOpen = drawerState.targetValue == DrawerValue.Open,
                        isVisible = drawerVisible,
                        searchQuery = searchQuery,
                        onSearchChange = onSearchChange,
                        onHome = {
                            scope.launch { drawerState.close() }
                            onNavigateHome?.invoke()
                        },
                        onSwitchProfile = appViewModel::switchProfile,
                        onCreateProfile = appViewModel::createProfile,
                        onRenameProfile = appViewModel::renameProfile,
                        onChangeAvatar = appViewModel::changeAvatar,
                        onSelectHomePreset = appViewModel::setHomeWallpaperPreset,
                        onChangeHomeWallpaper = appViewModel::setHomeWallpaper,
                        onDefaultTitleStyleChange = appViewModel::setDefaultTitleStyle,
                        onExportBackup = appViewModel::exportBackup,
                        onRestoreBackup = appViewModel::restoreBackup,
                        onMessage = { msg ->
                            scope.launch { drawerState.close() }
                            appViewModel.showMessage(msg)
                        },
                        onDarkThemeChange = appViewModel::setDarkTheme,
                        onAstronautThemeChange = appViewModel::setAstronautThemeEnabled,
                        onDebugAstronautChange = appViewModel::setDebugGoldUnlocked,
                        onUnlockGold = {
                            // Close the drawer so the gold Home and the "unlocked" message are the reveal.
                            scope.launch { drawerState.close() }
                            appViewModel.unlockGold()
                        },
                        onDebugAllowLockedScreenshotsChange = appViewModel::setDebugAllowLockedScreenshots,
                        onStartTour = onStartTour,
                        noteControls = noteControls,
                        modifier = Modifier.windowInsetsPadding(DrawerDefaults.windowInsets),
                    )
                    }
                }
            }
        },
        content = {
            Box(
                Modifier
                    .fillMaxSize()
                    .onSizeChanged { contentSizePx = it }
                    .drawWithContent {
                        if (blurSupported && drawerVisible) {
                            backdropLayer.record {
                                this@drawWithContent.drawContent()
                            }
                            drawLayer(backdropLayer)
                        } else {
                            drawContent()
                        }
                    },
            ) {
                content()
            }
        },
    )
}
