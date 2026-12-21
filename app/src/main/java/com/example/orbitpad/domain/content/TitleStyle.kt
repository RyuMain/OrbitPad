package com.example.orbitpad.domain.content

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Styling for a note's title. Nullable fields mean "inherit from the global title style".
 * For color overrides on a single note, [EXPLICIT_NONE_COLOR] (`0L`) explicitly clears a color
 * set by the global default, whereas `null` inherits the global color.
 */
@Serializable
data class TitleStyle(
    val bold: Boolean? = null,
    val underline: Boolean? = null,
    val font: NoteFont? = null,
    val textColorArgb: Long? = null,
    val highlightArgb: Long? = null,
) {
    val isEmpty: Boolean
        get() = bold == null &&
            underline == null &&
            font == null &&
            textColorArgb == null &&
            highlightArgb == null

    fun resolveWith(global: TitleStyle): ResolvedTitleStyle = ResolvedTitleStyle(
        bold = bold ?: global.bold ?: false,
        underline = underline ?: global.underline ?: false,
        font = font ?: global.font ?: NoteFont.SANS,
        textColorArgb = when (textColorArgb) {
            null -> global.textColorArgb?.takeIf { it != EXPLICIT_NONE_COLOR }
            EXPLICIT_NONE_COLOR -> null
            else -> textColorArgb
        },
        highlightArgb = when (highlightArgb) {
            null -> global.highlightArgb?.takeIf { it != EXPLICIT_NONE_COLOR }
            EXPLICIT_NONE_COLOR -> null
            else -> highlightArgb
        }?.let(HighlightPalette::upgradeArgb),
    )

    fun asGlobalDefault(): ResolvedTitleStyle = resolveWith(Empty)

    companion object {
        const val EXPLICIT_NONE_COLOR = 0L
        val Empty = TitleStyle()
    }
}

/** Concrete title styling after merging per-note overrides with the global default. */
data class ResolvedTitleStyle(
    val bold: Boolean = false,
    val underline: Boolean = false,
    val font: NoteFont = NoteFont.SANS,
    val textColorArgb: Long? = null,
    val highlightArgb: Long? = null,
) {
    fun summary(): String {
        val parts = buildList {
            if (bold) add("Bold")
            if (underline) add("Underline")
            if (font != NoteFont.SANS) add(font.label)
            if (textColorArgb != null) add("Color")
            if (highlightArgb != null) add("Highlight")
        }
        return if (parts.isEmpty()) "Default" else parts.joinToString(" · ")
    }
}

object TitleStyleCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    fun encode(style: TitleStyle): String? =
        if (style.isEmpty) null else json.encodeToString(style)

    fun decode(raw: String?): TitleStyle =
        if (raw.isNullOrBlank()) TitleStyle.Empty
        else runCatching { json.decodeFromString<TitleStyle>(raw) }.getOrElse { TitleStyle.Empty }
}
