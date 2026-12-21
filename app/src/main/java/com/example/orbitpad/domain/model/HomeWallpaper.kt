package com.example.orbitpad.domain.model

/**
 * Built-in cosmic gradient wallpapers for the Home (Overview) screen.
 * Stored in settings via [key] so presets and user-picked photos share one preference slot.
 */
enum class HomeWallpaperPreset(val key: String, val label: String) {
    NEBULA("preset:nebula", "Deep Nebula"),
    AURORA("preset:aurora", "Aurora Horizon"),
    CORONA("preset:corona", "Solar Corona"),
    ;

    companion object {
        fun fromStorage(value: String?): HomeWallpaperPreset? =
            entries.firstOrNull { it.key == value }

        fun isCustomPhoto(value: String?): Boolean =
            value != null && fromStorage(value) == null

        fun describe(value: String?): String =
            fromStorage(value)?.label
                ?: if (value != null) "Custom photo active" else "Orbital starfield (Default)"
    }
}
