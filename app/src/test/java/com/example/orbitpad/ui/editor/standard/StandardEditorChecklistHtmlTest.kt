package com.example.orbitpad.ui.editor.standard

import com.example.orbitpad.ui.editor.CheckRowState
import com.mohamedrejeb.richeditor.model.RichTextState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StandardEditorChecklistHtmlTest {

    @Test
    fun `checklistToListHtml emits ordered and unordered lists with escaped text`() {
        val rows = listOf(
            CheckRowState(text = "Alpha & <Beta>"),
            CheckRowState(text = ""),
            CheckRowState(text = "\"Gamma\""),
        )
        val orderedHtml = checklistToListHtml(rows, ordered = true)
        assertEquals(
            "<ol><li>Alpha &amp; &lt;Beta&gt;</li><li></li><li>&quot;Gamma&quot;</li></ol>",
            orderedHtml,
        )

        val unorderedHtml = checklistToListHtml(rows, ordered = false)
        assertEquals(
            "<ul><li>Alpha &amp; &lt;Beta&gt;</li><li></li><li>&quot;Gamma&quot;</li></ul>",
            unorderedHtml,
        )
    }

    @Test
    fun `RichTextState parses converted list html cleanly after preceding text`() {
        val prev = RichTextState().apply { setHtml("<p>Intro paragraph</p>") }
        val listHtml = checklistToListHtml(listOf(CheckRowState(text = "Step one")), ordered = true)

        val merged = RichTextState().apply { setHtml(prev.toHtml() + listHtml) }
        val text = merged.annotatedString.text
        assertTrue("Intro should remain intact before list: $text", text.startsWith("Intro paragraph"))
        assertTrue("Converted list item should appear after intro: $text", text.contains("Step one"))
        assertFalse("Intro should not become an ordered list itself", merged.apply { selection = androidx.compose.ui.text.TextRange(0) }.isOrderedList)
    }
}
