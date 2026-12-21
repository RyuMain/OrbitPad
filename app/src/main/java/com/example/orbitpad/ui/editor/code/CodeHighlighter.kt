package com.example.orbitpad.ui.editor.code

import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import com.example.orbitpad.domain.content.CodeLanguage
import com.example.orbitpad.ui.theme.CelestialBlue
import com.example.orbitpad.ui.theme.CelestialLavender
import com.example.orbitpad.ui.theme.CelestialMint
import com.example.orbitpad.ui.theme.ProGold
import com.example.orbitpad.ui.theme.ProGoldDeep
import com.example.orbitpad.ui.theme.SlateMuted
import com.example.orbitpad.ui.theme.SoftCoral
import com.example.orbitpad.ui.theme.StarMuted
import com.example.orbitpad.ui.theme.TelemetryBlue
import com.example.orbitpad.ui.theme.TelemetryRed
import com.example.orbitpad.ui.theme.TelemetryTeal
import com.example.orbitpad.ui.theme.TelemetryViolet

enum class CodeTokenType {
    KEYWORD,
    TYPE_OR_TAG,
    STRING,
    NUMBER,
    COMMENT,
    ATTRIBUTE,
    PUNCTUATION,
}

data class CodeTokenSpan(val start: Int, val end: Int, val type: CodeTokenType)

@Immutable
data class CodeSyntaxPalette(
    val keyword: Color,
    val typeOrTag: Color,
    val string: Color,
    val number: Color,
    val comment: Color,
    val attribute: Color,
    val punctuation: Color,
) {
    fun styleFor(type: CodeTokenType): SpanStyle {
        val color = when (type) {
            CodeTokenType.KEYWORD -> keyword
            CodeTokenType.TYPE_OR_TAG -> typeOrTag
            CodeTokenType.STRING -> string
            CodeTokenType.NUMBER -> number
            CodeTokenType.COMMENT -> comment
            CodeTokenType.ATTRIBUTE -> attribute
            CodeTokenType.PUNCTUATION -> punctuation
        }
        return if (type == CodeTokenType.COMMENT) {
            SpanStyle(color = color, fontStyle = FontStyle.Italic)
        } else {
            SpanStyle(color = color)
        }
    }

    companion object {
        val Dark = CodeSyntaxPalette(
            keyword = CelestialLavender,
            typeOrTag = CelestialBlue,
            string = CelestialMint,
            number = ProGold,
            comment = StarMuted,
            attribute = SoftCoral,
            punctuation = StarMuted.copy(alpha = 0.85f),
        )

        val Light = CodeSyntaxPalette(
            keyword = TelemetryViolet,
            typeOrTag = TelemetryBlue,
            string = TelemetryTeal,
            number = ProGoldDeep,
            comment = SlateMuted,
            attribute = TelemetryRed,
            punctuation = SlateMuted,
        )
    }
}

class CodeOutputTransformation(
    private val language: CodeLanguage,
    private val palette: CodeSyntaxPalette,
) : OutputTransformation {
    override fun TextFieldBuffer.transformOutput() {
        val raw = asCharSequence().toString()
        if (raw.isEmpty()) return
        CodeHighlighter.tokenize(raw, language).forEach { span ->
            if (span.start < span.end && span.end <= length) {
                addStyle(palette.styleFor(span.type), span.start, span.end)
            }
        }
    }
}

object CodeHighlighter {

    private val pythonKeywords = setOf(
        "and", "as", "assert", "async", "await", "break", "case", "class", "continue",
        "def", "del", "elif", "else", "except", "False", "finally", "for", "from",
        "global", "if", "import", "in", "is", "lambda", "match", "None", "nonlocal",
        "not", "or", "pass", "raise", "return", "self", "True", "try", "while", "with", "yield",
    )

    private val pythonBuiltins = setOf(
        "Any", "bool", "bytes", "dict", "enumerate", "Exception", "filter", "float",
        "int", "len", "list", "map", "open", "Optional", "print", "range", "set",
        "str", "super", "tuple", "type", "zip",
    )

    private val jsKeywords = setOf(
        "async", "await", "break", "case", "catch", "class", "const", "continue",
        "debugger", "default", "delete", "do", "else", "export", "extends", "false",
        "finally", "for", "from", "function", "if", "import", "in", "instanceof",
        "let", "new", "null", "of", "return", "static", "super", "switch", "this",
        "throw", "true", "try", "typeof", "undefined", "var", "void", "while", "with", "yield",
    )

    private val tsExtraKeywords = setOf(
        "abstract", "any", "as", "declare", "enum", "implements", "infer", "interface",
        "is", "keyof", "namespace", "never", "override", "private", "protected",
        "public", "readonly", "satisfies", "type", "unknown",
    )

    private val jsTsTypes = setOf(
        "Array", "bigint", "boolean", "console", "Date", "document", "Error", "JSON",
        "Map", "Math", "number", "object", "Omit", "Partial", "Pick", "Promise",
        "Readonly", "Record", "Required", "Set", "string", "symbol", "window",
    )

    private val kotlinKeywords = setOf(
        "abstract", "actual", "annotation", "as", "break", "by", "catch", "class",
        "companion", "const", "constructor", "continue", "crossinline", "data", "do",
        "else", "enum", "expect", "external", "false", "final", "finally", "for", "fun",
        "if", "import", "in", "infix", "init", "inline", "inner", "interface", "internal",
        "is", "lateinit", "noinline", "null", "object", "open", "operator", "out",
        "override", "package", "private", "protected", "public", "reified", "return",
        "sealed", "super", "suspend", "tailrec", "this", "throw", "true", "try",
        "typealias", "typeof", "val", "var", "vararg", "when", "where", "while",
    )

    private val kotlinTypes = setOf(
        "Any", "Boolean", "Byte", "Char", "Double", "Float", "Int", "List", "Long",
        "Map", "MutableList", "MutableMap", "MutableSet", "Nothing", "Pair", "Result",
        "Set", "Short", "String", "Triple", "Unit",
    )

    private val sqlKeywords = setOf(
        "ADD", "ALL", "ALTER", "AND", "AS", "ASC", "BETWEEN", "BY", "CASE", "CHECK",
        "COALESCE", "COUNT", "CREATE", "CROSS", "DEFAULT", "DELETE", "DESC", "DISTINCT",
        "DROP", "ELSE", "END", "EXISTS", "FALSE", "FROM", "FULL", "GROUP", "HAVING",
        "IF", "IN", "INDEX", "INNER", "INSERT", "INTO", "IS", "JOIN", "KEY", "LEFT",
        "LIKE", "LIMIT", "NOT", "NULL", "OFFSET", "ON", "OR", "ORDER", "OUTER", "PRIMARY",
        "REFERENCES", "RIGHT", "SELECT", "SET", "SUM", "TABLE", "THEN", "TRUE", "UNION",
        "UNIQUE", "UPDATE", "VALUES", "WHEN", "WHERE",
    )

    private val sqlTypes = setOf(
        "BIGINT", "BLOB", "BOOLEAN", "CHAR", "DATE", "DATETIME", "DECIMAL", "DOUBLE",
        "FLOAT", "INT", "INTEGER", "JSON", "NUMERIC", "REAL", "TEXT", "TIMESTAMP", "VARCHAR",
    )

    fun highlight(code: String, language: CodeLanguage, palette: CodeSyntaxPalette): AnnotatedString {
        if (code.isEmpty()) return AnnotatedString("")
        val spans = tokenize(code, language)
        return buildAnnotatedString {
            append(code)
            spans.forEach { span ->
                val color = when (span.type) {
                    CodeTokenType.KEYWORD -> palette.keyword
                    CodeTokenType.TYPE_OR_TAG -> palette.typeOrTag
                    CodeTokenType.STRING -> palette.string
                    CodeTokenType.NUMBER -> palette.number
                    CodeTokenType.COMMENT -> palette.comment
                    CodeTokenType.ATTRIBUTE -> palette.attribute
                    CodeTokenType.PUNCTUATION -> palette.punctuation
                }
                val style = if (span.type == CodeTokenType.COMMENT) {
                    SpanStyle(color = color, fontStyle = FontStyle.Italic)
                } else {
                    SpanStyle(color = color)
                }
                addStyle(style, span.start, span.end)
            }
        }
    }

    fun tokenize(code: String, language: CodeLanguage): List<CodeTokenSpan> = when (language) {
        CodeLanguage.HTML -> tokenizeHtml(code)
        CodeLanguage.CSS -> tokenizeCss(code)
        CodeLanguage.PYTHON -> tokenizePython(code)
        CodeLanguage.JAVASCRIPT -> tokenizeJsTs(code, isTypeScript = false)
        CodeLanguage.TYPESCRIPT -> tokenizeJsTs(code, isTypeScript = true)
        CodeLanguage.KOTLIN -> tokenizeKotlin(code)
        CodeLanguage.JSON -> tokenizeJson(code)
        CodeLanguage.SQL -> tokenizeSql(code)
    }

    private fun tokenizePython(code: String): List<CodeTokenSpan> {
        val spans = mutableListOf<CodeTokenSpan>()
        val n = code.length
        var i = 0
        while (i < n) {
            val c = code[i]
            when {
                c == '#' -> {
                    val end = code.indexOf('\n', i).let { if (it == -1) n else it }
                    spans += CodeTokenSpan(i, end, CodeTokenType.COMMENT)
                    i = end
                }
                isPythonTripleQuote(code, i) -> {
                    val quote = code.substring(i, i + 3)
                    val end = findClosingTripleQuote(code, i + 3, quote)
                    spans += CodeTokenSpan(i, end, CodeTokenType.STRING)
                    i = end
                }
                isPythonStringPrefix(code, i) -> {
                    val quoteIndex = i + 1
                    val end = if (quoteIndex + 2 < n && code[quoteIndex] == code[quoteIndex + 1] && code[quoteIndex] == code[quoteIndex + 2]) {
                        findClosingTripleQuote(code, quoteIndex + 3, code.substring(quoteIndex, quoteIndex + 3))
                    } else {
                        findClosingQuote(code, quoteIndex + 1, code[quoteIndex], allowNewline = false)
                    }
                    spans += CodeTokenSpan(i, end, CodeTokenType.STRING)
                    i = end
                }
                c == '"' || c == '\'' -> {
                    val end = findClosingQuote(code, i + 1, c, allowNewline = false)
                    spans += CodeTokenSpan(i, end, CodeTokenType.STRING)
                    i = end
                }
                c == '@' && i + 1 < n && isIdentStart(code[i + 1]) -> {
                    val end = scanIdentEnd(code, i + 1)
                    spans += CodeTokenSpan(i, end, CodeTokenType.ATTRIBUTE)
                    i = end
                }
                c.isDigit() -> {
                    val end = scanNumberEnd(code, i)
                    spans += CodeTokenSpan(i, end, CodeTokenType.NUMBER)
                    i = end
                }
                isIdentStart(c) -> {
                    val end = scanIdentEnd(code, i)
                    val word = code.substring(i, end)
                    when {
                        word in pythonKeywords -> spans += CodeTokenSpan(i, end, CodeTokenType.KEYWORD)
                        word in pythonBuiltins || word.first().isUpperCase() ->
                            spans += CodeTokenSpan(i, end, CodeTokenType.TYPE_OR_TAG)
                    }
                    i = end
                }
                else -> i++
            }
        }
        return spans
    }

    private fun tokenizeJsTs(code: String, isTypeScript: Boolean): List<CodeTokenSpan> {
        val spans = mutableListOf<CodeTokenSpan>()
        val n = code.length
        var i = 0
        while (i < n) {
            val c = code[i]
            when {
                c == '/' && i + 1 < n && code[i + 1] == '/' -> {
                    val end = code.indexOf('\n', i).let { if (it == -1) n else it }
                    spans += CodeTokenSpan(i, end, CodeTokenType.COMMENT)
                    i = end
                }
                c == '/' && i + 1 < n && code[i + 1] == '*' -> {
                    val close = code.indexOf("*/", i + 2)
                    val end = if (close == -1) n else close + 2
                    spans += CodeTokenSpan(i, end, CodeTokenType.COMMENT)
                    i = end
                }
                c == '"' || c == '\'' || c == '`' -> {
                    val end = findClosingQuote(code, i + 1, c, allowNewline = c == '`')
                    spans += CodeTokenSpan(i, end, CodeTokenType.STRING)
                    i = end
                }
                isTypeScript && c == '@' && i + 1 < n && isIdentStart(code[i + 1]) -> {
                    val end = scanIdentEnd(code, i + 1)
                    spans += CodeTokenSpan(i, end, CodeTokenType.ATTRIBUTE)
                    i = end
                }
                c.isDigit() -> {
                    val end = scanNumberEnd(code, i)
                    spans += CodeTokenSpan(i, end, CodeTokenType.NUMBER)
                    i = end
                }
                isIdentStart(c) -> {
                    val end = scanIdentEnd(code, i)
                    val word = code.substring(i, end)
                    when {
                        word in jsKeywords || (isTypeScript && word in tsExtraKeywords) ->
                            spans += CodeTokenSpan(i, end, CodeTokenType.KEYWORD)
                        word in jsTsTypes || word.first().isUpperCase() ->
                            spans += CodeTokenSpan(i, end, CodeTokenType.TYPE_OR_TAG)
                    }
                    i = end
                }
                else -> i++
            }
        }
        return spans
    }

    private fun tokenizeHtml(code: String): List<CodeTokenSpan> {
        val spans = mutableListOf<CodeTokenSpan>()
        val n = code.length
        var i = 0
        while (i < n) {
            if (code.startsWith("<!--", i)) {
                val close = code.indexOf("-->", i + 4)
                val end = if (close == -1) n else close + 3
                spans += CodeTokenSpan(i, end, CodeTokenType.COMMENT)
                i = end
                continue
            }
            if (code.startsWith("<!", i)) {
                val close = code.indexOf('>', i + 2)
                val end = if (close == -1) n else close + 1
                spans += CodeTokenSpan(i, end, CodeTokenType.KEYWORD)
                i = end
                continue
            }
            // Only a real tag opener ("<div", "</div") enters tag mode; a lone "<" (e.g. `a < b`) is plain text.
            if (code[i] == '<' && i + 1 < n && (code[i + 1].isLetter() || code[i + 1] == '/')) {
                val tagStart = i
                var j = i + 1
                if (j < n && code[j] == '/') j++
                spans += CodeTokenSpan(tagStart, j, CodeTokenType.PUNCTUATION)

                // Tag name
                if (j < n && code[j].isLetter()) {
                    val nameStart = j
                    while (j < n && (code[j].isLetterOrDigit() || code[j] == '-' || code[j] == ':')) j++
                    spans += CodeTokenSpan(nameStart, j, CodeTokenType.TYPE_OR_TAG)
                }

                // Inside tag: attributes, strings, and closing bracket
                while (j < n && code[j] != '>') {
                    when {
                        code[j].isWhitespace() -> j++
                        code[j] == '/' && j + 1 < n && code[j + 1] == '>' -> {
                            spans += CodeTokenSpan(j, j + 2, CodeTokenType.PUNCTUATION)
                            j += 2
                            break
                        }
                        code[j] == '"' || code[j] == '\'' -> {
                            val end = findClosingQuote(code, j + 1, code[j], allowNewline = true)
                            spans += CodeTokenSpan(j, end, CodeTokenType.STRING)
                            j = end
                        }
                        code[j] == '=' -> {
                            spans += CodeTokenSpan(j, j + 1, CodeTokenType.PUNCTUATION)
                            j++
                        }
                        code[j].isLetter() || code[j] == '@' || code[j] == ':' -> {
                            val attrStart = j
                            while (j < n && (code[j].isLetterOrDigit() || code[j] in "-_:@.")) j++
                            spans += CodeTokenSpan(attrStart, j, CodeTokenType.ATTRIBUTE)
                        }
                        else -> j++
                    }
                }
                if (j < n && code[j] == '>') {
                    spans += CodeTokenSpan(j, j + 1, CodeTokenType.PUNCTUATION)
                    j++
                }
                i = j
                continue
            }
            i++
        }
        return spans
    }

    private fun tokenizeKotlin(code: String): List<CodeTokenSpan> {
        val spans = mutableListOf<CodeTokenSpan>()
        val n = code.length
        var i = 0
        while (i < n) {
            val c = code[i]
            when {
                c == '/' && i + 1 < n && code[i + 1] == '/' -> {
                    val end = code.indexOf('\n', i).let { if (it == -1) n else it }
                    spans += CodeTokenSpan(i, end, CodeTokenType.COMMENT)
                    i = end
                }
                c == '/' && i + 1 < n && code[i + 1] == '*' -> {
                    val close = code.indexOf("*/", i + 2)
                    val end = if (close == -1) n else close + 2
                    spans += CodeTokenSpan(i, end, CodeTokenType.COMMENT)
                    i = end
                }
                code.startsWith("\"\"\"", i) -> {
                    val end = findClosingTripleQuote(code, i + 3, "\"\"\"")
                    spans += CodeTokenSpan(i, end, CodeTokenType.STRING)
                    i = end
                }
                c == '"' || c == '\'' -> {
                    val end = findClosingQuote(code, i + 1, c, allowNewline = false)
                    spans += CodeTokenSpan(i, end, CodeTokenType.STRING)
                    i = end
                }
                c == '@' && i + 1 < n && isIdentStart(code[i + 1]) -> {
                    val end = scanIdentEnd(code, i + 1)
                    spans += CodeTokenSpan(i, end, CodeTokenType.ATTRIBUTE)
                    i = end
                }
                c.isDigit() -> {
                    val end = scanNumberEnd(code, i)
                    spans += CodeTokenSpan(i, end, CodeTokenType.NUMBER)
                    i = end
                }
                isIdentStart(c) -> {
                    val end = scanIdentEnd(code, i)
                    val word = code.substring(i, end)
                    when {
                        word in kotlinKeywords -> spans += CodeTokenSpan(i, end, CodeTokenType.KEYWORD)
                        word in kotlinTypes || word.first().isUpperCase() ->
                            spans += CodeTokenSpan(i, end, CodeTokenType.TYPE_OR_TAG)
                    }
                    i = end
                }
                else -> i++
            }
        }
        return spans
    }

    private fun tokenizeCss(code: String): List<CodeTokenSpan> {
        val spans = mutableListOf<CodeTokenSpan>()
        val n = code.length
        var i = 0
        var braceDepth = 0
        while (i < n) {
            val c = code[i]
            when {
                c == '/' && i + 1 < n && code[i + 1] == '*' -> {
                    val close = code.indexOf("*/", i + 2)
                    val end = if (close == -1) n else close + 2
                    spans += CodeTokenSpan(i, end, CodeTokenType.COMMENT)
                    i = end
                }
                c == '"' || c == '\'' -> {
                    val end = findClosingQuote(code, i + 1, c, allowNewline = false)
                    spans += CodeTokenSpan(i, end, CodeTokenType.STRING)
                    i = end
                }
                c == '{' -> {
                    spans += CodeTokenSpan(i, i + 1, CodeTokenType.PUNCTUATION)
                    braceDepth++
                    i++
                }
                c == '}' -> {
                    spans += CodeTokenSpan(i, i + 1, CodeTokenType.PUNCTUATION)
                    braceDepth = (braceDepth - 1).coerceAtLeast(0)
                    i++
                }
                c == '@' && i + 1 < n && code[i + 1].isLetter() -> {
                    var end = i + 1
                    while (end < n && (code[end].isLetterOrDigit() || code[end] == '-')) end++
                    spans += CodeTokenSpan(i, end, CodeTokenType.KEYWORD)
                    i = end
                }
                c == '#' && i + 1 < n && (code[i + 1].isLetterOrDigit() || code[i + 1] == '-' || code[i + 1] == '_') -> {
                    var end = i + 1
                    while (end < n && (code[end].isLetterOrDigit() || code[end] == '-' || code[end] == '_')) end++
                    spans += CodeTokenSpan(i, end, if (braceDepth > 0) CodeTokenType.NUMBER else CodeTokenType.TYPE_OR_TAG)
                    i = end
                }
                c == '.' && braceDepth == 0 && i + 1 < n && (code[i + 1].isLetter() || code[i + 1] == '-' || code[i + 1] == '_') -> {
                    var end = i + 1
                    while (end < n && (code[end].isLetterOrDigit() || code[end] == '-' || code[end] == '_')) end++
                    spans += CodeTokenSpan(i, end, CodeTokenType.TYPE_OR_TAG)
                    i = end
                }
                c.isDigit() -> {
                    var end = scanNumberEnd(code, i)
                    while (end < n && (code[end].isLetter() || code[end] == '%')) end++
                    spans += CodeTokenSpan(i, end, CodeTokenType.NUMBER)
                    i = end
                }
                c.isLetter() || c == '-' -> {
                    var end = i + 1
                    while (end < n && (code[end].isLetterOrDigit() || code[end] == '-' || code[end] == '_')) end++
                    var after = end
                    while (after < n && (code[after] == ' ' || code[after] == '\t')) after++
                    when {
                        braceDepth > 0 && after < n && code[after] == ':' ->
                            spans += CodeTokenSpan(i, end, CodeTokenType.ATTRIBUTE)
                        braceDepth == 0 ->
                            spans += CodeTokenSpan(i, end, CodeTokenType.TYPE_OR_TAG)
                    }
                    i = end
                }
                else -> i++
            }
        }
        return spans
    }

    private fun tokenizeJson(code: String): List<CodeTokenSpan> {
        val spans = mutableListOf<CodeTokenSpan>()
        val n = code.length
        var i = 0
        while (i < n) {
            val c = code[i]
            when {
                c == '"' -> {
                    val end = findClosingQuote(code, i + 1, '"', allowNewline = false)
                    var after = end
                    while (after < n && code[after].isWhitespace()) after++
                    val type = if (after < n && code[after] == ':') CodeTokenType.ATTRIBUTE else CodeTokenType.STRING
                    spans += CodeTokenSpan(i, end, type)
                    i = end
                }
                c.isDigit() || (c == '-' && i + 1 < n && code[i + 1].isDigit()) -> {
                    val start = i
                    if (c == '-') i++
                    val end = scanNumberEnd(code, i)
                    spans += CodeTokenSpan(start, end, CodeTokenType.NUMBER)
                    i = end
                }
                c in "{}[],:" -> {
                    spans += CodeTokenSpan(i, i + 1, CodeTokenType.PUNCTUATION)
                    i++
                }
                c.isLetter() -> {
                    val end = scanIdentEnd(code, i)
                    val word = code.substring(i, end)
                    if (word == "true" || word == "false" || word == "null") {
                        spans += CodeTokenSpan(i, end, CodeTokenType.KEYWORD)
                    }
                    i = end
                }
                else -> i++
            }
        }
        return spans
    }

    private fun tokenizeSql(code: String): List<CodeTokenSpan> {
        val spans = mutableListOf<CodeTokenSpan>()
        val n = code.length
        var i = 0
        while (i < n) {
            val c = code[i]
            when {
                c == '-' && i + 1 < n && code[i + 1] == '-' -> {
                    val end = code.indexOf('\n', i).let { if (it == -1) n else it }
                    spans += CodeTokenSpan(i, end, CodeTokenType.COMMENT)
                    i = end
                }
                c == '/' && i + 1 < n && code[i + 1] == '*' -> {
                    val close = code.indexOf("*/", i + 2)
                    val end = if (close == -1) n else close + 2
                    spans += CodeTokenSpan(i, end, CodeTokenType.COMMENT)
                    i = end
                }
                c == '\'' -> {
                    val end = findClosingQuote(code, i + 1, '\'', allowNewline = true)
                    spans += CodeTokenSpan(i, end, CodeTokenType.STRING)
                    i = end
                }
                c == '"' || c == '`' -> {
                    val end = findClosingQuote(code, i + 1, c, allowNewline = false)
                    spans += CodeTokenSpan(i, end, CodeTokenType.ATTRIBUTE)
                    i = end
                }
                c.isDigit() -> {
                    val end = scanNumberEnd(code, i)
                    spans += CodeTokenSpan(i, end, CodeTokenType.NUMBER)
                    i = end
                }
                isIdentStart(c) -> {
                    val end = scanIdentEnd(code, i)
                    val upper = code.substring(i, end).uppercase()
                    when {
                        upper in sqlKeywords -> spans += CodeTokenSpan(i, end, CodeTokenType.KEYWORD)
                        upper in sqlTypes -> spans += CodeTokenSpan(i, end, CodeTokenType.TYPE_OR_TAG)
                    }
                    i = end
                }
                else -> i++
            }
        }
        return spans
    }

    private fun isPythonTripleQuote(code: String, i: Int): Boolean =
        code.startsWith("\"\"\"", i) || code.startsWith("'''", i)

    private fun isPythonStringPrefix(code: String, i: Int): Boolean {
        if (i + 1 >= code.length) return false
        val p = code[i].lowercaseChar()
        if (p !in "frbu") return false
        if (i > 0 && isIdentPart(code[i - 1])) return false
        val next = code[i + 1]
        return next == '"' || next == '\''
    }

    private fun findClosingTripleQuote(code: String, start: Int, quote: String): Int {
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

    private fun findClosingQuote(code: String, start: Int, quote: Char, allowNewline: Boolean): Int {
        var i = start
        while (i < code.length) {
            val c = code[i]
            if (c == '\\') {
                i += 2
                continue
            }
            if (c == quote) return i + 1
            if (!allowNewline && c == '\n') return i
            i++
        }
        return code.length
    }

    private fun isIdentStart(c: Char) = c.isLetter() || c == '_' || c == '$'
    private fun isIdentPart(c: Char) = c.isLetterOrDigit() || c == '_' || c == '$'

    private fun scanIdentEnd(code: String, start: Int): Int {
        var i = start + 1
        while (i < code.length && isIdentPart(code[i])) i++
        return i
    }

    private fun scanNumberEnd(code: String, start: Int): Int {
        var i = start
        if (i + 1 < code.length && code[i] == '0' && code[i + 1].lowercaseChar() in "xbo") {
            i += 2
            while (i < code.length && (code[i].isLetterOrDigit() || code[i] == '_')) i++
            return i
        }
        while (i < code.length && (code[i].isDigit() || code[i] == '.' || code[i] == '_')) i++
        if (i < code.length && code[i] == 'n') i++
        return i
    }
}
