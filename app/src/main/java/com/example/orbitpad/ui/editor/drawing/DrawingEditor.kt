package com.example.orbitpad.ui.editor.drawing

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.example.orbitpad.domain.content.DrawingPaperStyle
import com.example.orbitpad.ui.components.OrbitMotion
import com.example.orbitpad.ui.components.OrbitSurfaces
import com.example.orbitpad.ui.ink.CanvasToolOverlay
import com.example.orbitpad.ui.ink.InkLayer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import com.example.orbitpad.ui.ink.InkToolsPanel
import com.example.orbitpad.ui.ink.ZoomControlsPill
import com.example.orbitpad.ui.ink.canvasTransformGestures
import com.example.orbitpad.ui.ink.rememberCanvasZoomState
import com.example.orbitpad.ui.theme.Slate
import com.example.orbitpad.ui.theme.StarWhite

/** The color adaptive "Ink" takes on the drawing's paper background (or current app theme). */
@Composable
fun themeInk(paperStyle: DrawingPaperStyle = DrawingPaperStyle.THEME): Color = when (paperStyle) {
    DrawingPaperStyle.WHITE -> Slate
    DrawingPaperStyle.BLACK -> StarWhite
    DrawingPaperStyle.THEME -> if (MaterialTheme.colorScheme.background.luminance() < 0.5f) StarWhite else Slate
}

/** Full-screen zoomable canvas for finger and stylus (pressure/tilt handled by Jetpack Ink). */
@Composable
fun DrawingEditor(
    vm: DrawingEditorViewModel,
    contentPadding: PaddingValues,
    toolboxOpen: Boolean,
    onToolboxOpenChange: (Boolean) -> Unit,
    isViewerMode: Boolean = false,
) {
    val ink = themeInk(vm.paperStyle)
    val hintColor = when (vm.paperStyle) {
        DrawingPaperStyle.WHITE -> Slate.copy(alpha = 0.45f)
        DrawingPaperStyle.BLACK -> StarWhite.copy(alpha = 0.48f)
        DrawingPaperStyle.THEME -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    }
    val density = LocalDensity.current.density
    val zoomState = rememberCanvasZoomState()
    val gestureScope = rememberCoroutineScope()

    SideEffect {
        vm.syncShapeRenderEnv(themeInk = ink, density = density, zoom = zoomState.zoom)
    }
    LaunchedEffect(vm.tools.shape, vm.tools.fill, vm.tools.eraser, isViewerMode) {
        val active = vm.activeShape
        if (active != null && (isViewerMode || vm.tools.shape != active.shape)) {
            vm.commitActiveShape(themeInk = ink, density = density, zoom = zoomState.zoom)
        }
    }
    DisposableEffect(vm) {
        onDispose { vm.commitActiveShape() }
    }

    Box(
        Modifier
            .fillMaxSize()
            .padding(
                start = 5.dp,
                end = 9.dp,
                top = contentPadding.calculateTopPadding(),
                bottom = 10.dp,
            )
            .clipToBounds(),
    ) {
        // Keep canvas gesture & ink layers in a dedicated sibling Box so interacting with the
        // floating toolbox or zoom pill never triggers canvasTransformGestures / InkLayer underneath.
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { size -> zoomState.updateBounds(size, size.toSize()) }
                .canvasTransformGestures(
                    state = zoomState,
                    allowOneFingerPan = { false },
                    scope = gestureScope,
                    onInteractStart = { if (toolboxOpen) onToolboxOpenChange(false) },
                ),
        ) {
            if (vm.strokes.isEmpty() && vm.activeShape == null && !isViewerMode) {
                Text(
                    "Draw anywhere",
                    style = MaterialTheme.typography.titleMedium,
                    color = hintColor,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            val currentZoom = zoomState.zoom
            val brush = vm.tools.brush(ink, density, epsilonScale = 1f / currentZoom)
            // Eraser size is on-screen (dp): divide by zoom so zooming in erases finer detail.
            val eraserStrokeDiameter = vm.tools.eraserSize * density / currentZoom
            InkLayer(
                strokes = vm.strokes,
                brush = brush,
                nextBrush = { vm.tools.brush(ink, density, epsilonScale = 1f / zoomState.zoom) },
                eraserMode = vm.tools.eraser,
                themeInk = ink,
                onStrokesFinished = vm::onStrokesFinished,
                onEraseStart = { vm.startErase(vm.tools.eraserSize * density / zoomState.zoom) },
                onErase = vm::erase,
                onEraseEnd = vm::endErase,
                onEraseCancel = vm::cancelErase,
                liveEraser = vm.activeEraser,
                eraserCursorDiameter = eraserStrokeDiameter,
                eraserHardness = vm.tools.eraserHardness,
                scale = currentZoom,
                offset = zoomState.pan,
                multiplyHighlighter = ink == Slate,
                onInteractStart = { if (toolboxOpen) onToolboxOpenChange(false) },
                readOnly = isViewerMode,
                modifier = Modifier.fillMaxSize(),
            )
            // Bucket and shapes sit above the pen so their touches never start a stroke.
            if (!isViewerMode && (vm.tools.fill || vm.tools.shape != null)) {
                CanvasToolOverlay(
                    tools = vm.tools,
                    themeInk = ink,
                    zoom = currentZoom,
                    pan = zoomState.pan,
                    activeShape = vm.activeShape,
                    onActiveShapeChange = vm::updateActiveShape,
                    onCommitActiveShape = { vm.commitActiveShape(ink, density, zoomState.zoom) },
                    onDiscardActiveShape = vm::discardActiveShape,
                    onFill = { tap, viewSize ->
                        val picked = vm.tools.displayColor(ink)
                        vm.fillAt(
                            tap = tap,
                            viewSize = viewSize,
                            zoom = zoomState.zoom,
                            pan = zoomState.pan,
                            themeInk = ink,
                            color = picked.copy(alpha = picked.alpha * vm.tools.opacity),
                        )
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        // Keep the last text while the notice fades out.
        val notice = vm.canvasNotice
        val shownNotice = remember { mutableStateOf("") }.apply { if (notice != null) value = notice }
        AnimatedVisibility(
            visible = notice != null,
            enter = fadeIn(OrbitMotion.enter(durationMillis = 160)),
            exit = fadeOut(OrbitMotion.exit(durationMillis = 160)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 72.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = OrbitSurfaces.panelColor(),
                border = OrbitSurfaces.panelBorder(),
                shadowElevation = 4.dp,
            ) {
                Text(
                    shownNotice.value,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                )
            }
        }
        ZoomControlsPill(
            state = zoomState,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(12.dp),
        )
        AnimatedVisibility(
            visible = toolboxOpen && !isViewerMode,
            enter = fadeIn(OrbitMotion.enter(durationMillis = 200)) +
                scaleIn(OrbitMotion.enter(), initialScale = 0.94f, transformOrigin = TransformOrigin(1f, 0f)),
            exit = fadeOut(OrbitMotion.exit(durationMillis = 120)) +
                scaleOut(OrbitMotion.exit(), targetScale = 0.96f, transformOrigin = TransformOrigin(1f, 0f)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp),
        ) {
            InkToolsPanel(
                tools = vm.tools,
                themeInk = ink,
                onClose = { onToolboxOpenChange(false) },
                onClear = vm::clearCanvas,
                showUndoRedo = false,
                canvasTools = true,
            )
        }
    }
}
