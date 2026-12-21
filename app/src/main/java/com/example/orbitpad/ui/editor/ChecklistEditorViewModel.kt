package com.example.orbitpad.ui.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.viewModelScope
import com.example.orbitpad.di.AppContainer
import com.example.orbitpad.domain.content.CheckItem
import com.example.orbitpad.domain.content.NoteContentCodec
import com.example.orbitpad.domain.content.ChecklistDoc
import com.example.orbitpad.domain.content.ChecklistTemplate
import com.example.orbitpad.domain.content.ChecklistSection
import com.example.orbitpad.domain.content.newId
import com.example.orbitpad.domain.content.LinkMarkup
import com.example.orbitpad.domain.content.checklistBody
import com.example.orbitpad.ui.export.ExportBlock
import com.example.orbitpad.ui.export.ExportDoc
import com.example.orbitpad.ui.export.ExportFormat
import com.example.orbitpad.ui.navigation.EditorKey
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class ChecklistSectionState(
    val id: String = newId(),
    title: String = "",
    collapsed: Boolean = false,
    rows: List<CheckRowState> = listOf(CheckRowState()),
) {
    var title by mutableStateOf(title)
    var collapsed by mutableStateOf(collapsed)
    val rows = mutableStateListOf<CheckRowState>().apply {
        addAll(rows.ifEmpty { listOf(CheckRowState()) })
    }

    val totalItems: Int get() = rows.sumOf { 1 + it.subItems.size }
    val checkedItems: Int get() = rows.sumOf { (if (it.checked) 1 else 0) + it.subItems.count { s -> s.checked } }

    fun toSection(): ChecklistSection = ChecklistSection(
        id = id,
        title = title,
        collapsed = collapsed,
        items = rows.map { it.toItem() },
    )

    companion object {
        fun from(section: ChecklistSection) = ChecklistSectionState(
            id = section.id.ifBlank { newId() },
            title = section.title,
            collapsed = section.collapsed,
            rows = section.items.map(CheckRowState::from).ifEmpty { listOf(CheckRowState()) },
        )
    }
}

/**
 * Sectioned checklist (packing, prep, groceries, to-dos…) with reusable templates, bulk helpers,
 * undo/redo history, and PDF / Long-image (.png) export.
 */
@OptIn(FlowPreview::class)
class ChecklistEditorViewModel(c: AppContainer, key: EditorKey) : NoteEditorViewModel(c, key), HistoryEditor {

    val sections = mutableStateListOf<ChecklistSectionState>()

    val savedTemplates: StateFlow<List<ChecklistTemplate>> = c.settings.checklistTemplates
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Row or section title that should take keyboard focus next. */
    var pendingFocusRowId by mutableStateOf<String?>(null)
        private set
    var pendingFocusSectionId by mutableStateOf<String?>(null)
        private set

    override var canUndo by mutableStateOf(false)
        private set
    override var canRedo by mutableStateOf(false)
        private set

    private val undoStack = ArrayDeque<List<ChecklistSection>>()
    private val redoStack = ArrayDeque<List<ChecklistSection>>()
    private var settledSnapshot: List<ChecklistSection>? = null
    private var applyingHistory = false

    val totalItemCount: Int
        get() = sections.sumOf { it.totalItems }

    val checkedItemCount: Int
        get() = sections.sumOf { it.checkedItems }

    val hasContent: Boolean
        get() = sections.any { s -> s.title.isNotBlank() || s.rows.any { it.text.isNotBlank() } }

    override val exportFormats: List<ExportFormat> = listOf(
        ExportFormat.ORBIT_NOTE,
        ExportFormat.PDF,
        ExportFormat.IMAGE,
        ExportFormat.TXT,
        ExportFormat.MARKDOWN,
    )

    override suspend fun loadContent(raw: String) {
        val doc = NoteContentCodec.decodeChecklist(raw)
        sections.clear()
        sections.addAll(doc.resolvedSections().map(ChecklistSectionState::from))
        if (sections.isEmpty()) sections.add(ChecklistSectionState())
        settledSnapshot = currentSectionSnapshot()
        observeTypingForUndo()
        if (key.isNew) pendingFocusRowId = sections.first().rows.firstOrNull()?.id
    }

    private fun observeTypingForUndo() {
        viewModelScope.launch {
            snapshotFlow { currentSectionSnapshot() }
                .drop(1)
                .debounce(700.milliseconds)
                .collect { latest ->
                    if (applyingHistory) return@collect
                    val previous = settledSnapshot
                    if (previous != null && previous != latest) {
                        pushUndo(previous)
                        settledSnapshot = latest
                    }
                }
        }
    }

    override fun snapshot(): EditorSnapshot {
        val sectionModels = sections.map { it.toSection() }
        val flatItems = sectionModels.flatMap { it.items }
        return EditorSnapshot(
            content = NoteContentCodec.encodeChecklist(
                ChecklistDoc(
                    version = 2,
                    items = flatItems.ifEmpty { listOf(CheckItem()) },
                    sections = sectionModels,
                ),
            ),
            body = checklistBody(sectionModels),
        )
    }

    override fun changeFingerprint(): Any = sections.map { section ->
        listOf(
            section.id,
            section.title,
            section.collapsed,
            section.rows.map { Triple(it.id, it.text, it.checked) },
        )
    }

    override fun plainText(): String = buildString {
        sections.forEach { section ->
            if (section.title.isNotBlank()) appendLine(section.title.trim())
            section.rows.filter { it.text.isNotBlank() }.forEach { appendLine(LinkMarkup.plain(it.text).trim()) }
        }
    }.trimEnd()

    override fun exportDoc(): ExportDoc {
        val blocks = buildList {
            val nonEmptySections = sections.filter { s ->
                s.title.isNotBlank() || s.rows.any { it.text.isNotBlank() }
            }
            if (nonEmptySections.isEmpty()) {
                add(ExportBlock.Checklist(emptyList()))
            } else if (nonEmptySections.size == 1 && nonEmptySections.first().title.isBlank()) {
                add(ExportBlock.Checklist(nonEmptySections.first().rows.map { it.toItem() }))
            } else {
                nonEmptySections.forEach { section ->
                    if (section.title.isNotBlank()) {
                        add(ExportBlock.Section(section.title))
                    }
                    val items = section.rows.map { it.toItem() }.filter { it.text.isNotBlank() }
                    if (items.isNotEmpty() || section.title.isNotBlank()) {
                        add(ExportBlock.Checklist(items))
                    }
                }
            }
        }
        return ExportDoc(
            title = title,
            blocks = blocks,
            titleStyle = resolvedTitleStyle,
        )
    }

    // ── Undo / Redo ──────────────────────────────────────────────────────────

    override fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(currentSectionSnapshot())
        applySnapshot(previous)
    }

    override fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(currentSectionSnapshot())
        applySnapshot(next)
    }

    private fun currentSectionSnapshot(): List<ChecklistSection> = sections.map { it.toSection() }

    private fun recordUndoCheckpoint() {
        if (applyingHistory) return
        val before = settledSnapshot ?: currentSectionSnapshot()
        val live = currentSectionSnapshot()
        if (before != live) {
            pushUndo(before)
        }
        pushUndo(live)
        settledSnapshot = live
    }

    private fun commitPostMutationSnapshot() {
        settledSnapshot = currentSectionSnapshot()
    }

    private fun pushUndo(snapshot: List<ChecklistSection>) {
        if (undoStack.lastOrNull() == snapshot) return
        undoStack.addLast(snapshot)
        while (undoStack.size > MAX_UNDO_STEPS) undoStack.removeFirst()
        redoStack.clear()
        refreshHistoryFlags()
    }

    private fun applySnapshot(snapshot: List<ChecklistSection>) {
        applyingHistory = true
        try {
            sections.clear()
            sections.addAll(snapshot.map(ChecklistSectionState::from).ifEmpty { listOf(ChecklistSectionState()) })
            settledSnapshot = currentSectionSnapshot()
            refreshHistoryFlags()
        } finally {
            applyingHistory = false
        }
    }

    private fun refreshHistoryFlags() {
        canUndo = undoStack.isNotEmpty()
        canRedo = redoStack.isNotEmpty()
    }

    // ── Section & Row Actions ────────────────────────────────────────────────

    fun onEnter(sectionId: String, rowId: String) {
        val section = sections.firstOrNull { it.id == sectionId } ?: return
        val index = section.rows.indexOfFirst { it.id == rowId }.takeIf { it >= 0 } ?: return
        recordUndoCheckpoint()
        val next = CheckRowState()
        section.rows.add(index + 1, next)
        commitPostMutationSnapshot()
        pendingFocusRowId = next.id
    }

    fun onBackspaceWhenEmpty(sectionId: String, rowId: String) {
        val secIdx = sections.indexOfFirst { it.id == sectionId }.takeIf { it >= 0 } ?: return
        val section = sections[secIdx]
        val rowIdx = section.rows.indexOfFirst { it.id == rowId }.takeIf { it >= 0 } ?: return

        recordUndoCheckpoint()
        if (section.rows.size > 1) {
            section.rows.removeAt(rowIdx)
            commitPostMutationSnapshot()
            pendingFocusRowId = section.rows[(rowIdx - 1).coerceAtLeast(0)].id
        } else if (sections.size > 1) {
            sections.removeAt(secIdx)
            commitPostMutationSnapshot()
            val targetSection = sections[(secIdx - 1).coerceAtLeast(0)]
            targetSection.collapsed = false
            pendingFocusRowId = targetSection.rows.lastOrNull()?.id
        } else {
            val row = section.rows[rowIdx]
            row.text = ""
            row.checked = false
            row.subItems.clear()
            commitPostMutationSnapshot()
            pendingFocusRowId = row.id
        }
    }

    fun addRowToSection(sectionId: String) {
        val section = sections.firstOrNull { it.id == sectionId } ?: return
        section.collapsed = false
        recordUndoCheckpoint()
        val row = CheckRowState()
        section.rows.add(row)
        commitPostMutationSnapshot()
        pendingFocusRowId = row.id
    }

    fun addSubItemToRow(sectionId: String, parentRowId: String) {
        val section = sections.firstOrNull { it.id == sectionId } ?: return
        val parent = section.rows.firstOrNull { it.id == parentRowId } ?: return
        recordUndoCheckpoint()
        val child = parent.addSubItem()
        commitPostMutationSnapshot()
        pendingFocusRowId = child.id
    }

    fun removeSubItemFromRow(sectionId: String, parentRowId: String, childId: String) {
        val section = sections.firstOrNull { it.id == sectionId } ?: return
        val parent = section.rows.firstOrNull { it.id == parentRowId } ?: return
        recordUndoCheckpoint()
        parent.removeSubItem(childId)
        commitPostMutationSnapshot()
    }

    fun onEnterSubRow(sectionId: String, parentRowId: String, childRowId: String) {
        val section = sections.firstOrNull { it.id == sectionId } ?: return
        val parent = section.rows.firstOrNull { it.id == parentRowId } ?: return
        val index = parent.subItems.indexOfFirst { it.id == childRowId }.takeIf { it >= 0 } ?: return
        recordUndoCheckpoint()
        val next = CheckRowState()
        parent.subItems.add(index + 1, next)
        commitPostMutationSnapshot()
        pendingFocusRowId = next.id
    }

    fun onBackspaceSubRow(sectionId: String, parentRowId: String, childRowId: String) {
        val section = sections.firstOrNull { it.id == sectionId } ?: return
        val parent = section.rows.firstOrNull { it.id == parentRowId } ?: return
        val index = parent.subItems.indexOfFirst { it.id == childRowId }.takeIf { it >= 0 } ?: return
        recordUndoCheckpoint()
        parent.subItems.removeAt(index)
        commitPostMutationSnapshot()
        pendingFocusRowId = parent.subItems.getOrNull((index - 1).coerceAtLeast(0))?.id ?: parent.id
    }

    fun addSection(initialTitle: String = "") {
        recordUndoCheckpoint()
        val firstRow = CheckRowState()
        val section = ChecklistSectionState(
            title = initialTitle,
            collapsed = false,
            rows = listOf(firstRow),
        )
        sections.add(section)
        commitPostMutationSnapshot()
        if (initialTitle.isBlank()) {
            pendingFocusSectionId = section.id
        } else {
            pendingFocusRowId = firstRow.id
        }
    }

    fun focusSectionFirstRow(sectionId: String) {
        val section = sections.firstOrNull { it.id == sectionId } ?: return
        section.collapsed = false
        val first = section.rows.firstOrNull() ?: CheckRowState().also { section.rows.add(it) }
        pendingFocusRowId = first.id
    }

    fun toggleSectionCollapsed(sectionId: String) {
        val section = sections.firstOrNull { it.id == sectionId } ?: return
        section.collapsed = !section.collapsed
    }

    fun moveSection(sectionId: String, delta: Int) {
        val index = sections.indexOfFirst { it.id == sectionId }.takeIf { it >= 0 } ?: return
        val target = (index + delta).coerceIn(0, sections.lastIndex)
        if (target == index) return
        recordUndoCheckpoint()
        val moved = sections.removeAt(index)
        sections.add(target, moved)
        commitPostMutationSnapshot()
    }

    fun deleteSection(sectionId: String) {
        val index = sections.indexOfFirst { it.id == sectionId }.takeIf { it >= 0 } ?: return
        recordUndoCheckpoint()
        if (sections.size <= 1) {
            sections[0].title = ""
            sections[0].collapsed = false
            sections[0].rows.clear()
            sections[0].rows.add(CheckRowState())
        } else {
            sections.removeAt(index)
        }
        commitPostMutationSnapshot()
    }

    fun moveRowToSection(rowId: String, fromSectionId: String, targetSectionId: String) {
        if (fromSectionId == targetSectionId) return
        val from = sections.firstOrNull { it.id == fromSectionId } ?: return
        val target = sections.firstOrNull { it.id == targetSectionId } ?: return
        val rowIdx = from.rows.indexOfFirst { it.id == rowId }.takeIf { it >= 0 } ?: return
        recordUndoCheckpoint()
        val row = from.rows.removeAt(rowIdx)
        if (from.rows.isEmpty()) from.rows.add(CheckRowState())
        if (target.rows.size == 1 && target.rows.first().text.isBlank()) {
            target.rows.clear()
        }
        target.collapsed = false
        target.rows.add(row)
        commitPostMutationSnapshot()
    }

    fun uncheckSection(sectionId: String) {
        val section = sections.firstOrNull { it.id == sectionId } ?: return
        if (section.rows.none { it.checked }) return
        recordUndoCheckpoint()
        section.rows.forEach { it.checked = false }
        commitPostMutationSnapshot()
    }

    fun uncheckAll() {
        if (sections.none { s -> s.rows.any { it.checked } }) return
        recordUndoCheckpoint()
        sections.forEach { section -> section.rows.forEach { it.checked = false } }
        commitPostMutationSnapshot()
    }

    fun clearChecked() {
        if (checkedItemCount == 0) return
        recordUndoCheckpoint()
        sections.forEach { section ->
            section.rows.removeAll { it.checked && it.text.isNotBlank() }
            if (section.rows.isEmpty()) section.rows.add(CheckRowState())
        }
        commitPostMutationSnapshot()
    }

    fun moveCheckedToBottom() {
        val hasMovable = sections.any { section ->
            val firstChecked = section.rows.indexOfFirst { it.checked && it.text.isNotBlank() }
            val lastUnchecked = section.rows.indexOfLast { !it.checked && it.text.isNotBlank() }
            firstChecked in 0 until lastUnchecked
        }
        if (!hasMovable) return
        recordUndoCheckpoint()
        sections.forEach { section ->
            val unchecked = section.rows.filter { !it.checked && it.text.isNotBlank() }
            val checked = section.rows.filter { it.checked && it.text.isNotBlank() }
            val blanks = section.rows.filter { it.text.isBlank() }
            section.rows.clear()
            section.rows.addAll(unchecked)
            section.rows.addAll(checked)
            if (section.rows.isEmpty() || blanks.isNotEmpty()) {
                if (section.rows.isEmpty()) section.rows.add(CheckRowState())
            }
        }
        commitPostMutationSnapshot()
    }

    // ── Reusable List Templates ──────────────────────────────────────────────

    /**
     * Captures the current sectioned list as a reusable template (items reset to unchecked).
     * Returns true if saved, false if there was nothing meaningful to save.
     */
    fun saveCurrentAsTemplate(name: String): Boolean {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return false
        val capturedSections = sections.mapNotNull { section ->
            val items = section.rows
                .filter { it.text.isNotBlank() }
                .map { CheckItem(id = newId(), text = it.text.trim(), checked = false) }
            if (section.title.isBlank() && items.isEmpty()) {
                null
            } else {
                ChecklistSection(
                    id = newId(),
                    title = section.title.trim(),
                    collapsed = false,
                    items = items.ifEmpty { listOf(CheckItem()) },
                )
            }
        }
        if (capturedSections.isEmpty()) return false
        val template = ChecklistTemplate(
            id = newId(),
            name = cleanName,
            sections = capturedSections,
        )
        val updated = listOf(template) + savedTemplates.value
        viewModelScope.launch { c.settings.setChecklistTemplates(updated) }
        return true
    }

    /**
     * Loads a saved [template] into the current note either by replacing the current list
     * or appending its sections on the fly.
     */
    fun applyTemplate(template: ChecklistTemplate, replaceExisting: Boolean) {
        val freshSections = template.sections.map { section ->
            ChecklistSection(
                id = newId(),
                title = section.title,
                collapsed = false,
                items = section.items
                    .map { item -> CheckItem(id = newId(), text = item.text, checked = false) }
                    .ifEmpty { listOf(CheckItem()) },
            )
        }.ifEmpty { listOf(ChecklistSection()) }

        recordUndoCheckpoint()
        if (replaceExisting || !hasContent) {
            sections.clear()
            sections.addAll(freshSections.map(ChecklistSectionState::from))
            if (title.isBlank()) updateTitle(template.name)
        } else {
            sections.addAll(freshSections.map(ChecklistSectionState::from))
        }
        commitPostMutationSnapshot()
        pendingFocusRowId = sections.lastOrNull()?.rows?.firstOrNull()?.id
    }

    fun deleteTemplate(templateId: String) {
        val updated = savedTemplates.value.filterNot { it.id == templateId }
        viewModelScope.launch { c.settings.setChecklistTemplates(updated) }
    }

    fun consumeFocus() {
        pendingFocusRowId = null
        pendingFocusSectionId = null
    }

    private companion object {
        const val MAX_UNDO_STEPS = 40
    }
}
