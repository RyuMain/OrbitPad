package com.example.orbitpad.data.storage

import android.content.Context
import com.example.orbitpad.core.security.KeystoreCipher
import com.example.orbitpad.core.security.writeAtomically
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Note attachments that hold note *content* (ink strokes, thumbnails of them) are written
 * AES-GCM encrypted with a Keystore key, inside the note's media folder. They are deleted with
 * the folder when the note is purged.
 */
class EncryptedNoteFiles(
    context: Context,
    private val cipher: KeystoreCipher,
) {
    private val filesDir = context.filesDir

    fun file(noteId: Long, name: String): File = File(NoteMediaDirs.dirFor(filesDir, noteId), name)

    suspend fun write(noteId: Long, name: String, bytes: ByteArray): String = withContext(Dispatchers.IO) {
        val target = file(noteId, name)
        target.parentFile?.mkdirs()
        target.writeAtomically(cipher.encrypt(bytes))
        target.absolutePath
    }

    /** Returns null if the file doesn't exist or can't be decrypted. */
    suspend fun read(noteId: Long, name: String): ByteArray? = withContext(Dispatchers.IO) {
        val target = file(noteId, name)
        if (!target.exists()) return@withContext null
        runCatching { cipher.decrypt(target.readBytes()) }.getOrNull()
    }

    suspend fun delete(noteId: Long, name: String) = withContext(Dispatchers.IO) {
        file(noteId, name).delete()
    }
}
