package com.example.orbitpad.ui.editor.code

import com.example.orbitpad.domain.content.CodeLanguage
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CodeStructureTest {

    private fun starts(text: String) = buildList {
        add(0)
        text.forEachIndexed { i, c -> if (c == '\n') add(i + 1) }
    }

    @Test
    fun `indent levels count units and bridge blank lines`() {
        val code = "fun a() {\n    if (x) {\n        go()\n\n        stop()\n    }\n}"
        val levels = CodeStructure.indentLevels(code, starts(code), unitColumns = 4, tabSize = 4)
        assertArrayEquals(intArrayOf(0, 1, 2, 2, 2, 1, 0), levels)
    }

    @Test
    fun `tabs count as the tab size`() {
        val code = "a\n\tb\n\t\tc"
        assertArrayEquals(intArrayOf(0, 1, 2), CodeStructure.indentLevels(code, starts(code), 2, tabSize = 2))
    }

    @Test
    fun `finds the partner of the bracket beside the cursor`() {
        val code = "f(a[1], {b})"
        val spans = CodeHighlighter.tokenize(code, CodeLanguage.JAVASCRIPT)
        // Cursor right after `(`.
        assertEquals(1 to 11, CodeStructure.matchingBracket(code, 2, spans))
        // Cursor right after the final `)`.
        assertEquals(1 to 11, CodeStructure.matchingBracket(code, 12, spans))
        // Cursor before `{`.
        assertEquals(8 to 10, CodeStructure.matchingBracket(code, 8, spans))
    }

    @Test
    fun `brackets inside strings and comments are ignored`() {
        val code = "f(\")\") // )"
        val spans = CodeHighlighter.tokenize(code, CodeLanguage.JAVASCRIPT)
        assertEquals(1 to 5, CodeStructure.matchingBracket(code, 2, spans))
        assertNull(CodeStructure.matchingBracket("x = 1", 2, emptyList()))
    }

    @Test
    fun `unbalanced bracket has no partner`() {
        assertNull(CodeStructure.matchingBracket("f(a", 2, emptyList()))
    }
}
