package com.example.orbitpad.core.security

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.orbitpad.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.min

/**
 * The vault PIN, stored as a salted PBKDF2 hash *inside a Keystore-encrypted file*, so even a
 * copied file can't be brute-forced off the device.
 */
class VaultPinStore(context: Context, private val cipher: KeystoreCipher) {
    private val file = File(context.noBackupFilesDir, "vault.pin")
    private val _hasPin = MutableStateFlow(file.exists())
    val hasPin: StateFlow<Boolean> = _hasPin.asStateFlow()

    suspend fun setPin(pin: String) = withContext(Dispatchers.IO) {
        file.writeAtomically(cipher.encrypt(PinHasher.hash(pin).toByteArray()))
        _hasPin.value = true
    }

    suspend fun verify(pin: String): Boolean = withContext(Dispatchers.Default) {
        runCatching { PinHasher.verify(pin, cipher.decrypt(file.readBytes()).decodeToString()) }.getOrDefault(false)
    }
}

sealed interface PinResult {
    data object Success : PinResult
    data class Wrong(val attemptsBeforeLockout: Int) : PinResult
    data class LockedOut(val untilMillis: Long) : PinResult
}

/**
 * Tracks which locked notes are open this session. Everything relocks when the app goes to
 * the background, and each note relocks when its editor closes. Wrong PINs trigger an
 * escalating lockout that survives app restarts.
 */
class LockManager(
    private val pins: VaultPinStore,
    private val settings: SettingsRepository,
) {
    val hasPin: StateFlow<Boolean> = pins.hasPin
    val biometricEnabled: Flow<Boolean> = settings.biometricEnabled

    private val _unlocked = MutableStateFlow<Set<Long>>(emptySet())
    val unlocked: StateFlow<Set<Long>> = _unlocked.asStateFlow()

    @Volatile
    private var graceUntil = 0L

    init {
        // Must run on the main thread (AppContainer is created in Application.onCreate).
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_STOP -> if (System.currentTimeMillis() > graceUntil) relockAll()
                    Lifecycle.Event.ON_START -> graceUntil = 0L
                    else -> Unit
                }
            },
        )
    }

    /**
     * Call right before OrbitPad itself opens another app's screen (photo picker, share sheet,
     * calendar) so an open locked note isn't relocked by that trip. Expires on return or after
     * two minutes.
     */
    fun allowExternalActivity() {
        graceUntil = System.currentTimeMillis() + EXTERNAL_GRACE_MS
    }

    fun isUnlocked(noteId: Long) = noteId in _unlocked.value

    fun markUnlocked(noteId: Long) = _unlocked.update { it + noteId }

    fun relock(noteId: Long) = _unlocked.update { it - noteId }

    fun relockAll() {
        _unlocked.value = emptySet()
    }

    suspend fun setPin(pin: String) {
        pins.setPin(pin)
        settings.setPinThrottle(0, 0)
    }

    suspend fun setBiometricEnabled(enabled: Boolean) = settings.setBiometricEnabled(enabled)

    suspend fun lockedOutUntil(): Long = settings.pinThrottle().second.takeIf { it > System.currentTimeMillis() } ?: 0L

    suspend fun checkPin(pin: String): PinResult {
        val now = System.currentTimeMillis()
        val (failures, lockedUntil) = settings.pinThrottle()
        if (lockedUntil > now) return PinResult.LockedOut(lockedUntil)

        if (pins.verify(pin)) {
            settings.setPinThrottle(0, 0)
            return PinResult.Success
        }
        val newFailures = failures + 1
        return if (newFailures >= FREE_ATTEMPTS) {
            // 30s, 1m, 2m, 4m... capped at 15 minutes.
            val step = newFailures - FREE_ATTEMPTS
            val until = now + min(BASE_LOCKOUT_MS shl min(step, 10), MAX_LOCKOUT_MS)
            settings.setPinThrottle(newFailures, until)
            PinResult.LockedOut(until)
        } else {
            settings.setPinThrottle(newFailures, 0)
            PinResult.Wrong(FREE_ATTEMPTS - newFailures)
        }
    }

    private companion object {
        const val FREE_ATTEMPTS = 5
        const val BASE_LOCKOUT_MS = 30_000L
        const val MAX_LOCKOUT_MS = 15 * 60_000L
        const val EXTERNAL_GRACE_MS = 2 * 60_000L
    }
}
