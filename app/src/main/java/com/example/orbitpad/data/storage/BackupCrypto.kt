package com.example.orbitpad.data.storage

import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class CapsuleCryptoException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Passphrase-based encryption for portable Orbit Capsule (.orbit) backup files.
 * Uses PBKDF2WithHmacSHA256 + AES-256-GCM so backups can move cleanly between devices
 * without depending on hardware-bound Android Keystore keys.
 *
 * Binary layout: [magic:9 ("ORBITCAP1")][salt:16][iv:12][ciphertext + 128-bit GCM tag]
 */
object BackupCrypto {

    private val MAGIC = "ORBITCAP1".toByteArray(Charsets.US_ASCII)
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128
    private const val ITERATIONS = 120_000
    private const val HEADER_BYTES = 9 + SALT_BYTES + IV_BYTES
    private const val CIPHER_ALG = "AES/GCM/NoPadding"
    private const val KDF_ALG = "PBKDF2WithHmacSHA256"

    private val rng = SecureRandom()

    fun encrypt(plaintext: ByteArray, passphrase: String): ByteArray {
        require(passphrase.isNotEmpty()) { "Passphrase must not be empty" }
        val salt = ByteArray(SALT_BYTES).also(rng::nextBytes)
        val iv = ByteArray(IV_BYTES).also(rng::nextBytes)
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance(CIPHER_ALG).apply {
            init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        }
        val ciphertext = cipher.doFinal(plaintext)
        return ByteArray(MAGIC.size + salt.size + iv.size + ciphertext.size).apply {
            var offset = 0
            MAGIC.copyInto(this, offset); offset += MAGIC.size
            salt.copyInto(this, offset); offset += salt.size
            iv.copyInto(this, offset); offset += iv.size
            ciphertext.copyInto(this, offset)
        }
    }

    fun decrypt(capsuleBytes: ByteArray, passphrase: String): ByteArray {
        if (passphrase.isEmpty()) throw CapsuleCryptoException("Enter the backup passphrase.")
        if (capsuleBytes.size <= HEADER_BYTES || !capsuleBytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            throw CapsuleCryptoException("This file isn't a valid Orbit Capsule backup.")
        }
        val saltStart = MAGIC.size
        val ivStart = saltStart + SALT_BYTES
        val dataStart = ivStart + IV_BYTES
        val salt = capsuleBytes.copyOfRange(saltStart, ivStart)
        val iv = capsuleBytes.copyOfRange(ivStart, dataStart)
        val key = deriveKey(passphrase, salt)
        return try {
            Cipher.getInstance(CIPHER_ALG).apply {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            }.doFinal(capsuleBytes, dataStart, capsuleBytes.size - dataStart)
        } catch (e: AEADBadTagException) {
            throw CapsuleCryptoException("Wrong passphrase or corrupted backup file.", e)
        } catch (e: Exception) {
            throw CapsuleCryptoException("Couldn't decrypt this backup file.", e)
        }
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return try {
            val encoded = SecretKeyFactory.getInstance(KDF_ALG).generateSecret(spec).encoded
            SecretKeySpec(encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
