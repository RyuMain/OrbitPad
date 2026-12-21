package com.example.orbitpad.domain.repository

import com.example.orbitpad.domain.content.ChecklistTemplate
import com.example.orbitpad.domain.content.TitleStyle
import com.example.orbitpad.domain.model.Note
import com.example.orbitpad.domain.model.NoteTemplate
import com.example.orbitpad.domain.model.Profile
import kotlinx.coroutines.flow.Flow

interface NoteRepository {
    /** Non-deleted notes for one profile, favorites first, then most recently updated. */
    fun observeNotes(profileId: Long): Flow<List<Note>>

    /** Non-deleted notes across *all* profiles (the free-tier limit is app-wide). */
    fun observeActiveNoteCount(): Flow<Int>
    suspend fun activeNoteCount(): Int

    suspend fun createNote(profileId: Long, template: NoteTemplate, title: String = "", body: String = ""): Long

    suspend fun getNote(noteId: Long): Note?
    fun observeNote(noteId: Long): Flow<Note?>

    /** Saves editor output and bumps updatedAt. */
    suspend fun updateContent(noteId: Long, title: String, body: String, content: String, titleStyle: String? = null)
    suspend fun setTags(noteId: Long, tags: List<String>)
    suspend fun setWallpaper(noteId: Long, path: String?)
    suspend fun setLocked(noteId: Long, locked: Boolean)
    suspend fun setColor(noteId: Long, colorKey: String?)
    suspend fun setFavorite(noteId: Long, favorite: Boolean)

    /** Hides notes immediately; they stay recoverable via [restore] until purged. */
    suspend fun softDelete(noteIds: List<Long>)
    suspend fun restore(noteIds: List<Long>)

    /** Permanently erases soft-deleted notes (and their attachment files). */
    suspend fun purgeDeleted(noteIds: List<Long>)

    /** Erases any soft-deleted leftovers, e.g. if the app closed during an undo window. */
    suspend fun purgeAllDeleted()
}

interface ProfileRepository {
    fun observeProfiles(): Flow<List<Profile>>
    suspend fun profileCount(): Int
    suspend fun createProfile(name: String, avatarPath: String?): Long
    suspend fun updateName(profileId: Long, name: String)
    suspend fun updateAvatar(profileId: Long, avatarPath: String?)
    suspend fun getProfile(id: Long): Profile?
}

interface SettingsRepository {
    val darkTheme: Flow<Boolean>
    val astronautThemeEnabled: Flow<Boolean>
    val activeProfileId: Flow<Long?>
    /**
     * The secret Astronaut Gold unlock (Konami code on the Field Guide's Classic controller).
     * App-wide, so every profile gets it, and it survives app updates.
     */
    val goldUnlocked: Flow<Boolean>
    val homeWallpaperPath: Flow<String?>
    val defaultTitleStyle: Flow<TitleStyle>
    val checklistTemplates: Flow<List<ChecklistTemplate>>
    val airlockSkipBoxesPrompt: Flow<Boolean>
    val guidedTourOffered: Flow<Boolean>

    suspend fun setDarkTheme(dark: Boolean)
    suspend fun setAstronautThemeEnabled(enabled: Boolean)
    suspend fun setActiveProfile(profileId: Long)
    suspend fun setGoldUnlocked(unlocked: Boolean)
    suspend fun setHomeWallpaperPath(path: String?)
    suspend fun setDefaultTitleStyle(style: TitleStyle)
    suspend fun setChecklistTemplates(templates: List<ChecklistTemplate>)
    suspend fun setAirlockSkipBoxesPrompt(skip: Boolean)
    suspend fun setGuidedTourOffered(offered: Boolean)

    /** Fingerprint/face unlock for locked notes (the PIN always works too). */
    val biometricEnabled: Flow<Boolean>
    suspend fun setBiometricEnabled(enabled: Boolean)

    /** Failed PIN attempts and lockout deadline, persisted so restarting the app doesn't reset them. */
    suspend fun pinThrottle(): Pair<Int, Long>
    suspend fun setPinThrottle(failures: Int, lockedUntil: Long)
}
