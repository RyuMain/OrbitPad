package com.example.orbitpad.di

import android.content.Context
import android.text.format.DateFormat
import com.example.orbitpad.core.security.DatabaseKeyManager
import com.example.orbitpad.core.security.KeystoreCipher
import com.example.orbitpad.core.security.LockManager
import com.example.orbitpad.core.security.VaultPinStore
import com.example.orbitpad.data.local.OrbitDatabase
import com.example.orbitpad.data.repository.DataStoreSettingsRepository
import com.example.orbitpad.data.repository.RoomNoteRepository
import com.example.orbitpad.data.repository.RoomProfileRepository
import com.example.orbitpad.data.storage.AvatarStorage
import com.example.orbitpad.data.storage.EncryptedNoteFiles
import com.example.orbitpad.data.storage.HomeWallpaperStorage
import com.example.orbitpad.data.storage.NoteMediaStorage
import com.example.orbitpad.data.storage.OrbitCapsuleManager
import com.example.orbitpad.domain.repository.NoteRepository
import com.example.orbitpad.domain.repository.ProfileRepository
import com.example.orbitpad.domain.repository.SettingsRepository
import com.example.orbitpad.domain.usecase.CreateNoteUseCase
import com.example.orbitpad.domain.usecase.CreateProfileUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Manual dependency graph (one instance per process, owned by [com.example.orbitpad.OrbitPadApp]).
 * Kept deliberately small; swapping to Hilt later only touches this file and the ViewModel factory.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val database: OrbitDatabase by lazy {
        val passphrase = DatabaseKeyManager(appContext, KeystoreCipher(DB_KEY_ALIAS)).getOrCreatePassphrase()
        OrbitDatabase.create(appContext, passphrase)
    }

    val settings: SettingsRepository = DataStoreSettingsRepository(appContext)
    val notes: NoteRepository by lazy { RoomNoteRepository(database.noteDao(), appContext.filesDir) }
    val profiles: ProfileRepository by lazy { RoomProfileRepository(database.profileDao()) }
    val avatars = AvatarStorage(appContext)
    val homeWallpapers = HomeWallpaperStorage(appContext)
    val noteMedia = NoteMediaStorage(appContext)
    val noteFiles by lazy { EncryptedNoteFiles(appContext, KeystoreCipher(MEDIA_KEY_ALIAS)) }

    /** The phone's current 12/24-hour preference (read live, so a settings change applies on next use). */
    val is24HourClock: Boolean get() = DateFormat.is24HourFormat(appContext)

    /** Created eagerly: it registers the "relock on background" observer on the main thread. */
    val locks = LockManager(VaultPinStore(appContext, KeystoreCipher(PIN_KEY_ALIAS)), settings)

    val capsule by lazy { OrbitCapsuleManager(appContext, database, noteFiles, settings, locks) }

    val createNote by lazy { CreateNoteUseCase(notes) }
    val createProfile by lazy { CreateProfileUseCase(profiles) }

    private companion object {
        const val DB_KEY_ALIAS = "orbitpad_db_wrap_key"
        const val MEDIA_KEY_ALIAS = "orbitpad_note_media_key"
        const val PIN_KEY_ALIAS = "orbitpad_vault_pin_key"
    }
}
