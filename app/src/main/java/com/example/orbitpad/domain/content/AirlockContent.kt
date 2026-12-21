package com.example.orbitpad.domain.content

import kotlinx.serialization.Serializable

/** One of several logins kept inside a single box, e.g. "Work" and "Personal" under Google. */
@Serializable
data class AirlockAccount(
    val id: String = newId(),
    val label: String = "",
    val username: String = "",
    val secret: String = "",
    val notes: String = "",
) {
    fun isBlank(): Boolean = label.isBlank() && username.isBlank() && secret.isBlank() && notes.isBlank()
}

@Serializable
data class AirlockEntry(
    val id: String = newId(),
    val label: String = "",
    val username: String = "",
    val secret: String = "",
    val notes: String = "",
    val badgeColorArgb: Long? = null,
    val badgeIconKey: String? = null,
    val cardColorArgb: Long? = null,
    val cardThemeKey: String? = null,
    /** Name text color; null = the card's normal text color. */
    val nameColorArgb: Long? = null,
    /** Name weight: true = semibold (the default look), false = regular. */
    val nameBold: Boolean = true,
    val nameItalic: Boolean = false,
    /** Extra logins inside this box, besides its own username and password. */
    val accounts: List<AirlockAccount> = emptyList(),
    val isImportant: Boolean = false,
    val createdAt: Long = 0L,
) {
    fun isBlank(): Boolean = label.isBlank() && username.isBlank() && secret.isBlank() && notes.isBlank() &&
        accounts.all { it.isBlank() }

    fun hasCustomStyle(): Boolean =
        badgeColorArgb != null || badgeIconKey != null || cardColorArgb != null || cardThemeKey != null ||
            nameColorArgb != null || !nameBold || nameItalic || isImportant
}

/**
 * Built-in app themes & cosmic backgrounds available for individual Airlock entry cards.
 * [astronautOnly] themes are the gold ones, part of the secret Astronaut Gold unlock (Konami code
 * in the Field Guide): until then they aren't listed at all, and anything already using one
 * falls back to the default look.
 */
enum class AirlockEntryTheme(
    val key: String,
    val label: String,
    val subtitle: String,
    val astronautOnly: Boolean = false,
) {
    DEEP_ORBIT("deep_orbit", "Deep Orbit", "Dark space"),
    DAYLIGHT("daylight", "Daylight", "Lunar light"),
    ASTRONAUT_DARK("astronaut_dark", "Solar Obsidian", "Astronaut dark", astronautOnly = true),
    ASTRONAUT_LIGHT("astronaut_light", "Sunlit Champagne", "Astronaut light", astronautOnly = true),
    NEBULA("nebula", "Deep Nebula", "Cosmic glow"),
    AURORA("aurora", "Aurora Horizon", "Arctic emerald"),
    CORONA("corona", "Solar Corona", "Warm amber"),
    ;

    companion object {
        fun fromKey(key: String?): AirlockEntryTheme? = entries.firstOrNull { it.key == key }

        /**
         * The theme key a box should actually render with: a saved [astronautOnly] theme shows as the
         * default card until gold is unlocked, but the saved key is kept so it returns afterwards.
         */
        fun displayKey(savedKey: String?, isAstronaut: Boolean): String? =
            if (!isAstronaut && fromKey(savedKey)?.astronautOnly == true) null else savedKey
    }
}

/** How an Airlock note is edited: compact labelled boxes, or one free-form text page. */
@Serializable
enum class AirlockMode { BOXES, TEXT }

/** Password Vault ("Airlock") note. Stored in the encrypted database; never shown on the grid. */
@Serializable
data class AirlockDoc(
    val version: Int = 2,
    val mode: AirlockMode = AirlockMode.BOXES,
    /** Used in [AirlockMode.BOXES]. */
    val entries: List<AirlockEntry> = listOf(AirlockEntry()),
    /** Used in [AirlockMode.TEXT]. */
    val text: String = "",
)

object AirlockCodec {
    fun decode(raw: String): AirlockDoc =
        if (raw.isBlank()) AirlockDoc()
        else runCatching { NoteContentCodec.json.decodeFromString<AirlockDoc>(raw) }.getOrElse { AirlockDoc() }

    fun encode(doc: AirlockDoc): String = NoteContentCodec.json.encodeToString(doc)
}
