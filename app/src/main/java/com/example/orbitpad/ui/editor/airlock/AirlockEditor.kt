package com.example.orbitpad.ui.editor.airlock

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.orbitpad.OrbitPadApp
import com.example.orbitpad.domain.content.AirlockAccount
import com.example.orbitpad.domain.content.AirlockEntry
import com.example.orbitpad.domain.content.AirlockEntryTheme
import com.example.orbitpad.domain.content.AirlockImport
import com.example.orbitpad.domain.content.AirlockMode
import com.example.orbitpad.ui.components.OrbitCheckbox
import com.example.orbitpad.ui.components.OrbitDialogTitle
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitMotion
import com.example.orbitpad.ui.components.OrbitSurfaces
import com.example.orbitpad.ui.editor.NoteTitleField
import com.example.orbitpad.ui.editor.links.InsertToolButton
import com.example.orbitpad.ui.editor.links.LinkDockHost
import com.example.orbitpad.ui.editor.links.LinkFieldController
import com.example.orbitpad.ui.editor.links.LinkTextField
import com.example.orbitpad.ui.editor.links.LinkVisualTransformation
import com.example.orbitpad.ui.editor.links.linkField
import com.example.orbitpad.ui.editor.links.rememberInsertLinkAction
import com.example.orbitpad.ui.theme.OrbitPadTheme
import com.example.orbitpad.ui.theme.VividEditorTheme
import com.example.orbitpad.ui.theme.readableContentColor
import com.example.orbitpad.ui.theme.SoftCoral
import com.example.orbitpad.ui.theme.TelemetryRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val SecureDialog = DialogProperties()

@Composable
fun AirlockEditor(
    vm: AirlockEditorViewModel,
    contentPadding: PaddingValues,
    snackbar: SnackbarHostState,
    isAstronaut: Boolean = false,
    isViewerMode: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var showImport by remember { mutableStateOf(false) }
    var convertPreview by remember { mutableStateOf<List<AirlockEntry>?>(null) }
    var customizeEntryId by remember { mutableStateOf<String?>(null) }
    var confirmDeleteId by remember { mutableStateOf<String?>(null) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }
    /** Box id to account id. */
    var confirmDeleteAccount by remember { mutableStateOf<Pair<String, String>?>(null) }
    val skipBoxesPrompt by vm.skipBoxesPrompt.collectAsStateWithLifecycle()

    val copy: (String, String) -> Unit = { label, value ->
        vm.copySecure(context, label, value)
        scope.launch { snackbar.showSnackbar("$label copied. Clears from the clipboard in 45 seconds.") }
    }
    val addEntry: () -> Unit = {
        val id = vm.addEntry()
        val index = vm.entries.indexOfFirst { it.id == id }
        if (index >= 0) scope.launch { listState.animateScrollToItem(index + ENTRY_ITEM_OFFSET) }
    }
    val delete: (String) -> Unit = { id ->
        vm.removeEntry(id)?.let { removed ->
            scope.launch {
                val result = snackbar.showSnackbar("Entry deleted", actionLabel = "Undo", duration = SnackbarDuration.Long)
                if (result == SnackbarResult.ActionPerformed) vm.restoreEntry(removed.first, removed.second)
            }
        }
    }

    val deleteAccount: (String, String) -> Unit = { entryId, accountId ->
        vm.removeAccount(entryId, accountId)?.let { (index, account) ->
            // An account nobody typed into just goes away.
            if (!account.isBlank()) scope.launch {
                val result = snackbar.showSnackbar("Account deleted", actionLabel = "Undo", duration = SnackbarDuration.Long)
                if (result == SnackbarResult.ActionPerformed) vm.restoreAccount(entryId, index, account)
            }
        }
    }

    val linkFields = remember { LinkFieldController() }
    val insertLink = rememberInsertLinkAction(
        controller = linkFields,
        dialogProperties = SecureDialog,
        fallback = { vm.textState.takeIf { vm.mode == AirlockMode.TEXT } },
    )

    LinkDockHost(
        isViewerMode = isViewerMode,
        controller = linkFields,
        // The toolbar has Insert; the dock only shows the bubble for a link under the cursor.
        showInsert = false,
        dialogProperties = SecureDialog,
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .consumeWindowInsets(contentPadding)
            .imePadding(),
    ) {
        BackHandler(enabled = vm.selectionMode, onBack = vm::clearSelection)

        Column(Modifier.fillMaxSize()) {
            NoteTitleField(
                value = vm.title,
                onValueChange = vm::updateTitle,
                titleStyle = vm.titleStyle,
                onTitleStyleChange = vm::updateTitleStyle,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 12.dp),
            )
            if (vm.selectionMode) {
                AirlockSelectionHeader(
                    count = vm.selection.size,
                    allSelected = vm.selection.size == vm.entries.size,
                    onSelectAll = vm::selectAll,
                    onDeleteSelected = { confirmDeleteSelected = true },
                    onClearSelection = vm::clearSelection,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            } else {
                AirlockSearchBar(vm, Modifier.padding(horizontal = 20.dp))
                Spacer(Modifier.height(10.dp))
                AirlockToolbar(
                    vm = vm,
                    onModeChange = { target ->
                        if (target == AirlockMode.TEXT) {
                            vm.switchToText()
                        } else {
                            val preview = vm.previewBoxes()
                            if (preview.isEmpty() || skipBoxesPrompt) {
                                vm.switchToBoxes(preview)
                            } else {
                                convertPreview = preview
                            }
                        }
                    },
                    onAdd = addEntry,
                    insertEnabled = !isViewerMode && (linkFields.active != null || vm.mode == AirlockMode.TEXT),
                    onInsertLink = insertLink,
                    isViewerMode = isViewerMode,
                    modifier = Modifier.padding(start = 20.dp, end = 14.dp, bottom = 4.dp),
                )
            }
            when (vm.mode) {
                AirlockMode.BOXES -> AirlockBoxes(
                    vm = vm,
                    listState = listState,
                    copy = copy,
                    onAdd = addEntry,
                    onImport = { showImport = true },
                    onDelete = { confirmDeleteId = it },
                    onDeleteAccount = { entryId, accountId ->
                        val account = vm.entries.firstOrNull { it.id == entryId }?.accounts?.firstOrNull { it.id == accountId }
                        if (account?.isBlank() == true) deleteAccount(entryId, accountId)
                        else confirmDeleteAccount = entryId to accountId
                    },
                    onCustomize = { customizeEntryId = it },
                    isAstronaut = isAstronaut,
                    isViewerMode = isViewerMode,
                    selectionMode = vm.selectionMode,
                    selection = vm.selection,
                    onToggleSelection = vm::toggleSelection,
                    modifier = Modifier.weight(1f),
                )
                AirlockMode.TEXT -> AirlockTextPage(vm, isViewerMode, Modifier.weight(1f))
            }
        }
    }

    if (showImport) {
        ImportDialog(
            onDismiss = { showImport = false },
            onImport = { imported ->
                showImport = false
                val first = vm.importEntries(imported)
                scope.launch {
                    listState.animateScrollToItem(first + ENTRY_ITEM_OFFSET)
                    snackbar.showSnackbar("Added ${imported.size} ${if (imported.size == 1) "entry" else "entries"}.")
                }
            },
        )
    }

    customizeEntryId?.let { id ->
        vm.entries.firstOrNull { it.id == id }?.let { entry ->
            AirlockEntryStudioDialog(
                entry = entry,
                initialTab = EntryStudioTab.TITLE,
                onRename = { vm.updateEntryName(entry.id, it) },
                onNameStyle = { color, bold, italic -> vm.updateEntryNameStyle(entry.id, color, bold, italic) },
                onBadge = { color, icon -> vm.updateEntryBadge(entry.id, color, icon) },
                onAppearance = { color, theme -> vm.updateEntryCardAppearance(entry.id, color, theme) },
                onDismiss = { customizeEntryId = null },
                onSelect = {
                    customizeEntryId = null
                    vm.toggleSelection(entry.id)
                },
                onToggleImportant = { vm.toggleImportant(entry.id) },
                onMove = { delta -> vm.moveEntryByDelta(entry.id, delta) },
                isAstronaut = isAstronaut,
            )
        } ?: run { customizeEntryId = null }
    }

    confirmDeleteId?.let { id ->
        val entry = vm.entries.firstOrNull { it.id == id }
        if (entry == null) {
            confirmDeleteId = null
        } else {
            AlertDialog(
                onDismissRequest = { confirmDeleteId = null },
                properties = SecureDialog,
                containerColor = OrbitSurfaces.dialogColor(),
                title = {
                    OrbitDialogTitle(
                        title = "Delete this entry?",
                        glyph = OrbitGlyph.Trash,
                        subtitle = entry.label.ifBlank { "Untitled entry" },
                        tint = MaterialTheme.colorScheme.error,
                    )
                },
                text = {
                    Text(
                        when (val count = entry.accounts.size) {
                            0 -> "Its username, password and notes will be removed from this Airlock."
                            1 -> "Its username, password and notes, plus the account inside it, will be removed from this Airlock."
                            else -> "Its username, password and notes, plus all $count accounts inside it, will be removed from this Airlock."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDeleteId = null
                        delete(id)
                    }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { confirmDeleteId = null }) { Text("Cancel") } },
            )
        }
    }

    confirmDeleteAccount?.let { (entryId, accountId) ->
        val entry = vm.entries.firstOrNull { it.id == entryId }
        val account = entry?.accounts?.firstOrNull { it.id == accountId }
        if (account == null) {
            confirmDeleteAccount = null
        } else {
            AlertDialog(
                onDismissRequest = { confirmDeleteAccount = null },
                properties = SecureDialog,
                containerColor = OrbitSurfaces.dialogColor(),
                title = {
                    OrbitDialogTitle(
                        title = "Delete this account?",
                        glyph = OrbitGlyph.Trash,
                        subtitle = account.label.ifBlank { "Untitled account" },
                        tint = MaterialTheme.colorScheme.error,
                    )
                },
                text = {
                    Text(
                        "It will be removed from ${entry.label.ifBlank { "this entry" }}. Everything else in the entry stays.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDeleteAccount = null
                        deleteAccount(entryId, accountId)
                    }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { confirmDeleteAccount = null }) { Text("Cancel") } },
            )
        }
    }

    if (confirmDeleteSelected) {
        val count = vm.selection.size
        AlertDialog(
            onDismissRequest = { confirmDeleteSelected = false },
            properties = SecureDialog,
            containerColor = OrbitSurfaces.dialogColor(),
            title = {
                OrbitDialogTitle(
                    title = "Delete $count ${if (count == 1) "entry" else "entries"}?",
                    glyph = OrbitGlyph.Trash,
                    subtitle = "Mass deletion",
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            text = {
                Text(
                    "Are you sure you want to delete ${if (count == 1) "this selected entry" else "these $count selected entries"}? ${if (count == 1) "Its" else "Their"} usernames, passwords, and notes will be removed from this Airlock.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteSelected = false
                    val deletedCount = vm.selection.size
                    val removed = vm.deleteSelected()
                    scope.launch {
                        val result = snackbar.showSnackbar(
                            "Deleted $deletedCount ${if (deletedCount == 1) "entry" else "entries"}",
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) vm.restoreEntries(removed)
                    }
                }) {
                    Text("Delete $count", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteSelected = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    convertPreview?.let { preview ->
        var dontShowAgain by remember(preview) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { convertPreview = null },
            properties = SecureDialog,
            containerColor = OrbitSurfaces.dialogColor(),
            title = { Text("Sort into boxes?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Found ${entriesLabel(preview.size)}: ${previewNames(preview)}.")
                    Text(
                        "Anything that couldn't be placed goes into that entry's notes, so nothing is lost. " +
                            "You can switch back to Text anytime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .toggleable(
                                value = dontShowAgain,
                                role = Role.Checkbox,
                                onValueChange = { dontShowAgain = it },
                            )
                            .padding(vertical = 2.dp),
                    ) {
                        OrbitCheckbox(
                            checked = dontShowAgain,
                            onCheckedChange = { dontShowAgain = it },
                            modifier = Modifier.size(36.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Do not show again",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (dontShowAgain) vm.setSkipBoxesPrompt(true)
                    vm.switchToBoxes(preview)
                    convertPreview = null
                }) { Text("Convert") }
            },
            dismissButton = { TextButton(onClick = { convertPreview = null }) { Text("Keep as text") } },
        )
    }
}

/** LazyColumn item index of the first entry (the title comes first). */
private const val ENTRY_ITEM_OFFSET = 1
private val OrbitGoldColor = Color(0xFFFFC21A)

/** The vivid editor accent, supplied to every template by VividEditorTheme in NoteEditorScreen. */
@Composable
@ReadOnlyComposable
private fun airlockAccentColor(): Color = MaterialTheme.colorScheme.primary

// ── Search & toolbar ─────────────────────────────────────────────────────────

@Composable
private fun AirlockSearchBar(vm: AirlockEditorViewModel, modifier: Modifier = Modifier) {
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    val hasQuery = vm.query.isNotBlank()
    val count = vm.matchCount
    val accent = airlockAccentColor()
    val shape = RoundedCornerShape(25.dp)
    val placeholder = when (vm.mode) {
        AirlockMode.BOXES -> "Search ${entriesLabel(vm.entries.count { !it.isBlank() })}"
        AirlockMode.TEXT -> "Search your list"
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(
                if (focused) 1.5.dp else 1.dp,
                if (focused) accent else MaterialTheme.colorScheme.outlineVariant,
                shape,
            )
            .padding(start = 18.dp, end = 6.dp),
    ) {
        OrbitIcon(
            OrbitGlyph.Search,
            contentDescription = null,
            size = 18.dp,
            tint = if (focused || hasQuery) accent else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BasicTextField(
            value = vm.query,
            onValueChange = vm::updateQuery,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
            // Search hides the keyboard so the results are visible; the arrows step through matches.
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
                .onFocusChanged { focused = it.isFocused },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (vm.query.isEmpty()) {
                        Text(
                            placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                            maxLines = 1,
                        )
                    }
                    inner()
                }
            },
        )
        if (hasQuery) {
            Text(
                if (count == 0) "No match" else "${vm.matchIndex + 1}/$count",
                style = MaterialTheme.typography.labelMedium,
                color = if (count == 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            IconButton(onClick = vm::previousMatch, enabled = count > 1, modifier = Modifier.size(36.dp)) {
                OrbitIcon(OrbitGlyph.Chevron, contentDescription = "Previous match", size = 18.dp, modifier = Modifier.rotate(180f))
            }
            IconButton(onClick = vm::nextMatch, enabled = count > 1, modifier = Modifier.size(36.dp)) {
                OrbitIcon(OrbitGlyph.Chevron, contentDescription = "Next match", size = 18.dp)
            }
            IconButton(
                onClick = {
                    vm.updateQuery("")
                    focusManager.clearFocus()
                },
                modifier = Modifier.size(36.dp),
            ) {
                OrbitIcon(OrbitGlyph.Close, contentDescription = "Clear search", size = 16.dp)
            }
        }
    }
}

@Composable
private fun AirlockToolbar(
    vm: AirlockEditorViewModel,
    onModeChange: (AirlockMode) -> Unit,
    onAdd: () -> Unit,
    insertEnabled: Boolean,
    onInsertLink: () -> Unit,
    isViewerMode: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val accent = airlockAccentColor()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
    ) {
        ModeToggle(vm.mode, onModeChange)
        Spacer(Modifier.weight(1f))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (vm.mode == AirlockMode.TEXT) {
                InsertToolButton(enabled = insertEnabled, onLink = onInsertLink)
            }
            if (vm.mode == AirlockMode.BOXES) {
                var sortMenuOpen by remember { mutableStateOf(false) }
                Box {
                    Surface(
                        onClick = { sortMenuOpen = true },
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text("Sort", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                            Spacer(Modifier.width(4.dp))
                            OrbitIcon(
                                OrbitGlyph.Chevron,
                                contentDescription = "Sort options",
                                size = 11.dp,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.rotate(90f),
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = sortMenuOpen,
                        onDismissRequest = { sortMenuOpen = false },
                    ) {
                        AirlockSortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = { Text(order.label) },
                                leadingIcon = {
                                    if (order == AirlockSortOrder.IMPORTANT_FIRST) {
                                        OrbitIcon(OrbitGlyph.Star, contentDescription = null, size = 16.dp, tint = OrbitGoldColor)
                                    }
                                },
                                onClick = {
                                    sortMenuOpen = false
                                    vm.sort(order)
                                },
                            )
                        }
                    }
                }
            }
            IconButton(
                onClick = { vm.maskSecrets = !vm.maskSecrets },
                modifier = Modifier.size(40.dp),
            ) {
                OrbitIcon(
                    if (vm.maskSecrets) OrbitGlyph.Eye else OrbitGlyph.EyeOff,
                    contentDescription = if (vm.maskSecrets) "Show passwords" else "Hide passwords",
                    size = 19.dp,
                )
            }
            if (vm.mode == AirlockMode.BOXES && !isViewerMode) {
                // Filled accent button: the main action on this screen.
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(accent)
                        .clickable(onClickLabel = "Add entry", role = Role.Button, onClick = onAdd),
                ) {
                    OrbitIcon(
                        OrbitGlyph.Plus,
                        contentDescription = "Add entry",
                        size = 18.dp,
                        tint = readableContentColor(accent),
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeToggle(mode: AirlockMode, onModeChange: (AirlockMode) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    val accent = airlockAccentColor()
    // Segmented pill: the selected mode is a filled accent capsule inside a soft track.
    Row(
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(3.dp)
            .selectableGroup(),
    ) {
        listOf(AirlockMode.BOXES to "Boxes", AirlockMode.TEXT to "Text").forEach { (value, label) ->
            val selected = mode == value
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) readableContentColor(accent) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(shape)
                    .selectable(selected = selected, role = Role.RadioButton) { if (!selected) onModeChange(value) }
                    .background(if (selected) accent else Color.Transparent)
                    .padding(horizontal = 18.dp, vertical = 7.dp),
            )
        }
    }
}

@Composable
private fun AirlockSelectionHeader(
    count: Int,
    allSelected: Boolean,
    onSelectAll: () -> Unit,
    onDeleteSelected: () -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 2.dp)
                .fillMaxWidth(),
        ) {
            IconButton(onClick = onClearSelection, modifier = Modifier.size(36.dp)) {
                OrbitIcon(OrbitGlyph.Close, contentDescription = "Cancel selection", size = 16.dp, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Text(
                text = "$count selected",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
            )
            TextButton(onClick = onSelectAll) {
                Text(if (allSelected) "Deselect all" else "Select all", color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            IconButton(onClick = onDeleteSelected, modifier = Modifier.size(36.dp)) {
                OrbitIcon(OrbitGlyph.Trash, contentDescription = "Delete selected", size = 18.dp, tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

// ── Boxes ────────────────────────────────────────────────────────────────────

@Composable
private fun AirlockBoxes(
    vm: AirlockEditorViewModel,
    listState: LazyListState,
    copy: (String, String) -> Unit,
    onAdd: () -> Unit,
    onImport: () -> Unit,
    onDelete: (String) -> Unit,
    onDeleteAccount: (entryId: String, accountId: String) -> Unit,
    onCustomize: (String) -> Unit,
    isViewerMode: Boolean = false,
    selectionMode: Boolean = false,
    selection: Set<String> = emptySet(),
    onToggleSelection: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    isAstronaut: Boolean = false,
) {
    val isSearching = vm.query.isNotBlank()
    val displayedEntries = remember(vm.entries, vm.query) {
        val q = vm.query.trim()
        if (q.isEmpty()) vm.entries else vm.entries.filter { it.matches(q) }
    }
    val currentMatchIndex = if (displayedEntries.isEmpty()) 0 else vm.matchIndex.coerceIn(0, displayedEntries.size - 1)

    var activeDraggedIndex by remember { mutableStateOf<Int?>(null) }
    var activeDraggedEntryId by remember { mutableStateOf<String?>(null) }
    var draggedInitialTop by remember { mutableFloatStateOf(0f) }
    var draggedOffsetY by remember { mutableFloatStateOf(0f) }
    var hasDragged by remember { mutableStateOf(false) }
    val canDragReorder = !isSearching && !isViewerMode && !selectionMode

    LaunchedEffect(vm.scrollRequest) {
        if (isSearching && displayedEntries.isNotEmpty()) {
            listState.animateScrollToItem(currentMatchIndex)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .then(
                if (canDragReorder) {
                    Modifier.pointerInput(Unit) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { offset ->
                                val touchY = offset.y
                                val item = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                                    touchY >= it.offset && touchY <= it.offset + it.size
                                }
                                if (item != null && item.index >= 0 && item.index < vm.entries.size) {
                                    activeDraggedIndex = item.index
                                    activeDraggedEntryId = vm.entries.getOrNull(item.index)?.id
                                    draggedInitialTop = item.offset.toFloat()
                                    draggedOffsetY = 0f
                                    hasDragged = false
                                }
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                if (kotlin.math.abs(dragAmount.y) > 1f || kotlin.math.abs(draggedOffsetY) > 4f) {
                                    hasDragged = true
                                }
                                draggedOffsetY += dragAmount.y
                                val currentIndex = activeDraggedIndex
                                if (currentIndex != null) {
                                    val currentY = draggedInitialTop + draggedOffsetY
                                    val targetItem = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                                        currentY >= it.offset && currentY <= it.offset + it.size
                                    }
                                    if (targetItem != null && targetItem.index >= 0 && targetItem.index < vm.entries.size) {
                                        val targetIndex = targetItem.index
                                        if (targetIndex != currentIndex) {
                                            vm.moveEntry(currentIndex, targetIndex)
                                            activeDraggedIndex = targetIndex
                                            draggedInitialTop = targetItem.offset.toFloat()
                                            draggedOffsetY = 0f
                                            hasDragged = true
                                        }
                                    }
                                }
                            },
                            onDragEnd = {
                                activeDraggedIndex = null
                                activeDraggedEntryId = null
                                draggedOffsetY = 0f
                            },
                            onDragCancel = {
                                activeDraggedIndex = null
                                activeDraggedEntryId = null
                                draggedOffsetY = 0f
                            },
                        )
                    }
                } else Modifier,
            ),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (isSearching && displayedEntries.isEmpty()) {
            item(key = "no_results") {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp),
                ) {
                    Text(
                        "No entries match \"${vm.query.trim()}\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            itemsIndexed(displayedEntries, key = { _, entry -> entry.id }) { index, entry ->
                val isBeingDragged = activeDraggedIndex == index
                EntryBox(
                    entry = entry,
                    expanded = vm.expandedId == entry.id,
                    matched = isSearching,
                    currentMatch = isSearching && index == currentMatchIndex,
                    query = if (isSearching) vm.query else "",
                    maskSecrets = vm.maskSecrets,
                    pendingFocusId = vm.pendingFocusId,
                    onConsumeFocus = vm::consumeFocus,
                    onToggleExpanded = { vm.toggleExpanded(entry.id) },
                    copy = copy,
                    onDelete = { onDelete(entry.id) },
                    onDeleteAccount = { accountId -> onDeleteAccount(entry.id, accountId) },
                    onCustomize = { onCustomize(entry.id) },
                    isAstronaut = isAstronaut,
                    isViewerMode = isViewerMode,
                    selectionMode = selectionMode,
                    selected = entry.id in selection,
                    onToggleSelected = { onToggleSelection(entry.id) },
                    onToggleImportant = { vm.toggleImportant(entry.id) },
                    modifier = if (isBeingDragged) {
                        Modifier
                            .zIndex(2f)
                            .graphicsLayer {
                                translationY = draggedOffsetY
                            }
                    } else Modifier,
                )
            }
        }
        if (!isSearching && !isViewerMode) {
            item(key = "actions") {
                val accent = airlockAccentColor()
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 10.dp)) {
                    Button(
                        onClick = onAdd,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = readableContentColor(accent)),
                        contentPadding = PaddingValues(vertical = 14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        OrbitIcon(OrbitGlyph.Plus, contentDescription = null, size = 18.dp, tint = readableContentColor(accent))
                        Text("  Add entry")
                    }
                    OutlinedButton(
                        onClick = onImport,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
                        contentPadding = PaddingValues(vertical = 14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        OrbitIcon(OrbitGlyph.Doc, contentDescription = null, size = 18.dp, tint = accent)
                        Text("  Import list")
                    }
                }
            }
        }
    }
}

@Composable
internal fun EntryBox(
    entry: AirlockEntryState,
    expanded: Boolean,
    matched: Boolean,
    currentMatch: Boolean,
    query: String,
    maskSecrets: Boolean,
    pendingFocusId: String?,
    onConsumeFocus: () -> Unit,
    onToggleExpanded: () -> Unit,
    copy: (String, String) -> Unit,
    onDelete: () -> Unit,
    onCustomize: () -> Unit,
    isAstronaut: Boolean = false,
    isViewerMode: Boolean = false,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onToggleSelected: () -> Unit = {},
    onToggleImportant: () -> Unit = {},
    modifier: Modifier = Modifier,
    onDeleteAccount: (String) -> Unit = {},
) {
    val displayThemeKey = AirlockEntryTheme.displayKey(entry.cardThemeKey, isAstronaut)
    val tokens = rememberEntryCardVisualTokens(entry.cardColorArgb, displayThemeKey)
    val border = when {
        selectionMode && selected -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        currentMatch -> BorderStroke(2.dp, tokens.currentMatchBorder)
        matched -> BorderStroke(1.dp, tokens.matchedBorder)
        expanded -> BorderStroke(1.dp, tokens.expandedBorder)
        else -> BorderStroke(1.dp, tokens.normalBorder)
    }
    val hasCustomCard = entry.cardColorArgb != null || displayThemeKey != null
    val deleteTint = if (hasCustomCard) {
        if (tokens.onCard.luminance() > 0.5f) SoftCoral else TelemetryRed
    } else {
        MaterialTheme.colorScheme.error
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = tokens.baseColor,
        contentColor = tokens.onCard,
        border = border,
        modifier = modifier,
    ) {
        Box(Modifier.fillMaxWidth()) {
            EntryCardThemeBackdrop(tokens.customTheme)
            Column {
                // Compact row: badge, name, username, and one-tap copy buttons.
                // Tap toggles open/closed; long-press opens the Customize entry menu.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            onClickLabel = if (selectionMode) (if (selected) "Deselect" else "Select") else if (expanded) "Close entry" else "Edit entry",
                            onClick = if (selectionMode) onToggleSelected else onToggleExpanded,
                        )
                        .padding(start = 16.dp, end = 10.dp, top = 14.dp, bottom = 14.dp),
                ) {
                    if (selectionMode) {
                        OrbitCheckbox(
                            checked = selected,
                            onCheckedChange = { onToggleSelected() },
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    EntryBadge(
                        label = entry.label,
                        badgeColorArgb = entry.badgeColorArgb,
                        badgeIconKey = entry.badgeIconKey,
                        accentColor = tokens.accent,
                        size = 40.dp,
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 14.dp, end = 8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (entry.isImportant) {
                                OrbitIcon(OrbitGlyph.Star, contentDescription = "Extra Important", size = 14.dp, tint = OrbitGoldColor, modifier = Modifier.padding(end = 5.dp))
                            }
                            Text(
                                highlighted(entry.label.ifBlank { "Untitled" }, query, tokens.searchHighlight),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = entry.nameWeight,
                                fontStyle = entry.nameFontStyle,
                                color = entry.nameColor(tokens),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (entry.username.isNotBlank()) {
                            Text(
                                highlighted(entry.username, query, tokens.searchHighlight),
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.onCardMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (entry.accounts.isNotEmpty()) {
                            val count = entry.accounts.size
                            // "+2" when the box has its own login too, so the total isn't misread.
                            val extra = entry.username.isNotBlank() || entry.secret.isNotEmpty()
                            Text(
                                (if (extra) "+" else "") + if (count == 1) "1 account" else "$count accounts",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.accent,
                                maxLines = 1,
                            )
                        }
                    }
                    if (!expanded) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (entry.username.isNotBlank()) {
                                CopyChip("User", "Copy username", tokens.chipBg, tokens.accent) { copy("Username", entry.username) }
                            }
                            if (entry.secret.isNotEmpty()) {
                                CopyChip("Pass", "Copy password", tokens.chipBg, tokens.accent) { copy("Password", entry.secret) }
                            }
                        }
                    }
                    // The star toggle is editing, so viewer mode keeps only the gold marker beside the name.
                    if (!selectionMode && !isViewerMode) {
                        IconButton(
                            onClick = onToggleImportant,
                            modifier = Modifier.size(36.dp),
                        ) {
                            OrbitIcon(
                                glyph = OrbitGlyph.Star,
                                contentDescription = if (entry.isImportant) "Unmark extra important" else "Mark extra important",
                                size = 17.dp,
                                tint = if (entry.isImportant) OrbitGoldColor else tokens.onCardMuted.copy(alpha = 0.45f),
                            )
                        }
                    }
                    OrbitIcon(
                        OrbitGlyph.Chevron,
                        contentDescription = null,
                        size = 16.dp,
                        tint = tokens.onCardMuted,
                        modifier = Modifier
                            .padding(horizontal = 6.dp)
                            .rotate(if (expanded) 180f else 0f),
                    )
                }

                if (expanded) {
                    val nameRequester = remember { FocusRequester() }
                    LaunchedEffect(pendingFocusId) {
                        if (pendingFocusId == entry.id) {
                            withFrameNanos { }
                            runCatching { nameRequester.requestFocus() }
                            onConsumeFocus()
                        }
                    }
                    Column(
                        Modifier
                            .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 14.dp),
                    ) {
                        HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(bottom = 16.dp))
                        MainEntryCard(
                            entry = entry,
                            expanded = entry.mainEntryExpanded,
                            onToggle = entry::toggleMainEntry,
                            tokens = tokens,
                            query = query,
                            maskSecrets = maskSecrets,
                            copy = copy,
                            nameRequester = nameRequester,
                            pendingFocusId = pendingFocusId,
                            onConsumeFocus = onConsumeFocus,
                            isViewerMode = isViewerMode,
                        )
                        if (entry.accounts.isNotEmpty()) {
                            AccountList(
                                entry = entry,
                                tokens = tokens,
                                query = query,
                                maskSecrets = maskSecrets,
                                deleteTint = deleteTint,
                                copy = copy,
                                onDeleteAccount = onDeleteAccount,
                                isViewerMode = isViewerMode,
                            )
                        } else if (!isViewerMode) {
                            Spacer(Modifier.height(8.dp))
                            AddAccountButton(tokens, onClick = entry::addAccount)
                        }
                        if (isViewerMode) {
                            Box(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                                AccentPillButton("Done", tokens, onToggleExpanded, Modifier.align(Alignment.CenterEnd))
                            }
                        } else {
                            // Delete · Customize (pen, centered) · Done
                            Box(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                                TextButton(onClick = onDelete, modifier = Modifier.align(Alignment.CenterStart)) {
                                    OrbitIcon(OrbitGlyph.Trash, contentDescription = null, size = 16.dp, tint = deleteTint)
                                    Text("  Delete", color = deleteTint, style = MaterialTheme.typography.labelLarge)
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(tokens.accent.copy(alpha = 0.14f))
                                        .border(1.dp, tokens.accent.copy(alpha = 0.35f), CircleShape)
                                        .clickable(onClickLabel = "Customize entry", role = Role.Button, onClick = onCustomize),
                                ) {
                                    OrbitIcon(
                                        glyph = OrbitGlyph.Edit,
                                        contentDescription = "Customize entry",
                                        size = 18.dp,
                                        tint = tokens.accent,
                                    )
                                }
                                AccentPillButton("Done", tokens, onToggleExpanded, Modifier.align(Alignment.CenterEnd))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MainEntryCard(
    entry: AirlockEntryState,
    expanded: Boolean,
    onToggle: () -> Unit,
    tokens: EntryCardVisualTokens,
    query: String,
    maskSecrets: Boolean,
    copy: (String, String) -> Unit,
    nameRequester: FocusRequester,
    pendingFocusId: String?,
    onConsumeFocus: () -> Unit,
    isViewerMode: Boolean = false,
) {
    val shape = RoundedCornerShape(16.dp)
    val hidden = maskSecrets && !entry.revealed
    val copyUser = { copy("Username", entry.username) }
    val copyPass = { copy("Password", entry.secret) }

    LaunchedEffect(pendingFocusId, expanded) {
        if (pendingFocusId == entry.id && expanded) {
            withFrameNanos { }
            runCatching { nameRequester.requestFocus() }
            onConsumeFocus()
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(subCardColor(tokens, expanded))
            .border(1.dp, if (expanded) tokens.expandedBorder else SolidColor(tokens.onCard.copy(alpha = 0.12f)), shape)
            .animateContentSize(OrbitMotion.standard()),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    onClickLabel = if (expanded) "Close main entry" else if (isViewerMode) "Open main entry" else "Edit main entry",
                    onClick = onToggle,
                )
                .heightIn(min = 60.dp)
                .padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        ) {
            Column(Modifier.weight(1f).padding(end = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Main entry",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.onCard,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (entry.username.isNotBlank()) {
                    Text(
                        highlighted(entry.username, query, tokens.searchHighlight),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.onCardMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!expanded) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (entry.username.isNotBlank()) {
                        CopyChip("User", "Copy username", tokens.chipBg, tokens.accent, copyUser)
                    }
                    if (entry.secret.isNotEmpty()) {
                        CopyChip("Pass", "Copy password", tokens.chipBg, tokens.accent, copyPass)
                    }
                }
            }
            OrbitIcon(
                OrbitGlyph.Chevron,
                contentDescription = null,
                size = 14.dp,
                tint = tokens.onCardMuted,
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .rotate(if (expanded) 180f else 0f),
            )
        }
        if (expanded) {
            Column(Modifier.padding(start = 16.dp, end = 10.dp, top = 2.dp, bottom = 10.dp)) {
                HorizontalDivider(color = tokens.divider)
                CompactField(
                    caption = "Name",
                    value = entry.label,
                    onValueChange = { entry.label = it },
                    placeholder = "e.g. PayPal",
                    textColor = tokens.onCard,
                    mutedColor = tokens.onCardMuted,
                    accentColor = tokens.accent,
                    capitalize = true,
                    focusRequester = nameRequester,
                    readOnly = isViewerMode,
                )
                FieldDivider(tokens.divider)
                CompactField(
                    caption = "User",
                    value = entry.username,
                    onValueChange = { entry.username = it },
                    placeholder = "Username or email",
                    textColor = tokens.onCard,
                    mutedColor = tokens.onCardMuted,
                    accentColor = tokens.accent,
                    keyboardType = KeyboardType.Email,
                    readOnly = isViewerMode,
                ) {
                    SmallIconButton(OrbitGlyph.Copy, "Copy username", tokens.onCard, copyUser)
                }
                FieldDivider(tokens.divider)
                CompactField(
                    caption = "Pass",
                    value = entry.secret,
                    onValueChange = { entry.secret = it },
                    placeholder = "Password or PIN",
                    textColor = tokens.onCard,
                    mutedColor = tokens.onCardMuted,
                    accentColor = tokens.accent,
                    masked = hidden,
                    keyboardType = KeyboardType.Password,
                    readOnly = isViewerMode,
                ) {
                    SmallIconButton(
                        if (hidden) OrbitGlyph.Eye else OrbitGlyph.EyeOff,
                        if (hidden) "Show password" else "Hide password",
                        tokens.onCard,
                    ) {
                        entry.revealed = !entry.revealed
                    }
                    SmallIconButton(OrbitGlyph.Copy, "Copy password", tokens.onCard, copyPass)
                }
                FieldDivider(tokens.divider)
                CompactField(
                    caption = "Notes",
                    value = entry.notes,
                    onValueChange = { entry.notes = it },
                    placeholder = "Optional",
                    textColor = tokens.onCard,
                    mutedColor = tokens.onCardMuted,
                    accentColor = tokens.accent,
                    singleLine = false,
                    readOnly = isViewerMode,
                    linkable = true,
                )
            }
        }
    }
}

@Composable
private fun AccountList(
    entry: AirlockEntryState,
    tokens: EntryCardVisualTokens,
    query: String,
    maskSecrets: Boolean,
    deleteTint: Color,
    copy: (String, String) -> Unit,
    onDeleteAccount: (String) -> Unit,
    isViewerMode: Boolean = false,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(top = 20.dp),
    ) {
        Text(
            "ACCOUNTS · ${entry.accounts.size}",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp,
            color = tokens.accent,
            modifier = Modifier.padding(start = 4.dp),
        )
        entry.accounts.forEach { account ->
            key(account.id) {
                AccountCard(
                    account = account,
                    expanded = entry.expandedAccountId == account.id,
                    requestFocus = entry.pendingAccountFocusId == account.id,
                    onConsumeFocus = entry::consumeAccountFocus,
                    onToggle = { entry.toggleAccount(account.id) },
                    tokens = tokens,
                    query = query,
                    maskSecrets = maskSecrets,
                    deleteTint = deleteTint,
                    copy = copy,
                    onDelete = { onDeleteAccount(account.id) },
                    isViewerMode = isViewerMode,
                )
            }
        }
        if (!isViewerMode) AddAccountButton(tokens, onClick = entry::addAccount)
    }
}

/** One login inside a box: a compact row with copy buttons that opens for editing when tapped. */
@Composable
private fun AccountCard(
    account: AirlockAccountState,
    expanded: Boolean,
    requestFocus: Boolean,
    onConsumeFocus: () -> Unit,
    onToggle: () -> Unit,
    tokens: EntryCardVisualTokens,
    query: String,
    maskSecrets: Boolean,
    deleteTint: Color,
    copy: (String, String) -> Unit,
    onDelete: () -> Unit,
    isViewerMode: Boolean = false,
) {
    val shape = RoundedCornerShape(16.dp)
    val hidden = maskSecrets && !account.revealed
    val name = account.label.trim()
    // Says whose login was copied: "Work password copied."
    val copyUser = { copy(if (name.isEmpty()) "Username" else "$name username", account.username) }
    val copyPass = { copy(if (name.isEmpty()) "Password" else "$name password", account.secret) }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(subCardColor(tokens, expanded))
            .border(1.dp, if (expanded) tokens.expandedBorder else SolidColor(tokens.onCard.copy(alpha = 0.12f)), shape)
            .animateContentSize(OrbitMotion.standard()),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    onClickLabel = if (expanded) "Close account" else if (isViewerMode) "Open account" else "Edit account",
                    onClick = onToggle,
                )
                .heightIn(min = 60.dp)
                .padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        ) {
            Column(Modifier.weight(1f).padding(end = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    highlighted(name.ifEmpty { "Untitled account" }, query, tokens.searchHighlight),
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.onCard,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (account.username.isNotBlank()) {
                    Text(
                        highlighted(account.username, query, tokens.searchHighlight),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.onCardMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!expanded) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (account.username.isNotBlank()) {
                        CopyChip("User", "Copy $name username", tokens.chipBg, tokens.accent, copyUser)
                    }
                    if (account.secret.isNotEmpty()) {
                        CopyChip("Pass", "Copy $name password", tokens.chipBg, tokens.accent, copyPass)
                    }
                }
            }
            OrbitIcon(
                OrbitGlyph.Chevron,
                contentDescription = null,
                size = 14.dp,
                tint = tokens.onCardMuted,
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .rotate(if (expanded) 180f else 0f),
            )
        }
        if (expanded) {
            val nameRequester = remember { FocusRequester() }
            LaunchedEffect(requestFocus) {
                if (requestFocus) {
                    withFrameNanos { }
                    runCatching { nameRequester.requestFocus() }
                    onConsumeFocus()
                }
            }
            Column(Modifier.padding(start = 16.dp, end = 10.dp, top = 2.dp, bottom = 8.dp)) {
                HorizontalDivider(color = tokens.divider)
                CompactField(
                    caption = "Name",
                    value = account.label,
                    onValueChange = { account.label = it },
                    placeholder = "e.g. Work or Personal",
                    textColor = tokens.onCard,
                    mutedColor = tokens.onCardMuted,
                    accentColor = tokens.accent,
                    capitalize = true,
                    focusRequester = nameRequester,
                    readOnly = isViewerMode,
                )
                FieldDivider(tokens.divider)
                CompactField(
                    caption = "User",
                    value = account.username,
                    onValueChange = { account.username = it },
                    placeholder = "Username or email",
                    textColor = tokens.onCard,
                    mutedColor = tokens.onCardMuted,
                    accentColor = tokens.accent,
                    keyboardType = KeyboardType.Email,
                    readOnly = isViewerMode,
                ) {
                    SmallIconButton(OrbitGlyph.Copy, "Copy account username", tokens.onCard, copyUser)
                }
                FieldDivider(tokens.divider)
                CompactField(
                    caption = "Pass",
                    value = account.secret,
                    onValueChange = { account.secret = it },
                    placeholder = "Password or PIN",
                    textColor = tokens.onCard,
                    mutedColor = tokens.onCardMuted,
                    accentColor = tokens.accent,
                    masked = hidden,
                    keyboardType = KeyboardType.Password,
                    readOnly = isViewerMode,
                ) {
                    SmallIconButton(
                        if (hidden) OrbitGlyph.Eye else OrbitGlyph.EyeOff,
                        if (hidden) "Show account password" else "Hide account password",
                        tokens.onCard,
                    ) {
                        account.revealed = !account.revealed
                    }
                    SmallIconButton(OrbitGlyph.Copy, "Copy account password", tokens.onCard, copyPass)
                }
                FieldDivider(tokens.divider)
                CompactField(
                    caption = "Notes",
                    value = account.notes,
                    onValueChange = { account.notes = it },
                    placeholder = "Optional",
                    textColor = tokens.onCard,
                    mutedColor = tokens.onCardMuted,
                    accentColor = tokens.accent,
                    singleLine = false,
                    readOnly = isViewerMode,
                    linkable = true,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) {
                    if (!isViewerMode) {
                        TextButton(onClick = onDelete) {
                            OrbitIcon(OrbitGlyph.Trash, contentDescription = null, size = 16.dp, tint = deleteTint)
                            Text("  Delete account", color = deleteTint, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    AccentPillButton("Done", tokens, onToggle)
                }
            }
        }
    }
}

/** Dashed-feel accent row that invites adding another login to the box. */
@Composable
private fun AddAccountButton(tokens: EntryCardVisualTokens, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(tokens.accent.copy(alpha = 0.08f))
            .border(1.dp, tokens.accent.copy(alpha = 0.32f), shape)
            .clickable(onClickLabel = "Add account", role = Role.Button, onClick = onClick),
    ) {
        OrbitIcon(OrbitGlyph.Plus, contentDescription = null, size = 16.dp, tint = tokens.accent)
        Text("  Add account", color = tokens.accent, style = MaterialTheme.typography.labelLarge)
    }
}

/** Small filled accent capsule used for "Done". */
@Composable
private fun AccentPillButton(label: String, tokens: EntryCardVisualTokens, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .background(tokens.accent.copy(alpha = 0.18f))
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 9.dp),
    ) {
        Text(label, color = tokens.accent, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Inner cards (main entry, accounts) pick up a faint accent tint, a little stronger while open,
 * so the box has colour without competing with the text.
 */
private fun subCardColor(tokens: EntryCardVisualTokens, expanded: Boolean): Color =
    lerp(tokens.onCard.copy(alpha = 0.05f), tokens.accent.copy(alpha = 0.10f), if (expanded) 0.75f else 0.45f)

@Composable
private fun CopyChip(
    text: String,
    description: String,
    backgroundColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .background(backgroundColor)
            .clickable(onClickLabel = description, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OrbitIcon(OrbitGlyph.Copy, contentDescription = null, size = 13.dp, tint = contentColor)
            Text(" $text", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = contentColor)
        }
    }
}

@Composable
private fun SmallIconButton(glyph: OrbitGlyph, description: String, tint: Color, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(38.dp)) {
        OrbitIcon(glyph, contentDescription = description, size = 18.dp, tint = tint)
    }
}

@Composable
private fun FieldDivider(color: Color) {
    HorizontalDivider(
        color = color,
        modifier = Modifier.padding(start = 68.dp),
    )
}

@Composable
private fun CompactField(
    caption: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    textColor: Color,
    mutedColor: Color,
    accentColor: Color,
    masked: Boolean = false,
    capitalize: Boolean = false,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    focusRequester: FocusRequester? = null,
    readOnly: Boolean = false,
    /** Notes fields: links can be inserted, and typed addresses become links. */
    linkable: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp),
    ) {
        Text(
            caption,
            style = MaterialTheme.typography.labelMedium,
            color = mutedColor,
            modifier = Modifier.width(68.dp),
        )
        val textStyle = MaterialTheme.typography.bodyMedium.copy(color = textColor)
        val keyboardOptions = KeyboardOptions(
            capitalization = if (capitalize) KeyboardCapitalization.Words else KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = keyboardType,
        )
        val fieldModifier = Modifier
            .weight(1f)
            .padding(vertical = 14.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        val decoration: @Composable (@Composable () -> Unit) -> Unit = { inner ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(
                        placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = mutedColor.copy(alpha = 0.65f),
                    )
                }
                inner()
            }
        }
        if (linkable && !masked) {
            LinkTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                maxLines = if (singleLine) 1 else 8,
                readOnly = readOnly,
                textStyle = textStyle,
                cursorBrush = SolidColor(accentColor),
                linkColor = accentColor,
                keyboardOptions = keyboardOptions,
                modifier = fieldModifier,
                decorationBox = decoration,
            )
        } else {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                maxLines = if (singleLine) 1 else 8,
                readOnly = readOnly,
                textStyle = textStyle,
                cursorBrush = SolidColor(accentColor),
                visualTransformation = if (masked) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = keyboardOptions,
                modifier = fieldModifier,
                decorationBox = decoration,
            )
        }
        trailing()
    }
}

@Preview(name = "Airlock Entry Cards · Dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Airlock Entry Cards · Light", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_NO)
@Composable
private fun PreviewAirlockEntryBoxes() {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val entries = remember {
        listOf(
            AirlockEntryState(
                AirlockEntry(
                    label = "GitHub",
                    username = "alex@orbit.dev",
                    secret = "s3cr3t",
                    badgeColorArgb = 0xFF4E7DFF,
                    badgeIconKey = AirlockBadgeIcon.CODE.key,
                    accounts = listOf(
                        AirlockAccount(label = "Work", username = "alex@company.com", secret = "w0rk"),
                        AirlockAccount(label = "Open source", username = "alex-oss", secret = "0ss"),
                    ),
                ),
            ),
            AirlockEntryState(
                AirlockEntry(
                    label = "Orbital Bank",
                    username = "alex@orbitpad.app",
                    secret = "hunter2",
                    badgeColorArgb = 0xFFE5A93B,
                    badgeIconKey = AirlockBadgeIcon.CARD.key,
                    cardThemeKey = AirlockEntryTheme.NEBULA.key,
                ),
            ),
            AirlockEntryState(
                AirlockEntry(
                    label = "Home Wi-Fi",
                    username = "Starship_5G",
                    secret = "pass1234",
                    badgeColorArgb = 0xFF2CB591,
                    badgeIconKey = AirlockBadgeIcon.WIFI.key,
                    cardColorArgb = 0xFFC2E8D8,
                ),
            ),
            AirlockEntryState(
                AirlockEntry(
                    label = "Gold Vault",
                    username = "supporter@orbit.app",
                    secret = "gold",
                    badgeColorArgb = 0xFFF5C96B,
                    badgeIconKey = AirlockBadgeIcon.SHIELD.key,
                    cardThemeKey = AirlockEntryTheme.ASTRONAUT_DARK.key,
                ),
            ),
        )
    }
    OrbitPadTheme(darkTheme = dark) {
        VividEditorTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(16.dp),
            ) {
                entries.forEachIndexed { idx, entry ->
                    EntryBox(
                        entry = entry,
                        expanded = idx == 0,
                        matched = false,
                        currentMatch = false,
                        query = "",
                        maskSecrets = true,
                        pendingFocusId = null,
                        onConsumeFocus = {},
                        onToggleExpanded = {},
                        copy = { _, _ -> },
                        onDelete = {},
                        onCustomize = {},
                    )
                }
            }
        }
        }
    }
}

// ── Text page ────────────────────────────────────────────────────────────────

@Composable
private fun AirlockTextPage(vm: AirlockEditorViewModel, isViewerMode: Boolean = false, modifier: Modifier = Modifier) {
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var fieldTop by remember { mutableFloatStateOf(0f) }
    val primary = airlockAccentColor()

    LaunchedEffect(vm.scrollRequest) {
        val range = vm.currentTextMatch() ?: return@LaunchedEffect
        val l = layout ?: return@LaunchedEffect
        val line = l.getLineForOffset(range.first.coerceAtMost(l.layoutInput.text.length))
        val margin = with(density) { 72.dp.toPx() }
        scroll.animateScrollTo((fieldTop + l.getLineTop(line) - margin).roundToInt().coerceAtLeast(0))
    }

    val links = vm.textState.links
    val transformation = remember(vm.maskSecrets, vm.textMatches, vm.matchIndex, primary, links) {
        LinkVisualTransformation(
            links = links,
            color = primary,
            baseDecoration = null,
            inner = AirlockTextTransformation(
                mask = vm.maskSecrets,
                matches = vm.textMatches,
                current = vm.matchIndex,
                highlight = primary.copy(alpha = 0.22f),
                currentHighlight = primary.copy(alpha = 0.5f),
            ),
        )
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 20.dp),
    ) {
        Text(
            "Paste or type in any format. Lines like “Password: …” stay hidden while masking is on. " +
                "Switch to Boxes anytime to sort it into entries.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp, bottom = 16.dp),
        )
        BasicTextField(
            value = vm.textValue,
            onValueChange = vm::updateText,
            readOnly = isViewerMode,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(primary),
            visualTransformation = transformation,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
            onTextLayout = { layout = it },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 320.dp)
                .onPlaced { fieldTop = it.positionInParent().y }
                .linkField(vm.textState, readOnly = isViewerMode),
            decorationBox = { inner ->
                Box {
                    if (vm.textValue.text.isEmpty()) {
                        Text(
                            TEXT_PLACEHOLDER,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        )
                    }
                    inner()
                }
            },
        )
        Spacer(Modifier.height(96.dp))
    }
}

private const val TEXT_PLACEHOLDER =
    "PayPal\nUsername: me@example.com\nPassword: ••••••••\n\nAmazon | me@example.com | ••••••••\n\n" +
        "Paste your old list here. Any layout works."

/** Masks password values (same length, so offsets don't move) and highlights search matches. */
private data class AirlockTextTransformation(
    val mask: Boolean,
    val matches: List<IntRange>,
    val current: Int,
    val highlight: Color,
    val currentHighlight: Color,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val shown = if (mask) {
            val chars = raw.toCharArray()
            AirlockImport.secretValueRanges(raw).forEach { range -> for (i in range) chars[i] = '•' }
            String(chars)
        } else raw
        val styled = buildAnnotatedString {
            append(shown)
            matches.forEachIndexed { i, r ->
                if (r.last < shown.length) {
                    addStyle(SpanStyle(background = if (i == current) currentHighlight else highlight), r.first, r.last + 1)
                }
            }
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }
}

// ── Import ───────────────────────────────────────────────────────────────────

@Composable
private fun ImportDialog(onDismiss: () -> Unit, onImport: (List<AirlockEntry>) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val locks = remember { (context.applicationContext as OrbitPadApp).container.locks }
    // Plain remember (not rememberSaveable): pasted passwords must never land in the saved-state bundle.
    var text by remember { mutableStateOf("") }
    var fileLoaded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val parsed = remember(text) { AirlockImport.parse(text) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { readLimited(context, uri) } }
                .onSuccess {
                    text = it
                    fileLoaded = true
                    error = null
                }
                .onFailure { error = "Couldn't read that file. Try a CSV or plain-text export under 4 MB." }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = SecureDialog,
        containerColor = OrbitSurfaces.dialogColor(),
        title = { Text("Import passwords") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Paste a list in any layout, or choose a CSV export from your browser or old password manager. " +
                        "Anything that doesn't fit a field goes into Notes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (fileLoaded) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OrbitIcon(OrbitGlyph.Doc, contentDescription = null, size = 18.dp, tint = MaterialTheme.colorScheme.primary)
                        Text("  File loaded", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            text = ""
                            fileLoaded = false
                        }) { Text("Clear") }
                    }
                } else {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        minLines = 5,
                        maxLines = 8,
                        placeholder = { Text("PayPal\nUsername: me@example.com\nPassword: …", style = MaterialTheme.typography.bodySmall) },
                        textStyle = MaterialTheme.typography.bodySmall,
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(onClick = {
                        locks.allowExternalActivity()
                        picker.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel"))
                    }) {
                        OrbitIcon(OrbitGlyph.Doc, contentDescription = null, size = 16.dp)
                        Text("  Choose a file…")
                    }
                }
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                if (parsed.isNotEmpty()) {
                    Text(
                        "Found ${entriesLabel(parsed.size)}: ${previewNames(parsed)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (fileLoaded) {
                    Text(
                        "After importing, delete the exported file. It isn't encrypted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onImport(parsed) }, enabled = parsed.isNotEmpty()) {
                Text(if (parsed.isEmpty()) "Add" else "Add ${parsed.size}")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private const val MAX_IMPORT_CHARS = 4_000_000

private fun readLimited(context: Context, uri: Uri): String {
    val input = context.contentResolver.openInputStream(uri) ?: error("No stream")
    return input.bufferedReader().use { reader ->
        val out = StringBuilder()
        val buffer = CharArray(8192)
        while (true) {
            val n = reader.read(buffer)
            if (n < 0) break
            out.appendRange(buffer, 0, n)
            require(out.length <= MAX_IMPORT_CHARS) { "File too large" }
        }
        out.toString()
    }
}

// ── Helpers ──────────────────────────────────────────────────────────────────

private fun entriesLabel(count: Int) = if (count == 1) "1 entry" else "$count entries"

private fun previewNames(entries: List<AirlockEntry>): String {
    val names = entries.map { it.label.ifBlank { it.username } }.filter { it.isNotBlank() }
    val shown = names.take(3).joinToString(", ")
    val more = names.size - 3
    return if (more > 0) "$shown and $more more" else shown.ifEmpty { "untitled entries" }
}

private fun highlighted(text: String, query: String, color: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    val q = query.trim()
    if (q.isEmpty()) return@buildAnnotatedString
    var from = 0
    while (true) {
        val at = text.indexOf(q, from, ignoreCase = true)
        if (at < 0) break
        addStyle(SpanStyle(background = color), at, at + q.length)
        from = at + q.length
    }
}
