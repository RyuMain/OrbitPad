package com.example.orbitpad.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * "Nebula Pastels" — muted, space-inspired card tints. The [key] is what's persisted on
 * the note, so labels and colors can evolve without a database migration.
 */
enum class NebulaPastel(val key: String, val label: String, val color: Color) {
    Lavender("lavender", "Soft Nebula Lavender", Color(0xFFCFC3F2)),
    Mint("mint", "Lunar Mint", Color(0xFFC2E8D8)),
    Peach("peach", "Solar Peach", Color(0xFFF6D2BC)),
    Sky("sky", "Cosmic Sky", Color(0xFFBED8F2)),
    Rose("rose", "Stardust Rose", Color(0xFFF0C6D3));

    companion object {
        fun fromKey(key: String?): NebulaPastel? = entries.firstOrNull { it.key == key }
    }
}

/** Picks slate or star-white text for [background], whichever reads better. */
fun readableContentColor(background: Color): Color =
    if (background.luminance() > 0.4f) Slate else StarWhite
