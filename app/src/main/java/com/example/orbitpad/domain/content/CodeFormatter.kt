package com.example.orbitpad.domain.content

/**
 * Pure-Kotlin, 100% offline code formatter for OrbitPad's Code Snippet editor.
 *
 * - HTML: Prettier-style tree formatter (block vs inline layout, attribute wrapping, void tags,
 *   raw `<pre>`/`<code>` preservation, `<script>`/`<style>` delegation).
 * - JavaScript / TypeScript: Lexer-aware brace indentation, control-flow/arrow spacing, and
 *   statement splitting (ignoring strings, template literals, comments, and regex literals).
 * - Python: Indentation-preserving PEP 8 cleanup (tab->4 spaces, blank lines, commas, inline comments).
 */
object CodeFormatter {

    private val htmlVoidTags = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input",
        "link", "meta", "param", "source", "track", "wbr",
    )

    private val htmlInlineTags = setOf(
        "a", "abbr", "b", "bdi", "bdo", "cite", "code", "data", "del", "dfn",
        "em", "i", "ins", "kbd", "label", "mark", "q", "s", "samp", "small",
        "span", "strong", "sub", "sup", "time", "u", "var",
    )

    private val htmlRawPreserveTags = setOf("pre", "textarea")

    private const val MAX_LINE_WIDTH = 80

    fun format(
        code: String,
        language: CodeLanguage,
        indentUnit: String = language.indentUnit,
    ): String {
        if (code.isBlank()) return code.trim()
        val normalized = code.replace("\r\n", "\n").replace('\r', '\n')
        val laidOut = when (language) {
            CodeLanguage.HTML -> formatHtml(normalized, indentUnit = indentUnit)
            CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT ->
                formatBraceLanguage(normalized, indentUnit = indentUnit, allowRegexLiterals = true)
            CodeLanguage.KOTLIN ->
                formatBraceLanguage(normalized, indentUnit = indentUnit, allowRegexLiterals = false)
            CodeLanguage.CSS -> formatCss(normalized, indentUnit = indentUnit)
            CodeLanguage.JSON -> formatJson(normalized, indentUnit = indentUnit)
            CodeLanguage.SQL -> formatSql(normalized)
            CodeLanguage.PYTHON -> formatPython(normalized, indentUnit = indentUnit)
        }
        // Layout is done; finish with in-line spacing (operators, colons, braces, PEP 8 blanks).
        return CodeSpacing.apply(laidOut, language, indentUnit)
    }

    // region HTML Formatter

    private sealed interface HtmlToken {
        data class Doctype(val raw: String) : HtmlToken
        data class Comment(val raw: String) : HtmlToken
        data class Text(val raw: String) : HtmlToken
        data class OpenTag(
            val name: String,
            val attributes: List<HtmlAttr>,
            val selfClosing: Boolean,
        ) : HtmlToken

        data class CloseTag(val name: String) : HtmlToken
        data class RawBlock(
            val openTag: OpenTag,
            val inner: String,
            val hasCloseTag: Boolean,
            val closeTagName: String,
        ) : HtmlToken
    }

    private data class HtmlAttr(val name: String, val value: String?) {
        fun render(): String = if (value == null) name else "$name=$value"
    }

    private sealed interface HtmlNode {
        data class Doctype(val raw: String) : HtmlNode
        data class Comment(val raw: String) : HtmlNode
        data class Text(val raw: String) : HtmlNode
        data class RawElement(
            val open: HtmlToken.OpenTag,
            val inner: String,
            val hasCloseTag: Boolean,
            val closeName: String,
        ) : HtmlNode

        data class Element(
            val open: HtmlToken.OpenTag,
            val children: MutableList<HtmlNode> = mutableListOf(),
            var hasCloseTag: Boolean = false,
            var closeName: String = open.name,
        ) : HtmlNode
    }

    private fun formatHtml(code: String, indentUnit: String = "  "): String {
        val tokens = tokenizeHtml(code)
        val roots = buildHtmlTree(tokens)
        val lines = mutableListOf<String>()
        emitHtmlNodes(roots, indentLevel = 0, out = lines, unit = indentUnit)
        return lines.joinToString("\n").trimEnd()
    }

    private fun tokenizeHtml(code: String): List<HtmlToken> {
        val tokens = mutableListOf<HtmlToken>()
        val n = code.length
        var i = 0
        while (i < n) {
            if (code.startsWith("<!--", i)) {
                val close = code.indexOf("-->", i + 4)
                val end = if (close == -1) n else close + 3
                tokens += HtmlToken.Comment(code.substring(i, end))
                i = end
                continue
            }
            if (code.startsWith("<!", i)) {
                val close = code.indexOf('>', i + 2)
                val end = if (close == -1) n else close + 1
                tokens += HtmlToken.Doctype(code.substring(i, end).trim())
                i = end
                continue
            }
            if (code[i] == '<' && i + 1 < n && (code[i + 1] == '/' || code[i + 1].isLetter())) {
                if (code[i + 1] == '/') {
                    var j = i + 2
                    while (j < n && code[j] != '>') j++
                    val closeName = code.substring(i + 2, j).trim()
                    if (j < n && code[j] == '>') j++
                    tokens += HtmlToken.CloseTag(closeName)
                    i = j
                    continue
                }

                // Parse <tagName attrs... >
                var j = i + 1
                val nameStart = j
                while (j < n && (code[j].isLetterOrDigit() || code[j] == '-' || code[j] == ':')) j++
                val tagName = code.substring(nameStart, j)

                val attrs = mutableListOf<HtmlAttr>()
                var selfClosing = false
                while (j < n && code[j] != '>') {
                    if (code[j].isWhitespace()) {
                        j++
                        continue
                    }
                    if (code[j] == '/' && j + 1 < n && code[j + 1] == '>') {
                        selfClosing = true
                        j += 2
                        break
                    }
                    val attrStart = j
                    while (j < n && !code[j].isWhitespace() && code[j] != '=' && code[j] != '>' &&
                        !(code[j] == '/' && j + 1 < n && code[j + 1] == '>')
                    ) {
                        j++
                    }
                    val attrName = code.substring(attrStart, j)
                    while (j < n && code[j].isWhitespace()) j++
                    var attrVal: String? = null
                    if (j < n && code[j] == '=') {
                        j++
                        while (j < n && code[j].isWhitespace()) j++
                        if (j < n && (code[j] == '"' || code[j] == '\'')) {
                            val q = code[j]
                            val valStart = j
                            j++
                            while (j < n && code[j] != q) {
                                if (code[j] == '\\' && j + 1 < n) j += 2 else j++
                            }
                            if (j < n && code[j] == q) j++
                            attrVal = code.substring(valStart, j)
                        } else {
                            val valStart = j
                            while (j < n && !code[j].isWhitespace() && code[j] != '>') j++
                            if (j > valStart) attrVal = code.substring(valStart, j)
                        }
                    }
                    if (attrName.isNotEmpty()) attrs += HtmlAttr(attrName, attrVal)
                }
                if (j < n && code[j] == '>') j++

                val openTag = HtmlToken.OpenTag(tagName, attrs, selfClosing)
                val lower = tagName.lowercase()
                if (!selfClosing && (lower == "script" || lower == "style" || lower in htmlRawPreserveTags)) {
                    val closePattern = Regex("</\\s*${Regex.escape(tagName)}\\s*>", RegexOption.IGNORE_CASE)
                    val match = closePattern.find(code, startIndex = j)
                    if (match != null) {
                        val inner = code.substring(j, match.range.first)
                        val matchedCloseName = match.value.removePrefix("</").removeSuffix(">").trim()
                        tokens += HtmlToken.RawBlock(openTag, inner, hasCloseTag = true, closeTagName = matchedCloseName)
                        i = match.range.last + 1
                    } else {
                        tokens += HtmlToken.RawBlock(openTag, code.substring(j), hasCloseTag = false, closeTagName = tagName)
                        i = n
                    }
                } else {
                    tokens += openTag
                    i = j
                }
                continue
            }

            // Text content
            val textStart = i
            i++
            while (i < n && !(code[i] == '<' && i + 1 < n && (code[i + 1] == '/' || code[i + 1] == '!' || code[i + 1].isLetter()))) {
                i++
            }
            tokens += HtmlToken.Text(code.substring(textStart, i))
        }
        return tokens
    }

    private fun buildHtmlTree(tokens: List<HtmlToken>): List<HtmlNode> {
        val roots = mutableListOf<HtmlNode>()
        val stack = mutableListOf<HtmlNode.Element>()

        fun append(node: HtmlNode) {
            if (stack.isEmpty()) roots += node else stack.last().children += node
        }

        for (token in tokens) {
            when (token) {
                is HtmlToken.Doctype -> append(HtmlNode.Doctype(token.raw))
                is HtmlToken.Comment -> append(HtmlNode.Comment(token.raw))
                is HtmlToken.Text -> append(HtmlNode.Text(token.raw))
                is HtmlToken.RawBlock -> append(
                    HtmlNode.RawElement(token.openTag, token.inner, token.hasCloseTag, token.closeTagName),
                )
                is HtmlToken.OpenTag -> {
                    val elem = HtmlNode.Element(token)
                    append(elem)
                    val lower = token.name.lowercase()
                    if (!token.selfClosing && lower !in htmlVoidTags) {
                        stack += elem
                    }
                }
                is HtmlToken.CloseTag -> {
                    val target = token.name.lowercase()
                    val matchIndex = stack.indexOfLast { it.open.name.lowercase() == target }
                    if (matchIndex != -1) {
                        val el = stack[matchIndex]
                        el.hasCloseTag = true
                        el.closeName = token.name
                        while (stack.size > matchIndex) {
                            stack.removeAt(stack.lastIndex)
                        }
                    } else {
                        // Unmatched closing tag: preserve verbatim so nothing is dropped.
                        append(HtmlNode.Text("</${token.name}>"))
                    }
                }
            }
        }
        return roots
    }

    private fun emitHtmlNodes(nodes: List<HtmlNode>, indentLevel: Int, out: MutableList<String>, unit: String) {
        val indent = unit.repeat(indentLevel)
        var i = 0
        while (i < nodes.size) {
            when (val node = nodes[i]) {
                is HtmlNode.Doctype -> {
                    out += "$indent${node.raw}"
                    i++
                }
                is HtmlNode.Comment -> {
                    val commentLines = node.raw.lines()
                    if (commentLines.size == 1) {
                        out += "$indent${commentLines[0].trim()}"
                    } else {
                        commentLines.forEachIndexed { idx, line ->
                            val t = line.trim()
                            out += if (idx == 0) "$indent$t" else "$indent$unit$t"
                        }
                    }
                    i++
                }
                is HtmlNode.RawElement -> {
                    emitRawHtmlElement(node, indentLevel, out, unit)
                    i++
                }
                is HtmlNode.Text -> {
                    if (node.raw.isBlank()) {
                        i++
                        continue
                    }
                    // Group consecutive inline elements/text on one line when possible
                    val inlineRun = mutableListOf<HtmlNode>()
                    var j = i
                    while (j < nodes.size && isInlineOrText(nodes[j])) {
                        inlineRun += nodes[j]
                        j++
                    }
                    val rendered = renderInlineRun(inlineRun)
                    if (rendered.isNotEmpty()) {
                        out += "$indent$rendered"
                    }
                    i = j
                }
                is HtmlNode.Element -> {
                    if (isInlineElement(node) && canGroupInlineRun(nodes, i)) {
                        val inlineRun = mutableListOf<HtmlNode>()
                        var j = i
                        while (j < nodes.size && isInlineOrText(nodes[j])) {
                            inlineRun += nodes[j]
                            j++
                        }
                        val rendered = renderInlineRun(inlineRun)
                        if (rendered.isNotEmpty()) {
                            out += "$indent$rendered"
                        }
                        i = j
                    } else {
                        emitHtmlElement(node, indentLevel, out, unit)
                        i++
                    }
                }
            }
        }
    }

    private fun isInlineElement(node: HtmlNode.Element): Boolean =
        node.open.name.lowercase() in htmlInlineTags

    private fun isInlineOrText(node: HtmlNode): Boolean = when (node) {
        is HtmlNode.Text -> true
        is HtmlNode.Element -> isInlineElement(node) && canRenderSingleLine(node)
        else -> false
    }

    private fun canGroupInlineRun(nodes: List<HtmlNode>, index: Int): Boolean {
        // Only group if there's an adjacent non-blank text node or another inline sibling.
        val prevIsText = index > 0 && nodes[index - 1] is HtmlNode.Text && !(nodes[index - 1] as HtmlNode.Text).raw.isBlank()
        val nextIsInline = index + 1 < nodes.size && isInlineOrText(nodes[index + 1]) &&
            (nodes[index + 1] !is HtmlNode.Text || !(nodes[index + 1] as HtmlNode.Text).raw.isBlank())
        return prevIsText || nextIsInline
    }

    private fun emitRawHtmlElement(node: HtmlNode.RawElement, indentLevel: Int, out: MutableList<String>, unit: String) {
        val indent = unit.repeat(indentLevel)
        val openLines = renderOpenTagLines(node.open, indent, unit)
        val lower = node.open.name.lowercase()
        if (lower in htmlRawPreserveTags) {
            val openStr = openLines.joinToString("\n")
            val closeStr = if (node.hasCloseTag) "</${node.closeName}>" else ""
            out += "$openStr${node.inner}$closeStr"
            return
        }

        val formattedInner = when (lower) {
            "script" -> formatBraceLanguage(node.inner.trim(), indentUnit = unit)
            "style" -> formatCss(node.inner.trim(), indentUnit = unit)
            else -> node.inner.trim()
        }
        if (formattedInner.isEmpty()) {
            val closeStr = if (node.hasCloseTag) "</${node.closeName}>" else ""
            if (openLines.size == 1) {
                out += "${openLines[0]}$closeStr"
            } else {
                out.addAll(openLines)
                if (closeStr.isNotEmpty()) out += "$indent$closeStr"
            }
        } else if ('\n' !in formattedInner && openLines.size == 1 &&
            openLines[0].length + formattedInner.length + node.closeName.length + 3 <= MAX_LINE_WIDTH
        ) {
            val closeStr = if (node.hasCloseTag) "</${node.closeName}>" else ""
            out += "${openLines[0]}$formattedInner$closeStr"
        } else {
            out.addAll(openLines)
            val innerIndent = unit.repeat(indentLevel + 1)
            formattedInner.lines().forEach { line ->
                out += if (line.isBlank()) "" else "$innerIndent$line"
            }
            if (node.hasCloseTag) out += "$indent</${node.closeName}>"
        }
    }

    private fun emitHtmlElement(node: HtmlNode.Element, indentLevel: Int, out: MutableList<String>, unit: String) {
        val indent = unit.repeat(indentLevel)
        val openLines = renderOpenTagLines(node.open, indent, unit)
        val lower = node.open.name.lowercase()
        val isVoidOrSelf = node.open.selfClosing || lower in htmlVoidTags

        if (isVoidOrSelf) {
            out.addAll(openLines)
            return
        }

        val meaningfulChildren = trimBlankEdgeText(node.children)
        val closeStr = if (node.hasCloseTag) "</${node.closeName}>" else ""

        if (meaningfulChildren.isEmpty()) {
            if (openLines.size == 1) {
                out += "${openLines[0]}$closeStr"
            } else {
                out.addAll(openLines)
                if (closeStr.isNotEmpty()) out += "$indent$closeStr"
            }
            return
        }

        if (openLines.size == 1 && node.hasCloseTag && canRenderSingleLine(node)) {
            val inlineBody = renderInlineRun(meaningfulChildren)
            val combined = "${openLines[0]}$inlineBody$closeStr"
            if (combined.length <= MAX_LINE_WIDTH) {
                out += combined
                return
            }
        }

        out.addAll(openLines)
        emitHtmlNodes(meaningfulChildren, indentLevel + 1, out, unit)
        if (closeStr.isNotEmpty()) {
            out += "$indent$closeStr"
        }
    }

    private fun renderOpenTagLines(open: HtmlToken.OpenTag, indent: String, unit: String = "  "): List<String> {
        val suffix = if (open.selfClosing) " />" else ">"
        if (open.attributes.isEmpty()) {
            return listOf("$indent<${open.name}$suffix")
        }
        val attrsJoined = open.attributes.joinToString(" ") { it.render() }
        val singleLine = "$indent<${open.name} $attrsJoined$suffix"
        if (singleLine.length <= MAX_LINE_WIDTH || open.attributes.size < 2) {
            return listOf(singleLine)
        }
        val lines = mutableListOf("$indent<${open.name}")
        val attrIndent = "$indent$unit"
        open.attributes.forEach { attr ->
            lines += "$attrIndent${attr.render()}"
        }
        lines += "$indent${suffix.trimStart()}"
        return lines
    }

    private fun canRenderSingleLine(node: HtmlNode.Element): Boolean {
        if (node.open.attributes.size >= 2 && renderOpenTagLines(node.open, "").size > 1) return false
        val meaningful = trimBlankEdgeText(node.children)
        if (meaningful.isEmpty()) return true
        for (child in meaningful) {
            when (child) {
                is HtmlNode.Text -> if ('\n' in child.raw.trim()) return false
                is HtmlNode.Element -> {
                    if (!isInlineElement(child)) return false
                    if (!canRenderSingleLine(child)) return false
                }
                else -> return false
            }
        }
        val totalLen = renderInlineRun(meaningful).length + node.open.name.length * 2 + 5
        return totalLen <= MAX_LINE_WIDTH
    }

    private fun trimBlankEdgeText(children: List<HtmlNode>): List<HtmlNode> {
        if (children.isEmpty()) return children
        var start = 0
        var end = children.size
        while (start < end && children[start] is HtmlNode.Text && (children[start] as HtmlNode.Text).raw.isBlank()) {
            start++
        }
        while (end > start && children[end - 1] is HtmlNode.Text && (children[end - 1] as HtmlNode.Text).raw.isBlank()) {
            end--
        }
        return children.subList(start, end)
    }

    private fun renderInlineRun(nodes: List<HtmlNode>): String {
        val sb = StringBuilder()
        nodes.forEachIndexed { index, node ->
            when (node) {
                is HtmlNode.Text -> {
                    var collapsed = node.raw.replace(Regex("\\s+"), " ")
                    if (index == 0) collapsed = collapsed.trimStart()
                    if (index == nodes.lastIndex) collapsed = collapsed.trimEnd()
                    sb.append(collapsed)
                }
                is HtmlNode.Element -> {
                    val attrs = if (node.open.attributes.isEmpty()) ""
                    else " " + node.open.attributes.joinToString(" ") { it.render() }
                    val lower = node.open.name.lowercase()
                    if (node.open.selfClosing || lower in htmlVoidTags) {
                        val suffix = if (node.open.selfClosing) " />" else ">"
                        sb.append("<${node.open.name}$attrs$suffix")
                    } else {
                        sb.append("<${node.open.name}$attrs>")
                        sb.append(renderInlineRun(trimBlankEdgeText(node.children)))
                        if (node.hasCloseTag) sb.append("</${node.closeName}>")
                    }
                }
                else -> Unit
            }
        }
        return sb.toString().trim()
    }

    // endregion

    // region JavaScript / TypeScript Formatter

    private val regexPrecedingKeywords = setOf(
        "return", "throw", "case", "typeof", "void", "delete", "await", "yield", "in", "of", "else",
    )

    private val controlKeywordsBeforeParen = setOf("if", "for", "while", "switch", "catch", "when")

    private val lambdaHeader = Regex("""\s*[A-Za-z_][\w\s,:<>?()]*->\s*""")

    private fun formatBraceLanguage(
        code: String,
        indentUnit: String = "  ",
        allowRegexLiterals: Boolean = true,
    ): String {
        val expanded = splitInlineStatements(code, allowRegexLiterals = allowRegexLiterals)
        val lines = expanded.lines()
        val out = mutableListOf<String>()
        var braceDepth = 0
        var inBlockComment = false
        var prevBlank = false
        var prevCode = ""
        // Depth thresholds for continuation lines that opened brackets: their contents keep the
        // extra continuation indent until the bracket closes back to that depth.
        val carried = mutableListOf<Int>()

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                if (!prevBlank && out.isNotEmpty()) {
                    out += ""
                    prevBlank = true
                }
                continue
            }
            prevBlank = false

            val startsInComment = inBlockComment
            val normalizedLine = if (inBlockComment) trimmed else normalizeJsLineSpacing(trimmed, allowRegexLiterals)

            // Count leading closing delimiters to dedent this line cleanly.
            val leadingClosers = countLeadingClosers(normalizedLine)
            val lineDepth = (braceDepth - leadingClosers).coerceAtLeast(0)
            val isContinuation = !startsInComment && leadingClosers == 0 &&
                (endsWithContinuation(prevCode) || startsWithContinuation(normalizedLine))
            val extra = carried.size + if (isContinuation) 1 else 0
            out += indentUnit.repeat(lineDepth + extra) + normalizedLine

            // Update net brace/bracket depth across this line (ignoring strings, comments, regexes).
            val delta = scanLineDepthDelta(normalizedLine, inBlockComment, allowRegexLiterals)
            if (isContinuation && delta.first > 0) carried += braceDepth
            braceDepth = (braceDepth + delta.first).coerceAtLeast(0)
            while (carried.isNotEmpty() && braceDepth <= carried.last()) carried.removeAt(carried.lastIndex)
            inBlockComment = delta.second
            if (!startsInComment && !normalizedLine.startsWith("//") && !normalizedLine.startsWith("/*")) {
                prevCode = normalizedLine
            }
        }

        // Remove trailing blank line if any
        while (out.isNotEmpty() && out.last().isEmpty()) {
            out.removeAt(out.lastIndex)
        }
        return out.joinToString("\n")
    }

    /**
     * Breaks single-line multi-statement blocks like `function f(){const a=1;return a;}`
     * into readable lines while preserving compact single-line object literals `{ a: 1, b: 2 }`
     * and `for (let i = 0; i < n; i++)` headers.
     */
    private fun splitInlineStatements(code: String, allowRegexLiterals: Boolean = true): String {
        val sb = StringBuilder(code.length + 32)
        val n = code.length
        var i = 0
        var parenDepth = 0
        var inBlockComment = false
        var lastSigWord = ""
        var lastSigChar = '\u0000'
        // Whether each open `{` was expanded onto its own lines; `;` inside a compact one
        // (`{ ok: true; value: T }`) must not split the line.
        val braceExpanded = ArrayDeque<Boolean>()

        fun isAfterSpaceOnlyOnLine(): Boolean {
            var k = sb.length - 1
            while (k >= 0 && sb[k] != '\n') {
                if (!sb[k].isWhitespace()) return false
                k--
            }
            return true
        }

        while (i < n) {
            val c = code[i]
            if (inBlockComment) {
                sb.append(c)
                if (c == '*' && i + 1 < n && code[i + 1] == '/') {
                    sb.append('/')
                    i += 2
                    inBlockComment = false
                } else {
                    i++
                }
                continue
            }
            if (c == '/' && i + 1 < n && code[i + 1] == '/') {
                val end = code.indexOf('\n', i).let { if (it == -1) n else it }
                sb.append(code, i, end)
                i = end
                continue
            }
            if (c == '/' && i + 1 < n && code[i + 1] == '*') {
                sb.append("/*")
                i += 2
                inBlockComment = true
                continue
            }
            if (c == '"' || c == '\'' || c == '`') {
                val end = scanQuotedEnd(code, i, allowNewline = c == '`')
                sb.append(code, i, end)
                lastSigChar = c
                lastSigWord = ""
                i = end
                continue
            }
            if (allowRegexLiterals && c == '/' && isRegexStart(lastSigChar, lastSigWord)) {
                val end = scanRegexLiteralEnd(code, i)
                sb.append(code, i, end)
                lastSigChar = '/'
                lastSigWord = ""
                i = end
                continue
            }

            if (c == '(') parenDepth++
            else if (c == ')' && parenDepth > 0) parenDepth--

            if (c == '{') {
                val expandBlock = shouldExpandOpenBrace(code, i, lastSigChar, lastSigWord)
                braceExpanded.addLast(expandBlock)
                sb.append('{')
                lastSigChar = '{'
                lastSigWord = ""
                i++
                if (expandBlock) {
                    var next = i
                    while (next < n && (code[next] == ' ' || code[next] == '\t')) next++
                    if (next < n && code[next] != '\n' && code[next] != '}') {
                        sb.append('\n')
                        i = next
                    }
                }
                continue
            }

            if (c == '}') {
                // If preceded by non-whitespace on the same line and the matching `{` wasn't a compact object, break before `}`.
                if (!isAfterSpaceOnlyOnLine() && !isSameLineBracePair(sb)) {
                    while (sb.isNotEmpty() && (sb.last() == ' ' || sb.last() == '\t')) sb.deleteCharAt(sb.lastIndex)
                    sb.append('\n')
                }
                sb.append('}')
                braceExpanded.removeLastOrNull()
                lastSigChar = '}'
                lastSigWord = ""
                i++
                // If followed immediately by another statement (not else/catch/finally/;/)/,/.) break onto next line
                var next = i
                while (next < n && (code[next] == ' ' || code[next] == '\t')) next++
                if (next < n && code[next] != '\n' && code[next] !in ");,.}]" &&
                    !startsWithKeyword(code, next, "else") &&
                    !startsWithKeyword(code, next, "catch") &&
                    !startsWithKeyword(code, next, "finally") &&
                    !startsWithKeyword(code, next, "while")
                ) {
                    sb.append('\n')
                    i = next
                }
                continue
            }

            if (c == ';' && parenDepth == 0 && braceExpanded.lastOrNull() != false) {
                sb.append(';')
                lastSigChar = ';'
                lastSigWord = ""
                i++
                var next = i
                while (next < n && (code[next] == ' ' || code[next] == '\t')) next++
                if (next < n && code[next] != '\n' && code[next] != '}' &&
                    !(code[next] == '/' && next + 1 < n && (code[next + 1] == '/' || code[next + 1] == '*'))
                ) {
                    sb.append('\n')
                    i = next
                }
                continue
            }

            if (c.isLetter() || c == '_' || c == '$') {
                val start = i
                while (i < n && (code[i].isLetterOrDigit() || code[i] == '_' || code[i] == '$')) i++
                val word = code.substring(start, i)
                sb.append(word)
                lastSigWord = word
                lastSigChar = word.last()
                continue
            }

            sb.append(c)
            if (!c.isWhitespace()) {
                lastSigChar = c
                lastSigWord = ""
            }
            i++
        }
        return sb.toString()
    }

    private fun shouldExpandOpenBrace(code: String, openIdx: Int, prevChar: Char, prevWord: String): Boolean {
        val after = code.indexOfFirstNonWs(openIdx + 1)
        if (after != -1 && code[after] == '}') return false // Keep `{}` empty pair intact
        // Kotlin lambda header `{ x ->` / `{ a, b ->` stays on the opening line.
        val lineEnd = code.indexOf('\n', openIdx).let { if (it == -1) code.length else it }
        if (lambdaHeader.matches(code.substring(openIdx + 1, lineEnd))) return false
        // TS union/intersection members `| { ok: true; value: T }` stay compact.
        if (prevChar == '|' || prevChar == '&') {
            val close = code.indexOf('}', openIdx)
            if (close != -1 && close < lineEnd) return false
        }
        if (prevChar == ')' || prevWord in setOf("else", "try", "finally", "do")) return true
        if (prevChar == '>' && openIdx >= 2) return true // `=> {`
        // Look ahead to matching `}` on the same line: if it contains `;`, another `{`, or > 60 chars, expand.
        var j = openIdx + 1
        var depth = 1
        while (j < code.length && code[j] != '\n') {
            when (code[j]) {
                '{', -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) {
                        val inner = code.substring(openIdx + 1, j)
                        return ';' in inner || '{' in inner || inner.length > 60
                    }
                }
            }
            j++
        }
        return true
    }

    private fun isSameLineBracePair(sb: StringBuilder): Boolean {
        var k = sb.length - 1
        var depth = 0
        while (k >= 0 && sb[k] != '\n') {
            if (sb[k] == '}') depth++
            else if (sb[k] == '{') {
                if (depth == 0) return true
                depth--
            }
            k--
        }
        return false
    }

    private fun normalizeJsLineSpacing(line: String, allowRegexLiterals: Boolean = true): String {
        val sb = StringBuilder(line.length + 8)
        val n = line.length
        var i = 0
        var lastSigWord = ""
        var lastSigChar = '\u0000'

        while (i < n) {
            val c = line[i]
            if (c == '/' && i + 1 < n && line[i + 1] == '/') {
                if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ')
                sb.append(line, i, n)
                break
            }
            if (c == '/' && i + 1 < n && line[i + 1] == '*') {
                val close = line.indexOf("*/", i + 2)
                val end = if (close == -1) n else close + 2
                sb.append(line, i, end)
                i = end
                continue
            }
            if (c == '"' || c == '\'' || c == '`') {
                val end = scanQuotedEnd(line, i, allowNewline = false)
                sb.append(line, i, end)
                lastSigChar = c
                lastSigWord = ""
                i = end
                continue
            }
            if (allowRegexLiterals && c == '/' && isRegexStart(lastSigChar, lastSigWord)) {
                val end = scanRegexLiteralEnd(line, i)
                sb.append(line, i, end)
                lastSigChar = '/'
                lastSigWord = ""
                i = end
                continue
            }

            if (c == ' ' || c == '\t') {
                while (i < n && (line[i] == ' ' || line[i] == '\t')) i++
                if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ')
                continue
            }

            if ((c == '=' || c == '-') && i + 1 < n && line[i + 1] == '>') {
                val arrow = if (c == '=') "=>" else "->"
                if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ')
                sb.append(arrow)
                i += 2
                while (i < n && (line[i] == ' ' || line[i] == '\t')) i++
                if (i < n) sb.append(' ')
                lastSigChar = '>'
                lastSigWord = ""
                continue
            }

            // Multi-char comparison & logical operators: ===, !==, ==, !=, <=, >=, &&, ||
            val op2 = if (i + 1 < n) line.substring(i, i + 2) else ""
            val op3 = if (i + 2 < n) line.substring(i, i + 3) else ""
            val matchedOp = when {
                op3 == "===" || op3 == "!==" -> op3
                op2 in setOf("==", "!=", "<=", ">=", "&&", "||", "+=", "-=", "*=", "/=", "%=") -> op2
                c == '=' -> "="
                else -> null
            }
            if (matchedOp != null) {
                if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ')
                sb.append(matchedOp)
                i += matchedOp.length
                while (i < n && (line[i] == ' ' || line[i] == '\t')) i++
                if (i < n) sb.append(' ')
                lastSigChar = matchedOp.last()
                lastSigWord = ""
                continue
            }

            if (c == ',') {
                sb.append(',')
                i++
                while (i < n && (line[i] == ' ' || line[i] == '\t')) i++
                if (i < n && line[i] !in ")]}") sb.append(' ')
                lastSigChar = ','
                lastSigWord = ""
                continue
            }

            if (c == '{') {
                if (sb.isNotEmpty() && sb.last() !in " ({[") sb.append(' ')
                sb.append('{')
                lastSigChar = '{'
                lastSigWord = ""
                i++
                continue
            }

            if (c == '(' && lastSigWord in controlKeywordsBeforeParen) {
                if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ')
                sb.append('(')
                lastSigChar = '('
                lastSigWord = ""
                i++
                continue
            }

            if (c.isLetter() || c == '_' || c == '$') {
                val start = i
                while (i < n && (line[i].isLetterOrDigit() || line[i] == '_' || line[i] == '$')) i++
                val word = line.substring(start, i)
                // `}else` -> `} else`, `if (x)return` -> `if (x) return`
                if (sb.isNotEmpty() && (sb.last() == '}' || sb.last() == ')')) sb.append(' ')
                sb.append(word)
                lastSigWord = word
                lastSigChar = word.last()
                continue
            }

            sb.append(c)
            lastSigChar = c
            lastSigWord = ""
            i++
        }
        return sb.toString().trim()
    }

    /**
     * True when [prev] leaves an expression hanging (`fun f() =`, `a &&`, `x ->`), so the next
     * line is a continuation. Lines that already opened a bracket don't count: the bracket
     * supplies the indent for what follows (`list.map { x ->`).
     */
    private fun endsWithContinuation(prev: String): Boolean {
        val t = prev.trimEnd()
        if (t.isEmpty()) return false
        val hangs = when {
            t.endsWith("&&") || t.endsWith("||") || t.endsWith("?:") -> true
            t.endsWith("->") || t.endsWith("=>") -> true
            t.endsWith("=") -> t.length < 2 || t[t.length - 2] !in "=!<>"
            t.endsWith("+") -> !t.endsWith("++")
            t.endsWith("?") -> true
            else -> false
        }
        return hangs && scanLineDepthDelta(t, startInBlockComment = false).first <= 0
    }

    /** True for lines that continue the previous expression: `.map {`, `?.let`, `?: x`, `&& y`, `| { ok }`. */
    private fun startsWithContinuation(line: String): Boolean = when {
        line.startsWith("...") -> false
        line.startsWith(".") || line.startsWith("?.") || line.startsWith("?:") -> true
        line.startsWith("&&") || line.startsWith("||") -> true
        line.startsWith("| ") -> true
        else -> false
    }

    private fun countLeadingClosers(line: String): Int {
        var count = 0
        for (c in line) {
            if (c == '}' || c == ']' || c == ')') count++
            else break
        }
        return count
    }

    private fun scanLineDepthDelta(
        line: String,
        startInBlockComment: Boolean,
        allowRegexLiterals: Boolean = true,
    ): Pair<Int, Boolean> {
        var delta = 0
        var inComment = startInBlockComment
        var i = 0
        val n = line.length
        var lastSigWord = ""
        var lastSigChar = '\u0000'

        while (i < n) {
            val c = line[i]
            if (inComment) {
                if (c == '*' && i + 1 < n && line[i + 1] == '/') {
                    inComment = false
                    i += 2
                } else {
                    i++
                }
                continue
            }
            if (c == '/' && i + 1 < n && line[i + 1] == '/') break
            if (c == '/' && i + 1 < n && line[i + 1] == '*') {
                inComment = true
                i += 2
                continue
            }
            if (c == '"' || c == '\'' || c == '`') {
                i = scanQuotedEnd(line, i, allowNewline = false)
                lastSigChar = c
                lastSigWord = ""
                continue
            }
            if (allowRegexLiterals && c == '/' && isRegexStart(lastSigChar, lastSigWord)) {
                i = scanRegexLiteralEnd(line, i)
                lastSigChar = '/'
                lastSigWord = ""
                continue
            }
            when (c) {
                '{', '[', '(' -> delta++
                '}', ']', ')' -> delta--
            }
            if (c.isLetter() || c == '_' || c == '$') {
                val start = i
                while (i < n && (line[i].isLetterOrDigit() || line[i] == '_' || line[i] == '$')) i++
                lastSigWord = line.substring(start, i)
                lastSigChar = lastSigWord.last()
                continue
            }
            if (!c.isWhitespace()) {
                lastSigChar = c
                lastSigWord = ""
            }
            i++
        }
        return delta to inComment
    }

    // endregion

    // region Python Formatter

    /**
     * Re-indents Python by block structure: each distinct indentation step becomes one [indentUnit],
     * so `if x:` at 2 spaces with a body at 8 spaces comes out as a clean 4/8 ladder. Lines inside
     * open brackets or after a `\` continuation keep their hanging offset relative to the statement
     * they continue, and multi-line strings move with their statement.
     */
    private fun formatPython(code: String, indentUnit: String = "    "): String {
        val rawLines = code.lines()
        val out = mutableListOf<String>()
        var inTripleQuote: String? = null
        var blankRun = 0
        val blockWidths = mutableListOf(0)
        var bracketDepth = 0
        var continued = false
        var anchorOrig = 0
        var anchorNew = 0

        fun widthOf(indent: String) = indent.replace("\t", "    ").length

        for (rawLine in rawLines) {
            if (inTripleQuote != null) {
                val lead = rawLine.takeWhile { it == ' ' || it == '\t' }
                val w = widthOf(lead)
                out += if (rawLine.isBlank()) {
                    ""
                } else if (w >= anchorOrig) {
                    " ".repeat(w - anchorOrig + anchorNew) + rawLine.substring(lead.length).trimEnd()
                } else {
                    rawLine.trimEnd()
                }
                val scan = scanPythonLine(rawLine, inTripleQuote)
                inTripleQuote = scan.second
                bracketDepth = (bracketDepth + scan.first).coerceAtLeast(0)
                blankRun = 0
                continue
            }

            if (rawLine.isBlank()) {
                if (out.isNotEmpty()) {
                    val maxBlanks = 2
                    if (blankRun < maxBlanks) {
                        out += ""
                        blankRun++
                    }
                }
                continue
            }
            blankRun = 0

            val indentChars = rawLine.takeWhile { it == ' ' || it == '\t' }
            val width = widthOf(indentChars)
            val body = rawLine.substring(indentChars.length).trimEnd()
            val cleanedBody = normalizePythonLine(body)

            val newIndent = when {
                // Hanging line inside (), [], {} or after a trailing backslash: keep its offset.
                bracketDepth > 0 || continued -> " ".repeat((anchorNew + width - anchorOrig).coerceAtLeast(0))
                // Comments don't open or close blocks; place them at the level their width implies.
                cleanedBody.startsWith("#") -> {
                    val level = if (width > blockWidths.last()) blockWidths.size else blockWidths.indexOfLast { it <= width }.coerceAtLeast(0)
                    indentUnit.repeat(level)
                }
                else -> {
                    if (width > blockWidths.last()) {
                        blockWidths += width
                    } else {
                        while (blockWidths.size > 1 && blockWidths.last() > width) blockWidths.removeAt(blockWidths.lastIndex)
                        // Dedent that lands between two known levels: treat it as its own level.
                        if (blockWidths.last() < width) blockWidths += width
                    }
                    val level = blockWidths.size - 1
                    anchorOrig = width
                    anchorNew = level * indentUnit.length
                    indentUnit.repeat(level)
                }
            }
            out += "$newIndent$cleanedBody"

            val scan = scanPythonLine(cleanedBody, null)
            inTripleQuote = scan.second
            bracketDepth = (bracketDepth + scan.first).coerceAtLeast(0)
            continued = inTripleQuote == null && !cleanedBody.startsWith("#") && cleanedBody.endsWith("\\")
        }

        while (out.isNotEmpty() && out.last().isEmpty()) {
            out.removeAt(out.lastIndex)
        }
        return out.joinToString("\n")
    }

    private fun normalizePythonLine(body: String): String {
        val sb = StringBuilder(body.length + 8)
        val n = body.length
        var i = 0
        while (i < n) {
            val c = body[i]
            if (c == '#') {
                if (sb.isNotEmpty()) {
                    while (sb.isNotEmpty() && sb.last() == ' ') sb.deleteCharAt(sb.lastIndex)
                    if (sb.isNotEmpty()) sb.append("  ")
                }
                sb.append(body, i, n)
                break
            }
            if (body.startsWith("\"\"\"", i) || body.startsWith("'''", i)) {
                val q = body.substring(i, i + 3)
                val end = scanTripleQuoteEnd(body, i + 3, q)
                sb.append(body, i, end)
                i = end
                continue
            }
            if (c == '"' || c == '\'') {
                val end = scanQuotedEnd(body, i, allowNewline = false)
                sb.append(body, i, end)
                i = end
                continue
            }
            if (c == ',') {
                sb.append(',')
                i++
                while (i < n && (body[i] == ' ' || body[i] == '\t')) i++
                if (i < n && body[i] !in ")]}#") sb.append(' ')
                continue
            }
            if (c == ' ' || c == '\t') {
                while (i < n && (body[i] == ' ' || body[i] == '\t')) i++
                if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ')
                continue
            }
            sb.append(c)
            i++
        }
        return sb.toString().trimEnd()
    }

    /**
     * Scans one Python line starting in triple-quote state [current] (or null). Returns the net
     * bracket depth change outside strings and comments, and the triple-quote state at line end.
     */
    private fun scanPythonLine(line: String, current: String?): Pair<Int, String?> {
        var state = current
        var depth = 0
        var i = 0
        val n = line.length
        while (i < n) {
            if (state != null) {
                if (line[i] == '\\') {
                    i += 2
                    continue
                }
                if (line.startsWith(state, i)) {
                    state = null
                    i += 3
                } else {
                    i++
                }
            } else {
                val c = line[i]
                if (c == '#') break
                if (line.startsWith("\"\"\"", i) || line.startsWith("'''", i)) {
                    state = line.substring(i, i + 3)
                    i += 3
                } else if (c == '"' || c == '\'') {
                    i = scanQuotedEnd(line, i, allowNewline = false)
                } else {
                    if (c == '(' || c == '[' || c == '{') depth++
                    else if (c == ')' || c == ']' || c == '}') depth--
                    i++
                }
            }
        }
        return depth to state
    }

    // endregion

    // region Shared Lexer Helpers

    private fun scanQuotedEnd(code: String, start: Int, allowNewline: Boolean): Int {
        val q = code[start]
        var i = start + 1
        while (i < code.length) {
            val c = code[i]
            if (c == '\\') {
                i += 2
                continue
            }
            if (c == q) return i + 1
            if (!allowNewline && c == '\n') return i
            i++
        }
        return code.length
    }

    private fun scanTripleQuoteEnd(code: String, start: Int, quote: String): Int {
        var i = start
        while (i < code.length) {
            if (code[i] == '\\') {
                i += 2
                continue
            }
            if (code.startsWith(quote, i)) return i + 3
            i++
        }
        return code.length
    }

    private fun scanRegexLiteralEnd(code: String, start: Int): Int {
        var i = start + 1
        var inClass = false
        while (i < code.length) {
            val c = code[i]
            if (c == '\\') {
                i += 2
                continue
            }
            if (c == '\n') return i
            if (c == '[') inClass = true
            else if (c == ']' && inClass) inClass = false
            else if (c == '/' && !inClass) {
                i++
                while (i < code.length && code[i].isLetter()) i++
                return i
            }
            i++
        }
        return code.length
    }

    private fun isRegexStart(prevChar: Char, prevWord: String): Boolean {
        if (prevWord in regexPrecedingKeywords) return true
        return prevChar in "\u0000([{,;:=!&|^~+-*%<>?"
    }

    private fun startsWithKeyword(code: String, index: Int, kw: String): Boolean {
        if (!code.startsWith(kw, index)) return false
        val after = index + kw.length
        return after >= code.length || !(code[after].isLetterOrDigit() || code[after] == '_' || code[after] == '$')
    }

    private fun String.indexOfFirstNonWs(start: Int): Int {
        var i = start
        while (i < length) {
            if (!this[i].isWhitespace()) return i
            i++
        }
        return -1
    }

    // endregion

    // region JSON Formatter

    private fun formatJson(code: String, indentUnit: String): String {
        val sb = StringBuilder(code.length + 32)
        var depth = 0
        var i = 0
        val n = code.length

        fun appendIndent(level: Int) {
            repeat(level.coerceAtLeast(0)) { sb.append(indentUnit) }
        }

        fun nextNonWs(from: Int): Char? {
            var k = from
            while (k < n && code[k].isWhitespace()) k++
            return if (k < n) code[k] else null
        }

        while (i < n) {
            val c = code[i]
            when {
                c.isWhitespace() -> i++
                c == '"' -> {
                    val end = scanQuotedEnd(code, i, allowNewline = false)
                    sb.append(code, i, end)
                    i = end
                }
                c == '{' || c == '[' -> {
                    val close = if (c == '{') '}' else ']'
                    val next = nextNonWs(i + 1)
                    if (next == close) {
                        sb.append(c).append(close)
                        i++
                        while (i < n && code[i] != close) i++
                        i++
                    } else {
                        sb.append(c).append('\n')
                        depth++
                        appendIndent(depth)
                        i++
                    }
                }
                c == '}' || c == ']' -> {
                    depth = (depth - 1).coerceAtLeast(0)
                    sb.append('\n')
                    appendIndent(depth)
                    sb.append(c)
                    i++
                }
                c == ',' -> {
                    sb.append(',').append('\n')
                    appendIndent(depth)
                    i++
                }
                c == ':' -> {
                    sb.append(": ")
                    i++
                }
                else -> {
                    sb.append(c)
                    i++
                }
            }
        }
        return sb.toString().trim()
    }

    // endregion

    // region CSS Formatter

    private fun formatCss(code: String, indentUnit: String): String {
        val sb = StringBuilder(code.length + 32)
        val n = code.length
        var i = 0
        var depth = 0

        fun trimTrailingSpacesOnLine() {
            while (sb.isNotEmpty() && (sb.last() == ' ' || sb.last() == '\t')) {
                sb.deleteCharAt(sb.lastIndex)
            }
        }

        fun ensureNewlineAndIndent(level: Int) {
            trimTrailingSpacesOnLine()
            if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
            repeat(level.coerceAtLeast(0)) { sb.append(indentUnit) }
        }

        while (i < n) {
            val c = code[i]
            when {
                c == '/' && i + 1 < n && code[i + 1] == '*' -> {
                    val close = code.indexOf("*/", i + 2)
                    val end = if (close == -1) n else close + 2
                    sb.append(code, i, end)
                    i = end
                    if (i < n && code[i] != '\n') {
                        ensureNewlineAndIndent(depth)
                    }
                }
                c == '"' || c == '\'' -> {
                    val end = scanQuotedEnd(code, i, allowNewline = false)
                    sb.append(code, i, end)
                    i = end
                }
                c.isWhitespace() -> {
                    val hadNewline = generateSequence(i) { it + 1 }
                        .takeWhile { it < n && code[it].isWhitespace() }
                        .any { code[it] == '\n' }
                    while (i < n && code[i].isWhitespace()) i++
                    if (sb.isNotEmpty() && sb.last() != '\n' && sb.last() != ' ' && i < n && code[i] !in "{};") {
                        if (hadNewline && depth == 0 && sb.last() == '}') {
                            sb.append("\n\n")
                        } else {
                            sb.append(' ')
                        }
                    }
                }
                c == '{' -> {
                    trimTrailingSpacesOnLine()
                    if (sb.isNotEmpty() && sb.last() != '\n') sb.append(' ')
                    sb.append('{')
                    depth++
                    ensureNewlineAndIndent(depth)
                    i++
                }
                c == '}' -> {
                    depth = (depth - 1).coerceAtLeast(0)
                    ensureNewlineAndIndent(depth)
                    sb.append('}')
                    var next = i + 1
                    while (next < n && code[next].isWhitespace()) next++
                    if (next < n && code[next] != '}') {
                        sb.append('\n')
                        if (depth == 0) sb.append('\n')
                        repeat(depth) { sb.append(indentUnit) }
                    }
                    i++
                }
                c == ';' -> {
                    trimTrailingSpacesOnLine()
                    sb.append(';')
                    var next = i + 1
                    while (next < n && code[next].isWhitespace()) next++
                    if (next < n && code[next] != '}') {
                        ensureNewlineAndIndent(depth)
                    }
                    i++
                }
                c == ':' -> {
                    trimTrailingSpacesOnLine()
                    sb.append(':')
                    // Add space after property colon inside a declaration block (not pseudo-classes at top level).
                    if (depth > 0) sb.append(' ')
                    i++
                    while (i < n && (code[i] == ' ' || code[i] == '\t')) i++
                }
                else -> {
                    sb.append(c)
                    i++
                }
            }
        }
        return sb.toString().lines().joinToString("\n") { it.trimEnd() }.trim()
    }

    // endregion

    // region SQL Formatter

    private val sqlKeywords = setOf(
        "SELECT", "DISTINCT", "FROM", "WHERE", "AND", "OR", "NOT", "IN", "IS", "NULL",
        "AS", "ON", "JOIN", "INNER", "LEFT", "RIGHT", "FULL", "OUTER", "CROSS",
        "GROUP", "BY", "HAVING", "ORDER", "ASC", "DESC", "LIMIT", "OFFSET",
        "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE", "CREATE", "TABLE",
        "PRIMARY", "KEY", "DEFAULT", "IF", "EXISTS", "UNION", "ALL",
    )

    private val sqlClauseStarters = setOf(
        "SELECT", "FROM", "WHERE", "INNER JOIN", "LEFT JOIN", "RIGHT JOIN",
        "FULL JOIN", "CROSS JOIN", "JOIN", "GROUP BY", "HAVING", "ORDER BY",
        "LIMIT", "OFFSET", "VALUES", "SET", "UNION",
    )

    private fun formatSql(code: String): String {
        val sb = StringBuilder(code.length + 16)
        val n = code.length
        var i = 0
        var lastTokenUpper = ""

        fun trimSpaces() {
            while (sb.isNotEmpty() && (sb.last() == ' ' || sb.last() == '\t')) {
                sb.deleteCharAt(sb.lastIndex)
            }
        }

        while (i < n) {
            val c = code[i]
            when {
                c == '-' && i + 1 < n && code[i + 1] == '-' -> {
                    val end = code.indexOf('\n', i).let { if (it == -1) n else it }
                    if (sb.isNotEmpty() && sb.last() !in "\n ") sb.append(' ')
                    sb.append(code, i, end)
                    i = end
                }
                c == '/' && i + 1 < n && code[i + 1] == '*' -> {
                    val close = code.indexOf("*/", i + 2)
                    val end = if (close == -1) n else close + 2
                    sb.append(code, i, end)
                    i = end
                }
                c == '\'' || c == '"' -> {
                    val end = scanQuotedEnd(code, i, allowNewline = false)
                    sb.append(code, i, end)
                    lastTokenUpper = ""
                    i = end
                }
                c.isWhitespace() -> {
                    while (i < n && code[i].isWhitespace()) i++
                    if (sb.isNotEmpty() && sb.last() !in "\n (") sb.append(' ')
                }
                c.isLetter() || c == '_' -> {
                    val start = i
                    while (i < n && (code[i].isLetterOrDigit() || code[i] == '_')) i++
                    val word = code.substring(start, i)
                    val upper = word.uppercase()
                    val rendered = if (upper in sqlKeywords) upper else word

                    val twoWord = if (lastTokenUpper.isNotEmpty()) "$lastTokenUpper $upper" else ""
                    if (twoWord in sqlClauseStarters) {
                        // Replace preceding "<lastTokenUpper> " with newline + "<twoWord>"
                        val removeLen = lastTokenUpper.length + 1
                        if (sb.length >= removeLen) {
                            val tail = sb.substring(sb.length - removeLen)
                            if (tail == "$lastTokenUpper ") {
                                sb.delete(sb.length - removeLen, sb.length)
                                trimSpaces()
                                if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                                sb.append(twoWord)
                                lastTokenUpper = upper
                                continue
                            }
                        }
                    }

                    if (upper in sqlClauseStarters && sb.isNotEmpty()) {
                        val twoWordStarter = upper in setOf("JOIN", "BY") && lastTokenUpper in setOf("INNER", "LEFT", "RIGHT", "FULL", "CROSS", "GROUP", "ORDER")
                        if (!twoWordStarter) {
                            trimSpaces()
                            if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                        }
                    }
                    sb.append(rendered)
                    lastTokenUpper = upper
                }
                c == ',' -> {
                    trimSpaces()
                    sb.append(", ")
                    i++
                    while (i < n && code[i].isWhitespace()) i++
                    lastTokenUpper = ""
                }
                c == ';' -> {
                    trimSpaces()
                    sb.append(';')
                    i++
                    while (i < n && code[i].isWhitespace()) i++
                    if (i < n) sb.append("\n\n")
                    lastTokenUpper = ""
                }
                else -> {
                    sb.append(c)
                    lastTokenUpper = ""
                    i++
                }
            }
        }
        return sb.toString().lines().joinToString("\n") { it.trimEnd() }.trim()
    }

    // endregion
}
