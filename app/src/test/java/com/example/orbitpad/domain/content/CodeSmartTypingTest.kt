package com.example.orbitpad.domain.content

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * As-you-type helpers in [CodeAutoEdit]. Cases are written with `|` marking the cursor; the
 * helpers simulate the text field's raw edit and then apply the auto-edit patch, like the editor.
 */
class CodeSmartTypingTest {

    private fun split(marked: String): Pair<String, Int> = marked.replace("|", "") to marked.indexOf('|')

    private fun render(result: Pair<String, Int>) =
        result.first.substring(0, result.second) + "|" + result.first.substring(result.second)

    /** Types [insert] at the cursor (replacing [selectLen] chars after it, like typing over a selection). */
    private fun type(marked: String, insert: String, lang: CodeLanguage, selectLen: Int = 0): String {
        val (text, cursor) = split(marked)
        val end = cursor + selectLen
        val newText = text.substring(0, cursor) + insert + text.substring(end)
        val patch = CodeAutoEdit.computePatch(
            oldText = text,
            oldSelectionCollapsed = selectLen == 0,
            origStart = cursor,
            origEnd = end,
            newText = newText,
            newRangeStart = cursor,
            newRangeEnd = cursor + insert.length,
            language = lang,
            indentUnit = lang.indentUnit,
            oldCursor = cursor,
        )
        return render(patch?.applyTo(newText) ?: (newText to cursor + insert.length))
    }

    private fun backspace(marked: String, lang: CodeLanguage): String {
        val (text, cursor) = split(marked)
        val newText = text.removeRange(cursor - 1, cursor)
        val patch = CodeAutoEdit.computePatch(
            oldText = text,
            oldSelectionCollapsed = true,
            origStart = cursor - 1,
            origEnd = cursor,
            newText = newText,
            newRangeStart = cursor - 1,
            newRangeEnd = cursor - 1,
            language = lang,
            indentUnit = lang.indentUnit,
            oldCursor = cursor,
        )
        return render(patch?.applyTo(newText) ?: (newText to cursor - 1))
    }

    // ── Smart paste ──────────────────────────────────────────────────────────

    @Test
    fun `paste of whole lines is re-indented to the cursor's level`() {
        val pasted = "if (a) {\n  go()\n}"
        val result = type("function f() {\n    |\n}", pasted, CodeLanguage.JAVASCRIPT)
        assertEquals("function f() {\n    if (a) {\n      go()\n    }|\n}", result)
    }

    @Test
    fun `paste copied from mid-line keeps the block shape`() {
        // Copied starting at `if`, so the first line has no indent but the rest kept theirs.
        val pasted = "if (a) {\n            go()\n        }"
        val result = type("  |", pasted, CodeLanguage.JAVASCRIPT)
        // The body was 4 deeper than its closing brace in the source, and stays 4 deeper here.
        assertEquals("  if (a) {\n      go()\n  }|", result)
    }

    @Test
    fun `paste converts leading tabs and trims trailing spaces`() {
        val pasted = "def f():   \n\treturn 1  "
        val result = type("|", pasted, CodeLanguage.PYTHON)
        assertEquals("def f():\n    return 1|", result)
    }

    @Test
    fun `paste after code on the line continues at that line's indent`() {
        val pasted = "{\n  a: 1\n}"
        val result = type("    const x = |", pasted, CodeLanguage.JAVASCRIPT)
        assertEquals("    const x = {\n      a: 1\n    }|", result)
    }

    // ── Wrap selection ───────────────────────────────────────────────────────

    @Test
    fun `typing an opening bracket or quote over a selection wraps it`() {
        assertEquals("call(value|)", type("call|value", "(", CodeLanguage.KOTLIN, selectLen = 5))
        assertEquals("\"name|\"", type("|name", "\"", CodeLanguage.PYTHON, selectLen = 4))
    }

    @Test
    fun `backtick only wraps in JavaScript and TypeScript`() {
        assertEquals("`x|`", type("|x", "`", CodeLanguage.TYPESCRIPT, selectLen = 1))
        assertEquals("`|", type("|x", "`", CodeLanguage.KOTLIN, selectLen = 1))
    }

    // ── Smart backspace ──────────────────────────────────────────────────────

    @Test
    fun `backspace in indentation removes a whole level`() {
        assertEquals("    |", backspace("        |", CodeLanguage.PYTHON))
        assertEquals("  |x", backspace("    |x", CodeLanguage.JAVASCRIPT))
        // Off-grid indent snaps to the previous stop.
        assertEquals("    |", backspace("      |", CodeLanguage.KOTLIN))
    }

    @Test
    fun `backspace after code deletes a single character`() {
        assertEquals("val x =|", backspace("val x = |", CodeLanguage.KOTLIN))
    }

    @Test
    fun `backspace inside an empty pair still removes both`() {
        assertEquals("f|", backspace("f(|)", CodeLanguage.KOTLIN))
    }

    // ── Newline helpers ──────────────────────────────────────────────────────

    @Test
    fun `enter after doc comment opener builds the block`() {
        assertEquals("/**\n * |\n */", type("/**|", "\n", CodeLanguage.KOTLIN))
        assertEquals("  /**\n   * |\n   */", type("  /**|", "\n", CodeLanguage.JAVASCRIPT))
    }

    @Test
    fun `enter inside a block comment continues the star`() {
        assertEquals("/**\n * One\n * |\n */", type("/**\n * One|\n */", "\n", CodeLanguage.TYPESCRIPT))
    }

    @Test
    fun `star lines outside comments are not continued`() {
        assertEquals("x = a\n  * b\n  |", type("x = a\n  * b|", "\n", CodeLanguage.JAVASCRIPT))
    }

    @Test
    fun `enter on a whitespace-only line leaves no trailing spaces`() {
        assertEquals("fun a() {\n\n    |", type("fun a() {\n    |", "\n", CodeLanguage.KOTLIN))
    }

    @Test
    fun `python dedents after a block-ending statement`() {
        assertEquals("def f():\n    return 1\n|", type("def f():\n    return 1|", "\n", CodeLanguage.PYTHON))
        assertEquals("for x in y:\n    if x:\n        break\n    |", type("for x in y:\n    if x:\n        break|", "\n", CodeLanguage.PYTHON))
    }

    // ── Dedent on closers ────────────────────────────────────────────────────

    @Test
    fun `closing paren and bracket dedent on a blank line`() {
        assertEquals("call(\n  a,\n)|", type("call(\n  a,\n  |", ")", CodeLanguage.JAVASCRIPT))
        assertEquals("val xs = listOf(\n    1,\n]|", type("val xs = listOf(\n    1,\n    |", "]", CodeLanguage.KOTLIN))
    }

    @Test
    fun `python else snaps back to its if`() {
        assertEquals(
            "if a:\n    b()\nelse:|",
            type("if a:\n    b()\n    else|", ":", CodeLanguage.PYTHON),
        )
    }

    @Test
    fun `python else already lined up with a nested if is left alone`() {
        val code = "if a:\n    if b:\n        c()\n    else|"
        assertEquals("if a:\n    if b:\n        c()\n    else:|", type(code, ":", CodeLanguage.PYTHON))
    }

    @Test
    fun `python except snaps back to try`() {
        assertEquals(
            "try:\n    go()\nexcept ValueError:|",
            type("try:\n    go()\n    except ValueError|", ":", CodeLanguage.PYTHON),
        )
    }
}
