package com.example.orbitpad.domain.model

import com.example.orbitpad.domain.content.TitleStyle

/** Note templates. All are free. */
enum class NoteTemplate(val displayName: String, val defaultTitle: String, storedKey: String? = null) {
    STANDARD("Standard Note", "Standard Note"),

    /** Shipped as "Shopping List"; saved notes, backups and settings still use that key. */
    CHECKLIST("Checklist", "Checklist", storedKey = "SHOPPING_LIST"),
    DRAWING("Freehand Drawing", "Drawing"),
    AIRLOCK("Airlock", "Airlock"),
    FLIGHT_LOG("Flight Log", "Flight Log"),
    ANNOTATION("PDF & Photo Annotation", "Markup"),
    CODE("Code Snippet", "Code Snippet"),
    FLASH_CARDS("Flash Cards", "Flash Cards");

    /**
     * What's saved with each note (and in backups). Never change a key once shipped: renaming
     * an entry keeps its old key via `storedKey`, as [CHECKLIST] does.
     */
    val key: String = storedKey ?: name

    companion object {
        fun fromKey(key: String): NoteTemplate = entries.firstOrNull { it.key == key || it.name == key } ?: STANDARD
    }
}

data class Profile(
    val id: Long,
    val name: String,
    val avatarPath: String?,
    val createdAt: Long,
)

data class Note(
    val id: Long,
    val profileId: Long,
    val template: NoteTemplate,
    val title: String,
    /** Plain-text projection of the note, used for snippets, search and export. */
    val body: String,
    /** Template-specific JSON document (see domain.content). */
    val content: String,
    val colorKey: String?,
    val isFavorite: Boolean,
    val isLocked: Boolean,
    val wallpaperPath: String?,
    val titleStyle: TitleStyle = TitleStyle.Empty,
    val createdAt: Long,
    val updatedAt: Long,
    /** User-defined tags used for organization and search. */
    val tags: List<String> = emptyList(),
) {
    /** Airlock notes and locked notes never reveal their body outside the editor. */
    val isContentHidden: Boolean get() = isLocked || template == NoteTemplate.AIRLOCK
}
