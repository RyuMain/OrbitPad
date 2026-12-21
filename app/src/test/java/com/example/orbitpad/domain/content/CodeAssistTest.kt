package com.example.orbitpad.domain.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeAssistTest {

    @Test
    fun `html auto-closes non-void tags on gt and skips void tags`() {
        val oldDiv = "<div"
        val newDiv = "<div>"
        val patch = CodeAutoEdit.computePatch(
            oldText = oldDiv,
            oldSelectionCollapsed = true,
            origStart = 4,
            origEnd = 4,
            newText = newDiv,
            newRangeStart = 4,
            newRangeEnd = 5,
            language = CodeLanguage.HTML,
        )!!
        val res = patch.applyTo(newDiv)
        assertEquals("<div></div>", res.first)
        assertEquals(5, res.second)

        val voidPatch = CodeAutoEdit.computePatch(
            oldText = "<br",
            oldSelectionCollapsed = true,
            origStart = 3,
            origEnd = 3,
            newText = "<br>",
            newRangeStart = 3,
            newRangeEnd = 4,
            language = CodeLanguage.HTML,
        )
        assertNull(voidPatch)
    }

    @Test
    fun `html completes nearest unclosed tag when typing closing slash`() {
        val old = "<section><p>hi</p><"
        val afterSlash = "<section><p>hi</p></"
        val patch = CodeAutoEdit.computePatch(
            oldText = old,
            oldSelectionCollapsed = true,
            origStart = old.length,
            origEnd = old.length,
            newText = afterSlash,
            newRangeStart = old.length,
            newRangeEnd = afterSlash.length,
            language = CodeLanguage.HTML,
        )!!
        val res = patch.applyTo(afterSlash)
        assertEquals("<section><p>hi</p></section>", res.first)
        assertEquals(res.first.length, res.second)

        // Does not duplicate if matching closing tag already immediately follows cursor
        val dupOld = "<h1>Orbit<"
        val dupNew = "<h1>Orbit</</h1>"
        val dupPatch = CodeAutoEdit.computePatch(
            oldText = dupOld,
            oldSelectionCollapsed = true,
            origStart = dupOld.length,
            origEnd = dupOld.length,
            newText = dupNew,
            newRangeStart = dupOld.length,
            newRangeEnd = dupOld.length + 1,
            language = CodeLanguage.HTML,
        )
        assertNull(dupPatch)
    }

    @Test
    fun `bracket auto-pairing, skip-over, and backspace deletion work cleanly`() {
        val openPatch = CodeAutoEdit.computePatch(
            oldText = "fn",
            oldSelectionCollapsed = true,
            origStart = 2,
            origEnd = 2,
            newText = "fn(",
            newRangeStart = 2,
            newRangeEnd = 3,
            language = CodeLanguage.PYTHON,
        )!!
        val paired = openPatch.applyTo("fn(")
        assertEquals("fn()", paired.first)
        assertEquals(3, paired.second)

        val skipPatch = CodeAutoEdit.computePatch(
            oldText = "fn()",
            oldSelectionCollapsed = true,
            origStart = 3,
            origEnd = 3,
            newText = "fn())",
            newRangeStart = 3,
            newRangeEnd = 4,
            language = CodeLanguage.PYTHON,
        )!!
        val skipped = skipPatch.applyTo("fn())")
        assertEquals("fn()", skipped.first)
        assertEquals(4, skipped.second)

        val bsPatch = CodeAutoEdit.computePatch(
            oldText = "fn()",
            oldSelectionCollapsed = true,
            origStart = 2,
            origEnd = 3,
            newText = "fn)",
            newRangeStart = 2,
            newRangeEnd = 2,
            language = CodeLanguage.PYTHON,
        )!!
        val deleted = bsPatch.applyTo("fn)")
        assertEquals("fn", deleted.first)
        assertEquals(2, deleted.second)
    }

    @Test
    fun `newline between braces or html tags expands into three-line indented block`() {
        val oldJs = "if (ok) {}"
        val newJs = "if (ok) {\n}"
        val jsPatch = CodeAutoEdit.computePatch(
            oldText = oldJs,
            oldSelectionCollapsed = true,
            origStart = 9,
            origEnd = 9,
            newText = newJs,
            newRangeStart = 9,
            newRangeEnd = 10,
            language = CodeLanguage.JAVASCRIPT,
        )!!
        val jsOut = jsPatch.applyTo(newJs)
        assertEquals("if (ok) {\n  \n}", jsOut.first)
        assertEquals(12, jsOut.second)

        val oldHtml = "  <div></div>"
        val newHtml = "  <div>\n</div>"
        val htmlPatch = CodeAutoEdit.computePatch(
            oldText = oldHtml,
            oldSelectionCollapsed = true,
            origStart = 7,
            origEnd = 7,
            newText = newHtml,
            newRangeStart = 7,
            newRangeEnd = 8,
            language = CodeLanguage.HTML,
        )!!
        val htmlOut = htmlPatch.applyTo(newHtml)
        assertEquals("  <div>\n    \n  </div>", htmlOut.first)
        assertEquals(12, htmlOut.second)
    }

    @Test
    fun `closing brace on indented blank line in js auto-dedents`() {
        val old = "function f() {\n  "
        val new = "function f() {\n  }"
        val patch = CodeAutoEdit.computePatch(
            oldText = old,
            oldSelectionCollapsed = true,
            origStart = old.length,
            origEnd = old.length,
            newText = new,
            newRangeStart = old.length,
            newRangeEnd = new.length,
            language = CodeLanguage.JAVASCRIPT,
        )!!
        val res = patch.applyTo(new)
        assertEquals("function f() {\n}", res.first)
        assertEquals(res.first.length, res.second)
    }

    @Test
    fun `completer suggests html tags, attributes, and code symbols and keywords`() {
        val tagRes = CodeCompleter.suggest("<sec", 4, CodeLanguage.HTML)
        assertEquals(0, tagRes.replaceStart)
        assertEquals(4, tagRes.replaceEnd)
        assertTrue(tagRes.items.any { it.label == "<section>" && it.insertText == "<section></section>" })

        val attrRes = CodeCompleter.suggest("<div cl", 7, CodeLanguage.HTML)
        assertEquals(5, attrRes.replaceStart)
        assertTrue(attrRes.items.any { it.label == "class" && it.insertText == "class=\"\"" })

        val pyCode = "orbit_speed = 42\nret"
        val pyRes = CodeCompleter.suggest(pyCode, pyCode.length, CodeLanguage.PYTHON)
        assertTrue(pyRes.items.any { it.label == "return" })

        val pySymCode = "orbit_speed = 42\norb"
        val pySymRes = CodeCompleter.suggest(pySymCode, pySymCode.length, CodeLanguage.PYTHON)
        assertTrue(pySymRes.items.any { it.label == "orbit_speed" && it.kind == CompletionKind.SYMBOL })

        val ktRes = CodeCompleter.suggest("sus", 3, CodeLanguage.KOTLIN)
        assertTrue(ktRes.items.any { it.label == "suspend" })

        val cssRes = CodeCompleter.suggest("dis", 3, CodeLanguage.CSS)
        assertTrue(cssRes.items.any { it.label.startsWith("display:") })

        val sqlRes = CodeCompleter.suggest("sel", 3, CodeLanguage.SQL)
        assertTrue(sqlRes.items.any { it.label == "SELECT" })
    }

    @Test
    fun `disabling autoClosePairs skips bracket pairing while keeping newline indent`() {
        val pairPatch = CodeAutoEdit.computePatch(
            oldText = "fn",
            oldSelectionCollapsed = true,
            origStart = 2,
            origEnd = 2,
            newText = "fn(",
            newRangeStart = 2,
            newRangeEnd = 3,
            language = CodeLanguage.KOTLIN,
            autoClosePairs = false,
        )
        assertNull(pairPatch)

        val newlinePatch = CodeAutoEdit.computePatch(
            oldText = "fun go() {",
            oldSelectionCollapsed = true,
            origStart = 10,
            origEnd = 10,
            newText = "fun go() {\n",
            newRangeStart = 10,
            newRangeEnd = 11,
            language = CodeLanguage.KOTLIN,
            autoClosePairs = false,
        )!!
        assertEquals("fun go() {\n    ", newlinePatch.applyTo("fun go() {\n").first)
    }
}
