package com.securevault.app.domain.model

enum class VaultMode { REAL, DECOY }

enum class AutoLockDuration(val seconds: Int) {
    IMMEDIATE(0),
    THIRTY_SECONDS(30),
    ONE_MINUTE(60),
    FIVE_MINUTES(300),
    NEVER(-1)
}

enum class AppTheme { LIGHT, DARK, SYSTEM }

data class AuthResult(
    val success: Boolean,
    val vaultMode: VaultMode? = null,
    val remainingAttempts: Int? = null,
    val lockedOutForSeconds: Int? = null
)
