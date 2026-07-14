package com.securevault.app.presentation.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.securevault.app.data.local.datastore.SettingsDataStore
import com.securevault.app.domain.model.AppTheme
import com.securevault.app.domain.model.AutoLockDuration
import com.securevault.app.domain.repository.AuthRepository
import com.securevault.app.domain.usecase.BackupVaultUseCase
import com.securevault.app.domain.usecase.ChangePinUseCase
import com.securevault.app.domain.usecase.RestoreVaultUseCase
import com.securevault.app.domain.usecase.SetupDecoyPinUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val theme: AppTheme = AppTheme.SYSTEM,
    val autoLock: AutoLockDuration = AutoLockDuration.ONE_MINUTE,
    val biometricEnabled: Boolean = false,
    val intruderSelfieEnabled: Boolean = false,
    val hasDecoyVault: Boolean = false,
    val keepOriginalAfterHide: Boolean = false
)

sealed class BackupOpResult {
    data object Idle : BackupOpResult()
    data object InProgress : BackupOpResult()
    data class Success(val message: String) : BackupOpResult()
    data class Failure(val message: String) : BackupOpResult()
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    private val authRepository: AuthRepository,
    private val changePinUseCase: ChangePinUseCase,
    private val setupDecoyPinUseCase: SetupDecoyPinUseCase,
    private val backupVaultUseCase: BackupVaultUseCase,
    private val restoreVaultUseCase: RestoreVaultUseCase
) : ViewModel() {

    private data class SettingsPart1(val theme: AppTheme, val autoLock: AutoLockDuration, val biometric: Boolean)
    private data class SettingsPart2(val intruder: Boolean, val decoy: Boolean, val keepOriginal: Boolean)

    private val settingsPart1 = combine(
        settingsDataStore.theme, settingsDataStore.autoLockDuration, authRepository.biometricEnabled
    ) { theme, autoLock, biometric -> SettingsPart1(theme, autoLock, biometric) }

    private val settingsPart2 = combine(
        authRepository.intruderSelfieEnabled, authRepository.hasDecoyVault, settingsDataStore.keepOriginalAfterHide
    ) { intruder, decoy, keepOriginal -> SettingsPart2(intruder, decoy, keepOriginal) }

    val uiState: StateFlow<SettingsUiState> = combine(settingsPart1, settingsPart2) { p1, p2 ->
        SettingsUiState(p1.theme, p1.autoLock, p1.biometric, p2.intruder, p2.decoy, p2.keepOriginal)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsUiState())

    private val _backupResult = MutableStateFlow<BackupOpResult>(BackupOpResult.Idle)
    val backupResult: StateFlow<BackupOpResult> = _backupResult

    fun setTheme(theme: AppTheme) = viewModelScope.launch { settingsDataStore.setTheme(theme) }
    fun setAutoLock(duration: AutoLockDuration) = viewModelScope.launch { settingsDataStore.setAutoLockDuration(duration) }
    fun setKeepOriginal(keep: Boolean) = viewModelScope.launch { settingsDataStore.setKeepOriginalAfterHide(keep) }
    fun setBiometricEnabled(enabled: Boolean) = viewModelScope.launch { authRepository.setBiometricEnabled(enabled) }
    fun setIntruderSelfieEnabled(enabled: Boolean) = viewModelScope.launch { authRepository.setIntruderSelfieEnabled(enabled) }

    fun changePin(current: String, new: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch { onResult(changePinUseCase(current, new)) }
    }

    fun setupDecoyPin(pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch { onResult(setupDecoyPinUseCase(pin)) }
    }

    fun clearDecoyVault() = viewModelScope.launch { authRepository.clearDecoyVault() }

    fun backupVault(destination: Uri, password: String, decoy: Boolean) {
        viewModelScope.launch {
            _backupResult.value = BackupOpResult.InProgress
            val result = backupVaultUseCase(destination, password, decoy)
            _backupResult.value = result.fold(
                onSuccess = { BackupOpResult.Success("Backup created") },
                onFailure = { BackupOpResult.Failure(it.message ?: "Backup failed") }
            )
        }
    }

    fun restoreVault(source: Uri, password: String, decoy: Boolean) {
        viewModelScope.launch {
            _backupResult.value = BackupOpResult.InProgress
            val result = restoreVaultUseCase(source, password, decoy)
            _backupResult.value = result.fold(
                onSuccess = { count -> BackupOpResult.Success("Restored $count item(s)") },
                onFailure = { BackupOpResult.Failure(it.message ?: "Restore failed") }
            )
        }
    }

    fun resetBackupState() {
        _backupResult.value = BackupOpResult.Idle
    }

    fun factoryReset(onDone: () -> Unit) {
        viewModelScope.launch {
            authRepository.factoryReset()
            onDone()
        }
    }
}
