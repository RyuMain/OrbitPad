package com.example.orbitpad.domain.content

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

/*
 * Template-specific note content, stored as JSON in NoteEntity.content (inside the encrypted
 * database). Every document carries a schema version so future migrations stay possible, and
 * unknown fields are ignored so older builds can still open newer notes.
 */

fun newId(): String = UUID.randomUUID().toString()

@Serializable
data class CheckItem(
    val id: String = newId(),
    val text: String = "",
    val checked: Boolean = false,
    val subItems: List<CheckItem> = emptyList(),
)

// ── Standard Note ─────────────────────────────────────────────────────────────

@Serializable
sealed interface Block {
    val id: String
}

/** A run of rich text, stored as HTML produced by the rich-text editor. */
@Serializable
@SerialName("text")
data class TextBlock(override val id: String = newId(), val html: String = "") : Block

@Serializable
@SerialName("checklist")
data class ChecklistBlock(override val id: String = newId(), val items: List<CheckItem> = listOf(CheckItem())) : Block

@Serializable
@SerialName("divider")
data class DividerBlock(override val id: String = newId()) : Block

/** [path] is an app-private copy under files/notes/<noteId>/. */
@Serializable
@SerialName("image")
data class ImageBlock(override val id: String = newId(), val path: String) : Block

/** Starts a new page; its number is derived from position (the first page is page 1). */
@Serializable
@SerialName("page")
data class PageBreakBlock(override val id: String = newId()) : Block

/** Whole-note "auto-format" alignment. MIDDLE = centered horizontally and vertically. */
@Serializable
enum class NoteAlignment { LEFT, RIGHT, CENTER, MIDDLE }

/** Bundled-offline note fonts (system families, always available without a network). */
@Serializable
enum class NoteFont(val label: String) {
    SANS("Orbit Sans"),
    SERIF("Serif"),
    MONO("Monospace"),
    SCRIPT("Calligraphy Script"),
    ELEGANT_LIGHT("Elegant Light"),
    EXECUTIVE_MEDIUM("Executive Medium"),
    ACADEMIC_SERIF("Academic Serif"),
    SLAB_SERIF("Slab Serif"),
    CONDENSED("Condensed Pro"),
    CONDENSED_LIGHT("Editorial Light"),
    CASUAL("Casual Hand"),
    ROUNDED("Soft Rounded"),
    SMALL_CAPS("Small Caps"),
    HEADLINE_BLACK("Heavy Headline"),
    SERIF_MONO("Serif Code"),
    VINTAGE_TYPEWRITER("Typewriter Mono"),
    GOTHIC_CALLIGRAPHY("Gothic Script"),
    MINIMALIST_THIN("Minimalist Thin"),
    SUBHEAD_SEMI("Subhead Pro"),
    JOURNAL_CURSIVE("Journal Script"),
    FORMAL_CORPORATE("Corporate Heavy");
}

/** Background style for a Standard Note (independent of the home screen background). */
@Serializable
enum class StandardBackground(val label: String) {
    DEFAULT("Default"),
    SOLID("Solid color"),
    COLLEGE_RULED("College-ruled"),
}

@Serializable
data class StandardDoc(
    val version: Int = 1,
    val blocks: List<Block> = listOf(TextBlock()),
    val alignment: NoteAlignment = NoteAlignment.LEFT,
    val font: NoteFont = NoteFont.SANS,
    val background: StandardBackground = StandardBackground.DEFAULT,
)

// ── Checklist ─────────────────────────────────────────────────────────────────

@Serializable
data class ChecklistSection(
    val id: String = newId(),
    val title: String = "",
    val collapsed: Boolean = false,
    val items: List<CheckItem> = listOf(CheckItem()),
)

@Serializable
data class ChecklistDoc(
    val version: Int = 2,
    val items: List<CheckItem> = listOf(CheckItem()),
    val sections: List<ChecklistSection> = emptyList(),
) {
    /** Normalizes both legacy v1 flat [items] and v2 [sections] into editable sections. */
    fun resolvedSections(): List<ChecklistSection> = when {
        sections.isNotEmpty() -> sections
        items.isNotEmpty() -> listOf(ChecklistSection(id = "default", title = "", items = items))
        else -> listOf(ChecklistSection(id = "default", title = "", items = listOf(CheckItem())))
    }
}

/** A user-saved reusable list (packing, prep, groceries, routines…) shared across Checklist notes. */
@Serializable
data class ChecklistTemplate(
    val id: String = newId(),
    val name: String,
    val sections: List<ChecklistSection>,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val itemCount: Int
        get() = sections.sumOf { section -> section.items.count { it.text.isNotBlank() } }

    val sectionCount: Int
        get() = sections.count { section ->
            section.title.isNotBlank() || section.items.any { it.text.isNotBlank() }
        }
}

object ChecklistTemplateCodec {
    fun decodeList(raw: String?): List<ChecklistTemplate> =
        if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { NoteContentCodec.json.decodeFromString<List<ChecklistTemplate>>(raw) }
                .getOrElse { emptyList() }
        }

    fun encodeList(templates: List<ChecklistTemplate>): String =
        NoteContentCodec.json.encodeToString(templates)
}

// ── Codec ─────────────────────────────────────────────────────────────────────

object NoteContentCodec {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "type"
    }

    fun decodeStandard(raw: String): StandardDoc =
        if (raw.isBlank()) StandardDoc() else runCatching { json.decodeFromString<StandardDoc>(raw) }.getOrElse { StandardDoc() }

    fun encodeStandard(doc: StandardDoc): String = json.encodeToString(doc)

    fun decodeChecklist(raw: String): ChecklistDoc =
        if (raw.isBlank()) ChecklistDoc() else runCatching { json.decodeFromString<ChecklistDoc>(raw) }.getOrElse { ChecklistDoc() }

    fun encodeChecklist(doc: ChecklistDoc): String = json.encodeToString(doc)
}

// ── Plain-text helpers (snippets, search, word count, export) ────────────────

fun checklistLines(items: List<CheckItem>): List<String> =
    items.filter { it.text.isNotBlank() }.map { (if (it.checked) "☑ " else "☐ ") + LinkMarkup.plain(it.text).trim() }

fun checklistBody(sections: List<ChecklistSection>): String {
    val nonEmpty = sections.filter { section ->
        section.title.isNotBlank() || section.items.any { it.text.isNotBlank() }
    }
    if (nonEmpty.isEmpty()) return ""
    if (nonEmpty.size == 1 && nonEmpty.first().title.isBlank()) {
        return checklistLines(nonEmpty.first().items).joinToString("\n")
    }
    return buildList {
        nonEmpty.forEach { section ->
            val lines = checklistLines(section.items)
            if (section.title.isNotBlank()) add("[${section.title.trim()}]")
            addAll(lines)
        }
    }.joinToString("\n")
}

object TextStats {
    /**
     * Counts words: a letter or digit followed by letters, digits, apostrophes or hyphens.
     *
     * A single linear scan by code point. (Regex.findAll on Android builds a new ICU matcher per
     * match that copies the whole input, which is quadratic and ran a 24k-character note out of
     * memory while typing.)
     */
    fun words(text: String): Int {
        var count = 0
        var inWord = false
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val wordChar = Character.isLetterOrDigit(cp)
            if (!inWord) {
                if (wordChar) {
                    inWord = true
                    count++
                }
            } else if (!wordChar && cp != '\''.code && cp != '’'.code && cp != '-'.code) {
                inWord = false
            }
            i += Character.charCount(cp)
        }
        return count
    }

    /** Characters excluding line breaks. */
    fun characters(text: String): Int = text.count { it != '\n' && it != '\r' }
}
