package com.securevault.app.core.crypto

import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.spec.SecretKeySpec

/**
 * Exercises CryptoManager's stream cipher logic against a plain (non-Keystore)
 * AES key so this test can run under Robolectric/JVM without a real device's
 * hardware-backed Keystore. On-device instrumentation tests cover the real
 * AndroidKeyStore-backed path (see androidTest/KeystoreIntegrationTest).
 */
class CryptoManagerTest {

    private lateinit var cryptoManager: CryptoManager
    private lateinit var keystoreHelper: KeystoreHelper

    @Before
    fun setUp() {
        keystoreHelper = mockk()
        val rawKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        every { keystoreHelper.getOrCreateMasterKey() } returns rawKey
        every { keystoreHelper.getOrCreateDecoyKey() } returns
            SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")
        cryptoManager = CryptoManager(keystoreHelper)
    }

    @Test
    fun `encrypt then decrypt returns original plaintext`() {
        val plaintext = "The quick brown fox jumps over the lazy dog".repeat(1000).toByteArray()
        val encryptedOut = ByteArrayOutputStream()

        cryptoManager.encryptStream(ByteArrayInputStream(plaintext), encryptedOut)

        val decryptedOut = ByteArrayOutputStream()
        cryptoManager.decryptStream(ByteArrayInputStream(encryptedOut.toByteArray()), decryptedOut)

        assertThat(decryptedOut.toByteArray()).isEqualTo(plaintext)
    }

    @Test
    fun `encryptStream returns correct sha256 of plaintext`() {
        val plaintext = "hello vault".toByteArray()
        val out = ByteArrayOutputStream()
        val hash = cryptoManager.encryptStream(ByteArrayInputStream(plaintext), out)

        assertThat(hash).isEqualTo(cryptoManager.sha256Hex(plaintext))
    }

    @Test(expected = SecurityException::class)
    fun `tampered ciphertext fails integrity check on decrypt`() {
        val plaintext = "sensitive data".toByteArray()
        val encryptedOut = ByteArrayOutputStream()
        cryptoManager.encryptStream(ByteArrayInputStream(plaintext), encryptedOut)

        val tampered = encryptedOut.toByteArray()
        // Flip a byte well inside the ciphertext (past version+IV header)
        tampered[tampered.size - 1] = (tampered[tampered.size - 1] + 1).toByte()

        cryptoManager.decryptStream(ByteArrayInputStream(tampered), ByteArrayOutputStream())
    }

    @Test(expected = SecurityException::class)
    fun `corrupted version header is rejected`() {
        val plaintext = "data".toByteArray()
        val encryptedOut = ByteArrayOutputStream()
        cryptoManager.encryptStream(ByteArrayInputStream(plaintext), encryptedOut)

        val corrupted = encryptedOut.toByteArray()
        corrupted[0] = 99 // invalid format version

        cryptoManager.decryptStream(ByteArrayInputStream(corrupted), ByteArrayOutputStream())
    }

    @Test
    fun `different encryptions of same plaintext produce different ciphertext (random IV)`() {
        val plaintext = "repeat me".toByteArray()
        val out1 = ByteArrayOutputStream()
        val out2 = ByteArrayOutputStream()

        cryptoManager.encryptStream(ByteArrayInputStream(plaintext), out1)
        cryptoManager.encryptStream(ByteArrayInputStream(plaintext), out2)

        assertThat(out1.toByteArray()).isNotEqualTo(out2.toByteArray())
    }
}
