package com.securevault.app.core.crypto

import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Streaming AES-256-GCM encryption for arbitrary-size media files.
 *
 * File format written to disk:
 *   [1 byte version][12 bytes IV][ciphertext ... ][16 byte GCM auth tag is embedded in ciphertext]
 *
 * GCM gives us both confidentiality AND integrity/authenticity in one primitive:
 * any bit-flip (corruption or tampering) makes decryption throw, which is how
 * [verifyIntegrity] and the decrypt path detect corrupted/tampered vault files.
 * We additionally store a SHA-256 digest of the plaintext in Room so we can
 * verify integrity without a full decrypt pass (see VaultRepositoryImpl).
 */
@Singleton
class CryptoManager @Inject constructor(
    private val keystoreHelper: KeystoreHelper
) {
    companion object {
        private const val FORMAT_VERSION: Byte = 1
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val STREAM_BUFFER_SIZE = 64 * 1024 // 64KB — good balance for low-end devices
    }

    private val secureRandom = SecureRandom()

    /**
     * Encrypts [input] into [output] using the vault's Keystore-backed key.
     * Returns the SHA-256 hash of the *plaintext* for later integrity checks.
     */
    fun encryptStream(input: InputStream, output: OutputStream, useDecoyKey: Boolean = false): String {
        val key: SecretKey = if (useDecoyKey) keystoreHelper.getOrCreateDecoyKey() else keystoreHelper.getOrCreateMasterKey()
        val iv = ByteArray(GCM_IV_LENGTH).also { secureRandom.nextBytes(it) }

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))

        output.write(byteArrayOf(FORMAT_VERSION))
        output.write(iv)

        val digest = MessageDigest.getInstance("SHA-256")
        CipherOutputStream(output, cipher).use { cipherOut ->
            val buffer = ByteArray(STREAM_BUFFER_SIZE)
            var read: Int
            input.use { inp ->
                while (inp.read(buffer).also { read = it } != -1) {
                    digest.update(buffer, 0, read)
                    cipherOut.write(buffer, 0, read)
                }
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Decrypts a file produced by [encryptStream]. Throws [SecurityException]
     * if the auth tag doesn't verify (corruption or tampering) so callers can
     * surface `error_integrity_failed` instead of writing out garbage bytes.
     */
    fun decryptStream(input: InputStream, output: OutputStream, useDecoyKey: Boolean = false) {
        val key: SecretKey = if (useDecoyKey) keystoreHelper.getOrCreateDecoyKey() else keystoreHelper.getOrCreateMasterKey()

        input.use { inp ->
            val version = inp.read()
            if (version != FORMAT_VERSION.toInt()) {
                throw SecurityException("Unsupported or corrupted vault file (bad version header)")
            }
            val iv = ByteArray(GCM_IV_LENGTH)
            var totalRead = 0
            while (totalRead < GCM_IV_LENGTH) {
                val n = inp.read(iv, totalRead, GCM_IV_LENGTH - totalRead)
                if (n == -1) throw EOFException("Truncated vault file")
                totalRead += n
            }

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))

            try {
                CipherInputStream(inp, cipher).use { cipherIn ->
                    val buffer = ByteArray(STREAM_BUFFER_SIZE)
                    var read: Int
                    while (cipherIn.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                    }
                }
            } catch (e: Exception) {
                // AEADBadTagException (or generic failure) means the ciphertext
                // was tampered with or corrupted on disk.
                throw SecurityException("Integrity verification failed for vault file", e)
            } finally {
                output.flush()
            }
        }
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
