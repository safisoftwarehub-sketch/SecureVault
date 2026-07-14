package com.securevault.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.securevault.app.core.crypto.CryptoManager
import com.securevault.app.core.crypto.KeystoreHelper
import com.securevault.app.core.crypto.PasswordHasher
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * Runs on a real device/emulator so it exercises the actual AndroidKeyStore
 * (StrongBox/TEE) path rather than a mocked key, unlike the JVM unit tests.
 */
@RunWith(AndroidJUnit4::class)
class KeystoreIntegrationTest {

    @Test
    fun encryptDecryptRoundTrip_usesRealAndroidKeystore() {
        val keystoreHelper = KeystoreHelper()
        val cryptoManager = CryptoManager(keystoreHelper)

        val plaintext = "integration test payload".toByteArray()
        val encrypted = ByteArrayOutputStream()
        cryptoManager.encryptStream(ByteArrayInputStream(plaintext), encrypted)

        val decrypted = ByteArrayOutputStream()
        cryptoManager.decryptStream(ByteArrayInputStream(encrypted.toByteArray()), decrypted)

        assertThat(decrypted.toByteArray()).isEqualTo(plaintext)
    }

    @Test
    fun realAndDecoyKeys_areIndependent() {
        val keystoreHelper = KeystoreHelper()
        val cryptoManager = CryptoManager(keystoreHelper)

        val plaintext = "real vault secret".toByteArray()
        val encryptedWithRealKey = ByteArrayOutputStream()
        cryptoManager.encryptStream(ByteArrayInputStream(plaintext), encryptedWithRealKey, useDecoyKey = false)

        // Attempting to decrypt real-key ciphertext with the decoy key must fail loudly,
        // not silently produce garbage — this is what keeps the two vaults cryptographically separate.
        var threw = false
        try {
            cryptoManager.decryptStream(
                ByteArrayInputStream(encryptedWithRealKey.toByteArray()),
                ByteArrayOutputStream(),
                useDecoyKey = true
            )
        } catch (e: SecurityException) {
            threw = true
        }
        assertThat(threw).isTrue()
    }

    @Test
    fun pbkdf2HashAndVerify_roundTripsOnDevice() {
        val hasher = PasswordHasher()
        val result = hasher.hash("482913".toCharArray())
        assertThat(hasher.verify("482913".toCharArray(), result.hash, result.salt)).isTrue()
    }
}
