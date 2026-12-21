package com.example.orbitpad.ui.editor.code

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import com.example.orbitpad.di.AppContainer
import com.example.orbitpad.domain.content.CodeAutoEdit
import com.example.orbitpad.domain.content.CodeCodec
import com.example.orbitpad.domain.content.CodeCompleter
import com.example.orbitpad.domain.content.CodeCompletion
import com.example.orbitpad.domain.content.CodeDoc
import com.example.orbitpad.domain.content.CodeFormatter
import com.example.orbitpad.domain.content.CodeIndent
import com.example.orbitpad.domain.content.CodeLanguage
import com.example.orbitpad.domain.content.CodeLineActions
import com.example.orbitpad.domain.content.CodeSnippet
import com.example.orbitpad.domain.content.CodeSnippets
import com.example.orbitpad.domain.content.CompletionResult
import com.example.orbitpad.ui.editor.EditorSnapshot
import com.example.orbitpad.ui.editor.HistoryEditor
import com.example.orbitpad.ui.editor.NoteEditorViewModel
import com.example.orbitpad.ui.export.ExportBlock
import com.example.orbitpad.ui.export.ExportDoc
import com.example.orbitpad.ui.export.ExportFormat
import com.example.orbitpad.ui.navigation.EditorKey

/** Syntax-highlighted monospace code snippet editor with auto-indent, auto-close, autocomplete, snippets, options, and formatting. */
class CodeEditorViewModel(c: AppContainer, key: EditorKey) : NoteEditorViewModel(c, key), HistoryEditor {

    var language: CodeLanguage? by mutableStateOf(null)
        private set

    var wordWrap: Boolean by mutableStateOf(false)
        private set

    var showLineNumbers: Boolean by mutableStateOf(true)
        private set

    var fontSizeSp: Int by mutableStateOf(14)
        private set

    var tabSizeOverride: Int? by mutableStateOf(null)
        private set

    var autoClosePairs: Boolean by mutableStateOf(true)
        private set

    val codeState = TextFieldState()

    var requestEditorFocus by mutableStateOf(false)
        private set

    val resolvedIndentUnit: String
        get() = language?.resolvedIndentUnit(tabSizeOverride) ?: "  "

    val resolvedTabSize: Int
        get() = language?.resolvedTabSize(tabSizeOverride) ?: (tabSizeOverride ?: 2)

    override val canUndo: Boolean get() = codeState.undoState.canUndo
    override val canRedo: Boolean get() = codeState.undoState.canRedo

    override fun undo() {
        codeState.undoState.undo()
    }

    override fun redo() {
        codeState.undoState.redo()
    }

    val autoAssistTransformation = InputTransformation {
        val lang = language ?: return@InputTransformation
        if (changes.changeCount != 1) return@InputTransformation
        val origRange = changes.getOriginalRange(0)
        val newRange = changes.getRange(0)
        val patch = CodeAutoEdit.computePatch(
            oldText = originalText.toString(),
            oldSelectionCollapsed = originalSelection.collapsed,
            origStart = origRange.start,
            origEnd = origRange.end,
            newText = asCharSequence().toString(),
            newRangeStart = newRange.start,
            newRangeEnd = newRange.end,
            language = lang,
            indentUnit = lang.resolvedIndentUnit(tabSizeOverride),
            autoClosePairs = autoClosePairs,
            oldCursor = originalSelection.start,
        ) ?: return@InputTransformation
        replace(patch.replaceStart, patch.replaceEnd, patch.replacement)
        selection = TextRange(patch.newCursor.coerceIn(0, length))
    }

    override suspend fun loadContent(raw: String) {
        val doc = CodeCodec.decode(raw)
        language = doc.language
        wordWrap = doc.wordWrap
        showLineNumbers = doc.showLineNumbers
        fontSizeSp = doc.fontSizeSp.coerceIn(12, 18)
        tabSizeOverride = doc.tabSize?.takeIf { it == 2 || it == 4 }
        autoClosePairs = doc.autoClosePairs
        codeState.edit {
            replace(0, length, doc.code)
            selection = TextRange(doc.code.length)
        }
        codeState.undoState.clearHistory()
    }

    override fun snapshot(): EditorSnapshot {
        val code = codeState.text.toString()
        return EditorSnapshot(
            content = CodeCodec.encode(
                CodeDoc(
                    language = language,
                    code = code,
                    wordWrap = wordWrap,
                    showLineNumbers = showLineNumbers,
                    fontSizeSp = fontSizeSp,
                    tabSize = tabSizeOverride,
                    autoClosePairs = autoClosePairs,
                ),
            ),
            body = code.trim(),
        )
    }

    override fun changeFingerprint(): Any = listOf(
        language,
        codeState.text.toString(),
        wordWrap,
        showLineNumbers,
        fontSizeSp,
        tabSizeOverride,
        autoClosePairs,
    )

    override fun plainText(): String = codeState.text.toString()

    override val exportFormats: List<ExportFormat>
        get() = buildList {
            add(ExportFormat.ORBIT_NOTE)
            if (language != null) add(ExportFormat.CODE)
            add(ExportFormat.PDF)
            add(ExportFormat.TXT)
            add(ExportFormat.MARKDOWN)
        }

    override fun exportDoc(): ExportDoc {
        val lang = language
        val code = codeState.text.toString()
        val blocks = buildList {
            if (lang != null) add(ExportBlock.Field("Language", lang.displayName))
            if (code.isNotBlank()) {
                val styled = if (lang != null) {
                    CodeHighlighter.highlight(code, lang, CodeSyntaxPalette.Light)
                } else {
                    AnnotatedString(code)
                }
                val fence = lang?.fenceName.orEmpty()
                add(ExportBlock.Text(styled = styled, markdown = "```$fence\n${code.trimEnd()}\n```"))
            }
        }
        return ExportDoc(
            title = title,
            blocks = blocks,
            fileExtensionOverride = lang?.extension,
        )
    }

    fun selectLanguage(chosen: CodeLanguage, useStarterTemplate: Boolean = false) {
        language = chosen
        if (useStarterTemplate && codeState.text.isBlank()) {
            val starter = CodeSnippets.starterTemplate(chosen)
            codeState.edit {
                replace(0, length, starter)
                // Cursor at the top so the editor opens on the start of the template, not
                // scrolled sideways to the end of its longest last line.
                selection = TextRange(0)
            }
        }
        requestEditorFocus = true
    }

    fun consumeFocus() {
        requestEditorFocus = false
    }

    fun toggleWordWrap() {
        wordWrap = !wordWrap
    }

    fun toggleLineNumbers() {
        showLineNumbers = !showLineNumbers
    }

    fun setFontSize(sizeSp: Int) {
        fontSizeSp = sizeSp.coerceIn(12, 18)
    }

    fun setTabSize(size: Int?) {
        tabSizeOverride = size?.takeIf { it == 2 || it == 4 }
    }

    fun toggleAutoClosePairs() {
        autoClosePairs = !autoClosePairs
    }

    fun cursorLineAndColumn(): Pair<Int, Int> =
        CodeLineActions.cursorLineAndColumn(codeState.text, codeState.selection.start)

    /**
     * Suggestions for the word at the cursor. Returns the shared [NO_COMPLETIONS] instance when
     * there's nothing to offer so derived state stays equal while typing plain text, and stays
     * quiet inside comments and string literals.
     */
    fun currentCompletions(): CompletionResult {
        val lang = language ?: return NO_COMPLETIONS
        val sel = codeState.selection
        if (!sel.collapsed) return NO_COMPLETIONS
        val code = codeState.text.toString()
        if (lang != CodeLanguage.HTML && isInsideCommentOrString(code, sel.start, lang)) return NO_COMPLETIONS
        val result = CodeCompleter.suggest(code, sel.start, lang)
        return if (result.items.isEmpty()) NO_COMPLETIONS else result
    }

    fun applyCompletion(result: CompletionResult, item: CodeCompletion) {
        codeState.edit {
            val start = result.replaceStart.coerceIn(0, length)
            val end = result.replaceEnd.coerceIn(start, length)
            // Multi-line completions follow the current line's indent; `\t` marks one indent unit.
            val lineStart = originalText.lastIndexOf('\n', startIndex = (start - 1).coerceAtLeast(0)).let {
                if (start == 0 || it == -1) 0 else it + 1
            }
            val baseIndent = originalText.substring(lineStart, start).takeWhile { it == ' ' || it == '\t' }
            val unit = resolvedIndentUnit
            fun expand(s: String) = s.replace("\t", unit).replace("\n", "\n$baseIndent")
            val split = (item.insertText.length - item.cursorOffsetFromEnd).coerceIn(0, item.insertText.length)
            val before = expand(item.insertText.substring(0, split))
            val after = expand(item.insertText.substring(split))
            replace(start, end, before + after)
            selection = TextRange((start + before.length).coerceIn(0, length))
        }
    }

    private fun isInsideCommentOrString(code: String, cursor: Int, lang: CodeLanguage): Boolean {
        if (cursor == 0) return false
        for (span in CodeHighlighter.tokenize(code, lang)) {
            if (span.start >= cursor) break
            if (span.type != CodeTokenType.COMMENT && span.type != CodeTokenType.STRING) continue
            if (cursor < span.end) return true
            if (cursor == span.end) {
                val closed = when (span.type) {
                    // Block comments are closed by */ or -->; line comments run to the line end.
                    CodeTokenType.COMMENT -> code.startsWith("*/", span.end - 2) || code.startsWith("-->", span.end - 3)
                    else -> {
                        val quoteAt = (span.start until span.end).firstOrNull { code[it] == '"' || code[it] == '\'' || code[it] == '`' }
                        quoteAt != null && span.end - 1 > quoteAt && code[span.end - 1] == code[quoteAt]
                    }
                }
                if (!closed) return true
            }
        }
        return false
    }

    fun formatCode(): FormatOutcome {
        val lang = language ?: return FormatOutcome.EMPTY
        val current = codeState.text.toString()
        if (current.isBlank()) return FormatOutcome.EMPTY
        val formatted = CodeFormatter.format(current, lang, indentUnit = resolvedIndentUnit)
        if (formatted == current) return FormatOutcome.UNCHANGED
        // Keep the cursor on the same code: count the non-whitespace characters before it and find
        // the matching spot in the formatted text (formatting only moves whitespace around).
        val oldCursor = codeState.selection.start.coerceIn(0, current.length)
        val anchor = (0 until oldCursor).count { !current[it].isWhitespace() }
        var seen = 0
        var newCursor = formatted.length
        for (i in formatted.indices) {
            if (seen == anchor) {
                newCursor = i
                break
            }
            if (!formatted[i].isWhitespace()) seen++
        }
        codeState.edit {
            replace(0, length, formatted)
            selection = TextRange(newCursor.coerceIn(0, length))
        }
        return FormatOutcome.FORMATTED
    }

    fun insertTab() {
        val indent = resolvedIndentUnit
        val current = codeState.text.toString()
        val sel = codeState.selection
        val result = CodeIndent.insertTab(current, sel.start, sel.end, indent)
        applyEdit(result.first, result.second.first, result.second.second)
    }

    fun outdent() {
        val indent = resolvedIndentUnit
        val current = codeState.text.toString()
        val sel = codeState.selection
        val result = CodeIndent.outdentLines(current, sel.start, sel.end, indent)
        applyEdit(result.first, result.second.first, result.second.second)
    }

    fun toggleComment(): Boolean {
        val lang = language ?: return false
        val current = codeState.text.toString()
        val sel = codeState.selection
        val result = CodeLineActions.toggleComment(current, sel.start, sel.end, lang) ?: return false
        applyEdit(result.first, result.second.first, result.second.second)
        return true
    }

    fun duplicateLine() {
        val current = codeState.text.toString()
        val sel = codeState.selection
        val result = CodeLineActions.duplicateLineOrSelection(current, sel.start, sel.end)
        applyEdit(result.first, result.second.first, result.second.second)
    }

    /**
     * Inserts [snippet] on its own line(s), indented to match the line the cursor is on. A
     * whitespace-only current line is replaced rather than left dangling above the snippet.
     */
    fun insertSnippet(snippet: CodeSnippet) {
        codeState.edit {
            var start = minOf(selection.start, selection.end)
            val end = maxOf(selection.start, selection.end)
            val lineStart = if (start == 0) 0 else originalText.lastIndexOf('\n', startIndex = start - 1) + 1
            val beforeCursor = originalText.substring(lineStart, start)
            val baseIndent = originalText.substring(lineStart).takeWhile { it == ' ' || it == '\t' }
            val prefix = if (beforeCursor.isBlank()) {
                start = lineStart
                ""
            } else {
                "\n"
            }
            val indented = snippet.body.lines().joinToString("\n") { line ->
                if (line.isEmpty()) line else baseIndent + line
            }
            val lineEnd = originalText.indexOf('\n', startIndex = end).let { if (it == -1) originalText.length else it }
            val suffix = if (originalText.substring(end, lineEnd).isBlank()) "" else "\n$baseIndent"
            val body = prefix + indented
            replace(start, end, body + suffix)
            selection = TextRange(start + body.length)
        }
    }

    fun clearCode() {
        if (codeState.text.isEmpty()) return
        codeState.edit {
            replace(0, length, "")
            selection = TextRange(0)
        }
    }

    fun insertToken(token: String) {
        val paired = token in PAIRED_TOKENS
        codeState.edit {
            val start = minOf(selection.start, selection.end)
            val end = maxOf(selection.start, selection.end)
            if (paired && start != end) {
                // Wrap the selection: `name` + "" -> `"name"`, keeping the wrapped text selected.
                val half = token.length / 2
                replace(start, end, token.substring(0, half) + originalText.substring(start, end) + token.substring(half))
                selection = TextRange(start + half, end + half)
                return@edit
            }
            replace(start, end, token)
            val cursor = if (paired) start + token.length / 2 else start + token.length
            selection = TextRange(cursor)
        }
    }

    fun copyCode(context: Context): Boolean {
        val text = codeState.text.toString()
        if (text.isBlank()) return false
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return false
        clipboard.setPrimaryClip(ClipData.newPlainText(title.ifBlank { "Code Snippet" }, text))
        return true
    }

    private fun applyEdit(newText: String, selStart: Int, selEnd: Int) {
        codeState.edit {
            replace(0, length, newText)
            selection = TextRange(selStart.coerceIn(0, length), selEnd.coerceIn(0, length))
        }
    }

    enum class FormatOutcome { FORMATTED, UNCHANGED, EMPTY }

    private companion object {
        val PAIRED_TOKENS = setOf("{}", "()", "[]", "<>", "\"\"", "''")
        val NO_COMPLETIONS = CompletionResult(0, 0, emptyList())
    }
}
