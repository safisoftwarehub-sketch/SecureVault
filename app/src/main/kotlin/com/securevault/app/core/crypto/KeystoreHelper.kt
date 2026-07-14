package com.securevault.app.core.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Wraps the Android Keystore so the vault's master AES-256 key material never
 * exists in plaintext outside of secure hardware (StrongBox / TEE when available).
 *
 * The key itself is non-exportable: callers can only ask the Keystore to
 * encrypt/decrypt on their behalf via [CryptoManager], they can never read the
 * raw key bytes. This is what makes the vault meaningfully different from
 * "store an AES key in SharedPreferences".
 */
@Singleton
class KeystoreHelper @Inject constructor() {

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val MASTER_KEY_ALIAS = "securevault_master_key_v1"
        private const val DECOY_KEY_ALIAS = "securevault_decoy_key_v1"
    }

    private val keyStore: KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    /** Returns the real-vault master key, generating it on first run. */
    fun getOrCreateMasterKey(): SecretKey = getOrCreateKey(MASTER_KEY_ALIAS)

    /** A separate key for the decoy vault so real and decoy content are never cross-decryptable. */
    fun getOrCreateDecoyKey(): SecretKey = getOrCreateKey(DECOY_KEY_ALIAS)

    private fun getOrCreateKey(alias: String): SecretKey {
        keyStore.getKey(alias, null)?.let { return it as SecretKey }

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            // Falls back gracefully to TEE if StrongBox hardware isn't present on the device.
            .apply {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    setIsStrongBoxBacked(true)
                }
            }
            .build()

        return try {
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        } catch (e: Exception) {
            // StrongBox not available on this device — regenerate without it (still TEE-backed).
            val fallbackSpec = KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
            keyGenerator.init(fallbackSpec)
            keyGenerator.generateKey()
        }
    }

    /** Wipes both keys — used for "factory reset" / full vault destruction. */
    fun deleteAllKeys() {
        if (keyStore.containsAlias(MASTER_KEY_ALIAS)) keyStore.deleteEntry(MASTER_KEY_ALIAS)
        if (keyStore.containsAlias(DECOY_KEY_ALIAS)) keyStore.deleteEntry(DECOY_KEY_ALIAS)
    }
}
