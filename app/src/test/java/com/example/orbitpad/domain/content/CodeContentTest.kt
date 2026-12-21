package com.example.orbitpad.domain.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeContentTest {

    @Test
    fun `code doc round-trips through JSON, decodes legacy payloads, and falls back cleanly`() {
        val doc = CodeDoc(
            language = CodeLanguage.TYPESCRIPT,
            code = "const x: number = 42;",
            wordWrap = true,
            showLineNumbers = false,
            fontSizeSp = 16,
            tabSize = 4,
            autoClosePairs = false,
        )
        assertEquals(doc, CodeCodec.decode(CodeCodec.encode(doc)))

        // Legacy JSON without new option fields must decode with safe defaults.
        val legacy = CodeCodec.decode("""{"version":1,"language":"JAVASCRIPT","code":"let x = 1;"}""")
        assertEquals(CodeLanguage.JAVASCRIPT, legacy.language)
        assertEquals("let x = 1;", legacy.code)
        assertFalse(legacy.wordWrap)
        assertTrue(legacy.showLineNumbers)
        assertEquals(14, legacy.fontSizeSp)
        assertNull(legacy.tabSize)
        assertTrue(legacy.autoClosePairs)

        val blank = CodeCodec.decode("")
        assertNull(blank.language)
        assertEquals("", blank.code)

        val corrupt = CodeCodec.decode("{bad")
        assertNull(corrupt.language)
    }

    @Test
    fun `python auto-indent preserves indentation and adds block indent after colon`() {
        val old = "def launch():"
        val new = "def launch():\n"
        val (updated, cursor) = CodeIndent.autoIndentOnNewline(old, old.length, new, new.length, CodeLanguage.PYTHON)!!
        assertEquals("def launch():\n    ", updated)
        assertEquals(updated.length, cursor)
    }

    @Test
    fun `brace languages auto-indent after opening brace and respect indent override`() {
        val old = "  if (ready) {"
        val new = "  if (ready) {\n"
        val (updated, cursor) = CodeIndent.autoIndentOnNewline(old, old.length, new, new.length, CodeLanguage.JAVASCRIPT)!!
        assertEquals("  if (ready) {\n    ", updated)
        assertEquals(updated.length, cursor)

        val ktOld = "fun launch() {"
        val ktNew = "fun launch() {\n"
        val (ktUpdated, _) = CodeIndent.autoIndentOnNewline(ktOld, ktOld.length, ktNew, ktNew.length, CodeLanguage.KOTLIN)!!
        assertEquals("fun launch() {\n    ", ktUpdated)

        val jsonOld = "{\n"
        val (jsonUpdated, _) = CodeIndent.autoIndentOnNewline("{", 1, jsonOld, jsonOld.length, CodeLanguage.JSON)!!
        assertEquals("{\n  ", jsonUpdated)
    }

    @Test
    fun `html auto-indents after opening non-void tag but not void or self-closed tags`() {
        val oldDiv = "<section>"
        val newDiv = "<section>\n"
        val (updated, _) = CodeIndent.autoIndentOnNewline(oldDiv, oldDiv.length, newDiv, newDiv.length, CodeLanguage.HTML)!!
        assertEquals("<section>\n  ", updated)

        val oldVoid = "<br>"
        val newVoid = "<br>\n"
        assertNull(CodeIndent.autoIndentOnNewline(oldVoid, oldVoid.length, newVoid, newVoid.length, CodeLanguage.HTML))

        val oldInline = "<h1>Title</h1>"
        val newInline = "<h1>Title</h1>\n"
        assertNull(CodeIndent.autoIndentOnNewline(oldInline, oldInline.length, newInline, newInline.length, CodeLanguage.HTML))
    }

    @Test
    fun `tab insertion and multi-line indent and outdent`() {
        val (inserted, pos) = CodeIndent.insertTab("ab", 1, 1, "  ")
        assertEquals("a  b", inserted)
        assertEquals(3 to 3, pos)

        val multi = "line1\nline2"
        val (indented, indRange) = CodeIndent.insertTab(multi, 0, multi.length, "  ")
        assertEquals("  line1\n  line2", indented)
        assertEquals(2 to 15, indRange)

        val (outdented, outRange) = CodeIndent.outdentLines(indented, indRange.first, indRange.second, "  ")
        assertEquals("line1\nline2", outdented)
        assertEquals(0 to 11, outRange)
    }

    @Test
    fun `line comment toggle works across prefix and block comment languages`() {
        val kt = "  val a = 1\n  val b = 2"
        val (commented, range) = CodeLineActions.toggleComment(kt, 0, kt.length, CodeLanguage.KOTLIN)!!
        assertEquals("  // val a = 1\n  // val b = 2", commented)
        val (uncommented, _) = CodeLineActions.toggleComment(commented, range.first, range.second, CodeLanguage.KOTLIN)!!
        assertEquals(kt, uncommented)

        val (pyCommented, _) = CodeLineActions.toggleComment("x = 1", 0, 0, CodeLanguage.PYTHON)!!
        assertEquals("# x = 1", pyCommented)

        val (sqlCommented, _) = CodeLineActions.toggleComment("SELECT 1", 0, 0, CodeLanguage.SQL)!!
        assertEquals("-- SELECT 1", sqlCommented)

        val (htmlCommented, _) = CodeLineActions.toggleComment("  <p>hi</p>", 2, 2, CodeLanguage.HTML)!!
        assertEquals("  <!-- <p>hi</p> -->", htmlCommented)
        val (htmlUncommented, _) = CodeLineActions.toggleComment(htmlCommented, 2, 2, CodeLanguage.HTML)!!
        assertEquals("  <p>hi</p>", htmlUncommented)

        assertNull(CodeLineActions.toggleComment("""{"a": 1}""", 0, 0, CodeLanguage.JSON))
    }

    @Test
    fun `duplicate line, cursor position, and snippets work for all languages`() {
        val code = "first\nsecond"
        val (dup, dupSel) = CodeLineActions.duplicateLineOrSelection(code, 2, 2)
        assertEquals("first\nfirst\nsecond", dup)
        assertEquals(8 to 8, dupSel)

        assertEquals(2 to 4, CodeLineActions.cursorLineAndColumn("abc\ndef", 7))

        CodeLanguage.entries.forEach { lang ->
            assertTrue(CodeSnippets.starterTemplate(lang).isNotBlank())
            assertTrue(CodeSnippets.forLanguage(lang).isNotEmpty())
        }
    }
}
