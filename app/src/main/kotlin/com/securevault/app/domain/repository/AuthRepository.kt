package com.securevault.app.domain.repository

import com.securevault.app.domain.model.AuthResult
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    val isSetupComplete: Flow<Boolean>
    val biometricEnabled: Flow<Boolean>
    val intruderSelfieEnabled: Flow<Boolean>
    val hasDecoyVault: Flow<Boolean>

    suspend fun setupRealPin(pin: String)
    suspend fun setupDecoyPin(pin: String): Boolean // false if it collides with the real PIN
    suspend fun clearDecoyVault()

    suspend fun verifyPin(pin: String): AuthResult
    suspend fun setBiometricEnabled(enabled: Boolean)
    suspend fun setIntruderSelfieEnabled(enabled: Boolean)

    suspend fun changePin(currentPin: String, newPin: String): Boolean

    /** Wipes all PIN/biometric state — irreversible, used by "erase vault". */
    suspend fun factoryReset()
}
