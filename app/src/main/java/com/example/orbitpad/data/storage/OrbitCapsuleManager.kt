package com.example.orbitpad.data.storage

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.orbitpad.core.security.LockManager
import com.example.orbitpad.core.security.writeAtomically
import com.example.orbitpad.data.local.NoteEntity
import com.example.orbitpad.data.local.OrbitDatabase
import com.example.orbitpad.data.local.ProfileEntity
import com.example.orbitpad.domain.content.AnnotationDoc
import com.example.orbitpad.domain.content.DrawingDoc
import com.example.orbitpad.domain.content.ChecklistTemplateCodec
import com.example.orbitpad.domain.content.TitleStyleCodec
import com.example.orbitpad.domain.model.HomeWallpaperPreset
import com.example.orbitpad.domain.content.NoteTags
import com.example.orbitpad.domain.model.NoteTemplate
import com.example.orbitpad.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Exports and restores complete, passphrase-encrypted Orbit Capsule (.orbit) backups.
 *
 * Keystore-encrypted ink files inside `files/notes/<id>/` are decrypted on export and
 * re-encrypted with the destination device's Keystore on restore so backups transfer cleanly
 * across phones while remaining encrypted at rest and inside the capsule.
 */
class OrbitCapsuleManager(
    context: Context,
    private val database: OrbitDatabase,
    private val noteFiles: EncryptedNoteFiles,
    private val settings: SettingsRepository,
    private val locks: LockManager,
) {
    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver
    private val filesDir = appContext.filesDir
    private val avatarsDir = File(filesDir, "avatars")
    private val homeWallpapersDir = File(filesDir, "home_wallpapers")
    private val notesRootDir = File(filesDir, "notes")

    suspend fun exportToUri(uri: Uri, passphrase: String): CapsuleExportSummary = withContext(Dispatchers.IO) {
        val profiles = database.profileDao().getAll()
        val notes = database.noteDao().getAllActive()
        val darkTheme = settings.darkTheme.first()
        val activeProfileId = settings.activeProfileId.first()
        val homeWallpaperPath = settings.homeWallpaperPath.first()
        val defaultTitleStyle = TitleStyleCodec.encode(settings.defaultTitleStyle.first())
        val checklistTemplates = settings.checklistTemplates.first()
            .takeIf { it.isNotEmpty() }
            ?.let(ChecklistTemplateCodec::encodeList)

        val zipBuffer = ByteArrayOutputStream()
        val capsuleProfiles = mutableListOf<CapsuleProfile>()
        val capsuleNotes = mutableListOf<CapsuleNote>()

        ZipOutputStream(zipBuffer).use { zip ->
            val addedEntries = HashSet<String>()

            fun writeEntry(entryPath: String, bytes: ByteArray) {
                if (!addedEntries.add(entryPath)) return
                zip.putNextEntry(ZipEntry(entryPath))
                zip.write(bytes)
                zip.closeEntry()
            }

            // Profiles + avatars
            profiles.forEach { profile ->
                var avatarName: String? = null
                val avatarFile = profile.avatarPath?.let(::File)
                if (avatarFile != null && avatarFile.isFile) {
                    val safeName = CapsuleContentMapper.sanitizeFileName(avatarFile.name)
                    if (safeName != null) {
                        writeEntry("$AVATARS_DIR/$safeName", avatarFile.readBytes())
                        avatarName = safeName
                    }
                }
                capsuleProfiles += CapsuleProfile(
                    id = profile.id,
                    name = profile.name,
                    avatarFileName = avatarName,
                    createdAt = profile.createdAt,
                )
            }

            // Home background (preset key or custom image file)
            val packedHomeWallpaper = packHomeWallpaper(homeWallpaperPath) { fileName, bytes ->
                writeEntry("$HOME_WALLPAPER_DIR/$fileName", bytes)
            }

            // Notes + plain attachments + Keystore-decrypted ink files
            for (note in notes) {
                val noteDir = NoteMediaDirs.dirFor(filesDir, note.id)
                val noteFilesList = noteDir.listFiles()?.filter { it.isFile }.orEmpty()

                for (file in noteFilesList) {
                    val safeName = CapsuleContentMapper.sanitizeFileName(file.name) ?: continue
                    if (safeName in KEYSTORE_INK_FILES) {
                        val plainInk = noteFiles.read(note.id, safeName) ?: continue
                        writeEntry("$NOTES_INK_DIR/${note.id}/$safeName", plainInk)
                    } else {
                        writeEntry("$NOTES_MEDIA_DIR/${note.id}/$safeName", file.readBytes())
                    }
                }

                val wallpaperName = when {
                    HomeWallpaperPreset.fromStorage(note.wallpaperPath) != null -> note.wallpaperPath
                    else -> note.wallpaperPath?.let(::File)
                        ?.takeIf { it.isFile && it.parentFile?.canonicalFile == noteDir.canonicalFile }
                        ?.let { CapsuleContentMapper.sanitizeFileName(it.name) }
                }

                val packedContent = CapsuleContentMapper.packContent(note.template, note.content, note.id, filesDir)

                capsuleNotes += CapsuleNote(
                    id = note.id,
                    profileId = note.profileId,
                    template = note.template,
                    title = note.title,
                    body = note.body,
                    content = packedContent,
                    colorKey = note.colorKey,
                    isFavorite = note.isFavorite,
                    isLocked = note.isLocked,
                    wallpaperFileName = wallpaperName,
                    titleStyle = note.titleStyle,
                    tags = NoteTags.decode(note.tags),
                    createdAt = note.createdAt,
                    updatedAt = note.updatedAt,
                )
            }

            val manifest = CapsuleManifest(
                version = CapsuleManifest.CURRENT_VERSION,
                exportedAt = System.currentTimeMillis(),
                profiles = capsuleProfiles,
                notes = capsuleNotes,
                settings = CapsuleSettings(
                    darkTheme = darkTheme,
                    activeProfileId = activeProfileId,
                    homeWallpaper = packedHomeWallpaper,
                    defaultTitleStyle = defaultTitleStyle,
                    checklistTemplates = checklistTemplates,
                ),
            )
            writeEntry(MANIFEST_ENTRY, CapsuleContentMapper.json.encodeToString(manifest).toByteArray(Charsets.UTF_8))
        }

        val encrypted = BackupCrypto.encrypt(zipBuffer.toByteArray(), passphrase)
        resolver.openOutputStream(uri)?.use { out ->
            out.write(encrypted)
            out.flush()
        } ?: error("Couldn't open the backup destination for writing.")

        CapsuleExportSummary(
            profileCount = capsuleProfiles.size,
            noteCount = capsuleNotes.size,
            byteSize = encrypted.size,
        )
    }

    suspend fun restoreFromUri(uri: Uri, passphrase: String): CapsuleRestoreSummary = withContext(Dispatchers.IO) {
        val capsuleBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw CapsuleCryptoException("Couldn't read the selected backup file.")

        val zipBytes = BackupCrypto.decrypt(capsuleBytes, passphrase)
        val stageDir = File(appContext.cacheDir, "capsule_restore_${UUID.randomUUID()}").apply { mkdirs() }

        try {
            unpackZipToStage(zipBytes, stageDir)
            val manifestFile = File(stageDir, MANIFEST_ENTRY)
            if (!manifestFile.isFile) {
                throw CapsuleCryptoException("Backup archive is missing its manifest.")
            }
            val manifest = runCatching {
                CapsuleContentMapper.json.decodeFromString<CapsuleManifest>(manifestFile.readText(Charsets.UTF_8))
            }.getOrElse {
                throw CapsuleCryptoException("Backup manifest is damaged or unreadable.", it)
            }
            if (manifest.version > CapsuleManifest.CURRENT_VERSION) {
                throw CapsuleCryptoException("This backup was made by a newer version of OrbitPad.")
            }

            // Prepare restored profiles & avatar paths
            val stagedAvatars = File(stageDir, AVATARS_DIR)
            avatarsDir.mkdirs()
            val keptAvatars = HashSet<String>()
            val restoredProfiles = manifest.profiles.map { profile ->
                val avatarPath = profile.avatarFileName
                    ?.let { CapsuleContentMapper.sanitizeFileName(it) }
                    ?.let { name -> File(stagedAvatars, name).takeIf { it.isFile } }
                    ?.let { src ->
                        val target = File(avatarsDir, "${UUID.randomUUID()}.img")
                        target.writeAtomically(src.readBytes())
                        keptAvatars += target.name
                        target.absolutePath
                    }
                ProfileEntity(
                    id = profile.id,
                    name = profile.name,
                    avatarPath = avatarPath,
                    createdAt = profile.createdAt,
                )
            }

            // Prepare restored home background
            homeWallpapersDir.mkdirs()
            val keptHomeWallpapers = HashSet<String>()
            val restoredHomeWallpaper = unpackHomeWallpaper(manifest.settings.homeWallpaper, stageDir, keptHomeWallpapers)

            // Prepare restored note files & entities
            val validProfileIds = restoredProfiles.map { it.id }.toHashSet()
            val fallbackProfileId = restoredProfiles.firstOrNull()?.id
            val restoredNoteIds = HashSet<Long>()
            val restoredNotes = manifest.notes.mapNotNull { note ->
                val ownerId = if (note.profileId in validProfileIds) note.profileId else fallbackProfileId ?: return@mapNotNull null
                restoredNoteIds += note.id

                val targetNoteDir = NoteMediaDirs.dirFor(filesDir, note.id).apply {
                    deleteRecursively()
                    mkdirs()
                }

                val stagedPlainDir = File(stageDir, "$NOTES_MEDIA_DIR/${note.id}")
                if (stagedPlainDir.isDirectory) {
                    stagedPlainDir.listFiles()?.filter { it.isFile }?.forEach { src ->
                        CapsuleContentMapper.sanitizeFileName(src.name)?.let { safeName ->
                            File(targetNoteDir, safeName).writeAtomically(src.readBytes())
                        }
                    }
                }

                val stagedInkDir = File(stageDir, "$NOTES_INK_DIR/${note.id}")
                if (stagedInkDir.isDirectory) {
                    stagedInkDir.listFiles()?.filter { it.isFile }?.forEach { src ->
                        CapsuleContentMapper.sanitizeFileName(src.name)?.let { safeName ->
                            if (safeName in KEYSTORE_INK_FILES) {
                                noteFiles.write(note.id, safeName, src.readBytes())
                            }
                        }
                    }
                }

                val restoredWallpaper = when {
                    HomeWallpaperPreset.fromStorage(note.wallpaperFileName) != null -> note.wallpaperFileName
                    else -> note.wallpaperFileName
                        ?.let { CapsuleContentMapper.sanitizeFileName(it) }
                        ?.let { File(targetNoteDir, it).takeIf { f -> f.isFile }?.absolutePath }
                }

                val restoredContent = CapsuleContentMapper.unpackContent(note.template, note.content, note.id, filesDir)

                NoteEntity(
                    id = note.id,
                    profileId = ownerId,
                    template = note.template,
                    title = note.title,
                    body = note.body,
                    content = restoredContent,
                    colorKey = note.colorKey,
                    isFavorite = note.isFavorite,
                    isLocked = note.isLocked,
                    wallpaperPath = restoredWallpaper,
                    titleStyle = note.titleStyle,
                    tags = NoteTags.encode(note.tags),
                    isDeleted = false,
                    createdAt = note.createdAt,
                    updatedAt = note.updatedAt,
                )
            }

            // Replace Room rows inside a single transaction
            database.withTransaction {
                database.noteDao().deleteAll()
                database.profileDao().deleteAll()
                database.profileDao().insertAll(restoredProfiles)
                database.noteDao().insertAll(restoredNotes)
            }

            // Remove old unreferenced files from previous data
            avatarsDir.listFiles()?.filter { it.isFile && it.name !in keptAvatars }?.forEach { it.delete() }
            homeWallpapersDir.listFiles()?.filter { it.isFile && it.name !in keptHomeWallpapers }?.forEach { it.delete() }
            notesRootDir.listFiles()?.filter { dir ->
                dir.isDirectory && dir.name.toLongOrNull()?.let { it !in restoredNoteIds } != false
            }?.forEach { it.deleteRecursively() }

            // Restore settings & lock any sealed notes on arrival
            settings.setDarkTheme(manifest.settings.darkTheme)
            settings.setHomeWallpaperPath(restoredHomeWallpaper)
            settings.setDefaultTitleStyle(TitleStyleCodec.decode(manifest.settings.defaultTitleStyle))
            manifest.settings.checklistTemplates?.let {
                settings.setChecklistTemplates(ChecklistTemplateCodec.decodeList(it))
            }
            val targetActiveProfile = manifest.settings.activeProfileId?.takeIf { it in validProfileIds } ?: fallbackProfileId
            if (targetActiveProfile != null) {
                settings.setActiveProfile(targetActiveProfile)
            }
            locks.relockAll()

            CapsuleRestoreSummary(
                profileCount = restoredProfiles.size,
                noteCount = restoredNotes.size,
            )
        } finally {
            stageDir.deleteRecursively()
        }
    }

    private fun packHomeWallpaper(storedPath: String?, writeFile: (name: String, bytes: ByteArray) -> Unit): String? {
        if (storedPath == null) return null
        if (HomeWallpaperPreset.fromStorage(storedPath) != null) return storedPath
        val file = File(storedPath)
        if (!file.isFile) return null
        val safeName = CapsuleContentMapper.sanitizeFileName(file.name) ?: return null
        writeFile(safeName, file.readBytes())
        return CapsuleContentMapper.HOME_FILE_PREFIX + safeName
    }

    private fun unpackHomeWallpaper(
        packed: String?,
        stageDir: File,
        keptFiles: MutableSet<String>,
    ): String? {
        if (packed == null) return null
        if (HomeWallpaperPreset.fromStorage(packed) != null) return packed
        if (!packed.startsWith(CapsuleContentMapper.HOME_FILE_PREFIX)) return null
        val safeName = CapsuleContentMapper.sanitizeFileName(packed.removePrefix(CapsuleContentMapper.HOME_FILE_PREFIX))
            ?: return null
        val staged = File(File(stageDir, HOME_WALLPAPER_DIR), safeName)
        if (!staged.isFile) return null
        val target = File(homeWallpapersDir, "${UUID.randomUUID()}.img")
        target.writeAtomically(staged.readBytes())
        keptFiles += target.name
        return target.absolutePath
    }

    suspend fun exportSingleNote(noteId: Long, destFile: File): Boolean = withContext(Dispatchers.IO) {
        val note = database.noteDao().getById(noteId) ?: return@withContext false

        val zipBuffer = ByteArrayOutputStream()
        val capsuleNotes = mutableListOf<CapsuleNote>()

        ZipOutputStream(zipBuffer).use { zip ->
            val addedEntries = HashSet<String>()

            fun writeEntry(entryPath: String, bytes: ByteArray) {
                if (!addedEntries.add(entryPath)) return
                zip.putNextEntry(ZipEntry(entryPath))
                zip.write(bytes)
                zip.closeEntry()
            }

            val noteDir = NoteMediaDirs.dirFor(filesDir, note.id)
            val noteFilesList = noteDir.listFiles()?.filter { it.isFile }.orEmpty()

            for (file in noteFilesList) {
                val safeName = CapsuleContentMapper.sanitizeFileName(file.name) ?: continue
                if (safeName in KEYSTORE_INK_FILES) {
                    val plainInk = noteFiles.read(note.id, safeName) ?: continue
                    writeEntry("$NOTES_INK_DIR/${note.id}/$safeName", plainInk)
                } else {
                    writeEntry("$NOTES_MEDIA_DIR/${note.id}/$safeName", file.readBytes())
                }
            }

            val wallpaperName = when {
                HomeWallpaperPreset.fromStorage(note.wallpaperPath) != null -> note.wallpaperPath
                else -> note.wallpaperPath?.let(::File)
                    ?.takeIf { it.isFile && it.parentFile?.canonicalFile == noteDir.canonicalFile }
                    ?.let { CapsuleContentMapper.sanitizeFileName(it.name) }
            }

            val packedContent = CapsuleContentMapper.packContent(note.template, note.content, note.id, filesDir)

            capsuleNotes += CapsuleNote(
                id = note.id,
                profileId = note.profileId,
                template = note.template,
                title = note.title,
                body = note.body,
                content = packedContent,
                colorKey = note.colorKey,
                isFavorite = note.isFavorite,
                isLocked = note.isLocked,
                wallpaperFileName = wallpaperName,
                titleStyle = note.titleStyle,
                tags = NoteTags.decode(note.tags),
                createdAt = note.createdAt,
                updatedAt = note.updatedAt,
            )

            val manifest = CapsuleManifest(
                version = CapsuleManifest.CURRENT_VERSION,
                exportedAt = System.currentTimeMillis(),
                profiles = emptyList(),
                notes = capsuleNotes,
                settings = CapsuleSettings(
                    darkTheme = false,
                    activeProfileId = null,
                    homeWallpaper = null,
                    defaultTitleStyle = null,
                    checklistTemplates = null,
                ),
            )
            writeEntry(MANIFEST_ENTRY, CapsuleContentMapper.json.encodeToString(manifest).toByteArray(Charsets.UTF_8))
        }

        // Write directly, unencrypted so it can be shared as .orbitnote
        destFile.writeBytes(zipBuffer.toByteArray())
        true
    }

    suspend fun importSingleNote(uri: Uri): Long? = withContext(Dispatchers.IO) {
        val zipBytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
        val stageDir = File(appContext.cacheDir, "note_import_${UUID.randomUUID()}").apply { mkdirs() }

        try {
            unpackZipToStage(zipBytes, stageDir)
            val manifestFile = File(stageDir, MANIFEST_ENTRY)
            if (!manifestFile.isFile) return@withContext null
            val manifest = runCatching {
                CapsuleContentMapper.json.decodeFromString<CapsuleManifest>(manifestFile.readText(Charsets.UTF_8))
            }.getOrNull() ?: return@withContext null

            if (manifest.version > CapsuleManifest.CURRENT_VERSION) return@withContext null
            val importedNote = manifest.notes.firstOrNull() ?: return@withContext null

            val activeProfileId = settings.activeProfileId.first() ?: return@withContext null
            
            // Insert initial record to get new ID
            val now = System.currentTimeMillis()
            val newNoteId = database.noteDao().insert(
                NoteEntity(
                    profileId = activeProfileId,
                    template = importedNote.template,
                    title = importedNote.title,
                    body = importedNote.body,
                    content = "",
                    colorKey = importedNote.colorKey,
                    isFavorite = false,
                    isLocked = false,
                    wallpaperPath = null,
                    titleStyle = importedNote.titleStyle,
                    tags = NoteTags.encode(importedNote.tags),
                    isDeleted = false,
                    createdAt = now,
                    updatedAt = now,
                )
            )

            val targetNoteDir = NoteMediaDirs.dirFor(filesDir, newNoteId).apply {
                deleteRecursively()
                mkdirs()
            }

            val stagedPlainDir = File(stageDir, "$NOTES_MEDIA_DIR/${importedNote.id}")
            if (stagedPlainDir.isDirectory) {
                stagedPlainDir.listFiles()?.filter { it.isFile }?.forEach { src ->
                    CapsuleContentMapper.sanitizeFileName(src.name)?.let { safeName ->
                        File(targetNoteDir, safeName).writeAtomically(src.readBytes())
                    }
                }
            }

            val stagedInkDir = File(stageDir, "$NOTES_INK_DIR/${importedNote.id}")
            if (stagedInkDir.isDirectory) {
                stagedInkDir.listFiles()?.filter { it.isFile }?.forEach { src ->
                    CapsuleContentMapper.sanitizeFileName(src.name)?.let { safeName ->
                        if (safeName in KEYSTORE_INK_FILES) {
                            noteFiles.write(newNoteId, safeName, src.readBytes())
                        }
                    }
                }
            }

            val restoredContent = CapsuleContentMapper.unpackContent(importedNote.template, importedNote.content, newNoteId, filesDir)

            database.noteDao().updateContent(
                id = newNoteId,
                title = importedNote.title,
                titleStyle = importedNote.titleStyle,
                body = importedNote.body,
                content = restoredContent,
                updatedAt = now,
            )

            newNoteId
        } catch (e: Exception) {
            null
        } finally {
            stageDir.deleteRecursively()
        }
    }

    private fun unpackZipToStage(zipBytes: ByteArray, stageDir: File) {
        val stageRoot = stageDir.canonicalPath + File.separator
        ZipInputStream(zipBytes.inputStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val outFile = File(stageDir, entry.name)
                    if (!outFile.canonicalPath.startsWith(stageRoot)) {
                        throw CapsuleCryptoException("Backup archive contains an unsafe entry path.")
                    }
                    outFile.parentFile?.mkdirs()
                    outFile.outputStream().use { out -> zip.copyTo(out) }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
    }

    private companion object {
        const val MANIFEST_ENTRY = "manifest.json"
        const val AVATARS_DIR = "avatars"
        const val HOME_WALLPAPER_DIR = "home_wallpaper"
        const val NOTES_MEDIA_DIR = "notes"
        const val NOTES_INK_DIR = "notes_ink"

        val KEYSTORE_INK_FILES = setOf(
            DrawingDoc.STROKES_FILE,
            DrawingDoc.THUMB_DARK,
            DrawingDoc.THUMB_LIGHT,
            AnnotationDoc.LAYERS_FILE,
        )
    }
}
