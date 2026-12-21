package com.example.orbitpad.domain.usecase

import com.example.orbitpad.domain.model.NoteTemplate
import com.example.orbitpad.domain.repository.NoteRepository
import com.example.orbitpad.domain.repository.ProfileRepository

/** Creates a note. No limits: every template and any number of notes are free. */
class CreateNoteUseCase(private val notes: NoteRepository) {
    suspend operator fun invoke(profileId: Long, template: NoteTemplate): Long =
        notes.createNote(profileId, template)
}

/** Creates a profile, normalizing the name. No limits on how many profiles a user has. */
class CreateProfileUseCase(private val profiles: ProfileRepository) {
    suspend operator fun invoke(name: String, avatarPath: String?): Long =
        profiles.createProfile(normalizeName(name), avatarPath)

    companion object {
        const val DEFAULT_NAME = "Explorer"
        const val MAX_NAME_LENGTH = 32

        fun normalizeName(raw: String): String =
            raw.trim().replace(Regex("\\s+"), " ").take(MAX_NAME_LENGTH).ifEmpty { DEFAULT_NAME }
    }
}
