package com.example.orbitpad.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "avatar_path") val avatarPath: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/**
 * Every note belongs to exactly one profile; deleting a profile cascades to its notes,
 * which is what gives each profile an isolated workspace.
 */
@Entity(
    tableName = "notes",
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profile_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("profile_id"), Index("is_deleted")],
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "profile_id") val profileId: Long,
    /** [com.example.orbitpad.domain.model.NoteTemplate] name. */
    val template: String,
    val title: String,
    /** Plain-text projection (snippets, search, export). */
    val body: String,
    /** Template-specific serialized payload (rich text spans, strokes, list rows...). */
    val content: String,
    @ColumnInfo(name = "color_key") val colorKey: String?,
    @ColumnInfo(name = "is_favorite") val isFavorite: Boolean,
    @ColumnInfo(name = "is_locked") val isLocked: Boolean,
    @ColumnInfo(name = "wallpaper_path") val wallpaperPath: String?,
    @ColumnInfo(name = "title_style") val titleStyle: String? = null,
    @ColumnInfo(name = "tags", defaultValue = "''") val tags: String = "",
    @ColumnInfo(name = "is_deleted") val isDeleted: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)
