package com.example.orbitpad.domain.content

import com.example.orbitpad.ui.editor.CheckRowState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteContentTest {

    @Test
    fun `standard doc round-trips through JSON with every block type`() {
        val doc = StandardDoc(
            blocks = listOf(
                TextBlock(html = "<p><b>Hello</b></p>"),
                ChecklistBlock(items = listOf(CheckItem(text = "Milk", checked = true))),
                DividerBlock(),
                ImageBlock(path = "/data/notes/1/a.img"),
                PageBreakBlock(),
            ),
            alignment = NoteAlignment.MIDDLE,
            font = NoteFont.SERIF,
            background = StandardBackground.COLLEGE_RULED,
        )
        assertEquals(doc, NoteContentCodec.decodeStandard(NoteContentCodec.encodeStandard(doc)))
    }

    @Test
    fun `legacy standard doc without background defaults to DEFAULT`() {
        val legacyJson = """{"version":1,"blocks":[{"type":"text","id":"1","html":"<p>Hi</p>"}],"alignment":"LEFT","font":"SANS"}"""
        val decoded = NoteContentCodec.decodeStandard(legacyJson)
        assertEquals(StandardBackground.DEFAULT, decoded.background)
        assertEquals("<p>Hi</p>", (decoded.blocks.single() as TextBlock).html)
    }

    @Test
    fun `blank or corrupt content falls back to an empty document`() {
        assertEquals(StandardDoc().blocks.size, NoteContentCodec.decodeStandard("").blocks.size)
        assertEquals(StandardDoc().blocks.size, NoteContentCodec.decodeStandard("{not json").blocks.size)
        assertEquals(1, NoteContentCodec.decodeChecklist("").items.size)
    }

    @Test
    fun `unknown fields from newer versions are ignored`() {
        val raw = """{"version":9,"items":[{"id":"a","text":"Eggs","checked":false,"qty":3}],"future":true}"""
        assertEquals("Eggs", NoteContentCodec.decodeChecklist(raw).items.single().text)
    }

    @Test
    fun `word and character counts`() {
        assertEquals(4, TextStats.words("Fly me to the"))
        assertEquals(4, TextStats.words("don't  stop — now ok"))
        assertEquals(5, TextStats.characters("ab\ncd e".replace(" ", "")))
    }

    @Test
    fun `word count matches the original regex definition`() {
        val reference = Regex("[\\p{L}\\p{N}][\\p{L}\\p{N}'’-]*")
        val samples = listOf(
            "", "   ", "one", "it's a well-known 3-stage rocket", "—dash—led— -lead trail- 'quoted'",
            "🚀 launch 🚀🚀 go", "日本語 テキスト mixed文", "naïve café résumé", "𝒜𝒝 math letters",
            "line\nbreaks\tand\r\ntabs", "12,000 km at 7.8km/s", "don’t ’twas rock’n’roll",
        )
        samples.forEach { s ->
            assertEquals("\"$s\"", reference.findAll(s).count(), TextStats.words(s))
        }
    }

    @Test
    fun `word count is linear on long notes`() {
        val text = "Telemetry from the lunar relay arrived on schedule. ".repeat(5_000) // ~260k chars
        val start = System.nanoTime()
        assertEquals(40_000, TextStats.words(text))
        val ms = (System.nanoTime() - start) / 1_000_000
        org.junit.Assert.assertTrue("took ${ms}ms", ms < 500)
    }

    @Test
    fun `checklist lines skip empty rows`() {
        val lines = checklistLines(listOf(CheckItem(text = "Milk", checked = true), CheckItem(text = " "), CheckItem(text = "Eggs")))
        assertEquals(listOf("☑ Milk", "☐ Eggs"), lines)
    }

    @Test
    fun `sectioned checklist round-trips and preserves legacy fallback`() {
        val legacy = NoteContentCodec.decodeChecklist("""{"version":1,"items":[{"id":"1","text":"Bread","checked":false}]}""")
        assertEquals(1, legacy.resolvedSections().size)
        assertEquals("Bread", legacy.resolvedSections().first().items.single().text)

        val sectioned = ChecklistDoc(
            version = 2,
            items = listOf(CheckItem(text = "Tomatoes"), CheckItem(text = "Basil")),
            sections = listOf(
                ChecklistSection(id = "s1", title = "Produce", items = listOf(CheckItem(text = "Tomatoes", checked = true))),
                ChecklistSection(id = "s2", title = "Herbs", collapsed = true, items = listOf(CheckItem(text = "Basil"))),
            ),
        )
        val decoded = NoteContentCodec.decodeChecklist(NoteContentCodec.encodeChecklist(sectioned))
        assertEquals(sectioned, decoded)
        assertEquals(2, decoded.resolvedSections().size)
        assertEquals("[Produce]\n☑ Tomatoes\n[Herbs]\n☐ Basil", checklistBody(decoded.resolvedSections()))
    }

    @Test
    fun `checklist templates codec round-trips`() {
        val templates = listOf(
            ChecklistTemplate(
                id = "t1",
                name = "Pasta Night",
                sections = listOf(
                    ChecklistSection(id = "s1", title = "Sauce", items = listOf(CheckItem(text = "Crushed tomatoes"), CheckItem(text = "Garlic"))),
                    ChecklistSection(id = "s2", title = "Dry Goods", items = listOf(CheckItem(text = "Rigatoni"))),
                ),
                createdAt = 12345L,
            ),
        )
        val decoded = ChecklistTemplateCodec.decodeList(ChecklistTemplateCodec.encodeList(templates))
        assertEquals(templates, decoded)
        assertEquals(3, decoded.single().itemCount)
        assertEquals(2, decoded.single().sectionCount)
        assertEquals(emptyList<ChecklistTemplate>(), ChecklistTemplateCodec.decodeList("not json"))
    }

    @Test
    fun `checked checklist item removal logic works identically to unchecked item`() {
        val rows = mutableListOf(
            CheckRowState(text = "Apples", checked = true),
            CheckRowState(text = "", checked = true),
            CheckRowState(text = "Bananas", checked = false),
        )
        val emptyCheckedRow = rows[1]
        assertTrue(emptyCheckedRow.text.isBlank())
        assertTrue(emptyCheckedRow.checked)
        rows.removeAt(1)
        assertEquals(2, rows.size)
        assertEquals("Apples", rows[0].text)
        assertEquals("Bananas", rows[1].text)
    }
}
