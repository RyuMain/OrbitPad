package com.example.orbitpad.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY created_at ASC")
    fun observeAll(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles ORDER BY created_at ASC")
    suspend fun getAll(): List<ProfileEntity>

    @Query("SELECT COUNT(*) FROM profiles")
    suspend fun count(): Int

    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun getById(id: Long): ProfileEntity?

    @Insert
    suspend fun insert(profile: ProfileEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(profiles: List<ProfileEntity>)

    @Query("DELETE FROM profiles")
    suspend fun deleteAll()

    @Query("UPDATE profiles SET name = :name WHERE id = :id")
    suspend fun updateName(id: Long, name: String)

    @Query("UPDATE profiles SET avatar_path = :avatarPath WHERE id = :id")
    suspend fun updateAvatar(id: Long, avatarPath: String?)
}

@Dao
interface NoteDao {
    @Query(
        """
        SELECT * FROM notes
        WHERE profile_id = :profileId AND is_deleted = 0
        ORDER BY is_favorite DESC, updated_at DESC
        """,
    )
    fun observeForProfile(profileId: Long): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE is_deleted = 0 ORDER BY created_at ASC")
    suspend fun getAllActive(): List<NoteEntity>

    @Query("SELECT COUNT(*) FROM notes WHERE is_deleted = 0")
    fun observeActiveCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM notes WHERE is_deleted = 0")
    suspend fun activeCount(): Int

    @Insert
    suspend fun insert(note: NoteEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(notes: List<NoteEntity>)

    @Query("DELETE FROM notes")
    suspend fun deleteAll()

    @Query("SELECT * FROM notes WHERE id = :id AND is_deleted = 0")
    suspend fun getById(id: Long): NoteEntity?

    @Query("SELECT * FROM notes WHERE id = :id AND is_deleted = 0")
    fun observeById(id: Long): Flow<NoteEntity?>

    @Query("UPDATE notes SET title = :title, title_style = :titleStyle, body = :body, content = :content, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateContent(id: Long, title: String, titleStyle: String?, body: String, content: String, updatedAt: Long)

    @Query("UPDATE notes SET tags = :tags, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateTags(id: Long, tags: String, updatedAt: Long)

    @Query("UPDATE notes SET wallpaper_path = :path WHERE id = :id")
    suspend fun updateWallpaper(id: Long, path: String?)

    @Query("UPDATE notes SET is_locked = :locked WHERE id = :id")
    suspend fun updateLocked(id: Long, locked: Boolean)

    @Query("UPDATE notes SET color_key = :colorKey WHERE id = :id")
    suspend fun updateColor(id: Long, colorKey: String?)

    @Query("UPDATE notes SET is_favorite = :favorite WHERE id = :id")
    suspend fun updateFavorite(id: Long, favorite: Boolean)

    /** Soft delete (hidden, undoable) or restore. */
    @Query("UPDATE notes SET is_deleted = :deleted WHERE id IN (:ids)")
    suspend fun setDeleted(ids: List<Long>, deleted: Boolean)

    @Query("SELECT id FROM notes WHERE is_deleted = 1")
    suspend fun deletedIds(): List<Long>

    @Query("SELECT wallpaper_path FROM notes WHERE is_deleted = 1 AND id IN (:ids) AND wallpaper_path IS NOT NULL")
    suspend fun wallpaperPathsOfDeleted(ids: List<Long>): List<String>

    /** Permanently removes rows that are already soft-deleted (never touches live notes). */
    @Query("DELETE FROM notes WHERE is_deleted = 1 AND id IN (:ids)")
    suspend fun purgeDeleted(ids: List<Long>)
}
