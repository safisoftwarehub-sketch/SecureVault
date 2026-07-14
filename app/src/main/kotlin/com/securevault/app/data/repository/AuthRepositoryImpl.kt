package com.securevault.app.data.repository

import com.securevault.app.core.crypto.PasswordHasher
import com.securevault.app.data.local.datastore.AuthDataStore
import com.securevault.app.domain.model.AuthResult
import com.securevault.app.domain.model.VaultMode
import com.securevault.app.domain.repository.AuthRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val authDataStore: AuthDataStore,
    private val passwordHasher: PasswordHasher
) : AuthRepository {

    companion object {
        private const val MAX_ATTEMPTS_BEFORE_LOCKOUT = 5
        private const val BASE_LOCKOUT_SECONDS = 30
    }

    override val isSetupComplete: Flow<Boolean> = authDataStore.isSetupComplete
    override val biometricEnabled: Flow<Boolean> = authDataStore.biometricEnabled
    override val intruderSelfieEnabled: Flow<Boolean> = authDataStore.intruderSelfieEnabled
    override val hasDecoyVault: Flow<Boolean> = authDataStore.hasDecoyVault

    override suspend fun setupRealPin(pin: String) {
        val result = passwordHasher.hash(pin.toCharArray())
        authDataStore.saveRealPin(result.hash, result.salt)
    }

    override suspend fun setupDecoyPin(pin: String): Boolean {
        val real = authDataStore.getRealCredential()
        if (real != null && passwordHasher.verify(pin.toCharArray(), real.first, real.second)) {
            return false // decoy PIN must differ from the real one
        }
        val result = passwordHasher.hash(pin.toCharArray())
        authDataStore.saveDecoyPin(result.hash, result.salt)
        return true
    }

    override suspend fun clearDecoyVault() {
        authDataStore.clearDecoyPin()
    }

    override suspend fun verifyPin(pin: String): AuthResult {
        val now = System.currentTimeMillis()
        val lockoutUntil = authDataStore.getLockoutUntil()
        if (lockoutUntil > now) {
            return AuthResult(success = false, lockedOutForSeconds = ((lockoutUntil - now) / 1000).toInt())
        }

        val real = authDataStore.getRealCredential()
        if (real != null && passwordHasher.verify(pin.toCharArray(), real.first, real.second)) {
            authDataStore.resetFailedAttempts()
            return AuthResult(success = true, vaultMode = VaultMode.REAL)
        }

        val decoy = authDataStore.getDecoyCredential()
        if (decoy != null && passwordHasher.verify(pin.toCharArray(), decoy.first, decoy.second)) {
            authDataStore.resetFailedAttempts()
            return AuthResult(success = true, vaultMode = VaultMode.DECOY)
        }

        val attempts = authDataStore.incrementFailedAttempts()
        val remaining = (MAX_ATTEMPTS_BEFORE_LOCKOUT - attempts).coerceAtLeast(0)
        if (attempts >= MAX_ATTEMPTS_BEFORE_LOCKOUT) {
            // Exponential backoff: 30s, 60s, 120s, ... capped at 30 min
            val lockoutTier = (attempts - MAX_ATTEMPTS_BEFORE_LOCKOUT).coerceAtMost(6)
            val lockoutSeconds = (BASE_LOCKOUT_SECONDS shl lockoutTier).coerceAtMost(1800)
            authDataStore.setLockoutUntil(now + lockoutSeconds * 1000L)
            return AuthResult(success = false, remainingAttempts = 0, lockedOutForSeconds = lockoutSeconds)
        }

        return AuthResult(success = false, remainingAttempts = remaining)
    }

    override suspend fun setBiometricEnabled(enabled: Boolean) = authDataStore.setBiometricEnabled(enabled)

    override suspend fun setIntruderSelfieEnabled(enabled: Boolean) = authDataStore.setIntruderSelfieEnabled(enabled)

    override suspend fun changePin(currentPin: String, newPin: String): Boolean {
        val real = authDataStore.getRealCredential() ?: return false
        if (!passwordHasher.verify(currentPin.toCharArray(), real.first, real.second)) return false
        setupRealPin(newPin)
        return true
    }

    override suspend fun factoryReset() {
        authDataStore.clearAll()
    }
}
