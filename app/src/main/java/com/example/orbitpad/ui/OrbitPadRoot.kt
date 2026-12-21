package com.example.orbitpad.ui

import android.os.Build
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.example.orbitpad.R
import com.example.orbitpad.domain.model.Note
import com.example.orbitpad.domain.model.NoteTemplate
import com.example.orbitpad.ui.components.HomeSkyFlare
import com.example.orbitpad.ui.components.OrbitMotion
import com.example.orbitpad.ui.editor.LocalDefaultTitleStyle
import com.example.orbitpad.ui.editor.NoteEditorRoute
import com.example.orbitpad.ui.editor.ScreenBackground
import com.example.orbitpad.ui.navigation.EditorKey
import com.example.orbitpad.ui.navigation.OverviewKey
import com.example.orbitpad.ui.overview.OverviewEvent
import com.example.orbitpad.ui.overview.OverviewScreen
import com.example.orbitpad.ui.overview.OverviewViewModel
import com.example.orbitpad.ui.overview.TemplatePickerSheet
import com.example.orbitpad.ui.security.AuthDialog
import com.example.orbitpad.ui.security.VaultSettingsDialog
import com.example.orbitpad.ui.security.rememberLockManager
import com.example.orbitpad.ui.sidebar.OrbitDrawer
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.example.orbitpad.ui.tour.GuidedTourOverlay
import com.example.orbitpad.ui.tour.GuidedTourPhase
import com.example.orbitpad.ui.tour.LocalActiveTourStop
import com.example.orbitpad.ui.tour.LocalTourTargets
import com.example.orbitpad.ui.tour.TourScreen
import com.example.orbitpad.ui.tour.TourStop
import com.example.orbitpad.ui.tour.TourTargetRegistry
import kotlinx.coroutines.launch

@Composable
fun OrbitPadRoot(
    appViewModel: AppViewModel,
    overviewViewModel: OverviewViewModel,
) {
    val state by appViewModel.uiState.collectAsStateWithLifecycle()
    val tourPhase by appViewModel.tourPhase.collectAsStateWithLifecycle()
    val tourRegistry = remember { TourTargetRegistry() }
    val backStack = rememberNavBackStack(OverviewKey)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    // Configuration-aware resources (LocalContext's would go stale on a locale change).
    val resources = LocalResources.current

    fun open(key: NavKey) {
        // Ignore double taps that would stack the same editor twice.
        if (backStack.lastOrNull() != key) backStack.add(key)
    }

    LaunchedEffect(tourPhase) {
        val active = tourPhase as? GuidedTourPhase.Active ?: return@LaunchedEffect
        when (active.stop.screen) {
            TourScreen.EDITOR -> open(EditorKey(active.sampleNoteId, NoteTemplate.STANDARD.name, isNew = false))
            TourScreen.HOME -> {
                while (backStack.size > 1) {
                    backStack.removeAt(backStack.lastIndex)
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        appViewModel.messages.collect { snackbar.showSnackbar(it) }
    }
    LaunchedEffect(Unit) {
        overviewViewModel.events.collect { event ->
            // Each event gets its own coroutine so an open Undo window never blocks the next one.
            scope.launch {
                when (event) {
                    is OverviewEvent.NoteCreated ->
                        open(EditorKey(event.noteId, event.template.name, isNew = true))

                    is OverviewEvent.NotesDeleted -> {
                        // A newer delete closes the previous Undo window (finalizing it).
                        snackbar.currentSnackbarData?.dismiss()
                        val messageText = resources.getQuantityString(R.plurals.notes_deleted, event.ids.size, event.ids.size)
                        val result = snackbar.showSnackbar(
                            message = messageText,
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            overviewViewModel.undoDelete(event.ids)
                        } else {
                            overviewViewModel.finalizeDelete(event.ids)
                        }
                    }
                }
            }
        }
    }

    val activeTourStop = (tourPhase as? GuidedTourPhase.Active)?.stop
    val currentTourScreen = if (backStack.lastOrNull() is EditorKey) TourScreen.EDITOR else TourScreen.HOME

    // Surface (not a plain Box) so everything inside inherits onBackground as its content
    // color — otherwise icons/text on transparent containers fall back to black.
    CompositionLocalProvider(
        LocalDefaultTitleStyle provides state.defaultTitleStyle,
        LocalTourTargets provides tourRegistry,
        LocalActiveTourStop provides activeTourStop,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxSize(),
        ) {
            val tourBackdropLayer = rememberGraphicsLayer()
            var tourBackdropSizePx by remember { mutableStateOf(IntSize.Zero) }
            var tourOverlayActive by remember { mutableStateOf(false) }
            val tourBlurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

            Box(Modifier.fillMaxSize()) {
                // While a tour card is showing, the dimmed app underneath is hidden from TalkBack
                // so screen-reader focus can't wander behind the overlay.
                val tourCardShowing = activeTourStop != null && activeTourStop.screen == currentTourScreen
                Box(
                    Modifier
                        .fillMaxSize()
                        .onSizeChanged { tourBackdropSizePx = it }
                        .drawWithContent {
                            if (tourBlurSupported && (tourCardShowing || tourOverlayActive)) {
                                tourBackdropLayer.record {
                                    this@drawWithContent.drawContent()
                                }
                                drawLayer(tourBackdropLayer)
                            } else {
                                drawContent()
                            }
                        }
                        .then(if (tourCardShowing) Modifier.clearAndSetSemantics {} else Modifier),
                ) {
                NavDisplay(
                    backStack = backStack,
                    onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                    entryDecorators = listOf(
                        rememberSaveableStateHolderNavEntryDecorator(),
                        rememberViewModelStoreNavEntryDecorator(),
                    ),
                    // Nav3's default is a slow 700 ms crossfade. Opening a note now glides in from the
                    // right over the still-visible grid; closing slides it back out on top.
                    transitionSpec = {
                        ContentTransform(
                            targetContentEnter = slideInHorizontally(OrbitMotion.enter()) { it / 8 } +
                                fadeIn(OrbitMotion.enter(durationMillis = 200)),
                            initialContentExit = ExitTransition.KeepUntilTransitionsFinished,
                        )
                    },
                    popTransitionSpec = {
                        ContentTransform(
                            targetContentEnter = EnterTransition.None,
                            initialContentExit = slideOutHorizontally(OrbitMotion.exit(durationMillis = 200)) { it / 8 } +
                                fadeOut(OrbitMotion.exit(durationMillis = 180)),
                            targetContentZIndex = -1f,
                        )
                    },
                    predictivePopTransitionSpec = {
                        ContentTransform(
                            targetContentEnter = EnterTransition.None,
                            initialContentExit = scaleOut(targetScale = 0.9f) + fadeOut(),
                            targetContentZIndex = -1f,
                        )
                    },
                    entryProvider = entryProvider {
                        entry<OverviewKey> {
                            OverviewRoute(
                                appViewModel = appViewModel,
                                overviewViewModel = overviewViewModel,
                                tourPhase = tourPhase,
                                snackbar = snackbar,
                                onOpenNote = { note -> open(EditorKey(note.id, note.template.name)) },
                            )
                        }
                        entry<EditorKey> { key ->
                            NoteEditorRoute(
                                key = key,
                                appViewModel = appViewModel,
                                snackbar = snackbar,
                                onBack = { if (backStack.lastOrNull() == key) backStack.removeAt(backStack.lastIndex) },
                            )
                        }
                    },
                )
                }

                GuidedTourOverlay(
                    phase = tourPhase,
                    currentScreen = currentTourScreen,
                    registry = tourRegistry,
                    backdropLayer = if (tourBlurSupported) tourBackdropLayer else null,
                    backdropSizePx = tourBackdropSizePx,
                    onActiveChanged = { tourOverlayActive = it },
                    onBack = appViewModel::tourBack,
                    onNext = appViewModel::tourNext,
                    onSkip = appViewModel::tourSkip,
                    onComplete = appViewModel::tourComplete,
                )
            }
        }
    }
}

@Composable
private fun OverviewRoute(
    appViewModel: AppViewModel,
    overviewViewModel: OverviewViewModel,
    tourPhase: GuidedTourPhase,
    snackbar: SnackbarHostState,
    onOpenNote: (Note) -> Unit,
) {
    val appState by appViewModel.uiState.collectAsStateWithLifecycle()
    val notes by overviewViewModel.notes.collectAsStateWithLifecycle()
    val query by overviewViewModel.query.collectAsStateWithLifecycle()
    val selection by overviewViewModel.selection.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    val locks = rememberLockManager()
    var pendingSealedDelete by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingPinSetupForLockNoteId by remember { mutableStateOf<Long?>(null) }
    var pendingUnlockNoteId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(tourPhase) {
        if (tourPhase is GuidedTourPhase.Active) {
            pickerOpen = false
            if (drawerState.isOpen) drawerState.close()
        }
    }

    /** Deleting sealed (locked/Airlock) notes asks for the PIN or biometrics first. */
    fun guardedDelete(ids: Collection<Long>, action: () -> Unit) {
        val touchesSealed = notes.orEmpty().any { it.id in ids && (it.isContentHidden) }
        if (touchesSealed && locks.hasPin.value) pendingSealedDelete = action else action()
    }

    val pickerBackdropLayer = rememberGraphicsLayer()
    var pickerBackdropSizePx by remember { mutableStateOf(IntSize.Zero) }
    var pickerSheetActive by remember { mutableStateOf(false) }
    val blurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val activeTour = tourPhase as? GuidedTourPhase.Active

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { pickerBackdropSizePx = it }
                .drawWithContent {
                    if (blurSupported && (pickerOpen || pickerSheetActive)) {
                        pickerBackdropLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(pickerBackdropLayer)
                    } else {
                        drawContent()
                    }
                },
        ) {
            OrbitDrawer(
                appViewModel = appViewModel,
                drawerState = drawerState,
                // No edge-swipe into the sidebar while picking notes, choosing a template, or touring.
                gesturesEnabled = selection.isEmpty() && !pickerOpen && !pickerSheetActive && activeTour == null,
                searchQuery = query,
                onSearchChange = overviewViewModel::setQuery,
                onStartTour = {
                    scope.launch { drawerState.close() }
                    appViewModel.startGuidedTour()
                },
            ) {
                Box(Modifier.fillMaxSize()) {
                    ScreenBackground(wallpaperPath = appState.homeWallpaperPath)
                    // Home overview only: twinkles, flares and a soft glow over the backdrop.
                    HomeSkyFlare(wallpaperPath = appState.homeWallpaperPath)
                    OverviewScreen(
                        notes = notes,
                        query = query,
                        onQueryChange = overviewViewModel::setQuery,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onCreateNote = { pickerOpen = true },
                        onOpenNote = onOpenNote,
                        onColorPicked = overviewViewModel::setColor,
                        onToggleFavorite = overviewViewModel::toggleFavorite,
                        onTagClick = { overviewViewModel.setQuery("#$it") },
                        onToggleLock = { note ->
                            if (!note.isLocked) {
                                if (!locks.hasPin.value) pendingPinSetupForLockNoteId = note.id
                                else overviewViewModel.setLocked(note.id, true)
                            } else {
                                if (locks.hasPin.value) pendingUnlockNoteId = note.id
                                else overviewViewModel.setLocked(note.id, false)
                            }
                        },
                        selection = selection,
                        onToggleSelected = overviewViewModel::toggleSelection,
                        onSelectAll = overviewViewModel::selectAll,
                        onClearSelection = overviewViewModel::clearSelection,
                        onDeleteNote = { id -> guardedDelete(listOf(id)) { overviewViewModel.deleteNote(id) } },
                        onDeleteSelected = { guardedDelete(selection) { overviewViewModel.deleteSelected() } },
                        snackbarHostState = snackbar,
                        showTourInvite = appState.loaded && !appState.guidedTourOffered && activeTour == null && query.isEmpty(),
                        onStartTour = appViewModel::startGuidedTour,
                        onSkipTourInvite = appViewModel::dismissGuidedTourOffer,
                        tourSampleNoteId = activeTour?.sampleNoteId,
                        tourHighlightSampleCard = activeTour?.stop == TourStop.HOME_OVERVIEW,
                    )
                }
            }
        }

        TemplatePickerSheet(
            visible = pickerOpen,
            backdropLayer = if (blurSupported) pickerBackdropLayer else null,
            backdropSizePx = pickerBackdropSizePx,
            onActiveChanged = { pickerSheetActive = it },
            onPick = { template ->
                pickerOpen = false
                overviewViewModel.createNote(template)
            },
            onDismiss = { pickerOpen = false },
        )
    }

    pendingSealedDelete?.let { action ->
        AuthDialog(
            reason = stringResource(R.string.unlock_to_delete),
            onAuthenticated = {
                pendingSealedDelete = null
                action()
            },
            onDismiss = { pendingSealedDelete = null },
        )
    }

    pendingUnlockNoteId?.let { noteId ->
        AuthDialog(
            reason = stringResource(R.string.unlock_note),
            onAuthenticated = {
                pendingUnlockNoteId = null
                overviewViewModel.setLocked(noteId, false)
            },
            onDismiss = { pendingUnlockNoteId = null },
        )
    }

    pendingPinSetupForLockNoteId?.let { noteId ->
        VaultSettingsDialog(
            onDismiss = {
                if (locks.hasPin.value) overviewViewModel.setLocked(noteId, true)
                pendingPinSetupForLockNoteId = null
            },
        )
    }
}
