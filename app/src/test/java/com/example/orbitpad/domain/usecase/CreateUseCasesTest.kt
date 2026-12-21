package com.example.orbitpad.domain.usecase

import com.example.orbitpad.domain.model.Note
import com.example.orbitpad.domain.model.NoteTemplate
import com.example.orbitpad.domain.model.Profile
import com.example.orbitpad.domain.repository.NoteRepository
import com.example.orbitpad.domain.repository.ProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class CreateUseCasesTest {

    @Test
    fun `notes have no cap and every template is allowed`() = runBlocking {
        val notes = FakeNotes(count = 500)
        NoteTemplate.entries.forEach { CreateNoteUseCase(notes)(profileId = 1, template = it) }
        assertEquals(500 + NoteTemplate.entries.size, notes.count)
    }

    @Test
    fun `template default titles are assigned when title is empty`() {
        assertEquals("Airlock", NoteTemplate.AIRLOCK.defaultTitle)
        assertEquals("Markup", NoteTemplate.ANNOTATION.defaultTitle)
        assertEquals("Drawing", NoteTemplate.DRAWING.defaultTitle)
        assertEquals("Standard Note", NoteTemplate.STANDARD.defaultTitle)
        assertEquals("Checklist", NoteTemplate.CHECKLIST.defaultTitle)
        assertEquals("Flight Log", NoteTemplate.FLIGHT_LOG.defaultTitle)
        assertEquals("Code Snippet", NoteTemplate.CODE.defaultTitle)
    }

    @Test
    fun `checklist keeps the saved key it shipped with as Shopping List`() {
        // Notes and backups made before the rename say SHOPPING_LIST; they must open as Checklists.
        assertEquals("SHOPPING_LIST", NoteTemplate.CHECKLIST.key)
        assertEquals(NoteTemplate.CHECKLIST, NoteTemplate.fromKey("SHOPPING_LIST"))
        assertEquals(NoteTemplate.CHECKLIST, NoteTemplate.fromKey("CHECKLIST"))
        // Every other template is saved under its own name, as before.
        NoteTemplate.entries.filter { it != NoteTemplate.CHECKLIST }.forEach { assertEquals(it.name, it.key) }
        assertEquals(NoteTemplate.entries.size, NoteTemplate.entries.map { it.key }.toSet().size)
    }

    @Test
    fun `profiles have no cap`() = runBlocking {
        val profiles = FakeProfiles(count = 25)
        CreateProfileUseCase(profiles)("Another", null)
        assertEquals(26, profiles.count)
    }

    @Test
    fun `profile names are trimmed, collapsed and capped`() {
        assertEquals("Ada Lovelace", CreateProfileUseCase.normalizeName("  Ada    Lovelace  "))
        assertEquals(CreateProfileUseCase.MAX_NAME_LENGTH, CreateProfileUseCase.normalizeName("x".repeat(80)).length)
    }

    @Test
    fun `blank profile names fall back to the default`() {
        assertEquals(CreateProfileUseCase.DEFAULT_NAME, CreateProfileUseCase.normalizeName("   "))
    }

    private class FakeNotes(var count: Int) : NoteRepository {
        override fun observeNotes(profileId: Long): Flow<List<Note>> = emptyFlow()
        override fun observeActiveNoteCount(): Flow<Int> = flowOf(count)
        override suspend fun activeNoteCount() = count
        override suspend fun createNote(profileId: Long, template: NoteTemplate, title: String, body: String): Long =
            (++count).toLong()
        override suspend fun getNote(noteId: Long): Note? = null
        override fun observeNote(noteId: Long): Flow<Note?> = emptyFlow()
        override suspend fun updateContent(noteId: Long, title: String, body: String, content: String, titleStyle: String?) = Unit
        override suspend fun setTags(noteId: Long, tags: List<String>) = Unit
        override suspend fun setWallpaper(noteId: Long, path: String?) = Unit
        override suspend fun setLocked(noteId: Long, locked: Boolean) = Unit
        override suspend fun setColor(noteId: Long, colorKey: String?) = Unit
        override suspend fun setFavorite(noteId: Long, favorite: Boolean) = Unit
        override suspend fun softDelete(noteIds: List<Long>) = Unit
        override suspend fun restore(noteIds: List<Long>) = Unit
        override suspend fun purgeDeleted(noteIds: List<Long>) = Unit
        override suspend fun purgeAllDeleted() = Unit
    }

    private class FakeProfiles(var count: Int) : ProfileRepository {
        override fun observeProfiles(): Flow<List<Profile>> = emptyFlow()
        override suspend fun profileCount() = count
        override suspend fun createProfile(name: String, avatarPath: String?): Long = (++count).toLong()
        override suspend fun updateName(profileId: Long, name: String) = Unit
        override suspend fun updateAvatar(profileId: Long, avatarPath: String?) = Unit
        override suspend fun getProfile(id: Long): Profile? = null
    }
}
