package com.example.orbitpad.data.storage

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCryptoTest {

    @Test
    fun `encrypt and decrypt round-trips payload`() {
        val original = "OrbitPad Capsule payload — profiles, notes, and drawings".encodeToByteArray()
        val encrypted = BackupCrypto.encrypt(original, "my-secret-passphrase")

        assertFalse(encrypted.contentEquals(original))
        assertTrue(encrypted.copyOfRange(0, 9).decodeToString() == "ORBITCAP1")

        val decrypted = BackupCrypto.decrypt(encrypted, "my-secret-passphrase")
        assertArrayEquals(original, decrypted)
    }

    @Test
    fun `wrong passphrase throws CapsuleCryptoException`() {
        val encrypted = BackupCrypto.encrypt("hello".encodeToByteArray(), "correct-horse")

        assertThrows(CapsuleCryptoException::class.java) {
            BackupCrypto.decrypt(encrypted, "wrong-battery")
        }
    }

    @Test
    fun `corrupted header or truncated bytes throws CapsuleCryptoException`() {
        assertThrows(CapsuleCryptoException::class.java) {
            BackupCrypto.decrypt("NOTACAPSULE".encodeToByteArray(), "passphrase")
        }
    }
}
