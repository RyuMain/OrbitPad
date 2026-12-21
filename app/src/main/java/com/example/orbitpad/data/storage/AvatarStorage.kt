package com.example.orbitpad.data.storage

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Copies user-picked images into app-private storage so the app never depends on an
 * external URI permission that can be revoked, and nothing leaves the device.
 */
class AvatarStorage(context: Context) {

    private val dir = File(context.filesDir, "avatars").apply { mkdirs() }
    private val resolver = context.contentResolver

    suspend fun import(uri: Uri): String? = withContext(Dispatchers.IO) {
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

    suspend fun delete(path: String?) = withContext(Dispatchers.IO) {
        if (path != null && File(path).parentFile == dir) File(path).delete()
    }
}
