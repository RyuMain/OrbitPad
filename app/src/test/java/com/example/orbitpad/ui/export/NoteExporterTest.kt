package com.example.orbitpad.ui.export

import androidx.compose.ui.text.AnnotatedString
import com.example.orbitpad.domain.content.CheckItem
import org.junit.Assert.assertEquals
import org.junit.Test

class NoteExporterTest {

    private val doc = ExportDoc(
        title = "Launch day",
        blocks = listOf(
            ExportBlock.Text(AnnotatedString("Fuel up."), markdown = "**Fuel** up."),
            ExportBlock.Checklist(listOf(CheckItem(text = "Comms", checked = true), CheckItem(text = " "), CheckItem(text = "Suit"))),
            ExportBlock.Divider,
            ExportBlock.Field("Username", "ada"),
            ExportBlock.Field("Notes", ""),
        ),
    )

    @Test
    fun `plain text export`() {
        val expected = """
            |Launch day
            |
            |Fuel up.
            |
            |[x] Comms
            |[ ] Suit
            |
            |────────
            |
            |Username: ada
            |""".trimMargin()
        assertEquals(expected, NoteExporter.toText(doc))
    }

    @Test
    fun `markdown export keeps formatting and task lists`() {
        val expected = """
            |# Launch day
            |
            |**Fuel** up.
            |
            |- [x] Comms
            |- [ ] Suit
            |
            |---
            |
            |**Username:** ada
            |""".trimMargin()
        assertEquals(expected, NoteExporter.toMarkdown(doc))
    }

    @Test
    fun `file names are sanitized`() {
        assertEquals("Trip plan 2026", NoteExporter.safeName("Trip/plan: 2026?"))
        assertEquals("OrbitPad note", NoteExporter.safeName("   "))
    }

    @Test
    fun `sectioned checklist exports cleanly to text and markdown`() {
        val checklistDoc = ExportDoc(
            title = "Pasta Night",
            blocks = listOf(
                ExportBlock.Section("Produce"),
                ExportBlock.Checklist(listOf(CheckItem(text = "Garlic", checked = true), CheckItem(text = "Basil"))),
                ExportBlock.Section("Pantry"),
                ExportBlock.Checklist(listOf(CheckItem(text = "Rigatoni"))),
            ),
        )

        val expectedText = """
            |Pasta Night
            |
            |[Produce]
            |[x] Garlic
            |[ ] Basil
            |
            |[Pantry]
            |[ ] Rigatoni
            |""".trimMargin()
        assertEquals(expectedText, NoteExporter.toText(checklistDoc))

        val expectedMd = """
            |# Pasta Night
            |
            |## Produce
            |- [x] Garlic
            |- [ ] Basil
            |
            |## Pantry
            |- [ ] Rigatoni
            |""".trimMargin()
        assertEquals(expectedMd, NoteExporter.toMarkdown(checklistDoc))
    }
}
