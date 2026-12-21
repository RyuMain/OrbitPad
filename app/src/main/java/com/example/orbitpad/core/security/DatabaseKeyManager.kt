package com.example.orbitpad.core.security

import android.content.Context
import java.io.File
import java.security.SecureRandom

/**
 * Provides the SQLCipher passphrase. A random 256-bit passphrase is generated once, wrapped
 * with a Keystore key ([KeystoreCipher]) and stored in `noBackupFilesDir`. The plaintext
 * passphrase only ever exists in memory.
 */
class DatabaseKeyManager(
    context: Context,
    private val cipher: KeystoreCipher,
) {
    private val keyFile = File(context.noBackupFilesDir, KEY_FILE)

    @Synchronized
    fun getOrCreatePassphrase(): ByteArray {
        if (keyFile.exists()) {
            // If the Keystore key was wiped (e.g. device reset of credentials) this throws:
            // the database is unrecoverable by design, since nothing is stored off-device.
            return cipher.decrypt(keyFile.readBytes())
        }
        val passphrase = ByteArray(PASSPHRASE_BYTES).also { SecureRandom().nextBytes(it) }
        keyFile.writeAtomically(cipher.encrypt(passphrase))
        return passphrase
    }

    private companion object {
        const val KEY_FILE = "orbitpad_db.key"
        const val PASSPHRASE_BYTES = 32
    }
}

/** Writes via a temp file + rename so a crash can never leave a half-written file. */
internal fun File.writeAtomically(bytes: ByteArray) {
    val tmp = File(parentFile, "$name.tmp")
    tmp.writeBytes(bytes)
    check(tmp.renameTo(this)) { "Could not write $name" }
}
