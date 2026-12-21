package com.example.orbitpad.ui.editor.standard

import android.net.Uri
import androidx.compose.runtime.getValue
import com.example.orbitpad.domain.content.HighlightPalette
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.lifecycle.viewModelScope
import com.example.orbitpad.di.AppContainer
import com.example.orbitpad.domain.content.Block
import com.example.orbitpad.domain.content.ChecklistBlock
import com.example.orbitpad.domain.content.DividerBlock
import com.example.orbitpad.domain.content.ImageBlock
import com.example.orbitpad.domain.content.LinkMarkup
import com.example.orbitpad.domain.content.NoteAlignment
import com.example.orbitpad.domain.content.NoteContentCodec
import com.example.orbitpad.domain.content.NoteFont
import com.example.orbitpad.domain.content.PageBreakBlock
import com.example.orbitpad.domain.content.StandardBackground
import com.example.orbitpad.domain.content.StandardDoc
import com.example.orbitpad.domain.content.TextBlock
import com.example.orbitpad.domain.content.TitleStyle
import com.example.orbitpad.domain.content.checklistLines
import com.example.orbitpad.domain.content.newId
import com.example.orbitpad.ui.editor.CheckRowState
import com.example.orbitpad.ui.editor.EditorSnapshot
import com.example.orbitpad.ui.editor.FocusTarget
import com.example.orbitpad.ui.editor.HistoryEditor
import com.example.orbitpad.ui.editor.NoteEditorViewModel
import com.example.orbitpad.ui.export.ExportBlock
import com.example.orbitpad.ui.export.ExportDoc
import com.example.orbitpad.ui.navigation.EditorKey
import com.mohamedrejeb.richeditor.model.RichTextState
import android.os.SystemClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/** Live (editable) form of a [Block]. */
sealed interface EditorBlock {
    val id: String
}

class TextEditorBlock(override val id: String, val state: RichTextState) : EditorBlock
class ChecklistEditorBlock(override val id: String, val rows: MutableList<CheckRowState>) : EditorBlock
class DividerEditorBlock(override val id: String) : EditorBlock
class ImageEditorBlock(override val id: String, val path: String) : EditorBlock
class PageBreakEditorBlock(override val id: String) : EditorBlock

/**
 * Standard rich-text note: a vertical stack of blocks (rich text, checklists, images,
 * dividers, page breaks), whole-note alignment and font, and snapshot-based undo/redo.
 */
class StandardEditorViewModel(c: AppContainer, key: EditorKey) : NoteEditorViewModel(c, key), HistoryEditor {

    val blocks = mutableStateListOf<EditorBlock>()

    var alignment by mutableStateOf(NoteAlignment.LEFT)
        private set
    var font by mutableStateOf(NoteFont.SANS)
        private set
    var background by mutableStateOf(StandardBackground.DEFAULT)
        private set

    private var _activeTextBlockId by mutableStateOf<String?>(null)

    /** Text block the formatting tools act on (last focused). */
    var activeTextBlockId: String?
        get() = _activeTextBlockId
        set(value) {
            _activeTextBlockId = value
            if (value != null) {
                activeChecklistBlockId = null
                activeChecklistRowId = null
            }
        }

    /** Checklist block and row currently focused, if any. */
    var activeChecklistBlockId by mutableStateOf<String?>(null)
        private set
    var activeChecklistRowId by mutableStateOf<String?>(null)
        private set

    /** True while keyboard focus is inside a checklist row rather than the title or a text block. */
    val inChecklist: Boolean
        get() = !titleFocused &&
            activeChecklistBlockId != null &&
            blocks.any { it is ChecklistEditorBlock && it.id == activeChecklistBlockId }

    /** True when the note title was the last focused field, so Toolbox formats the title. */
    var titleFocused by mutableStateOf(false)

    /** Non-text block showing its remove control. */
    var selectedBlockId by mutableStateOf<String?>(null)

    var pendingFocus by mutableStateOf<FocusTarget?>(null)
        private set

    override var canUndo by mutableStateOf(false)
        private set
    override var canRedo by mutableStateOf(false)
        private set

    private val history = mutableListOf<StandardDoc>()
    private var historyIndex = 0

    // ── Load / save ──────────────────────────────────────────────────────────

    override suspend fun loadContent(raw: String) {
        applyDoc(NoteContentCodec.decodeStandard(raw))
        history.clear()
        history += buildDoc()
        historyIndex = 0
        updateHistoryFlags()
        if (key.isNew) {
            blocks.firstOrNull()?.let {
                activeTextBlockId = it.id
                pendingFocus = FocusTarget(it.id)
            }
        }
        trackHistory()
    }

    override fun snapshot(): EditorSnapshot {
        val doc = buildDoc()
        return EditorSnapshot(
            content = NoteContentCodec.encodeStandard(doc),
            body = plainText(),
            media = blocks.filterIsInstance<ImageEditorBlock>().mapTo(HashSet()) { it.path },
        )
    }

    override fun changeFingerprint(): Any = listOf(
        alignment,
        font,
        background,
        blocks.map { block ->
            when (block) {
                is TextEditorBlock -> block.state.annotatedString
                is ChecklistEditorBlock -> block.rows.map { it.text to it.checked }
                else -> block.id
            }
        },
    )

    override fun plainText(): String = blocks.mapNotNull { block ->
        when (block) {
            is TextEditorBlock -> block.state.annotatedString.text
            is ChecklistEditorBlock -> checklistLines(block.rows.map { it.toItem() }).joinToString("\n")
            is ImageEditorBlock -> null
            is DividerEditorBlock -> null
            is PageBreakEditorBlock -> null
        }
    }.filter { it.isNotBlank() }.joinToString("\n")

    override fun exportDoc() = ExportDoc(
        title = title,
        blocks = blocks.map { block ->
            when (block) {
                is TextEditorBlock -> ExportBlock.Text(block.state.annotatedString, block.state.toMarkdown())
                is ChecklistEditorBlock -> ExportBlock.Checklist(block.rows.map { it.toItem() })
                is DividerEditorBlock -> ExportBlock.Divider
                is ImageEditorBlock -> ExportBlock.Image(block.path)
                is PageBreakEditorBlock -> ExportBlock.PageBreak
            }
        },
    )

    private fun buildDoc() = StandardDoc(
        blocks = blocks.map { block ->
            when (block) {
                is TextEditorBlock -> TextBlock(block.id, block.state.toHtml())
                is ChecklistEditorBlock -> ChecklistBlock(block.id, block.rows.map { it.toItem() })
                is DividerEditorBlock -> DividerBlock(block.id)
                is ImageEditorBlock -> ImageBlock(block.id, block.path)
                is PageBreakEditorBlock -> PageBreakBlock(block.id)
            }
        },
        alignment = alignment,
        font = font,
        background = background,
    )

    private fun applyDoc(doc: StandardDoc) {
        alignment = doc.alignment
        font = doc.font
        background = doc.background
        blocks.clear()
        blocks.addAll(
            doc.blocks.map { block ->
                when (block) {
                    is TextBlock -> TextEditorBlock(block.id, richText(block.html))
                    is ChecklistBlock -> ChecklistEditorBlock(
                        block.id,
                        mutableStateListOf<CheckRowState>().apply { addAll(block.items.map(CheckRowState::from)) },
                    )
                    is DividerBlock -> DividerEditorBlock(block.id)
                    is ImageBlock -> ImageEditorBlock(block.id, block.path)
                    is PageBreakBlock -> PageBreakEditorBlock(block.id)
                }
            },
        )
        normalize()
    }

    // upgradeHtml swaps old pastel highlights for the current highlighter inks.
    private fun richText(html: String) =
        RichTextState().apply { if (html.isNotBlank()) setHtml(HighlightPalette.upgradeHtml(html)) }

    /** Always start and end with a text block, and never leave two text blocks adjacent. */
    private fun normalize() {
        var i = 1
        while (i < blocks.size) {
            val prev = blocks[i - 1]
            val cur = blocks[i]
            if (prev is TextEditorBlock && cur is TextEditorBlock) {
                mergeInto(prev, cur)
                blocks.removeAt(i)
            } else {
                i++
            }
        }
        if (blocks.firstOrNull() !is TextEditorBlock) blocks.add(0, TextEditorBlock(newId(), RichTextState()))
        if (blocks.last() !is TextEditorBlock) blocks.add(TextEditorBlock(newId(), RichTextState()))
    }

    private fun mergeInto(target: TextEditorBlock, other: TextEditorBlock) {
        val otherText = other.state.annotatedString.text
        if (otherText.isEmpty()) return
        if (target.state.annotatedString.text.isEmpty()) {
            target.state.setHtml(other.state.toHtml())
        } else {
            target.state.setHtml(target.state.toHtml() + other.state.toHtml())
        }
    }

    // ── Undo / redo ──────────────────────────────────────────────────────────

    /** Uptime of the first edit not yet captured in [history], or 0 when everything is committed. */
    private var pendingSince = 0L

    /**
     * Records an undo step once edits pause for [HISTORY_PAUSE_MS], and during a long unbroken
     * burst at least every [HISTORY_MAX_BURST_MS], so one Undo never wipes minutes of typing.
     */
    private fun trackHistory() = viewModelScope.launch {
        snapshotFlow { changeFingerprint() }
            .drop(1)
            .collectLatest {
                val now = SystemClock.uptimeMillis()
                if (pendingSince == 0L) pendingSince = now
                if (now - pendingSince < HISTORY_MAX_BURST_MS) delay(HISTORY_PAUSE_MS.milliseconds)
                commitHistory()
            }
    }

    private fun commitHistory() {
        pendingSince = 0L
        val doc = buildDoc()
        if (doc == history[historyIndex]) return
        while (history.lastIndex > historyIndex) history.removeAt(history.lastIndex)
        history += doc
        if (history.size > MAX_HISTORY) history.removeAt(0)
        historyIndex = history.lastIndex
        updateHistoryFlags()
    }

    override fun undo() {
        commitHistory() // capture any edit still inside the debounce window
        if (historyIndex == 0) return
        historyIndex--
        restoreHistory()
    }

    override fun redo() {
        if (historyIndex >= history.lastIndex) return
        historyIndex++
        restoreHistory()
    }

    /**
     * Rebuilds the blocks from history, keeping the user in the block they were editing (when it
     * still exists) with the cursor near where it was, so Undo doesn't drop focus or the keyboard.
     */
    private fun restoreHistory() {
        val previousId = activeTextBlockId
        val previousChecklistId = activeChecklistBlockId
        val previousRowId = activeChecklistRowId
        val previousCursor = (blocks.firstOrNull { it.id == previousId } as? TextEditorBlock)?.state?.selection?.max
        applyDoc(history[historyIndex])
        selectedBlockId = null
        val targetChecklist = if (previousChecklistId != null) {
            blocks.firstOrNull { it.id == previousChecklistId } as? ChecklistEditorBlock
        } else {
            null
        }
        if (targetChecklist != null) {
            val targetRow = targetChecklist.rows.firstOrNull { it.id == previousRowId }
                ?: targetChecklist.rows.firstOrNull()
            if (targetRow != null) {
                activeChecklistBlockId = targetChecklist.id
                activeChecklistRowId = targetRow.id
                pendingFocus = FocusTarget(targetChecklist.id, targetRow.id)
            } else {
                activeChecklistBlockId = null
                activeChecklistRowId = null
            }
        } else {
            val target = blocks.firstOrNull { it.id == previousId } as? TextEditorBlock
            if (target != null && previousCursor != null) {
                val len = target.state.annotatedString.text.length
                target.state.selection = TextRange(previousCursor.coerceIn(0, len))
                activeTextBlockId = target.id
                pendingFocus = FocusTarget(target.id)
            } else {
                activeTextBlockId = null
                activeChecklistBlockId = null
                activeChecklistRowId = null
            }
        }
        updateHistoryFlags()
    }

    private fun updateHistoryFlags() {
        canUndo = historyIndex > 0
        canRedo = historyIndex < history.lastIndex
    }

    // ── Focus tracking ───────────────────────────────────────────────────────

    fun onTitleFocused() {
        titleFocused = true
        selectedBlockId = null
    }

    fun onTextBlockFocused(blockId: String) {
        titleFocused = false
        activeTextBlockId = blockId
        selectedBlockId = null
        textBlockFocused = true
    }

    fun onTextBlockBlurred(blockId: String) {
        if (activeTextBlockId == blockId) textBlockFocused = false
    }

    /** True while a rich-text block (not the title or a checklist row) has keyboard focus. */
    var textBlockFocused by mutableStateOf(false)
        private set

    fun onChecklistRowFocused(blockId: String, rowId: String) {
        titleFocused = false
        activeChecklistBlockId = blockId
        activeChecklistRowId = rowId
        selectedBlockId = null
    }

    // ── Formatting (acts on the active text block) ───────────────────────────

    private val activeState: RichTextState?
        get() = (blocks.firstOrNull { it.id == activeTextBlockId } as? TextEditorBlock)?.state
            ?: blocks.filterIsInstance<TextEditorBlock>().lastOrNull()?.state

    val isBold: Boolean get() = !inChecklist && activeState?.currentSpanStyle?.fontWeight == FontWeight.Bold
    val isItalic: Boolean get() = !inChecklist && activeState?.currentSpanStyle?.fontStyle == FontStyle.Italic
    val isUnderline: Boolean
        get() = !inChecklist && activeState?.currentSpanStyle?.textDecoration?.contains(TextDecoration.Underline) == true
    val isStrikethrough: Boolean
        get() = !inChecklist && activeState?.currentSpanStyle?.textDecoration?.contains(TextDecoration.LineThrough) == true
    val isBulletList: Boolean get() = !inChecklist && activeState?.isUnorderedList == true
    val isNumberedList: Boolean get() = !inChecklist && activeState?.isOrderedList == true

    /** Text currently selected in the active block (empty when the cursor is collapsed). */
    val selectedBodyText: String
        get() {
            if (titleFocused || inChecklist) return ""
            val state = activeState ?: return ""
            if (state.selection.collapsed) return ""
            val text = state.annotatedString.text
            return text.substring(state.selection.min.coerceIn(0, text.length), state.selection.max.coerceIn(0, text.length))
        }
    val currentTextColor: Color get() = if (inChecklist) Color.Unspecified else (activeState?.currentSpanStyle?.color ?: Color.Unspecified)
    val currentHighlight: Color get() = if (inChecklist) Color.Unspecified else (activeState?.currentSpanStyle?.background ?: Color.Unspecified)

    val activeBold: Boolean get() = if (titleFocused) resolvedTitleStyle.bold else isBold
    val activeUnderline: Boolean get() = if (titleFocused) resolvedTitleStyle.underline else isUnderline
    val activeTextColor: Color
        get() = if (titleFocused) resolvedTitleStyle.textColorArgb?.let(::Color) ?: Color.Unspecified else currentTextColor
    val activeHighlight: Color
        get() = if (titleFocused) resolvedTitleStyle.highlightArgb?.let(::Color) ?: Color.Unspecified else currentHighlight
    val activeFont: NoteFont get() = if (titleFocused) resolvedTitleStyle.font else font

    fun toggleBold() {
        if (titleFocused) {
            updateTitleStyle(titleStyle.copy(bold = !resolvedTitleStyle.bold))
            return
        }
        if (inChecklist) return
        activeState?.toggleSpanStyle(SpanStyle(fontWeight = FontWeight.Bold))
    }

    /** Italic and strikethrough apply to rich-text body blocks only. */
    fun toggleItalic() {
        if (titleFocused || inChecklist) return
        activeState?.toggleSpanStyle(SpanStyle(fontStyle = FontStyle.Italic))
    }

    fun toggleStrikethrough() {
        if (titleFocused || inChecklist) return
        activeState?.toggleSpanStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
    }

    fun toggleBulletList() {
        if (titleFocused) return
        if (inChecklist) {
            convertActiveChecklistToList(ordered = false)
            return
        }
        activeState?.toggleUnorderedList()
    }

    fun toggleNumberedList() {
        if (titleFocused) return
        if (inChecklist) {
            convertActiveChecklistToList(ordered = true)
            return
        }
        activeState?.toggleOrderedList()
    }

    fun toggleUnderline() {
        if (titleFocused) {
            updateTitleStyle(titleStyle.copy(underline = !resolvedTitleStyle.underline))
            return
        }
        if (inChecklist) return
        activeState?.toggleSpanStyle(SpanStyle(textDecoration = TextDecoration.Underline))
    }

    /** [color] = null removes the text color. */
    fun setTextColor(color: Color?) {
        if (titleFocused) {
            val next = color?.toArgb()?.toLong() ?: TitleStyle.EXPLICIT_NONE_COLOR
            updateTitleStyle(titleStyle.copy(textColorArgb = next))
            return
        }
        if (inChecklist) return
        val state = activeState ?: return
        val current = state.currentSpanStyle.color
        if (current.isSpecified()) state.removeSpanStyle(SpanStyle(color = current))
        if (color != null) state.addSpanStyle(SpanStyle(color = color))
    }

    /** [color] = null removes the highlight. */
    fun setHighlight(color: Color?) {
        if (titleFocused) {
            val next = color?.toArgb()?.toLong() ?: TitleStyle.EXPLICIT_NONE_COLOR
            updateTitleStyle(titleStyle.copy(highlightArgb = next))
            return
        }
        if (inChecklist) return
        val state = activeState ?: return
        val current = state.currentSpanStyle.background
        if (current.isSpecified()) state.removeSpanStyle(SpanStyle(background = current))
        if (color != null) state.addSpanStyle(SpanStyle(background = color))
    }

    fun changeAlignment(value: NoteAlignment) {
        alignment = value
    }

    fun changeFont(value: NoteFont) {
        if (titleFocused) {
            updateTitleStyle(titleStyle.copy(font = value))
            return
        }
        font = value
    }

    fun changeBackground(value: StandardBackground) {
        background = value
    }

    fun applyDocumentPreset(
        font: NoteFont,
        alignment: NoteAlignment,
        background: StandardBackground,
        titleStyle: TitleStyle,
    ) {
        this.font = font
        this.alignment = alignment
        this.background = background
        updateTitleStyle(titleStyle)
        commitHistory()
    }

    private fun convertActiveChecklistToList(ordered: Boolean) {
        val checklistId = activeChecklistBlockId ?: return
        val index = blocks.indexOfFirst { it.id == checklistId }
        val checklist = blocks.getOrNull(index) as? ChecklistEditorBlock ?: return

        val activeRowIdx = checklist.rows.indexOfFirst { it.id == activeChecklistRowId }
            .takeIf { it >= 0 } ?: checklist.rows.lastIndex.coerceAtLeast(0)

        val fullListHtml = checklistToListHtml(checklist.rows, ordered = ordered)
        val htmlUpToActive = checklistToListHtml(checklist.rows.take(activeRowIdx + 1), ordered = ordered)

        val prevText = blocks.getOrNull(index - 1) as? TextEditorBlock
        val prevWasEmpty = prevText?.state?.annotatedString?.text?.isEmpty() == true
        val prevHtml = if (prevText != null && !prevWasEmpty) prevText.state.toHtml() else ""

        val listBlock = TextEditorBlock(newId(), richText(fullListHtml))
        blocks[index] = listBlock
        normalize()
        selectedBlockId = null

        val target = when {
            prevText != null && prevText in blocks -> prevText
            listBlock in blocks -> listBlock
            else -> blocks.filterIsInstance<TextEditorBlock>().last()
        }
        val cursorAnchorHtml = if (target === prevText && !prevWasEmpty) {
            prevHtml + htmlUpToActive
        } else {
            htmlUpToActive
        }
        val desiredCursor = richText(cursorAnchorHtml).annotatedString.text.length
        target.state.selection = TextRange(desiredCursor.coerceIn(0, target.state.annotatedString.text.length))
        titleFocused = false
        activeTextBlockId = target.id
        pendingFocus = FocusTarget(target.id)
    }

    // ── Insert ───────────────────────────────────────────────────────────────

    fun insertChecklist() {
        val row = CheckRowState()
        val block = ChecklistEditorBlock(newId(), mutableStateListOf(row))
        insertAtCursor(block)
    }

    fun insertDivider() = insertAtCursor(DividerEditorBlock(newId()))

    fun insertPageBreak() = insertAtCursor(PageBreakEditorBlock(newId()))

    fun insertImage(uri: Uri) = viewModelScope.launch {
        val path = c.noteMedia.importImage(noteId, uri) ?: return@launch
        insertAtCursor(ImageEditorBlock(newId(), path))
    }

    /** Turns the selected text into a link when [text] is unchanged from it; otherwise inserts new linked text. */
    fun insertLink(text: String, url: String) {
        if (titleFocused || inChecklist) return
        val state = activeState ?: return
        val selected = selectedBodyText
        if (selected.isNotEmpty() && text == selected) {
            state.addLinkToSelection(url)
        } else {
            state.addLink(text = text, url = url)
        }
    }

    /** Address of the rich-text link under the cursor in the focused text block, if any. */
    val activeLinkUrl: String?
        get() {
            if (titleFocused || inChecklist || !textBlockFocused) return null
            val state = activeState ?: return null
            return if (state.isLink) state.selectedLinkUrl else null
        }

    /** Visible text of the rich-text link under the cursor. */
    val activeLinkText: String get() = if (activeLinkUrl != null) activeState?.selectedLinkText.orEmpty() else ""

    /** Focus may have moved to the dialog by now, so these check the cursor's link, not focus. */
    fun updateActiveLink(url: String) {
        val state = activeState ?: return
        if (state.isLink) state.updateLink(url)
    }

    fun removeActiveLink() {
        val state = activeState ?: return
        if (state.isLink) state.removeLink()
    }

    /**
     * Inserts [block] after the active checklist (when focused inside a checklist) or at the
     * cursor of the active text block (splitting the text in two when mid-text). Focus moves
     * into the new checklist or the text that follows, so typing can continue.
     */
    private fun insertAtCursor(block: EditorBlock) {
        titleFocused = false
        if (inChecklist) {
            val checklistIndex = blocks.indexOfFirst { it.id == activeChecklistBlockId }
                .takeIf { it >= 0 && blocks[it] is ChecklistEditorBlock }
            if (checklistIndex != null) {
                blocks.add(checklistIndex + 1, block)
                if (block is ChecklistEditorBlock) {
                    normalize()
                    selectedBlockId = null
                    val firstRowId = block.rows.firstOrNull()?.id
                    activeChecklistBlockId = block.id
                    activeChecklistRowId = firstRowId
                    if (firstRowId != null) pendingFocus = FocusTarget(block.id, firstRowId)
                } else {
                    val existingNext = blocks.getOrNull(checklistIndex + 2) as? TextEditorBlock
                    val following = existingNext
                        ?: TextEditorBlock(newId(), RichTextState()).also { blocks.add(checklistIndex + 2, it) }
                    normalize()
                    selectedBlockId = null
                    following.state.selection = TextRange.Zero
                    activeTextBlockId = following.id
                    pendingFocus = FocusTarget(following.id)
                }
                return
            }
        }

        val activeIndex = blocks.indexOfFirst { it.id == activeTextBlockId }
            .takeIf { it >= 0 && blocks[it] is TextEditorBlock }
            ?: blocks.indexOfLast { it is TextEditorBlock }
        val active = blocks[activeIndex] as TextEditorBlock
        val text = active.state.annotatedString.text
        val cursor = active.state.selection.max.coerceIn(0, text.length)

        val following: TextEditorBlock = when {
            text.isEmpty() || cursor == 0 -> {
                // Insert before the current text; it simply moves down.
                blocks.add(activeIndex, block)
                active
            }
            cursor >= text.length -> {
                blocks.add(activeIndex + 1, block)
                val next = blocks.getOrNull(activeIndex + 2) as? TextEditorBlock
                next ?: TextEditorBlock(newId(), RichTextState()).also { blocks.add(activeIndex + 2, it) }
            }
            else -> {
                val tail = richText(active.state.toHtml())
                tail.removeTextRange(TextRange(0, cursor))
                active.state.removeTextRange(TextRange(cursor, text.length))
                val tailBlock = TextEditorBlock(newId(), tail)
                blocks.add(activeIndex + 1, block)
                blocks.add(activeIndex + 2, tailBlock)
                tailBlock
            }
        }
        normalize()
        selectedBlockId = null
        if (block is ChecklistEditorBlock) {
            val firstRowId = block.rows.firstOrNull()?.id
            activeChecklistBlockId = block.id
            activeChecklistRowId = firstRowId
            if (firstRowId != null) pendingFocus = FocusTarget(block.id, firstRowId)
        } else {
            activeTextBlockId = following.id
            pendingFocus = FocusTarget(following.id)
        }
    }

    // ── Block management ─────────────────────────────────────────────────────

    fun removeBlock(blockId: String) = removeBlockInternal(blockId, ensureTextAtGap = false)

    private fun removeBlockInternal(blockId: String, ensureTextAtGap: Boolean) {
        val index = blocks.indexOfFirst { it.id == blockId }.takeIf { it >= 0 } ?: return
        val prevText = blocks.getOrNull(index - 1) as? TextEditorBlock
        val nextText = blocks.getOrNull(index + 1) as? TextEditorBlock
        val prevLen = prevText?.state?.annotatedString?.text?.length ?: 0

        blocks.removeAt(index)
        val insertedGapText = if (ensureTextAtGap && prevText == null && nextText == null) {
            TextEditorBlock(newId(), RichTextState()).also { blocks.add(index, it) }
        } else {
            null
        }
        normalize()
        selectedBlockId = null

        when {
            insertedGapText != null && insertedGapText in blocks -> {
                titleFocused = false
                activeTextBlockId = insertedGapText.id
                pendingFocus = FocusTarget(insertedGapText.id)
            }
            prevText != null && prevText in blocks -> {
                val len = prevText.state.annotatedString.text.length
                prevText.state.selection = TextRange(prevLen.coerceIn(0, len))
                titleFocused = false
                activeTextBlockId = prevText.id
                pendingFocus = FocusTarget(prevText.id)
            }
            nextText != null && nextText in blocks -> {
                nextText.state.selection = TextRange.Zero
                titleFocused = false
                activeTextBlockId = nextText.id
                pendingFocus = FocusTarget(nextText.id)
            }
            else -> {
                val fallback = blocks.drop(index).filterIsInstance<TextEditorBlock>().firstOrNull()
                    ?: blocks.filterIsInstance<TextEditorBlock>().lastOrNull()
                if (fallback != null) {
                    titleFocused = false
                    activeTextBlockId = fallback.id
                    pendingFocus = FocusTarget(fallback.id)
                }
            }
        }
    }

    fun onChecklistEnter(blockId: String, rowId: String) {
        val block = blocks.firstOrNull { it.id == blockId } as? ChecklistEditorBlock ?: return
        val index = block.rows.indexOfFirst { it.id == rowId }.takeIf { it >= 0 } ?: return
        val row = block.rows[index]
        if (row.text.isBlank() && index == block.rows.lastIndex) {
            // Enter on an empty last row leaves the checklist for the text right after it.
            if (block.rows.size == 1) {
                removeBlockInternal(blockId, ensureTextAtGap = true)
            } else {
                val blockIndex = blocks.indexOf(block)
                block.rows.removeAt(index)
                val next = blocks.getOrNull(blockIndex + 1) as? TextEditorBlock
                    ?: TextEditorBlock(newId(), RichTextState()).also { blocks.add(blockIndex + 1, it) }
                normalize()
                val target = next.takeIf { it in blocks } ?: blocks.filterIsInstance<TextEditorBlock>().last()
                target.state.selection = TextRange.Zero
                titleFocused = false
                activeTextBlockId = target.id
                pendingFocus = FocusTarget(target.id)
            }
            return
        }
        val newRow = CheckRowState()
        block.rows.add(index + 1, newRow)
        titleFocused = false
        activeChecklistBlockId = blockId
        activeChecklistRowId = newRow.id
        pendingFocus = FocusTarget(blockId, newRow.id)
    }

    fun onChecklistBackspaceWhenEmpty(blockId: String, rowId: String) {
        val block = blocks.firstOrNull { it.id == blockId } as? ChecklistEditorBlock ?: return
        val index = block.rows.indexOfFirst { it.id == rowId }.takeIf { it >= 0 } ?: return
        if (block.rows.size == 1) {
            removeBlockInternal(blockId, ensureTextAtGap = true)
            return
        }
        block.rows.removeAt(index)
        val targetRow = block.rows[(index - 1).coerceAtLeast(0)]
        titleFocused = false
        activeChecklistBlockId = blockId
        activeChecklistRowId = targetRow.id
        pendingFocus = FocusTarget(blockId, targetRow.id)
    }

    /** Tapping blank space below the content puts the cursor at the end of the note. */
    fun focusEnd() {
        titleFocused = false
        blocks.filterIsInstance<TextEditorBlock>().lastOrNull()?.let {
            it.state.selection = TextRange(it.state.annotatedString.text.length)
            activeTextBlockId = it.id
            pendingFocus = FocusTarget(it.id)
        }
    }

    fun consumeFocus() {
        pendingFocus = null
    }

    private companion object {
        const val MAX_HISTORY = 100
        const val HISTORY_PAUSE_MS = 500L
        const val HISTORY_MAX_BURST_MS = 2_000L
    }
}

internal fun checklistToListHtml(rows: List<CheckRowState>, ordered: Boolean): String {
    val tag = if (ordered) "ol" else "ul"
    return buildString {
        append('<').append(tag).append('>')
        rows.forEach { row ->
            // Checklist rows keep links as [label](url); carry them over as real rich-text links.
            val linked = LinkMarkup.decode(row.text)
            append("<li>")
            var pos = 0
            linked.links.sortedBy { it.start }.forEach { link ->
                if (link.start < pos) return@forEach
                append(escapeHtml(linked.text.substring(pos, link.start)))
                append("<a href=\"").append(escapeHtml(link.url)).append("\">")
                append(escapeHtml(linked.text.substring(link.start, link.end))).append("</a>")
                pos = link.end
            }
            append(escapeHtml(linked.text.substring(pos))).append("</li>")
        }
        append("</").append(tag).append('>')
    }
}

private fun escapeHtml(text: String): String = buildString(text.length) {
    for (ch in text) {
        when (ch) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&#39;")
            else -> append(ch)
        }
    }
}

private fun Color.isSpecified() = this != Color.Unspecified
