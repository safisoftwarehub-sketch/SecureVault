package com.securevault.app.core.crypto

import android.util.Base64
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hashes the vault PIN/password with PBKDF2-HMAC-SHA256 before it ever touches
 * disk (DataStore). We never store the PIN itself — only salt + hash — so a
 * device backup or root-level file read can't recover the PIN directly.
 */
@Singleton
class PasswordHasher @Inject constructor() {

    companion object {
        private const val ITERATIONS = 120_000 // OWASP-recommended floor for PBKDF2-HMAC-SHA256 (2023+)
        private const val KEY_LENGTH_BITS = 256
        private const val SALT_LENGTH_BYTES = 16
        private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    }

    data class HashResult(val hash: String, val salt: String)

    fun hash(secret: CharArray, salt: ByteArray = generateSalt()): HashResult {
        val spec = PBEKeySpec(secret, salt, ITERATIONS, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance(ALGORITHM)
        val hashBytes = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return HashResult(
            hash = Base64.encodeToString(hashBytes, Base64.NO_WRAP),
            salt = Base64.encodeToString(salt, Base64.NO_WRAP)
        )
    }

    fun verify(secret: CharArray, storedHash: String, storedSalt: String): Boolean {
        val salt = Base64.decode(storedSalt, Base64.NO_WRAP)
        val candidate = hash(secret, salt).hash
        return constantTimeEquals(candidate, storedHash)
    }

    private fun generateSalt(): ByteArray =
        ByteArray(SALT_LENGTH_BYTES).also { SecureRandom().nextBytes(it) }

    /** Prevents timing side-channel attacks when comparing hashes. */
    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var result = 0
        for (i in a.indices) result = result or (a[i].code xor b[i].code)
        return result == 0
    }
}
