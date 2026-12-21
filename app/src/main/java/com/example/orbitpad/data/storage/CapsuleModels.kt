package com.example.orbitpad.data.storage

import com.example.orbitpad.domain.content.FlashCardCodec
import com.example.orbitpad.domain.content.ImageBlock
import com.example.orbitpad.domain.model.NoteTemplate
import com.example.orbitpad.domain.content.NoteContentCodec
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class CapsuleManifest(
    val version: Int = CURRENT_VERSION,
    val exportedAt: Long,
    val profiles: List<CapsuleProfile>,
    val notes: List<CapsuleNote>,
    val settings: CapsuleSettings,
) {
    companion object {
        const val CURRENT_VERSION = 1
    }
}

@Serializable
data class CapsuleProfile(
    val id: Long,
    val name: String,
    val avatarFileName: String? = null,
    val createdAt: Long,
)

@Serializable
data class CapsuleNote(
    val id: Long,
    val profileId: Long,
    val template: String,
    val title: String,
    val body: String,
    val content: String,
    val colorKey: String? = null,
    val isFavorite: Boolean = false,
    val isLocked: Boolean = false,
    val wallpaperFileName: String? = null,
    val titleStyle: String? = null,
    val tags: List<String> = emptyList(),
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
data class CapsuleSettings(
    val darkTheme: Boolean = true,
    val activeProfileId: Long? = null,
    /** Either null, "preset:<key>", or "file:<fileName>". */
    val homeWallpaper: String? = null,
    val defaultTitleStyle: String? = null,
    /** Saved Checklist templates. Keeps its original field name so older backups still restore. */
    @SerialName("shoppingListTemplates")
    val checklistTemplates: String? = null,
)

data class CapsuleExportSummary(
    val profileCount: Int,
    val noteCount: Int,
    val byteSize: Int,
)

data class CapsuleRestoreSummary(
    val profileCount: Int,
    val noteCount: Int,
)

object CapsuleContentMapper {
    const val NOTE_MEDIA_PREFIX = "capsule-note-media://"
    const val HOME_FILE_PREFIX = "file:"

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** Replaces absolute device paths inside a Standard Note's ImageBlocks with portable names. */
    fun packStandardImages(rawContent: String, noteId: Long, filesDir: File): String {
        if (rawContent.isBlank()) return rawContent
        val noteDirPrefix = NoteMediaDirs.dirFor(filesDir, noteId).absolutePath + File.separator
        val doc = NoteContentCodec.decodeStandard(rawContent)
        var changed = false
        val mapped = doc.blocks.map { block ->
            if (block is ImageBlock && block.path.startsWith(noteDirPrefix)) {
                changed = true
                block.copy(path = NOTE_MEDIA_PREFIX + File(block.path).name)
            } else {
                block
            }
        }
        return if (changed) NoteContentCodec.encodeStandard(doc.copy(blocks = mapped)) else rawContent
    }

    /** Restores portable ImageBlock names back to absolute paths inside [filesDir]. */
    fun unpackStandardImages(rawContent: String, noteId: Long, filesDir: File): String {
        if (rawContent.isBlank()) return rawContent
        val doc = NoteContentCodec.decodeStandard(rawContent)
        var changed = false
        val mapped = doc.blocks.map { block ->
            if (block is ImageBlock && block.path.startsWith(NOTE_MEDIA_PREFIX)) {
                val safeName = sanitizeFileName(block.path.removePrefix(NOTE_MEDIA_PREFIX))
                if (safeName != null) {
                    changed = true
                    block.copy(path = File(NoteMediaDirs.dirFor(filesDir, noteId), safeName).absolutePath)
                } else {
                    block
                }
            } else {
                block
            }
        }
        return if (changed) NoteContentCodec.encodeStandard(doc.copy(blocks = mapped)) else rawContent
    }

    /** Makes a note's content portable: in-note media paths become [NOTE_MEDIA_PREFIX] names. */
    fun packContent(template: String, rawContent: String, noteId: Long, filesDir: File): String = when (template) {
        NoteTemplate.STANDARD.key -> packStandardImages(rawContent, noteId, filesDir)
        NoteTemplate.FLASH_CARDS.key -> {
            val noteDirPrefix = NoteMediaDirs.dirFor(filesDir, noteId).absolutePath + File.separator
            FlashCardCodec.mapPhotoPaths(rawContent) { path ->
                if (path.startsWith(noteDirPrefix)) NOTE_MEDIA_PREFIX + File(path).name else null
            }
        }
        else -> rawContent
    }

    /** Reverses [packContent] for the note restored as [noteId]. */
    fun unpackContent(template: String, rawContent: String, noteId: Long, filesDir: File): String = when (template) {
        NoteTemplate.STANDARD.key -> unpackStandardImages(rawContent, noteId, filesDir)
        NoteTemplate.FLASH_CARDS.key -> FlashCardCodec.mapPhotoPaths(rawContent) { path ->
            if (path.startsWith(NOTE_MEDIA_PREFIX)) {
                sanitizeFileName(path.removePrefix(NOTE_MEDIA_PREFIX))
                    ?.let { File(NoteMediaDirs.dirFor(filesDir, noteId), it).absolutePath }
            } else {
                null
            }
        }
        else -> rawContent
    }

    fun sanitizeFileName(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || '/' in trimmed || '\\' in trimmed || ".." in trimmed) return null
        return trimmed
    }
}
