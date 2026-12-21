package com.example.orbitpad.data.storage

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Layout of per-note media: files/notes/<noteId>/… — deleted as a unit when a note is purged. */
object NoteMediaDirs {
    fun dirFor(filesDir: File, noteId: Long): File = File(File(filesDir, "notes"), noteId.toString())
}

/**
 * Copies user-picked images (inserted images, note wallpapers) into the note's private folder,
 * so notes never depend on external URIs and nothing leaves the device.
 */
class NoteMediaStorage(context: Context) {

    private val filesDir = context.filesDir
    private val resolver = context.contentResolver

    fun fileFor(noteId: Long, fileName: String): File = File(NoteMediaDirs.dirFor(filesDir, noteId), fileName)

    suspend fun importImage(noteId: Long, uri: Uri): String? = withContext(Dispatchers.IO) {
        val dir = NoteMediaDirs.dirFor(filesDir, noteId).apply { mkdirs() }
        val target = File(dir, "${UUID.randomUUID()}.img")
        runCatching {
            resolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return@withContext null
            target.absolutePath
        }.getOrElse {
            target.delete()
            null
        }
    }

    /** Copies [uri] into the note's folder under a fixed [fileName], replacing any previous copy. */
    suspend fun importFile(noteId: Long, uri: Uri, fileName: String): String? = withContext(Dispatchers.IO) {
        val dir = NoteMediaDirs.dirFor(filesDir, noteId).apply { mkdirs() }
        val target = File(dir, fileName)
        val temp = File(dir, "$fileName.part")
        runCatching {
            resolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            } ?: return@withContext null
            if (!temp.renameTo(target)) {
                target.delete()
                check(temp.renameTo(target))
            }
            target.absolutePath
        }.getOrElse {
            temp.delete()
            null
        }
    }

    /** Deletes files in the note's folder that nothing references any more. */
    suspend fun collectGarbage(noteId: Long, referenced: Set<String>) = withContext(Dispatchers.IO) {
        NoteMediaDirs.dirFor(filesDir, noteId).listFiles()
            ?.filter { it.isFile && it.absolutePath !in referenced }
            ?.forEach { it.delete() }
    }
}
