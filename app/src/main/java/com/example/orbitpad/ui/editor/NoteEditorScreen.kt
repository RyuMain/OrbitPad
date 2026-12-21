package com.example.orbitpad.ui.editor

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.roundToInt
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.orbitpad.BuildConfig
import com.example.orbitpad.OrbitPadApp
import com.example.orbitpad.domain.content.AnnotationSource
import com.example.orbitpad.domain.content.DrawingPaperStyle
import com.example.orbitpad.domain.content.NoteTags
import com.example.orbitpad.domain.content.StandardBackground
import com.example.orbitpad.domain.content.TextStats
import com.example.orbitpad.domain.model.HomeWallpaperPreset
import com.example.orbitpad.domain.model.Note
import com.example.orbitpad.domain.model.NoteTemplate
import com.example.orbitpad.ui.AppViewModel
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitDialogTitle
import com.example.orbitpad.ui.components.OrbitOptionRow
import com.example.orbitpad.ui.components.OrbitSurfaces
import com.example.orbitpad.ui.components.OrbitMotion
import com.example.orbitpad.ui.components.RuledPaperGuide
import com.example.orbitpad.ui.editor.airlock.AirlockEditor
import com.example.orbitpad.ui.editor.airlock.AirlockEditorViewModel
import com.example.orbitpad.ui.editor.annotation.AnnotationEditor
import com.example.orbitpad.ui.editor.annotation.AnnotationEditorViewModel
import com.example.orbitpad.ui.editor.code.CodeEditor
import com.example.orbitpad.ui.editor.code.CodeEditorViewModel
import com.example.orbitpad.ui.editor.drawing.DrawingEditor
import com.example.orbitpad.ui.editor.drawing.DrawingEditorViewModel
import com.example.orbitpad.ui.editor.flashcards.FlashCardEditor
import com.example.orbitpad.ui.editor.flashcards.FlashCardEditorViewModel
import com.example.orbitpad.ui.editor.flashcards.FlashCardStudyScreen
import com.example.orbitpad.ui.editor.flightlog.FlightLogEditor
import com.example.orbitpad.ui.editor.flightlog.FlightLogEditorViewModel
import com.example.orbitpad.ui.editor.standard.RuledPaperWindowState
import com.example.orbitpad.ui.editor.standard.StandardEditor
import com.example.orbitpad.ui.editor.standard.StandardEditorViewModel
import com.example.orbitpad.ui.export.ExportFormat
import com.example.orbitpad.ui.export.NoteExporter
import com.example.orbitpad.ui.export.sendToCalendar
import com.example.orbitpad.ui.navigation.EditorKey
import com.example.orbitpad.ui.security.LockGate
import com.example.orbitpad.ui.security.VaultSettingsDialog
import com.example.orbitpad.ui.sidebar.DrawingPaperDialog
import com.example.orbitpad.ui.sidebar.NoteBackgroundDialog
import com.example.orbitpad.ui.sidebar.OrbitDrawer
import com.example.orbitpad.ui.sidebar.SidebarGroup
import com.example.orbitpad.ui.sidebar.SidebarRow
import com.example.orbitpad.ui.sidebar.SwitchRow
import com.example.orbitpad.ui.theme.Slate
import com.example.orbitpad.ui.theme.StarWhite
import com.example.orbitpad.ui.theme.VividEditorTheme
import com.example.orbitpad.ui.tour.LocalActiveTourStop
import com.example.orbitpad.ui.tour.TourTargetId
import com.example.orbitpad.ui.tour.tourTarget
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Calendar
import java.util.TimeZone

/** Templates whose editor exists in this build. */
val AvailableEditors = setOf(
    NoteTemplate.STANDARD,
    NoteTemplate.CHECKLIST,
    NoteTemplate.DRAWING,
    NoteTemplate.AIRLOCK,
    NoteTemplate.FLIGHT_LOG,
    NoteTemplate.ANNOTATION,
    NoteTemplate.CODE,
    NoteTemplate.FLASH_CARDS,
)

private sealed interface NoteMeta {
    data object Loading : NoteMeta
    data object Missing : NoteMeta
    data class Present(val note: Note) : NoteMeta
}

/**
 * Picks the editor (and its ViewModel, scoped to this back-stack entry) for the note's template.
 * Locked and Airlock notes show the lock gate first; their content isn't even loaded until unlocked.
 */
@Composable
fun NoteEditorRoute(
    key: EditorKey,
    appViewModel: AppViewModel,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
) {
    val container = (LocalContext.current.applicationContext as OrbitPadApp).container
    val locks = container.locks
    val template = NoteTemplate.fromKey(key.template)
    val unlocked by locks.unlocked.collectAsStateWithLifecycle()
    val meta by produceState<NoteMeta>(NoteMeta.Loading, key.noteId) {
        container.notes.observeNote(key.noteId).collect { value = if (it == null) NoteMeta.Missing else NoteMeta.Present(it) }
    }

    // Leaving the note relocks it.
    DisposableEffect(key.noteId) { onDispose { locks.relock(key.noteId) } }

    when (val m = meta) {
        NoteMeta.Loading -> {
            ScreenBackground(
                backdrop = if (template == NoteTemplate.DRAWING) ScreenBackdrop.SolidPaper() else ScreenBackdrop.Orbital,
            )
            return
        }
        NoteMeta.Missing -> {
            LaunchedEffect(Unit) {
                appViewModel.cancelTourIfNoteMissing(key.noteId)
                onBack()
            }
            return
        }
        is NoteMeta.Present -> {
            val needsAuth = template == NoteTemplate.AIRLOCK || m.note.isLocked
            if (needsAuth && key.noteId !in unlocked) {
                LockGate(title = m.note.title, onUnlocked = { locks.markUnlocked(key.noteId) }, onBack = onBack)
                return
            }
        }
    }

    val vm: NoteEditorViewModel = when (template) {
        NoteTemplate.STANDARD -> viewModel<StandardEditorViewModel>(
            factory = viewModelFactory { initializer { StandardEditorViewModel(container, key) } },
        )
        NoteTemplate.CHECKLIST -> viewModel<ChecklistEditorViewModel>(
            factory = viewModelFactory { initializer { ChecklistEditorViewModel(container, key) } },
        )
        NoteTemplate.DRAWING -> viewModel<DrawingEditorViewModel>(
            factory = viewModelFactory { initializer { DrawingEditorViewModel(container, key) } },
        )
        NoteTemplate.ANNOTATION -> viewModel<AnnotationEditorViewModel>(
            factory = viewModelFactory { initializer { AnnotationEditorViewModel(container, key) } },
        )
        NoteTemplate.AIRLOCK -> viewModel<AirlockEditorViewModel>(
            factory = viewModelFactory { initializer { AirlockEditorViewModel(container, key) } },
        )
        NoteTemplate.FLIGHT_LOG -> viewModel<FlightLogEditorViewModel>(
            factory = viewModelFactory { initializer { FlightLogEditorViewModel(container, key) } },
        )
        NoteTemplate.CODE -> viewModel<CodeEditorViewModel>(
            factory = viewModelFactory { initializer { CodeEditorViewModel(container, key) } },
        )
        NoteTemplate.FLASH_CARDS -> viewModel<FlashCardEditorViewModel>(
            factory = viewModelFactory { initializer { FlashCardEditorViewModel(container, key) } },
        )
    }
    NoteEditorScreen(vm, appViewModel, snackbar, onBack)
}

@Composable
private fun NoteEditorScreen(
    vm: NoteEditorViewModel,
    appViewModel: AppViewModel,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val note by vm.note.collectAsStateWithLifecycle()
    val appState by appViewModel.uiState.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val activeTourStop = LocalActiveTourStop.current

    // Close if the note disappears, or if the user switches to another profile from the sidebar.
    LaunchedEffect(vm.missing) { if (vm.missing) onBack() }
    LaunchedEffect(activeTourStop, vm.isViewerMode) {
        if (activeTourStop?.requiresEditingMode == true && vm.isViewerMode) {
            vm.exitViewerMode()
        }
    }
    LaunchedEffect(appState.activeProfile?.id, note?.profileId) {
        val active = appState.activeProfile?.id
        val owner = note?.profileId
        if (active != null && owner != null && active != owner) onBack()
    }

    // PIN-locked content is kept out of screenshots, screen recording and the recent-apps preview
    // in release builds; debug builds allow bypassing FLAG_SECURE (toggleable in the Debug sidebar)
    // for Play Store screenshot capture.
    val allowScreenshotsInDebug =
        BuildConfig.DEBUG && BuildConfig.ENABLE_DEBUG_PRO_TOGGLE && appState.debugAllowLockedScreenshots
    val secure = note?.isLocked == true && !allowScreenshotsInDebug
    DisposableEffect(secure, activity) {
        val window = activity?.window
        if (secure) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    // On ink canvases an edge swipe should draw, not open the sidebar (the menu button still does).
    val isCanvas = vm is DrawingEditorViewModel || vm is AnnotationEditorViewModel
    var rootTopInWindow by remember { mutableFloatStateOf(0f) }
    val ruledState = remember { RuledPaperWindowState() }
    var drawingToolboxOpen by rememberSaveable { mutableStateOf(false) }
    val backdrop = when {
        vm is DrawingEditorViewModel -> ScreenBackdrop.SolidPaper(vm.paperStyle)
        vm is StandardEditorViewModel && vm.background == StandardBackground.SOLID -> ScreenBackdrop.SolidPaper()
        vm is StandardEditorViewModel && vm.background == StandardBackground.COLLEGE_RULED ->
            ScreenBackdrop.CollegeRuledPaper(
                ruledGuideProvider = {
                    RuledPaperGuide(
                        baselineY = if (!ruledState.textBaselineInWindow.isNaN()) ruledState.textBaselineInWindow - rootTopInWindow else Float.NaN,
                        lineSpacing = ruledState.lineSpacingPx,
                        titleBottomY = if (!ruledState.titleBottomInWindow.isNaN()) ruledState.titleBottomInWindow - rootTopInWindow else Float.NaN,
                        topBarBottomY = if (!ruledState.topBarBottomInWindow.isNaN()) ruledState.topBarBottomInWindow - rootTopInWindow else Float.NaN,
                        extendAboveTitle = ruledState.extendAboveTitle,
                    )
                },
            )
        else -> {
            val wp = note?.wallpaperPath
            val preset = HomeWallpaperPreset.fromStorage(wp)
            when {
                preset != null -> ScreenBackdrop.PresetWallpaper(preset)
                wp != null -> ScreenBackdrop.Wallpaper(wp)
                else -> ScreenBackdrop.Orbital
            }
        }
    }
    // Flash card study mode takes over the whole screen (no sidebar or top bar).
    if (vm is FlashCardEditorViewModel && vm.studying && vm.loaded) {
        VividEditorTheme {
            FlashCardStudyScreen(
                vm = vm,
                isAstronaut = appState.goldUnlocked,
                onExit = vm::exitStudy,
            )
        }
        return
    }

    val scaffoldContentColor = when ((vm as? DrawingEditorViewModel)?.paperStyle) {
        DrawingPaperStyle.WHITE -> Slate
        DrawingPaperStyle.BLACK -> StarWhite
        else -> MaterialTheme.colorScheme.onBackground
    }

    OrbitDrawer(
        appViewModel = appViewModel,
        drawerState = drawerState,
        gesturesEnabled = !isCanvas,
        onNavigateHome = onBack,
        noteControls = { sidebarVisible ->
            EditorNoteControls(
                vm = vm,
                note = note,
                snackbar = snackbar,
                sidebarVisible = sidebarVisible,
                onCloseDrawer = { scope.launch { drawerState.close() } },
            )
        },
    ) {
        // Every template shares the vivid accent; the sidebar keeps the app's calmer theme.
        VividEditorTheme {
        Box(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { rootTopInWindow = it.positionInWindow().y },
        ) {
            ScreenBackground(backdrop = backdrop)
            Scaffold(
                containerColor = Color.Transparent,
                contentColor = scaffoldContentColor,
                snackbarHost = { SnackbarHost(snackbar) },
                topBar = {
                    EditorTopBar(
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        historyVm = vm as? HistoryEditor,
                        inlineTitle = if (isCanvas) {
                            {
                                CompactTitleField(
                                    vm.title,
                                    vm::updateTitle,
                                    placeholder = if (vm is AnnotationEditorViewModel) "Untitled document" else "Untitled sketch",
                                    titleStyle = vm.titleStyle,
                                    onTitleStyleChange = vm::updateTitleStyle,
                                    readOnly = vm.isViewerMode,
                                )
                            }
                        } else null,
                        toolboxButton = if (vm is DrawingEditorViewModel && !vm.isViewerMode) {
                            {
                                com.example.orbitpad.ui.ink.InkToolboxButton(
                                    tools = vm.tools,
                                    themeInk = com.example.orbitpad.ui.editor.drawing.themeInk(vm.paperStyle),
                                    expanded = drawingToolboxOpen,
                                    onClick = { drawingToolboxOpen = !drawingToolboxOpen },
                                    modifier = Modifier.padding(end = 6.dp),
                                )
                            }
                        } else null,
                        isViewerMode = vm.isViewerMode,
                        onToggleViewerMode = vm::toggleViewerMode,
                        showViewerToggle = vm !is AirlockEditorViewModel,
                    )
                },
            ) { padding ->
                if (vm.loaded) {
                    val isViewerMode = vm.isViewerMode
                    when (vm) {
                        is StandardEditorViewModel -> StandardEditor(
                            vm = vm,
                            contentPadding = padding,
                            ruledState = ruledState,
                            isViewerMode = isViewerMode,
                        )
                        is ChecklistEditorViewModel -> ChecklistEditor(vm, padding, isViewerMode = isViewerMode)
                        is DrawingEditorViewModel -> DrawingEditor(
                            vm = vm,
                            contentPadding = padding,
                            toolboxOpen = drawingToolboxOpen,
                            onToolboxOpenChange = { drawingToolboxOpen = it },
                            isViewerMode = isViewerMode,
                        )
                        is AnnotationEditorViewModel -> AnnotationEditor(vm, padding, isViewerMode = isViewerMode)
                        is AirlockEditorViewModel -> AirlockEditor(
                            vm = vm,
                            contentPadding = padding,
                            snackbar = snackbar,
                            isAstronaut = appState.goldUnlocked,
                            isViewerMode = isViewerMode,
                        )
                        is FlightLogEditorViewModel -> FlightLogEditor(vm, padding, snackbar, isViewerMode)
                        is CodeEditorViewModel -> CodeEditor(vm, padding, snackbar, isViewerMode)
                        is FlashCardEditorViewModel -> FlashCardEditor(
                            vm = vm,
                            contentPadding = padding,
                            snackbar = snackbar,
                            isAstronaut = appState.goldUnlocked,
                            isViewerMode = isViewerMode,
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun EditorTopBar(
    onOpenDrawer: () -> Unit,
    historyVm: HistoryEditor?,
    inlineTitle: (@Composable () -> Unit)? = null,
    toolboxButton: (@Composable () -> Unit)? = null,
    isViewerMode: Boolean = false,
    onToggleViewerMode: () -> Unit = {},
    showViewerToggle: Boolean = true,
) {
    val scope = rememberCoroutineScope()
    val undoTilt = remember { Animatable(0f) }
    val redoTilt = remember { Animatable(0f) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .statusBarsPadding()
            .padding(horizontal = 8.dp)
            .fillMaxWidth()
            .height(56.dp),
    ) {
        IconButton(
            onClick = onOpenDrawer,
            modifier = Modifier.tourTarget(TourTargetId.EDITOR_SIDEBAR_MENU),
        ) { OrbitIcon(OrbitGlyph.Menu, contentDescription = "Open sidebar") }
        if (inlineTitle != null) {
            Box(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
            ) { inlineTitle() }
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (showViewerToggle) {
            IconButton(
                onClick = onToggleViewerMode,
                modifier = Modifier.tourTarget(TourTargetId.VIEWER_MODE_ICON),
            ) {
                OrbitIcon(
                    glyph = if (isViewerMode) OrbitGlyph.Edit else OrbitGlyph.Doc,
                    contentDescription = if (isViewerMode) "Switch to Editor mode" else "Switch to Viewer mode",
                    tint = LocalContentColor.current,
                )
            }
        }
        if (historyVm != null && !isViewerMode) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.tourTarget(TourTargetId.UNDO_REDO),
            ) {
                IconButton(
                    onClick = {
                        scope.launch {
                            undoTilt.snapTo(-14f)
                            undoTilt.animateTo(0f, OrbitMotion.pop())
                        }
                        historyVm.undo()
                    },
                    enabled = historyVm.canUndo,
                ) {
                    OrbitIcon(
                        OrbitGlyph.Undo,
                        contentDescription = "Undo",
                        tint = iconTint(historyVm.canUndo),
                        modifier = Modifier.graphicsLayer { rotationZ = undoTilt.value },
                    )
                }
                IconButton(
                    onClick = {
                        scope.launch {
                            redoTilt.snapTo(14f)
                            redoTilt.animateTo(0f, OrbitMotion.pop())
                        }
                        historyVm.redo()
                    },
                    enabled = historyVm.canRedo,
                ) {
                    OrbitIcon(
                        OrbitGlyph.Redo,
                        contentDescription = "Redo",
                        tint = iconTint(historyVm.canRedo),
                        modifier = Modifier.graphicsLayer { rotationZ = redoTilt.value },
                    )
                }
            }
        }
        if (toolboxButton != null) {
            toolboxButton()
        }
    }
}

@Composable
private fun iconTint(enabled: Boolean) =
    if (enabled) LocalContentColor.current else LocalContentColor.current.copy(alpha = 0.3f)

/** Note-scoped sidebar section: stats, title style, lock, wallpaper/paper, share & export, calendar. */
@Composable
private fun EditorNoteControls(
    vm: NoteEditorViewModel,
    note: Note?,
    snackbar: SnackbarHostState,
    sidebarVisible: Boolean,
    onCloseDrawer: () -> Unit,
) {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as OrbitPadApp).container }
    val locks = container.locks
    val hasPin by locks.hasPin.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var showPinSetup by rememberSaveable { mutableStateOf(false) }
    var showTitleStyle by rememberSaveable { mutableStateOf(false) }
    var showTagsDialog by rememberSaveable { mutableStateOf(false) }
    var showNoteBackground by rememberSaveable { mutableStateOf(false) }
    var showDrawingPaper by rememberSaveable { mutableStateOf(false) }
    var showExport by rememberSaveable { mutableStateOf(false) }
    var showCalendar by rememberSaveable { mutableStateOf(false) }
    var showChecklistTemplates by rememberSaveable { mutableStateOf(false) }
    var showDocumentFormatting by rememberSaveable { mutableStateOf(false) }
    val globalTitleDefault = LocalDefaultTitleStyle.current
    val resolvedTitle = vm.titleStyle.resolveWith(globalTitleDefault)

    // Only counted while the sidebar is showing them; otherwise every keystroke paid for a full
    // pass over the note even though nobody could see the numbers.
    val stats by remember(vm, sidebarVisible) {
        derivedStateOf {
            if (!sidebarVisible) return@derivedStateOf 0 to 0
            val text = vm.plainText()
            TextStats.words(text) to TextStats.characters(text)
        }
    }
    val wallpaperPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            (vm as? StandardEditorViewModel)?.changeBackground(StandardBackground.DEFAULT)
            vm.setWallpaper(uri)
        }
    }

    // Viewer mode keeps organizing, sharing and appearance controls but hides anything that
    // changes the note's content (list actions, text styling, formatting, removing the document).
    val viewer = vm.isViewerMode

    if (vm is ChecklistEditorViewModel && !viewer) {
        val templates by vm.savedTemplates.collectAsStateWithLifecycle()
        SidebarGroup(label = "Checklist", entranceIndex = 1) {
            SidebarRow(
                glyph = OrbitGlyph.ListCheck,
                title = "List templates",
                subtitle = if (templates.isEmpty()) {
                    "Save or reuse lists on the fly"
                } else {
                    "${templates.size} saved · Save or recall"
                },
                onClick = { showChecklistTemplates = true },
            )
            SidebarRow(
                glyph = OrbitGlyph.Plus,
                title = "Add section",
                subtitle = "Split items into categories or steps",
                onClick = {
                    onCloseDrawer()
                    vm.addSection()
                },
            )
            if (vm.checkedItemCount > 0) {
                SidebarRow(
                    glyph = OrbitGlyph.Undo,
                    title = "Uncheck all",
                    subtitle = "Reset ${vm.checkedItemCount} checked",
                    onClick = {
                        vm.uncheckAll()
                        onCloseDrawer()
                    },
                )
                SidebarRow(
                    glyph = OrbitGlyph.Trash,
                    title = "Clear checked",
                    subtitle = "Remove ${vm.checkedItemCount} completed",
                    onClick = {
                        vm.clearChecked()
                        onCloseDrawer()
                    },
                )
                if (vm.checkedItemCount < vm.totalItemCount) {
                    SidebarRow(
                        glyph = OrbitGlyph.AlignMiddle,
                        title = "Move checked to bottom",
                        subtitle = "Keep remaining items on top",
                        onClick = {
                            vm.moveCheckedToBottom()
                            onCloseDrawer()
                        },
                    )
                }
            }
        }
    }

    if (vm is StandardEditorViewModel) {
        SidebarGroup(
            label = "Document & Style",
            entranceIndex = 1,
        ) {
            SidebarRow(
                title = "${stats.first} ${if (stats.first == 1) "word" else "words"}",
                subtitle = "${stats.second} characters",
                onClick = null,
                leading = {
                    OrbitIcon(OrbitGlyph.Doc, contentDescription = null, size = 18.dp, tint = MaterialTheme.colorScheme.primary)
                },
            )
            if (!viewer) {
                SidebarRow(
                    title = "Text & title styling",
                    subtitle = resolvedTitle.summary(),
                    onClick = { showTitleStyle = true },
                    leading = {
                        Text(
                            "Aa",
                            style = MaterialTheme.typography.titleSmall.withResolvedTitleStyle(
                                resolved = resolvedTitle,
                                defaultColor = MaterialTheme.colorScheme.primary,
                            ),
                            maxLines = 1,
                        )
                    },
                )
                SidebarRow(
                    glyph = OrbitGlyph.Doc,
                    title = "Document formatting",
                    subtitle = "MLA, APA, Chicago, Executive Memo...",
                    onClick = { showDocumentFormatting = true },
                )
            }
        }

        SidebarGroup(label = "Organization", entranceIndex = 2) {
            SidebarRow(
                glyph = OrbitGlyph.ListBullet,
                title = "Tags",
                subtitle = note?.tags?.takeIf { it.isNotEmpty() }?.joinToString(" · ") { "#$it" }
                    ?: "Add tags to find this note faster",
                onClick = { showTagsDialog = true },
            )
        }

        SidebarGroup(
            label = "Appearance",
            entranceIndex = 3,
        ) {
            SidebarRow(
                glyph = OrbitGlyph.Image,
                title = if (note?.wallpaperPath == null) "Add wallpaper" else "Change wallpaper",
                subtitle = HomeWallpaperPreset.describe(note?.wallpaperPath),
                onClick = { showNoteBackground = true },
            )
            if (note?.wallpaperPath != null) {
                SidebarRow(glyph = OrbitGlyph.Close, title = "Remove wallpaper", subtitle = null, onClick = { vm.removeWallpaper() })
            }
        }

        SidebarGroup(
            label = "Actions & Security",
            entranceIndex = 4,
        ) {
            SidebarRow(
                glyph = OrbitGlyph.Share,
                title = "Share & export",
                subtitle = vm.exportFormats.joinToString(" · ") { if (it == ExportFormat.ORBIT_NOTE) "OrbitNote" else it.extension.uppercase() },
                onClick = { showExport = true },
            )
            SidebarRow(
                glyph = OrbitGlyph.Calendar,
                title = "Send to calendar",
                subtitle = "Add this note as an event",
                onClick = { showCalendar = true },
            )
            SwitchRow(
                glyph = OrbitGlyph.Lock,
                title = "Lock this note",
                subtitle = "PIN or fingerprint to open",
                checked = note?.isLocked == true,
                onCheckedChange = { lock ->
                    if (lock && !hasPin) showPinSetup = true else vm.setLocked(lock)
                },
            )
        }
    } else {
        val isChecklist = vm is ChecklistEditorViewModel
        val drawingVm = vm as? DrawingEditorViewModel

        SidebarGroup(
            label = if (drawingVm != null) "Canvas & Style" else "Document & Style",
            entranceIndex = if (isChecklist) 2 else 1,
        ) {
            SidebarRow(
                title = if (drawingVm != null) {
                    val count = drawingVm.strokes.count { !it.brush.family.equals(com.example.orbitpad.ui.ink.InkBrushes.eraser) }
                    "$count ${if (count == 1) "stroke" else "strokes"}"
                } else {
                    "${stats.first} ${if (stats.first == 1) "word" else "words"}"
                },
                subtitle = if (drawingVm != null) null else "${stats.second} characters",
                onClick = null,
                leading = {
                    OrbitIcon(OrbitGlyph.Doc, contentDescription = null, size = 18.dp, tint = MaterialTheme.colorScheme.primary)
                },
            )
            if (!viewer && drawingVm == null && vm !is AnnotationEditorViewModel) {
                SidebarRow(
                    title = "Text & title styling",
                    subtitle = resolvedTitle.summary(),
                    onClick = { showTitleStyle = true },
                    leading = {
                        Text(
                            "Aa",
                            style = MaterialTheme.typography.titleSmall.withResolvedTitleStyle(
                                resolved = resolvedTitle,
                                defaultColor = MaterialTheme.colorScheme.primary,
                            ),
                            maxLines = 1,
                        )
                    },
                )
            }
            if (!viewer && vm is AnnotationEditorViewModel && vm.source != null) {
                val isPdf = vm.doc.source == AnnotationSource.PDF
                SidebarRow(
                    glyph = OrbitGlyph.Trash,
                    title = if (isPdf) "Remove PDF" else "Remove photo",
                    subtitle = "Clear document to choose another",
                    onClick = {
                        onCloseDrawer()
                        vm.showRemoveDialog = true
                    },
                )
            }
        }

        SidebarGroup(label = "Organization", entranceIndex = if (isChecklist) 3 else 2) {
            SidebarRow(
                glyph = OrbitGlyph.ListBullet,
                title = "Tags",
                subtitle = note?.tags?.takeIf { it.isNotEmpty() }?.joinToString(" · ") { "#$it" }
                    ?: "Add tags to find this note faster",
                onClick = { showTagsDialog = true },
            )
        }

        SidebarGroup(
            label = "Appearance",
            entranceIndex = if (isChecklist) 4 else 3,
        ) {
            if (drawingVm != null) {
                SidebarRow(
                    glyph = OrbitGlyph.Paper,
                    title = "Canvas paper",
                    subtitle = drawingVm.paperStyle.label,
                    onClick = { showDrawingPaper = true },
                )
            } else {
                SidebarRow(
                    glyph = OrbitGlyph.Image,
                    title = if (note?.wallpaperPath == null) "Add wallpaper" else "Change wallpaper",
                    subtitle = HomeWallpaperPreset.describe(note?.wallpaperPath),
                    onClick = { showNoteBackground = true },
                )
                if (note?.wallpaperPath != null) {
                    SidebarRow(glyph = OrbitGlyph.Close, title = "Remove wallpaper", subtitle = null, onClick = { vm.removeWallpaper() })
                }
            }
        }

        SidebarGroup(
            label = "Actions & Security",
            entranceIndex = if (isChecklist) 5 else 4,
        ) {
            SidebarRow(
                glyph = OrbitGlyph.Share,
                title = "Share & export",
                subtitle = vm.exportFormats.joinToString(" · ") { if (it == ExportFormat.ORBIT_NOTE) "OrbitNote" else it.extension.uppercase() },
                onClick = { showExport = true },
            )
            if (!isChecklist) {
                SidebarRow(
                    glyph = OrbitGlyph.Calendar,
                    title = "Send to calendar",
                    subtitle = "Add this note as an event",
                    onClick = { showCalendar = true },
                )
            }
            if (vm !is AirlockEditorViewModel) {
                SwitchRow(
                    glyph = OrbitGlyph.Lock,
                    title = "Lock this note",
                    subtitle = "PIN or fingerprint to open",
                    checked = note?.isLocked == true,
                    onCheckedChange = { lock ->
                        if (lock && !hasPin) showPinSetup = true else vm.setLocked(lock)
                    },
                )
            }
        }
    }

    if (viewer) {
        // Jumping through input history rewrites the canvas, so it's an editing tool.
    } else if (vm is DrawingEditorViewModel) {
        InputHistorySidebarSection(
            historySize = vm.history.size,
            currentIndex = vm.history.currentIndex,
            onJumpTo = vm::jumpToHistory,
        )
    } else if (vm is AnnotationEditorViewModel) {
        InputHistorySidebarSection(
            historySize = vm.history.size,
            currentIndex = vm.history.currentIndex,
            onJumpTo = vm::jumpToHistory,
        )
    }

    if (showTagsDialog) {
        NoteTagsDialog(
            initialTags = note?.tags.orEmpty(),
            onSave = { tags ->
                vm.setTags(tags)
                showTagsDialog = false
            },
            onDismiss = { showTagsDialog = false },
        )
    }

    if (showChecklistTemplates && vm is ChecklistEditorViewModel) {
        ChecklistTemplatesDialog(
            vm = vm,
            onApplied = { msg ->
                showChecklistTemplates = false
                onCloseDrawer()
                scope.launch { snackbar.showSnackbar(msg) }
            },
            onDismiss = { showChecklistTemplates = false },
        )
    }

    if (showDocumentFormatting && vm is StandardEditorViewModel) {
        com.example.orbitpad.ui.editor.standard.DocumentFormattingDialog(
            vm = vm,
            onDismiss = { showDocumentFormatting = false },
        )
    }

    if (showPinSetup) {
        VaultSettingsDialog(onDismiss = {
            showPinSetup = false
            if (locks.hasPin.value) vm.setLocked(true)
        })
    }

    if (showTitleStyle) {
        TitleStyleDialog(
            dialogTitle = "Text & title styling",
            style = vm.titleStyle,
            globalDefault = globalTitleDefault,
            sampleTitle = vm.title.ifBlank { vm.plainText().take(40) },
            onSampleTitleChange = vm::updateTitle,
            onChange = vm::updateTitleStyle,
            onDismiss = { showTitleStyle = false },
        )
    }

    if (showNoteBackground && vm !is DrawingEditorViewModel) {
        NoteBackgroundDialog(
            currentValue = note?.wallpaperPath,
            onSelectPreset = { preset ->
                (vm as? StandardEditorViewModel)?.changeBackground(StandardBackground.DEFAULT)
                vm.setWallpaperPreset(preset)
                showNoteBackground = false
            },
            onPickCustomPhoto = {
                showNoteBackground = false
                locks.allowExternalActivity()
                wallpaperPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onDismiss = { showNoteBackground = false },
        )
    }

    if (showDrawingPaper && vm is DrawingEditorViewModel) {
        DrawingPaperDialog(
            currentStyle = vm.paperStyle,
            onSelect = { style ->
                vm.updatePaperStyle(style)
                showDrawingPaper = false
            },
            onDismiss = { showDrawingPaper = false },
        )
    }

    if (showExport) {
        ExportDialog(
            vm = vm,
            onDismiss = { showExport = false },
            onPick = { format ->
                showExport = false
                scope.launch {
                    val file = if (format == ExportFormat.ORBIT_NOTE) {
                        val dir = java.io.File(context.cacheDir, "exports").apply { deleteRecursively(); mkdirs() }
                        val safeName = NoteExporter.safeName(vm.title)
                        val destFile = java.io.File(dir, "$safeName.orbitnote")
                        if (container.capsule.exportSingleNote(vm.noteId, destFile)) destFile else null
                    } else if (vm is AnnotationEditorViewModel && format == ExportFormat.PDF) {
                        vm.exportPdf(context.cacheDir)
                    } else {
                        val doc = vm.exportDoc().copy(titleStyle = resolvedTitle)
                        runCatching { NoteExporter.export(context, doc, format) }.getOrNull()
                    }
                    if (file == null) {
                        snackbar.showSnackbar("Couldn't create the export.")
                    } else {
                        locks.allowExternalActivity()
                        NoteExporter.share(context, file, format.mime)
                    }
                }
            },
        )
    }

    if (showCalendar) {
        val flightLog = vm as? FlightLogEditorViewModel
        val firstSlot = flightLog?.firstScheduledTime()
        SendToCalendarDialog(
            initialDateMillis = flightLog?.dateUtcMillis(),
            initialHour = firstSlot?.first,
            initialMinute = firstSlot?.second,
            onDismiss = { showCalendar = false },
            onPick = { start ->
                showCalendar = false
                // Airlock secrets never go to another app; only the title does.
                val description = if (vm is AirlockEditorViewModel) "" else vm.plainText()
                locks.allowExternalActivity()
                val eventTitle = flightLog?.calendarTitle() ?: vm.title
                if (!sendToCalendar(context, eventTitle, description, start)) {
                    scope.launch { snackbar.showSnackbar("No calendar app found.") }
                }
            },
        )
    }
}

@Composable
private fun NoteTagsDialog(
    initialTags: List<String>,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by rememberSaveable(initialTags) {
        mutableStateOf(initialTags.joinToString(" ") { "#$it" })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Organize with tags") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Add up to ${NoteTags.MAX_TAGS} tags. Separate them with spaces or commas.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Tags") },
                    placeholder = { Text("#work #ideas") },
                    minLines = 2,
                    maxLines = 4,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(NoteTags.parseInput(input)) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun InputHistorySidebarSection(
    historySize: Int,
    currentIndex: Int,
    onJumpTo: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (historySize <= 1) return

    SidebarGroup(label = "Input History (60 steps)", entranceIndex = 2) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
            ) {
                Text(
                    text = if (currentIndex == 0) "Step 0 · Initial state" else "Step $currentIndex of ${historySize - 1}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "$historySize recorded",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                )
            }

            Slider(
                value = currentIndex.toFloat(),
                onValueChange = { onJumpTo(it.roundToInt().coerceIn(0, historySize - 1)) },
                valueRange = 0f..(historySize - 1).toFloat(),
                steps = if (historySize > 2) historySize - 2 else 0,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 2.dp),
            ) {
                val targets = remember(historySize, currentIndex) {
                    buildList {
                        add(0 to "Start")
                        if (currentIndex - 10 > 0) add((currentIndex - 10) to "-10")
                        if (currentIndex - 5 > 0 && currentIndex - 5 != currentIndex - 10) add((currentIndex - 5) to "-5")
                        if (currentIndex > 0 && currentIndex < historySize - 1) add(currentIndex to "Step $currentIndex")
                        if (currentIndex + 5 < historySize - 1) add((currentIndex + 5) to "+5")
                        if (currentIndex + 10 < historySize - 1 && currentIndex + 10 != currentIndex + 5) add((currentIndex + 10) to "+10")
                        if (historySize - 1 > 0) add((historySize - 1) to "Latest")
                    }.distinctBy { it.first }
                }

                targets.forEach { (targetIdx, label) ->
                    val isSelected = targetIdx == currentIndex
                    Surface(
                        onClick = { onJumpTo(targetIdx) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportDialog(vm: NoteEditorViewModel, onDismiss: () -> Unit, onPick: (ExportFormat) -> Unit) {
    val sensitive = vm is AirlockEditorViewModel
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OrbitSurfaces.dialogColor(),
        title = { OrbitDialogTitle("Share & export", glyph = OrbitGlyph.Share, subtitle = "Pick a format to share") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (sensitive) {
                    Text(
                        "This export contains your passwords as readable text. Only share it somewhere you trust.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                vm.exportFormats.forEach { format ->
                    val glyph = when (format) {
                        ExportFormat.PDF -> OrbitGlyph.PagePen
                        ExportFormat.IMAGE -> OrbitGlyph.Image
                        ExportFormat.TXT, ExportFormat.MARKDOWN -> OrbitGlyph.Doc
                        ExportFormat.ORBIT_NOTE -> OrbitGlyph.Share
                        ExportFormat.CODE -> OrbitGlyph.Code
                    }
                    val codeLang = (vm as? CodeEditorViewModel)?.language
                    val subtitle = when (format) {
                        ExportFormat.ORBIT_NOTE -> "Send to another OrbitPad user"
                        ExportFormat.IMAGE -> ".png · Tall shareable card"
                        ExportFormat.CODE -> ".${codeLang?.extension ?: "txt"} · Source code file"
                        else -> ".${format.extension}"
                    }
                    val title = when {
                        format == ExportFormat.ORBIT_NOTE -> "Share as OrbitNote"
                        vm is AnnotationEditorViewModel && format == ExportFormat.PDF -> "Annotated PDF"
                        format == ExportFormat.CODE -> "${codeLang?.displayName ?: "Source"} Code"
                        else -> format.label
                    }
                    OrbitOptionRow(
                        glyph = glyph,
                        title = title,
                        subtitle = subtitle,
                        onClick = { onPick(format) },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Pick a date, then a time; returns local epoch millis. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SendToCalendarDialog(
    initialDateMillis: Long? = null,
    initialHour: Int? = null,
    initialMinute: Int? = null,
    onPick: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    // DatePicker expects UTC midnight; "now" in the evening can already be tomorrow in UTC.
    val todayUtcMidnight = remember {
        LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    val dateState = rememberDatePickerState(initialSelectedDateMillis = initialDateMillis ?: todayUtcMidnight)
    val nextHour = (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) + 1) % 24
    val timeState = rememberTimePickerState(
        initialHour = initialHour ?: nextHour,
        initialMinute = initialMinute ?: 0,
    )

    if (!pickingTime) {
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(onClick = { pickingTime = true }, enabled = dateState.selectedDateMillis != null) { Text("Next") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        ) { DatePicker(state = dateState) }
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = OrbitSurfaces.dialogColor(),
            title = { OrbitDialogTitle("Pick a time", glyph = OrbitGlyph.Clock) },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    // DatePicker returns UTC midnight of the chosen day; rebuild it in local time.
                    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                        timeInMillis = dateState.selectedDateMillis ?: System.currentTimeMillis()
                    }
                    val local = Calendar.getInstance().apply {
                        set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), timeState.hour, timeState.minute, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    onPick(local.timeInMillis)
                }) { Text("Send") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        )
    }
}
