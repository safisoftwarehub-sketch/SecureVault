package com.securevault.app.presentation.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.securevault.app.domain.model.VaultMode
import com.securevault.app.domain.repository.AuthRepository
import com.securevault.app.domain.usecase.AuthenticateUseCase
import com.securevault.app.domain.usecase.SetupDecoyPinUseCase
import com.securevault.app.domain.usecase.SetupPinUseCase
import com.securevault.app.presentation.intruder.IntruderCaptureManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class AuthUiState {
    data object CheckingSetup : AuthUiState()
    data object NeedsSetup : AuthUiState()
    data class AwaitingPin(val error: String? = null, val lockedOutForSeconds: Int? = null) : AuthUiState()
    data class Unlocked(val vaultMode: VaultMode) : AuthUiState()
}

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val authenticateUseCase: AuthenticateUseCase,
    private val setupPinUseCase: SetupPinUseCase,
    private val setupDecoyPinUseCase: SetupDecoyPinUseCase,
    private val intruderCaptureManager: IntruderCaptureManager
) : ViewModel() {

    private val _uiState = MutableStateFlow<AuthUiState>(AuthUiState.CheckingSetup)
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    val biometricEnabled: StateFlow<Boolean> = MutableStateFlow(false).also { flow ->
        viewModelScope.launch { authRepository.biometricEnabled.collect { flow.value = it } }
    }.asStateFlow()

    init {
        viewModelScope.launch {
            val complete = authRepository.isSetupComplete.first()
            _uiState.value = if (complete) AuthUiState.AwaitingPin() else AuthUiState.NeedsSetup
        }
    }

    fun setupRealPin(pin: String) {
        viewModelScope.launch {
            setupPinUseCase(pin)
            _uiState.value = AuthUiState.Unlocked(VaultMode.REAL)
        }
    }

    fun setupDecoyPin(pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch { onResult(setupDecoyPinUseCase(pin)) }
    }

    fun submitPin(pin: String) {
        viewModelScope.launch {
            val result = authenticateUseCase(pin)
            _uiState.value = when {
                result.success && result.vaultMode != null -> AuthUiState.Unlocked(result.vaultMode)
                result.lockedOutForSeconds != null && result.lockedOutForSeconds > 0 ->
                    AuthUiState.AwaitingPin(lockedOutForSeconds = result.lockedOutForSeconds)
                else -> AuthUiState.AwaitingPin(error = "wrong_pin")
            }
            if (!result.success && authRepository.intruderSelfieEnabled.first()) {
                intruderCaptureManager.captureIfPermitted()
            }
        }
    }

    fun onBiometricSuccess() {
        _uiState.value = AuthUiState.Unlocked(VaultMode.REAL)
    }

    fun resetToAwaitingPin() {
        _uiState.value = AuthUiState.AwaitingPin()
    }
}
