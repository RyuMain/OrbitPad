package com.example.orbitpad.domain.content

/**
 * Text and pen colours shared by every template's colour picker. Same nine hues and names as
 * the [HighlightPalette] inks, but opaque mid-tones so text stays legible on both the dark
 * themes and light ones (pure highlighter hues like bright yellow vanish on white paper).
 */
object TextColorPalette {
    data class Swatch(val label: String, val argb: Int)

    val swatches: List<Swatch> = listOf(
        Swatch("Solar yellow", 0xFFD9A93B.toInt()),
        Swatch("Comet orange", 0xFFE07A3F.toInt()),
        Swatch("Mars red", 0xFFE5484D.toInt()),
        Swatch("Stardust rose", 0xFFE0609E.toInt()),
        Swatch("Nebula violet", 0xFF8E7CFF.toInt()),
        Swatch("Cosmic sky", 0xFF4A90E2.toInt()),
        Swatch("Aurora aqua", 0xFF1EAFC2.toInt()),
        Swatch("Lunar mint", 0xFF2FB38A.toInt()),
        Swatch("Meteor lime", 0xFF7CB342.toInt()),
    )
}
