package com.example.orbitpad.ui.editor.code

/**
 * Structure the code editor draws on top of the text: indent guides and the bracket pair at the
 * cursor. Pure functions over the text (plus the highlighter's comment/string spans), so they are
 * cheap to remember per text/cursor and easy to unit-test.
 */
object CodeStructure {

    /**
     * Indent guide depth for each logical line, in indent units. Blank lines take the smaller depth
     * of their neighbours so guides run unbroken through gaps inside a block.
     */
    fun indentLevels(text: CharSequence, lineStarts: List<Int>, unitColumns: Int, tabSize: Int): IntArray {
        val unit = unitColumns.coerceAtLeast(1)
        val levels = IntArray(lineStarts.size)
        val blank = BooleanArray(lineStarts.size)
        for (line in lineStarts.indices) {
            val start = lineStarts[line]
            val end = if (line + 1 < lineStarts.size) lineStarts[line + 1] - 1 else text.length
            var columns = 0
            var k = start
            while (k < end && (text[k] == ' ' || text[k] == '\t')) {
                columns += if (text[k] == '\t') tabSize else 1
                k++
            }
            blank[line] = k >= end
            levels[line] = columns / unit
        }
        // Blank lines: min of the nearest non-blank lines above and below.
        var prev = -1
        val nextNonBlank = IntArray(lineStarts.size) { -1 }
        var next = -1
        for (line in lineStarts.indices.reversed()) {
            nextNonBlank[line] = next
            if (!blank[line]) next = line
        }
        for (line in lineStarts.indices) {
            if (!blank[line]) {
                prev = line
                continue
            }
            val above = if (prev >= 0) levels[prev] else 0
            val below = nextNonBlank[line].let { if (it >= 0) levels[it] else 0 }
            levels[line] = minOf(above, below)
        }
        return levels
    }

    private val openers = mapOf('(' to ')', '[' to ']', '{' to '}')
    private val closers = mapOf(')' to '(', ']' to '[', '}' to '{')

    /**
     * The bracket next to [cursor] (the one just before it, else the one at it) and its partner,
     * as (first, second) offsets. Brackets inside comments and strings are ignored. Null if the
     * cursor isn't beside a bracket or it has no partner.
     */
    fun matchingBracket(text: CharSequence, cursor: Int, skip: List<CodeTokenSpan>): Pair<Int, Int>? {
        // Spans come sorted by start from the tokenizer; binary-search the one at [offset].
        val spans = skip.filter { it.type == CodeTokenType.COMMENT || it.type == CodeTokenType.STRING }
        fun ignored(offset: Int): Boolean {
            var lo = 0
            var hi = spans.lastIndex
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                val span = spans[mid]
                when {
                    offset < span.start -> hi = mid - 1
                    offset >= span.end -> lo = mid + 1
                    else -> return true
                }
            }
            return false
        }
        val candidates = listOf(cursor - 1, cursor).filter { it in text.indices }
        val at = candidates.firstOrNull { (text[it] in openers || text[it] in closers) && !ignored(it) } ?: return null
        val ch = text[at]
        val forward = ch in openers
        val target = if (forward) openers.getValue(ch) else closers.getValue(ch)
        var depth = 0
        var k = at
        while (true) {
            k += if (forward) 1 else -1
            if (k !in text.indices) return null
            val c = text[k]
            if (c != ch && c != target) continue
            if (ignored(k)) continue
            if (c == ch) depth++ else if (depth == 0) return if (forward) at to k else k to at else depth--
        }
    }
}
