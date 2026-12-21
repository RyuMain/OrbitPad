package com.example.orbitpad.domain.content

import kotlinx.serialization.Serializable

/** How big a card's words are drawn (the study view scales them down to fit long text). */
@Serializable
enum class FlashTextSize(val label: String) { SMALL("Small"), MEDIUM("Medium"), LARGE("Large") }

/**
 * A card's look. The background is a photo, else an app theme ([themeKey], the same themes as
 * Airlock boxes), else a solid [backgroundArgb], else the default card color.
 */
@Serializable
data class FlashCardStyle(
    val backgroundArgb: Long? = null,
    val themeKey: String? = null,
    /** App-private copy under files/notes/<noteId>/. */
    val photoPath: String? = null,
    val textColorArgb: Long? = null,
    val font: NoteFont = NoteFont.SANS,
    val bold: Boolean = true,
    val italic: Boolean = false,
    val textSize: FlashTextSize = FlashTextSize.MEDIUM,
) {
    val isDefault: Boolean get() = this == FlashCardStyle()
}

/** One card: [front] is the prompt, [back] the answer shown when the card is flipped. */
@Serializable
data class FlashCard(
    val id: String = newId(),
    val front: String = "",
    val back: String = "",
    val style: FlashCardStyle = FlashCardStyle(),
) {
    fun isBlank(): Boolean = front.isBlank() && back.isBlank()
}

/** Flash Cards note: an ordered deck, studied one card at a time in full screen. */
@Serializable
data class FlashCardDoc(
    val version: Int = 1,
    val cards: List<FlashCard> = listOf(FlashCard()),
)

object FlashCardCodec {
    fun decode(raw: String): FlashCardDoc =
        if (raw.isBlank()) FlashCardDoc()
        else runCatching { NoteContentCodec.json.decodeFromString<FlashCardDoc>(raw) }.getOrElse { FlashCardDoc() }

    fun encode(doc: FlashCardDoc): String = NoteContentCodec.json.encodeToString(doc)

    /** Snippet / search text: "front — back" per card. */
    fun body(cards: List<FlashCard>): String = cards
        .filterNot { it.isBlank() }
        .joinToString("\n") { card ->
            listOf(card.front.trim(), card.back.trim()).filter { it.isNotEmpty() }.joinToString(" — ")
        }

    /** Rewrites every card's photo path (used to make backups portable and to restore them). */
    fun mapPhotoPaths(raw: String, transform: (String) -> String?): String {
        if (raw.isBlank()) return raw
        val doc = decode(raw)
        var changed = false
        val cards = doc.cards.map { card ->
            val path = card.style.photoPath ?: return@map card
            val mapped = transform(path)
            if (mapped == null || mapped == path) {
                card
            } else {
                changed = true
                card.copy(style = card.style.copy(photoPath = mapped))
            }
        }
        return if (changed) encode(doc.copy(cards = cards)) else raw
    }
}
