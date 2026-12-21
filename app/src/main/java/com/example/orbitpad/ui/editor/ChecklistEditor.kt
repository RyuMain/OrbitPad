package com.example.orbitpad.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitMotion
import com.example.orbitpad.ui.components.OrbitSurfaces
import com.example.orbitpad.ui.editor.links.LinkDockHost

private val CardShape = RoundedCornerShape(18.dp)
private val ChipShape = RoundedCornerShape(999.dp)

/**
 * Sectioned checklist: progress bar, collapsible sections with inline names
 * and completion counts, spreadsheet checklist rows, quick section/bulk controls, and full
 * keyboard Enter/Backspace flow.
 */
@Composable
fun ChecklistEditor(
    vm: ChecklistEditorViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    isViewerMode: Boolean = false,
) {
    val rowRequesters = remember { HashMap<String, FocusRequester>() }
    val sectionRequesters = remember { HashMap<String, FocusRequester>() }

    LaunchedEffect(vm.pendingFocusRowId, vm.pendingFocusSectionId) {
        val targetRow = vm.pendingFocusRowId
        if (targetRow != null) {
            rowRequesters[targetRow]?.let {
                it.requestFocus()
                vm.consumeFocus()
            }
            return@LaunchedEffect
        }
        val targetSection = vm.pendingFocusSectionId
        if (targetSection != null) {
            sectionRequesters[targetSection]?.let {
                it.requestFocus()
                vm.consumeFocus()
            }
        }
    }

    LinkDockHost(
        isViewerMode = isViewerMode,
        modifier = modifier
            .fillMaxSize()
            .padding(contentPadding)
            .consumeWindowInsets(contentPadding)
            .imePadding(),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            NoteTitleField(
                value = vm.title,
                onValueChange = vm::updateTitle,
                titleStyle = vm.titleStyle,
                onTitleStyleChange = vm::updateTitleStyle,
                onDone = {
                    vm.sections.firstOrNull()?.rows?.firstOrNull()?.let { rowRequesters[it.id]?.requestFocus() }
                },
                readOnly = isViewerMode,
            )

            Spacer(Modifier.height(14.dp))
            ListSummaryHeader(
                totalItems = vm.totalItemCount,
                checkedItems = vm.checkedItemCount,
                onAddSection = { vm.addSection() },
                onClearChecked = vm::clearChecked,
                isViewerMode = isViewerMode,
            )

            Spacer(Modifier.height(20.dp))

            Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                vm.sections.forEachIndexed { sectionIndex, section ->
                    key(section.id) {
                        val secRequester = remember { FocusRequester() }.also { sectionRequesters[section.id] = it }
                        ChecklistSectionView(
                            section = section,
                            sectionIndex = sectionIndex,
                            sectionCount = vm.sections.size,
                            allSections = vm.sections,
                            sectionRequester = secRequester,
                            rowRequesters = rowRequesters,
                            onFocusFirstRow = { vm.focusSectionFirstRow(section.id) },
                            onToggleCollapsed = { vm.toggleSectionCollapsed(section.id) },
                            onAddItem = { vm.addRowToSection(section.id) },
                            onAddSubItem = { parentRowId -> vm.addSubItemToRow(section.id, parentRowId) },
                            onEnterRow = { rowId -> vm.onEnter(section.id, rowId) },
                            onBackspaceRow = { rowId -> vm.onBackspaceWhenEmpty(section.id, rowId) },
                            onEnterSubRow = { parentRowId, childRowId -> vm.onEnterSubRow(section.id, parentRowId, childRowId) },
                            onBackspaceSubRow = { parentRowId, childRowId -> vm.onBackspaceSubRow(section.id, parentRowId, childRowId) },
                            onMoveSection = { delta -> vm.moveSection(section.id, delta) },
                            onUncheckSection = { vm.uncheckSection(section.id) },
                            onDeleteSection = { vm.deleteSection(section.id) },
                            onMoveRowToSection = { rowId, targetId -> vm.moveRowToSection(rowId, section.id, targetId) },
                            isViewerMode = isViewerMode,
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            if (!isViewerMode) {
                AddSectionButton(onClick = { vm.addSection() })
            }
            Spacer(Modifier.height(120.dp))
        }
    }
}

@Composable
private fun ListSummaryHeader(
    totalItems: Int,
    checkedItems: Int,
    onAddSection: () -> Unit,
    onClearChecked: () -> Unit,
    isViewerMode: Boolean = false,
) {
    val progress by animateFloatAsState(
        targetValue = if (totalItems > 0) checkedItems.toFloat() / totalItems else 0f,
        animationSpec = OrbitMotion.standard(),
        label = "listProgress",
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = when {
                    totalItems == 0 -> "Ready for items"
                    checkedItems == totalItems -> "All $totalItems checked"
                    else -> "$checkedItems of $totalItems checked"
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (totalItems > 0 && checkedItems == totalItems) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.weight(1f),
            )

            if (!isViewerMode) {
                if (checkedItems > 0) {
                    ActionChip(
                        glyph = OrbitGlyph.Trash,
                        label = "Clear done",
                        onClick = onClearChecked,
                        emphasized = false,
                    )
                }
                ActionChip(
                    glyph = OrbitGlyph.Plus,
                    label = "Section",
                    onClick = onAddSection,
                    emphasized = true,
                )
            }
        }

        if (totalItems > 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}

@Composable
private fun ActionChip(
    glyph: OrbitGlyph,
    label: String,
    onClick: () -> Unit,
    emphasized: Boolean,
) {
    val container = if (emphasized) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
    }
    val border = if (emphasized) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val content = if (emphasized) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        onClick = onClick,
        shape = ChipShape,
        color = container,
        border = BorderStroke(1.dp, border),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            OrbitIcon(glyph, contentDescription = null, size = 13.dp, tint = content)
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = content)
        }
    }
}

@Composable
private fun ChecklistSectionView(
    section: ChecklistSectionState,
    sectionIndex: Int,
    sectionCount: Int,
    allSections: List<ChecklistSectionState>,
    sectionRequester: FocusRequester,
    rowRequesters: HashMap<String, FocusRequester>,
    onFocusFirstRow: () -> Unit,
    onToggleCollapsed: () -> Unit,
    onAddItem: () -> Unit,
    onAddSubItem: (parentRowId: String) -> Unit,
    onEnterRow: (String) -> Unit,
    onBackspaceRow: (String) -> Unit,
    onEnterSubRow: (parentRowId: String, childRowId: String) -> Unit,
    onBackspaceSubRow: (parentRowId: String, childRowId: String) -> Unit,
    onMoveSection: (Int) -> Unit,
    onUncheckSection: () -> Unit,
    onDeleteSection: () -> Unit,
    onMoveRowToSection: (rowId: String, targetSectionId: String) -> Unit,
    isViewerMode: Boolean = false,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (section.collapsed) -90f else 0f,
        animationSpec = OrbitMotion.standard(durationMillis = 200),
        label = "sectionChevron",
    )
    val total = section.totalItems
    val checked = section.checkedItems
    val allDone = total > 0 && checked == total

    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        // Flat, clean Section header bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 2.dp, end = 2.dp, top = 2.dp, bottom = 6.dp),
        ) {
            IconButton(
                onClick = onToggleCollapsed,
                modifier = Modifier.size(34.dp),
            ) {
                OrbitIcon(
                    glyph = OrbitGlyph.Chevron,
                    contentDescription = if (section.collapsed) "Expand section" else "Collapse section",
                    size = 15.dp,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.rotate(chevronRotation),
                )
            }

            BasicTextField(
                value = section.title,
                onValueChange = { section.title = it.replace("\n", "") },
                readOnly = isViewerMode,
                enabled = !isViewerMode,
                singleLine = true,
                textStyle = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = if (allDone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(onNext = { onFocusFirstRow() }),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(sectionRequester)
                    .padding(vertical = 6.dp),
                decorationBox = { inner ->
                    Box {
                        // Viewer mode drops the "type a name" hint for a lone unnamed section.
                        if (section.title.isEmpty() && !(isViewerMode && sectionCount == 1)) {
                            Text(
                                text = if (sectionCount == 1) {
                                    "Section (optional, e.g. Produce, Prep…)"
                                } else {
                                    "Section ${sectionIndex + 1}"
                                },
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                },
            )

            if (total > 0) {
                Surface(
                    shape = ChipShape,
                    color = if (allDone) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)
                    },
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) {
                    Text(
                        text = "$checked/$total",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (allDone) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            if (!isViewerMode) Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.size(34.dp),
                ) {
                    Text(
                        text = "•••",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    shape = RoundedCornerShape(16.dp),
                    containerColor = OrbitSurfaces.dialogColor(),
                    border = OrbitSurfaces.panelBorder(),
                ) {
                    DropdownMenuItem(
                        text = { Text("Add item") },
                        leadingIcon = { OrbitIcon(OrbitGlyph.Plus, contentDescription = null, size = 16.dp) },
                        onClick = {
                            menuOpen = false
                            onAddItem()
                        },
                    )
                    if (sectionCount > 1 && sectionIndex > 0) {
                        DropdownMenuItem(
                            text = { Text("Move section up") },
                            leadingIcon = {
                                OrbitIcon(
                                    OrbitGlyph.Chevron,
                                    contentDescription = null,
                                    size = 16.dp,
                                    modifier = Modifier.rotate(180f),
                                )
                            },
                            onClick = {
                                menuOpen = false
                                onMoveSection(-1)
                            },
                        )
                    }
                    if (sectionCount > 1 && sectionIndex < sectionCount - 1) {
                        DropdownMenuItem(
                            text = { Text("Move section down") },
                            leadingIcon = { OrbitIcon(OrbitGlyph.Chevron, contentDescription = null, size = 16.dp) },
                            onClick = {
                                menuOpen = false
                                onMoveSection(1)
                            },
                        )
                    }
                    if (checked > 0) {
                        DropdownMenuItem(
                            text = { Text("Uncheck section") },
                            leadingIcon = { OrbitIcon(OrbitGlyph.Undo, contentDescription = null, size = 16.dp) },
                            onClick = {
                                menuOpen = false
                                onUncheckSection()
                            },
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (sectionCount > 1) "Delete section" else "Clear section",
                                color = MaterialTheme.colorScheme.error,
                            )
                        },
                        leadingIcon = {
                            OrbitIcon(
                                OrbitGlyph.Trash,
                                contentDescription = null,
                                size = 16.dp,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = {
                            menuOpen = false
                            onDeleteSection()
                        },
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = !section.collapsed,
            enter = expandVertically(OrbitMotion.enter()) + fadeIn(OrbitMotion.enter()),
            exit = shrinkVertically(OrbitMotion.exit()) + fadeOut(OrbitMotion.exit()),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
            ) {
                section.rows.forEachIndexed { index, row ->
                    key(row.id) {
                        val requester = remember { FocusRequester() }.also { rowRequesters[row.id] = it }
                        var rowFocused by remember { mutableStateOf(false) }
                        var moveMenuOpen by remember { mutableStateOf(false) }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                        ChecklistRow(
                            row = row,
                            focusRequester = requester,
                            onEnter = { onEnterRow(row.id) },
                            onBackspaceWhenEmpty = { onBackspaceRow(row.id) },
                            placeholder = if (index == 0) "Add an item" else null,
                            gridStyle = false,
                            onFocusChange = { rowFocused = it },
                            isViewerMode = isViewerMode,
                            trailingContent = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    if (!isViewerMode && (rowFocused || row.subItems.isNotEmpty())) {
                                        Surface(
                                            onClick = { onAddSubItem(row.id) },
                                            shape = ChipShape,
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                            ) {
                                                OrbitIcon(OrbitGlyph.Plus, contentDescription = "Add sub-item", size = 11.dp, tint = MaterialTheme.colorScheme.primary)
                                                Spacer(Modifier.width(3.dp))
                                                Text("Sub-item", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                    }
                                    if (!isViewerMode && sectionCount > 1 && (rowFocused || moveMenuOpen)) {
                                        Box {
                                            IconButton(
                                                onClick = { moveMenuOpen = true },
                                                modifier = Modifier.size(32.dp),
                                            ) {
                                                OrbitIcon(
                                                    OrbitGlyph.Forward,
                                                    contentDescription = "Move item to another section",
                                                    size = 14.dp,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = moveMenuOpen,
                                                onDismissRequest = { moveMenuOpen = false },
                                                shape = RoundedCornerShape(16.dp),
                                                containerColor = OrbitSurfaces.dialogColor(),
                                                border = OrbitSurfaces.panelBorder(),
                                            ) {
                                                allSections.forEachIndexed { targetIndex, target ->
                                                    if (target.id != section.id) {
                                                        val label = target.title.ifBlank { "Section ${targetIndex + 1}" }
                                                        DropdownMenuItem(
                                                            text = { Text("Move to $label", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                            onClick = {
                                                                moveMenuOpen = false
                                                                onMoveRowToSection(row.id, target.id)
                                                            },
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                        )

                        if (row.subItems.isNotEmpty()) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 28.dp, top = 2.dp, bottom = 4.dp),
                            ) {
                                row.subItems.forEach { subRow ->
                                    key(subRow.id) {
                                        val subRequester = remember { FocusRequester() }.also { rowRequesters[subRow.id] = it }
                                        ChecklistRow(
                                            row = subRow,
                                            focusRequester = subRequester,
                                            onEnter = { onEnterSubRow(row.id, subRow.id) },
                                            onBackspaceWhenEmpty = { onBackspaceSubRow(row.id, subRow.id) },
                                            placeholder = "Sub-item",
                                            gridStyle = false,
                                            isViewerMode = isViewerMode,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                if (!isViewerMode) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Start,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button, onClickLabel = "Add item", onClick = onAddItem)
                            .padding(horizontal = 10.dp, vertical = 14.dp),
                    ) {
                        OrbitIcon(OrbitGlyph.Plus, contentDescription = null, size = 16.dp, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text("Add item", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun AddSectionButton(onClick: () -> Unit) {
    // Accent-tinted row, matching the Airlock's "Add account".
    Surface(
        onClick = onClick,
        shape = CardShape,
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
        ) {
            OrbitIcon(OrbitGlyph.Plus, contentDescription = null, size = 16.dp, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Add section",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
