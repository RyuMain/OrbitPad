package com.example.orbitpad.data.repository

import com.example.orbitpad.data.local.NoteDao
import com.example.orbitpad.data.local.NoteEntity
import com.example.orbitpad.data.local.ProfileDao
import com.example.orbitpad.data.local.ProfileEntity
import com.example.orbitpad.data.storage.NoteMediaDirs
import com.example.orbitpad.domain.content.NoteTags
import com.example.orbitpad.domain.content.TitleStyleCodec
import com.example.orbitpad.domain.model.Note
import com.example.orbitpad.domain.model.NoteTemplate
import com.example.orbitpad.domain.model.Profile
import com.example.orbitpad.domain.repository.NoteRepository
import com.example.orbitpad.domain.repository.ProfileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

/** @param appFilesDir only files inside this directory are ever deleted on purge. */
class RoomNoteRepository(
    private val dao: NoteDao,
    private val appFilesDir: File,
) : NoteRepository {

    override fun observeNotes(profileId: Long): Flow<List<Note>> =
        dao.observeForProfile(profileId).map { list -> list.map { it.toDomain() } }

    override fun observeActiveNoteCount(): Flow<Int> = dao.observeActiveCount()

    override suspend fun activeNoteCount(): Int = dao.activeCount()

    override suspend fun createNote(profileId: Long, template: NoteTemplate, title: String, body: String): Long {
        val now = System.currentTimeMillis()
        val initialTitle = title.ifBlank { template.defaultTitle }
        return dao.insert(
            NoteEntity(
                profileId = profileId,
                template = template.key,
                title = initialTitle,
                body = body,
                content = "",
                colorKey = null,
                isFavorite = false,
                isLocked = template == NoteTemplate.AIRLOCK,
                wallpaperPath = null,
                isDeleted = false,
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    override suspend fun getNote(noteId: Long): Note? = dao.getById(noteId)?.toDomain()

    override fun observeNote(noteId: Long): Flow<Note?> = dao.observeById(noteId).map { it?.toDomain() }

    override suspend fun updateContent(noteId: Long, title: String, body: String, content: String, titleStyle: String?) =
        dao.updateContent(noteId, title, titleStyle, body, content, System.currentTimeMillis())

    override suspend fun setTags(noteId: Long, tags: List<String>) =
        dao.updateTags(noteId, NoteTags.encode(tags), System.currentTimeMillis())

    override suspend fun setWallpaper(noteId: Long, path: String?) = dao.updateWallpaper(noteId, path)

    override suspend fun setLocked(noteId: Long, locked: Boolean) = dao.updateLocked(noteId, locked)

    override suspend fun setColor(noteId: Long, colorKey: String?) = dao.updateColor(noteId, colorKey)

    override suspend fun setFavorite(noteId: Long, favorite: Boolean) = dao.updateFavorite(noteId, favorite)

    override suspend fun softDelete(noteIds: List<Long>) = dao.setDeleted(noteIds, deleted = true)

    override suspend fun restore(noteIds: List<Long>) = dao.setDeleted(noteIds, deleted = false)

    override suspend fun purgeDeleted(noteIds: List<Long>) {
        if (noteIds.isEmpty()) return
        val files = dao.wallpaperPathsOfDeleted(noteIds)
        dao.purgeDeleted(noteIds)
        withContext(Dispatchers.IO) {
            val root = appFilesDir.canonicalPath + File.separator
            files.map(::File).filter { it.canonicalPath.startsWith(root) }.forEach { it.delete() }
            // Inserted images, wallpapers, drawings etc. live in a per-note folder.
            noteIds.forEach { NoteMediaDirs.dirFor(appFilesDir, it).deleteRecursively() }
        }
    }

    override suspend fun purgeAllDeleted() = purgeDeleted(dao.deletedIds())
}

class RoomProfileRepository(private val dao: ProfileDao) : ProfileRepository {

    override fun observeProfiles(): Flow<List<Profile>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun profileCount(): Int = dao.count()

    override suspend fun createProfile(name: String, avatarPath: String?): Long =
        dao.insert(ProfileEntity(name = name, avatarPath = avatarPath, createdAt = System.currentTimeMillis()))

    override suspend fun updateName(profileId: Long, name: String) = dao.updateName(profileId, name)

    override suspend fun updateAvatar(profileId: Long, avatarPath: String?) = dao.updateAvatar(profileId, avatarPath)

    override suspend fun getProfile(id: Long): Profile? = dao.getById(id)?.toDomain()
}

private fun NoteEntity.toDomain() = Note(
    id = id,
    profileId = profileId,
    template = NoteTemplate.fromKey(template),
    title = title,
    body = body,
    content = content,
    colorKey = colorKey,
    isFavorite = isFavorite,
    isLocked = isLocked,
    wallpaperPath = wallpaperPath,
    titleStyle = TitleStyleCodec.decode(titleStyle),
    createdAt = createdAt,
    tags = NoteTags.decode(tags),
    updatedAt = updatedAt,
)

private fun ProfileEntity.toDomain() = Profile(id = id, name = name, avatarPath = avatarPath, createdAt = createdAt)
