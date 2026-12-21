package com.example.orbitpad.domain.content

data class TextEditPatch(
    val replaceStart: Int,
    val replaceEnd: Int,
    val replacement: String,
    val newCursor: Int,
) {
    fun applyTo(text: String): Pair<String, Int> {
        val updated = text.substring(0, replaceStart) + replacement + text.substring(replaceEnd)
        return updated to newCursor
    }
}

/**
 * Pure-Kotlin structural auto-completion & smart typing rules:
 * - Newline auto-indent (plus block expansion between `{|}` or `<tag>|</tag>`), clearing the
 *   whitespace left on a blank line, doc-comment (slash-star-star) expansion and ` * ` continuation
 * - Smart paste: pasted multi-line code is re-indented to fit where it lands
 * - HTML auto-closing tags (`<div>` -> `<div>|</div>`, `</` -> `</div >`)
 * - Bracket & quote auto-pairing, skip-over, wrapping a selection, and empty-pair backspace
 * - Smart backspace: inside leading indentation, removes a whole indent level
 * - Closing `}` / `)` / `]` auto-dedent; Python `else:`/`elif`/`except`/`finally` dedent
 */
object CodeAutoEdit {

    private val htmlVoidTags = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input",
        "link", "meta", "param", "source", "track", "wbr",
    )

    private val openPairs = mapOf(
        '(' to ')',
        '[' to ']',
        '{' to '}',
        '"' to '"',
        '\'' to '\'',
        '`' to '`',
    )

    private val closingChars = setOf(')', ']', '}', '"', '\'', '`')

    fun computePatch(
        oldText: String,
        oldSelectionCollapsed: Boolean,
        origStart: Int,
        origEnd: Int,
        newText: String,
        newRangeStart: Int,
        newRangeEnd: Int,
        language: CodeLanguage,
        indentUnit: String = language.indentUnit,
        autoClosePairs: Boolean = true,
        /** Cursor before the edit; tells Backspace (cursor at [origEnd]) from forward Delete. */
        oldCursor: Int = origEnd,
    ): TextEditPatch? {
        val deletedLen = origEnd - origStart
        val inserted = newText.substring(newRangeStart, newRangeEnd)

        // Paste (or any multi-line insert): re-indent it to fit where it lands.
        if (inserted.length > 1 && '\n' in inserted) {
            return smartPaste(newText, newRangeStart, newRangeEnd, indentUnit)
        }

        if (!oldSelectionCollapsed) {
            // Typing an opening bracket or quote over a selection wraps it instead of replacing it.
            if (autoClosePairs && deletedLen > 0 && inserted.length == 1) {
                return wrapSelection(oldText.substring(origStart, origEnd), inserted[0], newRangeStart, newRangeEnd, language)
            }
            return null
        }

        if (inserted.isEmpty() && deletedLen == 1) {
            // 1. Single Backspace inside an empty pair like `(|)` or `"|"`
            if (autoClosePairs) {
                val expectedClose = openPairs[oldText[origStart]]
                if (expectedClose != null && newRangeStart < newText.length && newText[newRangeStart] == expectedClose) {
                    return TextEditPatch(
                        replaceStart = newRangeStart,
                        replaceEnd = newRangeStart + 1,
                        replacement = "",
                        newCursor = newRangeStart,
                    )
                }
            }
            // 1b. Backspace in leading indentation removes back to the previous indent stop.
            if (oldCursor == origEnd) return smartBackspace(oldText, origStart, newText, newRangeStart, indentUnit)
            return null
        }

        if (deletedLen != 0 || inserted.isEmpty()) return null

        // 2. Single Newline: expand `{|}` / `<tag>|</tag>` or apply standard newline auto-indent
        if (inserted == "\n") {
            return handleNewline(oldText, origStart, newText, newRangeEnd, language, indentUnit)
        }

        if (inserted.length != 1) return null
        val ch = inserted[0]

        // 3. HTML closing tag helpers
        if (autoClosePairs && language == CodeLanguage.HTML) {
            if (ch == '>') {
                handleHtmlOpenTagClosed(newText, newRangeStart, newRangeEnd)?.let { return it }
            } else if (ch == '/') {
                handleHtmlClosingSlash(newText, newRangeStart, newRangeEnd)?.let { return it }
            }
        }

        // 4. Skip-over existing closing bracket or quote
        if (autoClosePairs && ch in closingChars && shouldSkipOver(newText, newRangeStart, newRangeEnd, ch)) {
            return TextEditPatch(
                replaceStart = newRangeStart,
                replaceEnd = newRangeEnd,
                replacement = "",
                newCursor = newRangeStart + 1,
            )
        }

        // 5. Auto-dedent when a closer starts an indented blank line (`}` / `)` / `]`)
        if (dedentsOnClose(ch, language)) {
            handleClosingBraceDedent(newText, newRangeStart, newRangeEnd, indentUnit)?.let { return it }
        }

        // 5b. Python: `else:` / `elif ...:` / `except ...:` / `finally:` snap back to their block
        if (ch == ':' && language == CodeLanguage.PYTHON) {
            pythonDedentOnColon(newText, newRangeEnd)?.let { return it }
        }

        // 6. Auto-pair opening brackets & quotes
        if (autoClosePairs) {
            val closing = openPairs[ch]
            if (closing != null && shouldAutoPair(newText, newRangeStart, newRangeEnd, ch, language)) {
                return TextEditPatch(
                    replaceStart = newRangeEnd,
                    replaceEnd = newRangeEnd,
                    replacement = closing.toString(),
                    newCursor = newRangeEnd,
                )
            }
        }

        return null
    }

    private fun handleNewline(
        oldText: String,
        origCursor: Int,
        newText: String,
        newCursor: Int,
        language: CodeLanguage,
        indentUnit: String,
    ): TextEditPatch? {
        val lineStart = if (newCursor <= 1) 0 else newText.lastIndexOf('\n', startIndex = newCursor - 2) + 1
        val prevLine = newText.substring(lineStart, newCursor - 1)
        val baseIndent = prevLine.takeWhile { it == ' ' || it == '\t' }

        // Check for cursor between `{` and `}`, `(` and `)`, `[` and `]`, or `>` and `</tag>`
        val charBefore = newText.getOrNull(newCursor - 2)
        val restAfter = newText.substring(newCursor)
        val restTrimmed = restAfter.trimStart(' ', '\t')
        val isBetweenBraces = (charBefore == '{' && restTrimmed.startsWith("}")) ||
            (charBefore == '[' && restTrimmed.startsWith("]")) ||
            (charBefore == '(' && restTrimmed.startsWith(")"))
        val isBetweenHtmlTags = language == CodeLanguage.HTML &&
            charBefore == '>' &&
            restTrimmed.startsWith("</") &&
            !prevLine.trimEnd().endsWith("/>")

        if (isBetweenBraces || isBetweenHtmlTags) {
            val innerIndent = baseIndent + indentUnit
            val replacement = "$innerIndent\n$baseIndent"
            return TextEditPatch(
                replaceStart = newRangeStartOrCursor(newCursor),
                replaceEnd = newCursor,
                replacement = replacement,
                newCursor = newCursor + innerIndent.length,
            )
        }

        // Block comments: `/**` + Enter builds the whole doc block; inside one, keep the ` * ` going.
        if (language in BLOCK_COMMENT_LANGUAGES) {
            docCommentNewline(newText, lineStart, newCursor, prevLine, baseIndent)?.let { return it }
        }

        // Leaving a line that holds only whitespace: clear it so no trailing spaces are left behind.
        if (prevLine.isNotEmpty() && prevLine.isBlank()) {
            return TextEditPatch(
                replaceStart = lineStart,
                replaceEnd = newCursor,
                replacement = "\n" + prevLine,
                newCursor = lineStart + 1 + prevLine.length,
            )
        }

        val indent = CodeIndent.newlineIndent(
            oldText = oldText,
            oldSelectionStart = origCursor,
            newText = newText,
            newCursor = newCursor,
            language = language,
            indentUnit = indentUnit,
        ) ?: return null

        return TextEditPatch(
            replaceStart = newCursor,
            replaceEnd = newCursor,
            replacement = indent,
            newCursor = newCursor + indent.length,
        )
    }

    private fun newRangeStartOrCursor(cursor: Int) = cursor

    private val BLOCK_COMMENT_LANGUAGES = setOf(
        CodeLanguage.JAVASCRIPT,
        CodeLanguage.TYPESCRIPT,
        CodeLanguage.KOTLIN,
        CodeLanguage.CSS,
    )

    private fun lineStartOf(text: String, pos: Int): Int =
        if (pos <= 0) 0 else text.lastIndexOf('\n', startIndex = pos - 1) + 1

    private fun leadingWhitespace(line: String): String = line.takeWhile { it == ' ' || it == '\t' }

    /**
     * Re-indents a pasted block so it sits at the indentation where it lands while keeping its own
     * relative structure. Tabs at line starts become [indentUnit], line endings are normalized and
     * trailing whitespace is trimmed. Returns `null` when nothing would change.
     */
    internal fun smartPaste(text: String, start: Int, end: Int, indentUnit: String): TextEditPatch? {
        val pasted = text.substring(start, end).replace("\r\n", "\n").replace('\r', '\n')
        val lines = pasted.split('\n').map { line ->
            val lead = leadingWhitespace(line)
            (lead.replace("\t", indentUnit) + line.substring(lead.length)).trimEnd()
        }
        if (lines.size < 2) return null

        val lineStart = lineStartOf(text, start)
        val beforeOnLine = text.substring(lineStart, start)
        val pastingAtIndent = beforeOnLine.isBlank()
        // Where the block's base level goes: the cursor's own column on a blank line, else the line's indent.
        val targetIndent = if (pastingAtIndent) beforeOnLine else leadingWhitespace(beforeOnLine)

        val first = lines.first()
        val rest = lines.drop(1)
        val firstIndent = leadingWhitespace(first).length
        val restIndents = rest.filter { it.isNotBlank() }.map { leadingWhitespace(it).length }
        val minRest = restIndents.minOrNull() ?: 0
        var reference = when {
            first.isBlank() -> minRest
            firstIndent > 0 -> minOf(firstIndent, minRest)
            else -> minRest
        }
        // Copied from the middle of a line, e.g. `if (x) {` + body with no closing brace: the body
        // should sit one level inside the cursor's line, not at it.
        val lastRest = rest.lastOrNull { it.isNotBlank() }?.trimStart()
        val opensBlock = first.trimEnd().let { it.endsWith("{") || it.endsWith("[") || it.endsWith("(") || it.endsWith(":") }
        if (firstIndent == 0 && first.isNotBlank() && opensBlock && lastRest != null &&
            lastRest.firstOrNull() !in setOf('}', ']', ')')
        ) {
            reference = (minRest - indentUnit.length).coerceAtLeast(0)
        }

        val rebuilt = buildString {
            append(if (pastingAtIndent) first.trimStart() else first)
            rest.forEach { line ->
                append('\n')
                if (line.isBlank()) return@forEach
                val own = leadingWhitespace(line).length
                val relative = (own - reference).coerceAtLeast(0)
                append(targetIndent)
                append(" ".repeat(relative))
                append(line.trimStart())
            }
        }
        if (rebuilt == text.substring(start, end)) return null
        return TextEditPatch(
            replaceStart = start,
            replaceEnd = end,
            replacement = rebuilt,
            newCursor = start + rebuilt.length,
        )
    }

    /** `(`, `[`, `{` or a quote typed over a selection wraps it, leaving the cursor before the closer. */
    private fun wrapSelection(
        selected: String,
        ch: Char,
        start: Int,
        end: Int,
        language: CodeLanguage,
    ): TextEditPatch? {
        val closing = openPairs[ch] ?: return null
        if (ch == '`' && language != CodeLanguage.JAVASCRIPT && language != CodeLanguage.TYPESCRIPT) return null
        if (selected.isEmpty()) return null
        return TextEditPatch(
            replaceStart = start,
            replaceEnd = end,
            replacement = "$ch$selected$closing",
            newCursor = start + 1 + selected.length,
        )
    }

    /**
     * Backspace where everything before the cursor on its line is spaces: delete back to the
     * previous indent stop, so one press removes one indent level instead of one space.
     */
    private fun smartBackspace(
        oldText: String,
        deletedAt: Int,
        newText: String,
        cursor: Int,
        indentUnit: String,
    ): TextEditPatch? {
        if (oldText[deletedAt] != ' ' || indentUnit.any { it != ' ' } || indentUnit.length < 2) return null
        val lineStart = lineStartOf(newText, cursor)
        val before = newText.substring(lineStart, cursor)
        if (before.any { it != ' ' }) return null
        val column = before.length + 1 // column the deleted space ended at
        val stop = ((column - 1) / indentUnit.length) * indentUnit.length
        val extra = before.length - stop
        if (extra <= 0) return null
        return TextEditPatch(
            replaceStart = cursor - extra,
            replaceEnd = cursor,
            replacement = "",
            newCursor = cursor - extra,
        )
    }

    private fun dedentsOnClose(ch: Char, language: CodeLanguage): Boolean = when (language) {
        CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT, CodeLanguage.KOTLIN -> ch == '}' || ch == ')' || ch == ']'
        CodeLanguage.CSS -> ch == '}' || ch == ')'
        CodeLanguage.JSON -> ch == '}' || ch == ']'
        CodeLanguage.SQL -> ch == ')'
        CodeLanguage.PYTHON -> ch == ')' || ch == ']' || ch == '}'
        CodeLanguage.HTML -> false
    }

    private val pythonContinuationHeader = Regex("""^(else|elif\b.*|except\b.*|finally)\s*:$""")
    private val pythonBlockHeader = Regex("""^(if|elif|else|for|while|try|except|with|async\s+for|async\s+with)\b.*:\s*(#.*)?$""")

    /**
     * `else:` (and friends) typed at the body's depth moves back to the `if`/`try` it belongs to.
     * Lines already at the right depth (next to their header) are left alone.
     */
    private fun pythonDedentOnColon(text: String, colonEnd: Int): TextEditPatch? {
        val lineStart = lineStartOf(text, colonEnd)
        val lineEnd = text.indexOf('\n', colonEnd).let { if (it == -1) text.length else it }
        val line = text.substring(lineStart, lineEnd)
        val trimmed = line.trim()
        if (!pythonContinuationHeader.matches(trimmed)) return null
        val indent = leadingWhitespace(line)
        if (indent.isEmpty()) return null

        var cursorLineStart = lineStart
        while (cursorLineStart > 0) {
            val prevStart = lineStartOf(text, cursorLineStart - 1)
            val prev = text.substring(prevStart, cursorLineStart - 1)
            cursorLineStart = prevStart
            if (prev.isBlank()) continue
            val prevIndent = leadingWhitespace(prev)
            val prevTrim = prev.trim()
            when {
                prevIndent.length > indent.length -> continue
                prevIndent.length == indent.length -> {
                    // A header at our depth means we're already lined up with it.
                    if (pythonBlockHeader.matches(prevTrim)) return null
                    continue
                }
                else -> {
                    if (!pythonBlockHeader.matches(prevTrim)) return null
                    val removeLen = indent.length - prevIndent.length
                    return TextEditPatch(
                        replaceStart = lineStart,
                        replaceEnd = lineStart + removeLen,
                        replacement = "",
                        newCursor = colonEnd - removeLen,
                    )
                }
            }
        }
        return null
    }

    /** True when [pos] sits inside an unterminated `/* ... */` block comment. */
    private fun insideBlockComment(text: String, pos: Int): Boolean {
        val open = text.lastIndexOf("/*", startIndex = (pos - 2).coerceAtLeast(0))
        if (open == -1 || open >= pos) return false
        val close = text.indexOf("*/", startIndex = open + 2)
        return close == -1 || close >= pos
    }

    private fun docCommentNewline(
        text: String,
        lineStart: Int,
        cursor: Int,
        prevLine: String,
        baseIndent: String,
    ): TextEditPatch? {
        val prevTrim = prevLine.trim()
        val restOfLine = text.substring(cursor, text.indexOf('\n', cursor).let { if (it == -1) text.length else it })
        if (prevTrim == "/**" || prevTrim == "/*") {
            val alreadyClosed = text.indexOf("*/", cursor).let { close ->
                close != -1 && text.indexOf("/*", cursor).let { next -> next == -1 || next > close }
            }
            val bodyPrefix = "$baseIndent * "
            if (alreadyClosed || restOfLine.isNotBlank()) {
                return TextEditPatch(cursor, cursor, bodyPrefix, cursor + bodyPrefix.length)
            }
            return TextEditPatch(
                replaceStart = cursor,
                replaceEnd = cursor,
                replacement = "$bodyPrefix\n$baseIndent */",
                newCursor = cursor + bodyPrefix.length,
            )
        }
        if (prevTrim.startsWith("*") && !prevTrim.startsWith("*/") && !prevTrim.endsWith("*/") &&
            insideBlockComment(text, lineStart)
        ) {
            val prefix = "$baseIndent* "
            return TextEditPatch(cursor, cursor, prefix, cursor + prefix.length)
        }
        return null
    }

    private fun handleHtmlOpenTagClosed(
        text: String,
        gtStart: Int,
        gtEnd: Int,
    ): TextEditPatch? {
        if (gtStart > 0 && text[gtStart - 1] == '/') return null
        val ltIndex = findMatchingOpenLt(text, gtStart - 1) ?: return null
        if (ltIndex + 1 >= gtStart) return null
        val afterLt = text[ltIndex + 1]
        if (afterLt == '/' || afterLt == '!' || afterLt == '?') return null

        var i = ltIndex + 1
        while (i < gtStart && (text[i].isLetterOrDigit() || text[i] == '-' || text[i] == ':')) i++
        val tagName = text.substring(ltIndex + 1, i)
        if (tagName.isEmpty() || !tagName[0].isLetter()) return null
        if (tagName.lowercase() in htmlVoidTags) return null

        val afterCursor = text.substring(gtEnd).trimStart(' ', '\t')
        if (afterCursor.startsWith("</$tagName>", ignoreCase = true)) return null

        return TextEditPatch(
            replaceStart = gtEnd,
            replaceEnd = gtEnd,
            replacement = "</$tagName>",
            newCursor = gtEnd,
        )
    }

    private fun handleHtmlClosingSlash(
        text: String,
        slashStart: Int,
        slashEnd: Int,
    ): TextEditPatch? {
        if (slashStart == 0 || text[slashStart - 1] != '<') return null
        val next = text.getOrNull(slashEnd)
        if (next != null && !next.isWhitespace() && next != '<') return null

        val unclosed = findNearestUnclosedHtmlTag(text, slashStart - 1) ?: return null
        val afterCursor = text.substring(slashEnd).trimStart(' ', '\t')
        if (afterCursor.startsWith("</$unclosed>", ignoreCase = true)) return null
        val completion = "$unclosed>"
        return TextEditPatch(
            replaceStart = slashEnd,
            replaceEnd = slashEnd,
            replacement = completion,
            newCursor = slashEnd + completion.length,
        )
    }

    private fun handleClosingBraceDedent(
        text: String,
        braceStart: Int,
        braceEnd: Int,
        indentUnit: String,
    ): TextEditPatch? {
        val lineStart = if (braceStart == 0) 0 else text.lastIndexOf('\n', startIndex = braceStart - 1) + 1
        val beforeBraceOnLine = text.substring(lineStart, braceStart)
        if (beforeBraceOnLine.isEmpty() || beforeBraceOnLine.any { it != ' ' && it != '\t' }) return null

        val removeLen = when {
            beforeBraceOnLine.endsWith(indentUnit) -> indentUnit.length
            beforeBraceOnLine.endsWith("\t") -> 1
            else -> minOf(beforeBraceOnLine.length, indentUnit.length)
        }
        if (removeLen <= 0) return null

        return TextEditPatch(
            replaceStart = braceStart - removeLen,
            replaceEnd = braceStart,
            replacement = "",
            newCursor = braceEnd - removeLen,
        )
    }

    private fun shouldSkipOver(text: String, start: Int, end: Int, ch: Char): Boolean {
        if (end >= text.length || text[end] != ch) return false
        if (start > 0 && text[start - 1] == '\\') return false
        if (ch == '"' || ch == '\'' || ch == '`') {
            // Only skip over a quote if there's an unclosed opening quote before `start` on this line.
            val lineStart = if (start == 0) 0 else text.lastIndexOf('\n', startIndex = start - 1) + 1
            return countUnescaped(text, lineStart, start, ch) % 2 == 1
        }
        return true
    }

    private fun shouldAutoPair(
        text: String,
        start: Int,
        end: Int,
        ch: Char,
        language: CodeLanguage,
    ): Boolean {
        if (ch == '`' && language != CodeLanguage.JAVASCRIPT && language != CodeLanguage.TYPESCRIPT) {
            return false
        }
        if (start > 0 && text[start - 1] == '\\') return false

        val next = text.getOrNull(end)
        if (next != null && !next.isWhitespace() && next !in ")]},;:>") return false

        if (ch == '"' || ch == '\'' || ch == '`') {
            val prev = text.getOrNull(start - 1)
            if (prev != null && (prev.isLetterOrDigit() || prev == '_')) {
                val isPythonPrefix = language == CodeLanguage.PYTHON &&
                    prev.lowercaseChar() in "frbu" &&
                    (start < 2 || !(text[start - 2].isLetterOrDigit() || text[start - 2] == '_'))
                if (!isPythonPrefix) return false
            }
            val lineStart = if (start == 0) 0 else text.lastIndexOf('\n', startIndex = start - 1) + 1
            if (countUnescaped(text, lineStart, start, ch) % 2 == 1) return false
        }
        return true
    }

    private fun countUnescaped(text: String, from: Int, to: Int, target: Char): Int {
        var count = 0
        var i = from
        while (i < to) {
            if (text[i] == '\\') {
                i += 2
                continue
            }
            if (text[i] == target) count++
            i++
        }
        return count
    }

    private fun findMatchingOpenLt(text: String, fromIndex: Int): Int? {
        var quote: Char? = null
        var i = fromIndex
        while (i >= 0) {
            val c = text[i]
            if (quote != null) {
                if (c == quote && (i == 0 || text[i - 1] != '\\')) quote = null
            } else {
                when (c) {
                    '"', '\'' -> quote = c
                    '>' -> return null
                    '<' -> return i
                }
            }
            i--
        }
        return null
    }

    internal fun findNearestUnclosedHtmlTag(text: String, endExclusive: Int): String? {
        val stack = mutableListOf<String>()
        var i = 0
        while (i < endExclusive) {
            if (text.startsWith("<!--", i)) {
                val close = text.indexOf("-->", i + 4)
                i = if (close == -1 || close + 3 > endExclusive) endExclusive else close + 3
                continue
            }
            if (text[i] == '<' && i + 1 < endExclusive) {
                if (text[i + 1] == '/') {
                    var j = i + 2
                    while (j < endExclusive && text[j] != '>') j++
                    val closeName = text.substring(i + 2, j).trim().lowercase()
                    val idx = stack.indexOfLast { it.lowercase() == closeName }
                    if (idx != -1) {
                        while (stack.size > idx) stack.removeAt(stack.lastIndex)
                    }
                    i = if (j < endExclusive) j + 1 else endExclusive
                    continue
                }
                if (text[i + 1].isLetter()) {
                    var j = i + 1
                    while (j < endExclusive && (text[j].isLetterOrDigit() || text[j] == '-' || text[j] == ':')) j++
                    val name = text.substring(i + 1, j)
                    var quote: Char? = null
                    var selfClosing = false
                    while (j < endExclusive) {
                        val c = text[j]
                        if (quote != null) {
                            if (c == quote && text[j - 1] != '\\') quote = null
                        } else {
                            when {
                                c == '"' || c == '\'' -> quote = c
                                c == '>' -> {
                                    selfClosing = j > 0 && text[j - 1] == '/'
                                    j++
                                    break
                                }
                            }
                        }
                        j++
                    }
                    if (!selfClosing && name.lowercase() !in htmlVoidTags) {
                        stack += name
                    }
                    i = j
                    continue
                }
            }
            i++
        }
        return stack.lastOrNull()
    }
}

enum class CompletionKind {
    TAG,
    ATTR,
    KEYWORD,
    SNIPPET,
    SYMBOL,
}

data class CodeCompletion(
    val label: String,
    val insertText: String,
    val cursorOffsetFromEnd: Int = 0,
    val kind: CompletionKind,
)

data class CompletionResult(
    val replaceStart: Int,
    val replaceEnd: Int,
    val items: List<CodeCompletion>,
)

/**
 * Pure-Kotlin contextual autocomplete engine for HTML, Python, JavaScript, and TypeScript.
 * Produces tap-to-complete chips for the editor accessory bar from prefixes at the cursor.
 */
object CodeCompleter {

    private val htmlVoidTags = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input",
        "link", "meta", "param", "source", "track", "wbr",
    )

    private val htmlTags = listOf(
        "div", "span", "section", "article", "header", "footer", "main", "nav",
        "h1", "h2", "h3", "p", "a", "button", "input", "label", "form",
        "ul", "ol", "li", "img", "br", "hr", "table", "thead", "tbody", "tr", "th", "td",
        "script", "style", "link", "meta", "title", "head", "body", "html",
    )

    private val htmlAttrs = listOf(
        CodeCompletion("class", "class=\"\"", cursorOffsetFromEnd = 1, CompletionKind.ATTR),
        CodeCompletion("id", "id=\"\"", cursorOffsetFromEnd = 1, CompletionKind.ATTR),
        CodeCompletion("href", "href=\"\"", cursorOffsetFromEnd = 1, CompletionKind.ATTR),
        CodeCompletion("src", "src=\"\"", cursorOffsetFromEnd = 1, CompletionKind.ATTR),
        CodeCompletion("type", "type=\"\"", cursorOffsetFromEnd = 1, CompletionKind.ATTR),
        CodeCompletion("name", "name=\"\"", cursorOffsetFromEnd = 1, CompletionKind.ATTR),
        CodeCompletion("value", "value=\"\"", cursorOffsetFromEnd = 1, CompletionKind.ATTR),
        CodeCompletion("placeholder", "placeholder=\"\"", cursorOffsetFromEnd = 1, CompletionKind.ATTR),
        CodeCompletion("alt", "alt=\"\"", cursorOffsetFromEnd = 1, CompletionKind.ATTR),
        CodeCompletion("style", "style=\"\"", cursorOffsetFromEnd = 1, CompletionKind.ATTR),
        CodeCompletion("rel", "rel=\"\"", cursorOffsetFromEnd = 1, CompletionKind.ATTR),
        CodeCompletion("target", "target=\"_blank\"", cursorOffsetFromEnd = 0, CompletionKind.ATTR),
        CodeCompletion("disabled", "disabled", cursorOffsetFromEnd = 0, CompletionKind.ATTR),
        CodeCompletion("required", "required", cursorOffsetFromEnd = 0, CompletionKind.ATTR),
    )

    private val pythonEntries = listOf(
        CodeCompletion("def", "def ", 0, CompletionKind.KEYWORD),
        CodeCompletion("class", "class ", 0, CompletionKind.KEYWORD),
        CodeCompletion("return", "return ", 0, CompletionKind.KEYWORD),
        CodeCompletion("import", "import ", 0, CompletionKind.KEYWORD),
        CodeCompletion("from", "from ", 0, CompletionKind.KEYWORD),
        CodeCompletion("elif", "elif :", 1, CompletionKind.KEYWORD),
        CodeCompletion("else", "else:", 0, CompletionKind.KEYWORD),
        CodeCompletion("for", "for  in :", 5, CompletionKind.SNIPPET),
        CodeCompletion("while", "while :", 1, CompletionKind.KEYWORD),
        CodeCompletion("with", "with  as :", 5, CompletionKind.SNIPPET),
        CodeCompletion("try", "try:", 0, CompletionKind.KEYWORD),
        CodeCompletion("except", "except :", 1, CompletionKind.KEYWORD),
        CodeCompletion("async", "async def ", 0, CompletionKind.SNIPPET),
        CodeCompletion("await", "await ", 0, CompletionKind.KEYWORD),
        CodeCompletion("lambda", "lambda ", 0, CompletionKind.KEYWORD),
        CodeCompletion("print()", "print()", 1, CompletionKind.SNIPPET),
        CodeCompletion("len()", "len()", 1, CompletionKind.SNIPPET),
        CodeCompletion("range()", "range()", 1, CompletionKind.SNIPPET),
        CodeCompletion("enumerate()", "enumerate()", 1, CompletionKind.SNIPPET),
        CodeCompletion("isinstance()", "isinstance(, )", 3, CompletionKind.SNIPPET),
        CodeCompletion("True", "True", 0, CompletionKind.KEYWORD),
        CodeCompletion("False", "False", 0, CompletionKind.KEYWORD),
        CodeCompletion("None", "None", 0, CompletionKind.KEYWORD),
        CodeCompletion("dict", "dict", 0, CompletionKind.KEYWORD),
        CodeCompletion("list", "list", 0, CompletionKind.KEYWORD),
        CodeCompletion("str", "str", 0, CompletionKind.KEYWORD),
        CodeCompletion("int", "int", 0, CompletionKind.KEYWORD),
        CodeCompletion("bool", "bool", 0, CompletionKind.KEYWORD),
    )

    private val jsEntries = listOf(
        CodeCompletion("const", "const ", 0, CompletionKind.KEYWORD),
        CodeCompletion("let", "let ", 0, CompletionKind.KEYWORD),
        CodeCompletion("function", "function ", 0, CompletionKind.KEYWORD),
        CodeCompletion("return", "return ", 0, CompletionKind.KEYWORD),
        CodeCompletion("async", "async ", 0, CompletionKind.KEYWORD),
        CodeCompletion("await", "await ", 0, CompletionKind.KEYWORD),
        CodeCompletion("import", "import ", 0, CompletionKind.KEYWORD),
        CodeCompletion("export", "export ", 0, CompletionKind.KEYWORD),
        CodeCompletion("if ()", "if ()", 1, CompletionKind.SNIPPET),
        CodeCompletion("else", "else ", 0, CompletionKind.KEYWORD),
        CodeCompletion("for ()", "for ()", 1, CompletionKind.SNIPPET),
        CodeCompletion("while ()", "while ()", 1, CompletionKind.SNIPPET),
        CodeCompletion("try {}", "try {}", 1, CompletionKind.SNIPPET),
        CodeCompletion("catch ()", "catch (err)", 0, CompletionKind.SNIPPET),
        CodeCompletion("switch ()", "switch ()", 1, CompletionKind.SNIPPET),
        CodeCompletion("class", "class ", 0, CompletionKind.KEYWORD),
        CodeCompletion("console.log()", "console.log()", 1, CompletionKind.SNIPPET),
        CodeCompletion("Promise", "Promise", 0, CompletionKind.KEYWORD),
        CodeCompletion("Array", "Array", 0, CompletionKind.KEYWORD),
        CodeCompletion("JSON", "JSON", 0, CompletionKind.KEYWORD),
        CodeCompletion("Map", "Map", 0, CompletionKind.KEYWORD),
        CodeCompletion("Set", "Set", 0, CompletionKind.KEYWORD),
        CodeCompletion("true", "true", 0, CompletionKind.KEYWORD),
        CodeCompletion("false", "false", 0, CompletionKind.KEYWORD),
        CodeCompletion("null", "null", 0, CompletionKind.KEYWORD),
        CodeCompletion("undefined", "undefined", 0, CompletionKind.KEYWORD),
    )

    private val tsExtraEntries = listOf(
        CodeCompletion("interface", "interface ", 0, CompletionKind.KEYWORD),
        CodeCompletion("type", "type ", 0, CompletionKind.KEYWORD),
        CodeCompletion("enum", "enum ", 0, CompletionKind.KEYWORD),
        CodeCompletion("implements", "implements ", 0, CompletionKind.KEYWORD),
        CodeCompletion("readonly", "readonly ", 0, CompletionKind.KEYWORD),
        CodeCompletion("private", "private ", 0, CompletionKind.KEYWORD),
        CodeCompletion("public", "public ", 0, CompletionKind.KEYWORD),
        CodeCompletion("satisfies", "satisfies ", 0, CompletionKind.KEYWORD),
        CodeCompletion("unknown", "unknown", 0, CompletionKind.KEYWORD),
        CodeCompletion("never", "never", 0, CompletionKind.KEYWORD),
        CodeCompletion("number", "number", 0, CompletionKind.KEYWORD),
        CodeCompletion("string", "string", 0, CompletionKind.KEYWORD),
        CodeCompletion("boolean", "boolean", 0, CompletionKind.KEYWORD),
        CodeCompletion("Record<>", "Record<, >", 3, CompletionKind.SNIPPET),
        CodeCompletion("Partial<>", "Partial<>", 1, CompletionKind.SNIPPET),
        CodeCompletion("Promise<>", "Promise<>", 1, CompletionKind.SNIPPET),
    )

    private val kotlinEntries = listOf(
        CodeCompletion("fun", "fun ", 0, CompletionKind.KEYWORD),
        CodeCompletion("val", "val ", 0, CompletionKind.KEYWORD),
        CodeCompletion("var", "var ", 0, CompletionKind.KEYWORD),
        CodeCompletion("data class", "data class ", 0, CompletionKind.SNIPPET),
        CodeCompletion("sealed interface", "sealed interface ", 0, CompletionKind.SNIPPET),
        CodeCompletion("class", "class ", 0, CompletionKind.KEYWORD),
        CodeCompletion("object", "object ", 0, CompletionKind.KEYWORD),
        CodeCompletion("interface", "interface ", 0, CompletionKind.KEYWORD),
        CodeCompletion("suspend", "suspend ", 0, CompletionKind.KEYWORD),
        CodeCompletion("return", "return ", 0, CompletionKind.KEYWORD),
        // `\t` expands to the editor's indent unit; following lines inherit the current line's indent.
        CodeCompletion("when ()", "when () {\n\t\n}", 7, CompletionKind.SNIPPET),
        CodeCompletion("if ()", "if ()", 1, CompletionKind.SNIPPET),
        CodeCompletion("else", "else ", 0, CompletionKind.KEYWORD),
        CodeCompletion("for ()", "for (item in )", 1, CompletionKind.SNIPPET),
        CodeCompletion("println()", "println()", 1, CompletionKind.SNIPPET),
        CodeCompletion("listOf()", "listOf()", 1, CompletionKind.SNIPPET),
        CodeCompletion("mapOf()", "mapOf()", 1, CompletionKind.SNIPPET),
        CodeCompletion("String", "String", 0, CompletionKind.KEYWORD),
        CodeCompletion("Boolean", "Boolean", 0, CompletionKind.KEYWORD),
        CodeCompletion("Int", "Int", 0, CompletionKind.KEYWORD),
        CodeCompletion("Unit", "Unit", 0, CompletionKind.KEYWORD),
        CodeCompletion("true", "true", 0, CompletionKind.KEYWORD),
        CodeCompletion("false", "false", 0, CompletionKind.KEYWORD),
        CodeCompletion("null", "null", 0, CompletionKind.KEYWORD),
        CodeCompletion("override", "override ", 0, CompletionKind.KEYWORD),
        CodeCompletion("private", "private ", 0, CompletionKind.KEYWORD),
    )

    private val cssEntries = listOf(
        CodeCompletion("display: flex;", "display: flex;", 0, CompletionKind.ATTR),
        CodeCompletion("display: grid;", "display: grid;", 0, CompletionKind.ATTR),
        CodeCompletion("flex-direction", "flex-direction: column;", 0, CompletionKind.ATTR),
        CodeCompletion("justify-content", "justify-content: center;", 0, CompletionKind.ATTR),
        CodeCompletion("align-items", "align-items: center;", 0, CompletionKind.ATTR),
        CodeCompletion("gap", "gap: 12px;", 0, CompletionKind.ATTR),
        CodeCompletion("padding", "padding: 16px;", 0, CompletionKind.ATTR),
        CodeCompletion("margin", "margin: 0;", 0, CompletionKind.ATTR),
        CodeCompletion("background", "background: ;", 1, CompletionKind.ATTR),
        CodeCompletion("color", "color: ;", 1, CompletionKind.ATTR),
        CodeCompletion("border-radius", "border-radius: 12px;", 0, CompletionKind.ATTR),
        CodeCompletion("border", "border: 1px solid ;", 1, CompletionKind.ATTR),
        CodeCompletion("font-size", "font-size: 16px;", 0, CompletionKind.ATTR),
        CodeCompletion("font-weight", "font-weight: 600;", 0, CompletionKind.ATTR),
        CodeCompletion("position", "position: relative;", 0, CompletionKind.ATTR),
        CodeCompletion("width", "width: 100%;", 0, CompletionKind.ATTR),
        CodeCompletion("height", "height: ;", 1, CompletionKind.ATTR),
        CodeCompletion("transition", "transition: all 0.2s ease;", 0, CompletionKind.ATTR),
    )

    private val jsonEntries = listOf(
        CodeCompletion("true", "true", 0, CompletionKind.KEYWORD),
        CodeCompletion("false", "false", 0, CompletionKind.KEYWORD),
        CodeCompletion("null", "null", 0, CompletionKind.KEYWORD),
    )

    private val sqlEntries = listOf(
        CodeCompletion("SELECT", "SELECT ", 0, CompletionKind.KEYWORD),
        CodeCompletion("FROM", "FROM ", 0, CompletionKind.KEYWORD),
        CodeCompletion("WHERE", "WHERE ", 0, CompletionKind.KEYWORD),
        CodeCompletion("INNER JOIN", "INNER JOIN ", 0, CompletionKind.KEYWORD),
        CodeCompletion("LEFT JOIN", "LEFT JOIN ", 0, CompletionKind.KEYWORD),
        CodeCompletion("GROUP BY", "GROUP BY ", 0, CompletionKind.KEYWORD),
        CodeCompletion("ORDER BY", "ORDER BY ", 0, CompletionKind.KEYWORD),
        CodeCompletion("LIMIT", "LIMIT ", 0, CompletionKind.KEYWORD),
        CodeCompletion("INSERT INTO", "INSERT INTO ", 0, CompletionKind.KEYWORD),
        CodeCompletion("VALUES ()", "VALUES ()", 1, CompletionKind.SNIPPET),
        CodeCompletion("UPDATE", "UPDATE ", 0, CompletionKind.KEYWORD),
        CodeCompletion("DELETE FROM", "DELETE FROM ", 0, CompletionKind.KEYWORD),
        CodeCompletion("CREATE TABLE", "CREATE TABLE ", 0, CompletionKind.KEYWORD),
        CodeCompletion("COUNT(*)", "COUNT(*)", 0, CompletionKind.SNIPPET),
        CodeCompletion("COALESCE()", "COALESCE(, )", 3, CompletionKind.SNIPPET),
        CodeCompletion("DISTINCT", "DISTINCT ", 0, CompletionKind.KEYWORD),
        CodeCompletion("PRIMARY KEY", "PRIMARY KEY", 0, CompletionKind.KEYWORD),
        CodeCompletion("NOT NULL", "NOT NULL", 0, CompletionKind.KEYWORD),
    )

    fun suggest(
        code: String,
        cursor: Int,
        language: CodeLanguage,
        maxResults: Int = 5,
    ): CompletionResult {
        val safeCursor = cursor.coerceIn(0, code.length)
        if (language == CodeLanguage.HTML) {
            return suggestHtml(code, safeCursor, maxResults)
        }
        return suggestCodeWord(code, safeCursor, language, maxResults)
    }

    private fun suggestHtml(code: String, cursor: Int, maxResults: Int): CompletionResult {
        // Check if cursor is inside `<...` (after `<` on current tag, without closing `>`)
        val lineStart = if (cursor == 0) 0 else code.lastIndexOf('\n', startIndex = cursor - 1) + 1
        var lt = -1
        var quote: Char? = null
        var k = lineStart
        while (k < cursor) {
            val c = code[k]
            if (quote != null) {
                if (c == quote && (k == 0 || code[k - 1] != '\\')) quote = null
            } else {
                when (c) {
                    '"', '\'' -> quote = c
                    '<' -> lt = k
                    '>' -> lt = -1
                }
            }
            k++
        }
        if (quote != null) return CompletionResult(cursor, cursor, emptyList())

        if (lt != -1) {
            val inside = code.substring(lt + 1, cursor)
            // Closing tag prefix: `</di`
            if (inside.startsWith("/")) {
                val prefix = inside.drop(1)
                if (prefix.any { !it.isLetterOrDigit() && it != '-' }) {
                    return CompletionResult(cursor, cursor, emptyList())
                }
                val unclosed = CodeAutoEdit.findNearestUnclosedHtmlTag(code, lt)
                val candidates = buildList {
                    if (unclosed != null) add(unclosed)
                    htmlTags.forEach { if (it != unclosed) add(it) }
                }.filter { it.startsWith(prefix, ignoreCase = true) && !it.equals(prefix, ignoreCase = true) }
                    .take(maxResults)
                    .map { tag ->
                        CodeCompletion(
                            label = "</$tag>",
                            insertText = "</$tag>",
                            cursorOffsetFromEnd = 0,
                            kind = CompletionKind.TAG,
                        )
                    }
                return CompletionResult(lt, cursor, candidates)
            }

            // Tag name right after `<`: `<di`
            if (!inside.any { it.isWhitespace() }) {
                if (inside.isEmpty() || inside.any { !it.isLetterOrDigit() && it != '-' }) {
                    return CompletionResult(cursor, cursor, emptyList())
                }
                val matches = htmlTags
                    .filter { it.startsWith(inside, ignoreCase = true) && !it.equals(inside, ignoreCase = true) }
                    .take(maxResults)
                    .map { tag ->
                        if (tag in htmlVoidTags) {
                            CodeCompletion("<$tag>", "<$tag>", cursorOffsetFromEnd = 0, kind = CompletionKind.TAG)
                        } else {
                            CodeCompletion("<$tag>", "<$tag></$tag>", cursorOffsetFromEnd = tag.length + 3, kind = CompletionKind.TAG)
                        }
                    }
                return CompletionResult(lt, cursor, matches)
            }

            // Attribute prefix inside open tag: `<div cl`
            val attrStart = findWordStart(code, cursor, allowHyphen = true)
            val attrPrefix = code.substring(attrStart, cursor)
            if (attrPrefix.isEmpty()) return CompletionResult(cursor, cursor, emptyList())
            val attrMatches = htmlAttrs
                .filter { it.label.startsWith(attrPrefix, ignoreCase = true) && !it.label.equals(attrPrefix, ignoreCase = true) }
                .take(maxResults)
            return CompletionResult(attrStart, cursor, attrMatches)
        }

        return CompletionResult(cursor, cursor, emptyList())
    }

    private fun suggestCodeWord(
        code: String,
        cursor: Int,
        language: CodeLanguage,
        maxResults: Int,
    ): CompletionResult {
        val wordStart = findWordStart(code, cursor, allowHyphen = false)
        val prefix = code.substring(wordStart, cursor)
        if (prefix.isEmpty()) return CompletionResult(cursor, cursor, emptyList())

        val catalog = when (language) {
            CodeLanguage.PYTHON -> pythonEntries
            CodeLanguage.JAVASCRIPT -> jsEntries
            CodeLanguage.TYPESCRIPT -> jsEntries + tsExtraEntries
            CodeLanguage.KOTLIN -> kotlinEntries
            CodeLanguage.CSS -> cssEntries
            CodeLanguage.JSON -> jsonEntries
            CodeLanguage.SQL -> sqlEntries
            CodeLanguage.HTML -> emptyList()
        }

        val symbolWords = extractIdentifiers(code, excludeStart = wordStart, excludeEnd = cursor)
        val seenLabels = HashSet<String>()
        val scored = mutableListOf<Pair<Int, CodeCompletion>>()

        fun addCandidate(entry: CodeCompletion, baseRank: Int) {
            val bare = entry.label.removeSuffix("()").removeSuffix("<>").trim()
            if (!bare.startsWith(prefix, ignoreCase = true)) return
            if (bare == prefix && entry.insertText.trim() == prefix) return
            if (!seenLabels.add(entry.label)) return
            val exactCase = bare.startsWith(prefix, ignoreCase = false)
            val rank = (if (exactCase) 0 else 10) + baseRank
            scored += rank to entry
        }

        catalog.forEach { addCandidate(it, baseRank = 1) }
        symbolWords.forEach { sym ->
            addCandidate(CodeCompletion(sym, sym, cursorOffsetFromEnd = 0, kind = CompletionKind.SYMBOL), baseRank = 2)
        }

        val items = scored.sortedWith(compareBy({ it.first }, { it.second.label.length }, { it.second.label }))
            .map { it.second }
            .take(maxResults)

        return CompletionResult(wordStart, cursor, items)
    }

    private fun findWordStart(code: String, cursor: Int, allowHyphen: Boolean): Int {
        var i = cursor
        while (i > 0) {
            val c = code[i - 1]
            val valid = c.isLetterOrDigit() || c == '_' || c == '$' || (allowHyphen && c == '-')
            if (!valid) break
            i--
        }
        return i
    }

    private fun extractIdentifiers(code: String, excludeStart: Int, excludeEnd: Int): List<String> {
        val out = LinkedHashSet<String>()
        var i = 0
        val n = code.length
        while (i < n) {
            val c = code[i]
            if (c.isLetter() || c == '_' || c == '$') {
                val start = i
                i++
                while (i < n && (code[i].isLetterOrDigit() || code[i] == '_' || code[i] == '$')) i++
                if (i - start >= 2 && !(start == excludeStart && i == excludeEnd)) {
                    out += code.substring(start, i)
                }
            } else {
                i++
            }
        }
        return out.toList()
    }
}
