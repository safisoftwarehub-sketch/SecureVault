package com.securevault.app.data.local.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.authDataStore by preferencesDataStore(name = "securevault_auth")

/**
 * Only PBKDF2 hash + salt are persisted here — never the PIN/password itself.
 * See [com.securevault.app.core.crypto.PasswordHasher].
 */
@Singleton
class AuthDataStore @Inject constructor(
    private val context: Context
) {
    private object Keys {
        val REAL_HASH = stringPreferencesKey("real_pin_hash")
        val REAL_SALT = stringPreferencesKey("real_pin_salt")
        val DECOY_HASH = stringPreferencesKey("decoy_pin_hash")
        val DECOY_SALT = stringPreferencesKey("decoy_pin_salt")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val INTRUDER_SELFIE_ENABLED = booleanPreferencesKey("intruder_selfie_enabled")
        val FAILED_ATTEMPTS = intPreferencesKey("failed_attempts")
        val LOCKOUT_UNTIL = longPreferencesKey("lockout_until_epoch_ms")
        val IS_SETUP_COMPLETE = booleanPreferencesKey("setup_complete")
    }

    val isSetupComplete: Flow<Boolean> = context.authDataStore.data.map { it[Keys.IS_SETUP_COMPLETE] ?: false }
    val biometricEnabled: Flow<Boolean> = context.authDataStore.data.map { it[Keys.BIOMETRIC_ENABLED] ?: false }
    val intruderSelfieEnabled: Flow<Boolean> = context.authDataStore.data.map { it[Keys.INTRUDER_SELFIE_ENABLED] ?: false }
    val hasDecoyVault: Flow<Boolean> = context.authDataStore.data.map { it[Keys.DECOY_HASH] != null }

    suspend fun saveRealPin(hash: String, salt: String) {
        context.authDataStore.edit {
            it[Keys.REAL_HASH] = hash
            it[Keys.REAL_SALT] = salt
            it[Keys.IS_SETUP_COMPLETE] = true
        }
    }

    suspend fun saveDecoyPin(hash: String, salt: String) {
        context.authDataStore.edit {
            it[Keys.DECOY_HASH] = hash
            it[Keys.DECOY_SALT] = salt
        }
    }

    suspend fun clearDecoyPin() {
        context.authDataStore.edit {
            it.remove(Keys.DECOY_HASH)
            it.remove(Keys.DECOY_SALT)
        }
    }

    suspend fun getRealCredential(): Pair<String, String>? {
        val prefs = context.authDataStore.data.first()
        val hash = prefs[Keys.REAL_HASH] ?: return null
        val salt = prefs[Keys.REAL_SALT] ?: return null
        return hash to salt
    }

    suspend fun getDecoyCredential(): Pair<String, String>? {
        val prefs = context.authDataStore.data.first()
        val hash = prefs[Keys.DECOY_HASH] ?: return null
        val salt = prefs[Keys.DECOY_SALT] ?: return null
        return hash to salt
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.authDataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setIntruderSelfieEnabled(enabled: Boolean) {
        context.authDataStore.edit { it[Keys.INTRUDER_SELFIE_ENABLED] = enabled }
    }

    suspend fun getFailedAttempts(): Int = context.authDataStore.data.first()[Keys.FAILED_ATTEMPTS] ?: 0

    suspend fun incrementFailedAttempts(): Int {
        var newCount = 0
        context.authDataStore.edit {
            newCount = (it[Keys.FAILED_ATTEMPTS] ?: 0) + 1
            it[Keys.FAILED_ATTEMPTS] = newCount
        }
        return newCount
    }

    suspend fun resetFailedAttempts() {
        context.authDataStore.edit {
            it[Keys.FAILED_ATTEMPTS] = 0
            it.remove(Keys.LOCKOUT_UNTIL)
        }
    }

    suspend fun setLockoutUntil(epochMs: Long) {
        context.authDataStore.edit { it[Keys.LOCKOUT_UNTIL] = epochMs }
    }

    suspend fun getLockoutUntil(): Long = context.authDataStore.data.first()[Keys.LOCKOUT_UNTIL] ?: 0L

    /** Full factory reset — called from Settings > "Erase vault". */
    suspend fun clearAll() {
        context.authDataStore.edit { it.clear() }
    }
}
