package com.example.orbitpad.data.storage

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Copies the user-selected home-screen background photo into app-private storage so external
 * URI permission revocation never breaks it and nothing leaves the device.
 */
class HomeWallpaperStorage(context: Context) {

    private val dir = File(context.filesDir, "home_wallpapers").apply { mkdirs() }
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
