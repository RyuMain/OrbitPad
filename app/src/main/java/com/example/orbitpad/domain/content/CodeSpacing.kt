package com.example.orbitpad.domain.content

/**
 * Final spacing pass for the Format button, run after [CodeFormatter] has laid out lines and
 * indentation. Everything here is lexer-aware: strings, template literals, comments and regex
 * literals are copied untouched.
 *
 * - Spaces around assignment, comparison, logical and arithmetic operators (`a+b` -> `a + b`)
 *   while leaving unary minus, `i++`, spreads, ranges, `::`, `?.`, generics (`List<String>`) and
 *   JSX tags alone
 * - A space after `,`, after `;` inside `for (...)`, and after type / object-key colons
 *   (`name:string` -> `name: string`); spaced ternaries in JS/TS
 * - Padded single-line braces in JS/TS/Kotlin (`{a: 1}` -> `{ a: 1 }`)
 * - Python: PEP 8 keyword-argument `=` (no spaces) vs annotated defaults (spaces), compound
 *   headers split (`def f(): pass`), and two / one blank lines around top-level / nested defs
 * - CSS: missing final `;` added, media-query features spaced
 */
internal object CodeSpacing {

    fun apply(code: String, language: CodeLanguage, indentUnit: String): String = when (language) {
        CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT, CodeLanguage.KOTLIN, CodeLanguage.SQL ->
            spaceOperators(code, language)
        CodeLanguage.PYTHON -> pythonBlankLines(spaceOperators(splitPythonCompound(code, indentUnit), language))
        CodeLanguage.CSS -> cssPolish(code)
        CodeLanguage.HTML, CodeLanguage.JSON -> code
    }

    // region Operators

    private val jsKeywords = setOf(
        "return", "throw", "case", "typeof", "void", "delete", "await", "yield", "in", "of", "else",
        "new", "instanceof", "do", "export", "default", "const", "let", "var",
    )
    private val kotlinKeywords = setOf(
        "return", "in", "is", "as", "else", "throw", "fun", "val", "var", "if", "while", "when", "for",
    )
    private val pythonKeywords = setOf(
        "return", "in", "not", "and", "or", "is", "lambda", "yield", "else", "if", "elif", "while",
        "for", "import", "from", "print", "assert", "del", "raise", "with", "as", "await",
    )
    private val sqlKeywords = setOf(
        "select", "distinct", "from", "where", "and", "or", "not", "on", "join", "inner", "left",
        "right", "outer", "full", "cross", "by", "order", "group", "having", "limit", "offset",
        "as", "in", "is", "like", "between", "case", "when", "then", "else", "end", "set",
        "values", "into", "update", "insert", "delete", "union", "all", "returning", "exists",
    )

    /** Functions commonly called with explicit type arguments, so `name<` is a generic, not `<`. */
    private val genericCallers = setOf(
        "listOf", "mutableListOf", "setOf", "mutableSetOf", "mapOf", "mutableMapOf", "arrayOf",
        "emptyList", "emptySet", "emptyMap", "arrayListOf", "hashMapOf", "lazy", "useState",
        "useRef", "useMemo", "useCallback", "createContext", "fun", "class", "interface", "typealias",
    )

    private fun spacedOps(lang: CodeLanguage): List<String> = when (lang) {
        CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT -> listOf(
            "===", "!==", "**=", "&&=", "||=", "??=", "<<=", ">>=", "==", "!=", "<=", ">=",
            "&&", "||", "??", "+=", "-=", "*=", "/=", "%=", "=>", "**",
        )
        CodeLanguage.KOTLIN -> listOf(
            "===", "!==", "==", "!=", "<=", ">=", "&&", "||", "+=", "-=", "*=", "/=", "%=", "->", "?:",
        )
        CodeLanguage.PYTHON -> listOf(
            "**=", "//=", ">>=", "<<=", ":=", "==", "!=", "<=", ">=", "+=", "-=", "*=", "/=", "%=", "->", "//",
        )
        CodeLanguage.SQL -> listOf("<>", "!=", "<=", ">=", "||")
        else -> emptyList()
    }

    /** Multi-char tokens copied exactly, so their characters never trigger single-char rules. */
    private fun verbatimOps(lang: CodeLanguage): List<String> = when (lang) {
        CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT -> listOf(">>>", "...", "?.", "++", "--", "<<", ">>")
        CodeLanguage.KOTLIN -> listOf("..<", "...", "..", "::", "?.", "!!", "++", "--")
        CodeLanguage.PYTHON -> listOf("**", "<<", ">>", "...")
        CodeLanguage.SQL -> listOf("::")
        else -> emptyList()
    }

    private fun keywordsFor(lang: CodeLanguage) = when (lang) {
        CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT -> jsKeywords
        CodeLanguage.KOTLIN -> kotlinKeywords
        CodeLanguage.PYTHON -> pythonKeywords
        CodeLanguage.SQL -> sqlKeywords
        else -> emptySet()
    }

    private fun Char.isWordChar() = isLetterOrDigit() || this == '_' || this == '$'

    internal fun spaceOperators(code: String, lang: CodeLanguage): String {
        val js = lang == CodeLanguage.JAVASCRIPT || lang == CodeLanguage.TYPESCRIPT
        val kotlin = lang == CodeLanguage.KOTLIN
        val py = lang == CodeLanguage.PYTHON
        val sql = lang == CodeLanguage.SQL
        val spaced = spacedOps(lang)
        val verbatim = verbatimOps(lang)
        val keywords = keywordsFor(lang)

        val n = code.length
        val out = StringBuilder(n + n / 6)
        var lineStart = 0
        var i = 0
        val brackets = ArrayDeque<Char>()
        val paddedBraces = ArrayDeque<Boolean>()
        // Per line: `<` that opened a generic / JSX tag, and pending JS ternary `?`s.
        val angles = ArrayDeque<Char>()
        var ternaries = 0

        fun newLine() {
            lineStart = out.length
            angles.clear()
            ternaries = 0
        }

        fun copyTo(end: Int) {
            val from = out.length
            out.append(code, i, end)
            i = end
            val nl = out.lastIndexOf("\n")
            if (nl >= from) {
                lineStart = nl + 1
                angles.clear()
                ternaries = 0
            }
        }

        fun lineContentBlank(): Boolean {
            for (k in lineStart until out.length) if (out[k] != ' ' && out[k] != '\t') return false
            return true
        }

        fun trimTail() {
            if (lineContentBlank()) return
            while (out.length > lineStart && (out.last() == ' ' || out.last() == '\t')) out.setLength(out.length - 1)
        }

        fun lastSigIndex(): Int {
            var k = out.length - 1
            while (k >= lineStart && (out[k] == ' ' || out[k] == '\t')) k--
            return k
        }

        fun lastSig(): Char? = lastSigIndex().let { if (it >= lineStart) out[it] else null }

        fun lastWord(): String? {
            var k = lastSigIndex()
            val end = k + 1
            while (k >= lineStart && out[k].isWordChar()) k--
            return if (end > k + 1) out.substring(k + 1, end) else null
        }

        fun isOperandEnd(): Boolean {
            val idx = lastSigIndex()
            if (idx < lineStart) return false
            val c = out[idx]
            if (c == ')' || c == ']' || c == '"' || c == '\'' || c == '`') return true
            // Postfix `i++` / `i--` ends an operand too.
            if ((c == '+' || c == '-') && idx >= lineStart + 2 && out[idx - 1] == c && out[idx - 2].isWordChar()) return true
            if (!c.isWordChar()) return false
            val word = lastWord() ?: return true
            return word.lowercase() !in keywords
        }

        fun skipInputSpaces() {
            while (i < n && (code[i] == ' ' || code[i] == '\t')) i++
        }

        fun nextNonSpace(from: Int): Char? {
            var k = from
            while (k < n && (code[k] == ' ' || code[k] == '\t')) k++
            return if (k < n) code[k] else null
        }

        fun emitSpaced(op: String) {
            i += op.length
            trimTail()
            if (!lineContentBlank()) out.append(' ')
            out.append(op)
            skipInputSpaces()
            if (i < n && code[i] != '\n') out.append(' ')
        }

        /** `op` followed by exactly one space (unless the line ends): commas, type colons. */
        fun emitTrailingSpace(op: Char, trimBefore: Boolean) {
            i++
            if (trimBefore) trimTail()
            out.append(op)
            skipInputSpaces()
            if (i < n && code[i] != '\n' && code[i] !in ")]}") out.append(' ')
        }

        fun stringEnd(start: Int): Int {
            val q = code[start]
            if ((py || kotlin) && code.startsWith("$q$q$q", start) && q != '`') {
                val close = code.indexOf("$q$q$q", start + 3)
                return if (close == -1) n else close + 3
            }
            var k = start + 1
            var templateDepth = 0
            while (k < n) {
                val c = code[k]
                if (c == '\\' && !sql) {
                    k += 2
                    continue
                }
                if (q == '`') {
                    if (c == '$' && k + 1 < n && code[k + 1] == '{') {
                        templateDepth++
                        k += 2
                        continue
                    }
                    if (c == '}' && templateDepth > 0) templateDepth--
                    if (c == '`' && templateDepth == 0) return k + 1
                    k++
                    continue
                }
                if (c == '\n') return k
                if (c == q) {
                    if (sql && k + 1 < n && code[k + 1] == q) {
                        k += 2
                        continue
                    }
                    return k + 1
                }
                k++
            }
            return n
        }

        fun lineEnd(from: Int): Int = code.indexOf('\n', from).let { if (it == -1) n else it }

        fun isRegexStart(): Boolean {
            val prev = lastSig() ?: return true
            if (prev in "(,=:[!&|?{};+-*%<>~^") return true
            return prev.isWordChar() && lastWord() in jsKeywords
        }

        fun regexEnd(start: Int): Int? {
            var k = start + 1
            var inClass = false
            while (k < n) {
                val c = code[k]
                when {
                    c == '\n' -> return null
                    c == '\\' -> k++
                    c == '[' -> inClass = true
                    c == ']' -> inClass = false
                    c == '/' && !inClass -> {
                        k++
                        while (k < n && code[k].isLetter()) k++
                        return k
                    }
                }
                k++
            }
            return null
        }

        /** Whether the `{` at [start] closes again on the same line (so it can be padded). */
        fun closesOnSameLine(start: Int): Boolean {
            var depth = 0
            var k = start
            val end = lineEnd(start)
            while (k < end) {
                when (code[k]) {
                    '"', '\'', '`' -> {
                        k = stringEnd(k)
                        continue
                    }
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) return true
                    }
                }
                k++
            }
            return false
        }

        /** Python: inside `f(...)`, `=` is a keyword argument (no spaces) unless the param is annotated. */
        fun pythonKeywordArgEquals(): Boolean {
            if (brackets.lastOrNull() != '(') return false
            var k = out.length - 1
            var depth = 0
            while (k >= 0) {
                val c = out[k]
                if (c == ')' || c == ']' || c == '}') depth++
                if (c == '(' || c == '[' || c == '{') {
                    if (depth == 0) break
                    depth--
                }
                if (depth == 0 && c == ',') break
                if (depth == 0 && c == ':') return false
                k--
            }
            return true
        }

        while (i < n) {
            val c = code[i]

            if (c == '\n') {
                trimTail()
                out.append('\n')
                i++
                newLine()
                continue
            }

            // Strings and comments are copied untouched.
            if (c == '"' || c == '\'' || (c == '`' && (js || sql))) {
                copyTo(stringEnd(i))
                continue
            }
            if ((js || kotlin) && code.startsWith("//", i)) {
                copyTo(lineEnd(i))
                continue
            }
            if ((js || kotlin || sql) && code.startsWith("/*", i)) {
                val close = code.indexOf("*/", i + 2)
                copyTo(if (close == -1) n else close + 2)
                continue
            }
            if (py && c == '#') {
                copyTo(lineEnd(i))
                continue
            }
            if (sql && code.startsWith("--", i)) {
                copyTo(lineEnd(i))
                continue
            }
            if (js && c == '/' && isRegexStart()) {
                val end = regexEnd(i)
                if (end != null) {
                    copyTo(end)
                    continue
                }
            }

            // Inside a generic or JSX tag: leave everything but commas as written. JSX attributes
            // keep a tight `=` (`className="card"`), undoing the layout pass's blanket spacing.
            if (angles.isNotEmpty() && (js || kotlin)) {
                when (c) {
                    '<' -> angles.addLast('<')
                    '>' -> angles.removeLast()
                    ',' -> {
                        emitTrailingSpace(',', trimBefore = true)
                        continue
                    }
                    '=' -> if (angles.last() == 'J' && code.getOrNull(i + 1) != '>') {
                        trimTail()
                        out.append('=')
                        i++
                        skipInputSpaces()
                        continue
                    }
                }
                out.append(c)
                i++
                continue
            }

            val verbatimOp = verbatim.firstOrNull { code.startsWith(it, i) }
            if (verbatimOp != null) {
                out.append(verbatimOp)
                i += verbatimOp.length
                continue
            }

            val compound = spaced.firstOrNull { code.startsWith(it, i) }
            if (compound != null) {
                emitSpaced(compound)
                continue
            }

            when (c) {
                '(', '[' -> {
                    brackets.addLast(c)
                    out.append(c)
                    i++
                }
                ')', ']' -> {
                    if (brackets.isNotEmpty()) brackets.removeLast()
                    out.append(c)
                    i++
                }
                '{' -> {
                    brackets.addLast('{')
                    val pad = (js || kotlin) && i + 1 < n && code[i + 1] !in " \t\n}" && closesOnSameLine(i)
                    paddedBraces.addLast(pad)
                    out.append(if (pad) "{ " else "{")
                    i++
                    if (pad) skipInputSpaces()
                }
                '}' -> {
                    if (brackets.isNotEmpty()) brackets.removeLast()
                    val pad = paddedBraces.removeLastOrNull() ?: false
                    if (pad && !lineContentBlank()) {
                        trimTail()
                        out.append(' ')
                    }
                    out.append('}')
                    i++
                }
                '=' -> {
                    if (py && pythonKeywordArgEquals()) {
                        trimTail()
                        out.append('=')
                        i++
                        skipInputSpaces()
                    } else {
                        emitSpaced("=")
                    }
                }
                '<' -> {
                    val prevChar = out.lastOrNull()
                    val word = if (prevChar != null && prevChar.isWordChar()) lastWord() else null
                    val next = code.getOrNull(i + 1)
                    val comparison = when {
                        py || sql -> true
                        word != null -> word[0].isLowerCase() && word !in genericCallers &&
                            word !in keywords && next != null && (next.isDigit() || next.isLowerCase() || next in "(-")
                        else -> isOperandEnd() && next == ' '
                    }
                    if (comparison) emitSpaced("<") else {
                        // `<div` after a non-word character is a JSX tag; after a name it's a generic.
                        val jsx = js && word == null && next != null && next.isLetter()
                        if (js || kotlin) angles.addLast(if (jsx) 'J' else '<')
                        out.append('<')
                        i++
                    }
                }
                '>' -> {
                    val next = nextNonSpace(i + 1)
                    if (isOperandEnd() && next != null && next != '\n' && (next.isWordChar() || next in "(\"'-!")) {
                        emitSpaced(">")
                    } else {
                        out.append('>')
                        i++
                    }
                }
                '+', '-', '*', '/', '%' -> {
                    val prevIdx = lastSigIndex()
                    val exponent = (c == '+' || c == '-') && prevIdx >= lineStart + 1 &&
                        out[prevIdx].lowercaseChar() == 'e' && out[prevIdx - 1].isDigit() &&
                        (lastWord()?.firstOrNull()?.isDigit() == true)
                    if (isOperandEnd() && !exponent) emitSpaced(c.toString()) else {
                        out.append(c)
                        i++
                    }
                }
                ',' -> emitTrailingSpace(',', trimBefore = true)
                ';' -> {
                    if (brackets.lastOrNull() == '(' && (js || kotlin)) {
                        emitTrailingSpace(';', trimBefore = true)
                    } else {
                        out.append(';')
                        i++
                    }
                }
                '?' -> {
                    val next = code.getOrNull(i + 1)
                    if (js && next != null && next !in ":),=;" && next != '\n' && isOperandEnd()) {
                        ternaries++
                        emitSpaced("?")
                    } else {
                        out.append('?')
                        i++
                    }
                }
                ':' -> when {
                    sql -> {
                        out.append(':')
                        i++
                    }
                    js && ternaries > 0 -> {
                        ternaries--
                        emitSpaced(":")
                    }
                    py && brackets.lastOrNull() == '[' -> {
                        out.append(':')
                        i++
                    }
                    py && nextNonSpace(i + 1) == '#' -> {
                        trimTail()
                        out.append(":  ")
                        i++
                        skipInputSpaces()
                    }
                    else -> emitTrailingSpace(':', trimBefore = !kotlin)
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        trimTail()
        return out.toString()
    }

    // endregion

    // region Python layout

    private val pythonCompoundHeader = Regex("""^(def|class|if|elif|else|for|while|try|except|finally|with|async\s+def|async\s+for|async\s+with)\b""")

    /** `def g(self): pass` -> header on one line, body indented on the next. */
    internal fun splitPythonCompound(code: String, indentUnit: String): String {
        val out = StringBuilder(code.length + 16)
        var inTriple: String? = null
        var depth = 0
        for ([index, line] in code.split('\n').withIndex()) {
            if (index > 0) out.append('\n')
            val startDepth = depth
            val startTriple = inTriple
            // Track triple quotes and bracket depth for the next line.
            var k = 0
            while (k < line.length) {
                val c = line[k]
                if (inTriple != null) {
                    val close = line.indexOf(inTriple, k)
                    if (close == -1) {
                        k = line.length
                    } else {
                        k = close + 3
                        inTriple = null
                    }
                    continue
                }
                when {
                    c == '#' -> k = line.length
                    line.startsWith("\"\"\"", k) || line.startsWith("'''", k) -> {
                        inTriple = line.substring(k, k + 3)
                        k += 3
                    }
                    c == '"' || c == '\'' -> {
                        var e = k + 1
                        while (e < line.length && line[e] != c) e += if (line[e] == '\\') 2 else 1
                        k = e + 1
                    }
                    c in "([{" -> { depth++; k++ }
                    c in ")]}" -> { depth = (depth - 1).coerceAtLeast(0); k++ }
                    else -> k++
                }
            }
            val indent = line.takeWhile { it == ' ' || it == '\t' }
            val body = line.substring(indent.length)
            if (startTriple != null || startDepth > 0 || !pythonCompoundHeader.containsMatchIn(body)) {
                out.append(line)
                continue
            }
            val colon = topLevelColon(body)
            val rest = if (colon == -1) "" else body.substring(colon + 1).trim()
            if (colon == -1 || rest.isEmpty() || rest.startsWith("#")) {
                out.append(line)
                continue
            }
            out.append(indent).append(body, 0, colon + 1).append('\n').append(indent).append(indentUnit).append(rest)
        }
        return out.toString()
    }

    /** Index of the first `:` outside brackets and strings (not `:=`), or -1. */
    private fun topLevelColon(body: String): Int {
        var depth = 0
        var k = 0
        while (k < body.length) {
            val c = body[k]
            when {
                c == '#' -> return -1
                c == '"' || c == '\'' -> {
                    var e = k + 1
                    while (e < body.length && body[e] != c) e += if (body[e] == '\\') 2 else 1
                    k = e
                }
                c in "([{" -> depth++
                c in ")]}" -> depth--
                c == ':' && depth == 0 && body.getOrNull(k + 1) != '=' -> {
                    // `lambda x: ...` inside a header belongs to the lambda, not the header.
                    val before = body.substring(0, k)
                    if (Regex("""\blambda\b[^:]*$""").containsMatchIn(before)) {
                        k++
                        continue
                    }
                    return k
                }
            }
            k++
        }
        return -1
    }

    private val pythonDefStart = Regex("""^(def|class|async\s+def)\b""")

    /**
     * PEP 8 blank lines: two around top-level `def` / `class` (counting their decorators and the
     * comments directly above them), one before a nested `def`, except right under its header.
     */
    internal fun pythonBlankLines(code: String): String {
        val lines = code.split('\n')
        fun indentOf(s: String) = s.takeWhile { it == ' ' }.length
        val result = mutableListOf<String>()
        var lastTopLevelWasDef = false

        for ((k, line) in lines.withIndex()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                result += ""
                continue
            }
            val indent = indentOf(line)
            val prevNonBlank = (k - 1 downTo 0).firstOrNull { lines[it].isNotBlank() }
            val prevLine = prevNonBlank?.let { lines[it] }
            val prevTrim = prevLine?.trim()

            val isDecorator = trimmed.startsWith("@")
            val isDef = pythonDefStart.containsMatchIn(trimmed) || isDecorator
            // Only the first line of a decorator chain (or a def with no decorators) starts a
            // definition, and not when a comment directly above already carries the spacing.
            val directlyUnder = prevNonBlank == k - 1 && prevLine != null && indentOf(prevLine) == indent
            val startsDefinition = isDef && !(directlyUnder && (prevTrim!!.startsWith("@") || prevTrim.startsWith("#")))
            // A comment block directly above a def (no blank between) belongs to it; spacing goes
            // before the block's first comment line.
            val commentAttached = trimmed.startsWith("#") && prevTrim?.startsWith("#") != true && run {
                val nextCode = (k + 1 until lines.size).firstOrNull { !lines[it].trim().startsWith("#") }
                    ?: return@run false
                val touching = (k + 1..nextCode).none { lines[it].isBlank() }
                val target = lines[nextCode].trim()
                touching && (pythonDefStart.containsMatchIn(target) || target.startsWith("@"))
            }

            val required: Int? = when {
                prevNonBlank == null -> null
                (startsDefinition || commentAttached) && indent == 0 -> 2
                (startsDefinition || commentAttached) && indent > 0 ->
                    if (prevTrim!!.endsWith(":") && indentOf(prevLine) < indent) 0 else 1
                // Top-level code right after a def/class body.
                indent == 0 && lastTopLevelWasDef && indentOf(prevLine!!) > 0 && !trimmed.startsWith("#") -> 2
                else -> null
            }
            if (required != null) {
                while (result.isNotEmpty() && result.last().isEmpty()) result.removeAt(result.lastIndex)
                repeat(required) { result += "" }
            }
            if (indent == 0 && !trimmed.startsWith("#") && !isDecorator) {
                lastTopLevelWasDef = pythonDefStart.containsMatchIn(trimmed)
            }
            result += line
        }
        while (result.isNotEmpty() && result.last().isEmpty()) result.removeAt(result.lastIndex)
        return result.joinToString("\n")
    }

    // endregion

    // region CSS

    private val mediaFeature = Regex("""\(\s*([\w-]+)\s*:\s*""")

    internal fun cssPolish(code: String): String {
        val lines = code.split('\n').toMutableList()
        for (k in lines.indices) {
            val trimmed = lines[k].trim()
            if (trimmed.startsWith("@media") || trimmed.startsWith("@supports") || trimmed.startsWith("@container")) {
                lines[k] = mediaFeature.replace(lines[k]) { "(${it.groupValues[1]}: " }
                continue
            }
            val next = (k + 1 until lines.size).firstOrNull { lines[it].isNotBlank() }?.let { lines[it].trim() }
            val isDeclaration = ':' in trimmed && !trimmed.endsWith(";") && !trimmed.endsWith("{") &&
                !trimmed.endsWith("}") && !trimmed.endsWith(",") && !trimmed.startsWith("/*") &&
                !trimmed.startsWith("*") && !trimmed.startsWith("@")
            if (isDeclaration && next != null && next.startsWith("}")) lines[k] = lines[k].trimEnd() + ";"
        }
        return lines.joinToString("\n")
    }

    // endregion
}
