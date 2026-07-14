package com.securevault.app.presentation.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.securevault.app.R
import com.securevault.app.domain.model.AppTheme
import com.securevault.app.domain.model.AutoLockDuration

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onThemeChange: (AppTheme) -> Unit,
    onAutoLockChange: (AutoLockDuration) -> Unit,
    onBiometricToggle: (Boolean) -> Unit,
    onIntruderSelfieToggle: (Boolean) -> Unit,
    onKeepOriginalToggle: (Boolean) -> Unit,
    onChangePin: () -> Unit,
    onSetupDecoyVault: () -> Unit,
    onClearDecoyVault: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onLanguageChange: (String) -> Unit,
    onFactoryReset: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null) } }
            )
        }
    ) { padding ->
        LazyColumn(Modifier.padding(padding)) {
            item { SectionHeader(stringResource(R.string.settings_security)) }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_change_pin)) },
                    modifier = Modifier.clickableRow(onChangePin)
                )
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.use_biometric)) },
                    trailingContent = { Switch(checked = state.biometricEnabled, onCheckedChange = onBiometricToggle) }
                )
            }
            item {
                AutoLockRow(current = state.autoLock, onSelected = onAutoLockChange)
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_decoy_vault)) },
                    supportingContent = { Text(stringResource(R.string.settings_decoy_vault_desc)) },
                    trailingContent = {
                        Switch(
                            checked = state.hasDecoyVault,
                            onCheckedChange = { checked -> if (checked) onSetupDecoyVault() else onClearDecoyVault() }
                        )
                    }
                )
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_intruder_selfie)) },
                    supportingContent = { Text(stringResource(R.string.settings_intruder_selfie_desc)) },
                    trailingContent = { Switch(checked = state.intruderSelfieEnabled, onCheckedChange = onIntruderSelfieToggle) }
                )
            }
            item { Divider() }

            item { SectionHeader(stringResource(R.string.settings_theme)) }
            item { ThemeRow(current = state.theme, onSelected = onThemeChange) }
            item { Divider() }

            item { SectionHeader(stringResource(R.string.hide_media)) }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.keep_original)) },
                    trailingContent = { Switch(checked = state.keepOriginalAfterHide, onCheckedChange = onKeepOriginalToggle) }
                )
            }
            item { Divider() }

            item { SectionHeader(stringResource(R.string.settings_backup)) }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_backup)) },
                    modifier = Modifier.clickableRow(onBackup)
                )
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_restore)) },
                    modifier = Modifier.clickableRow(onRestore)
                )
            }
            item { Divider() }

            item { SectionHeader("Danger zone") }
            item {
                ListItem(
                    headlineContent = { Text("Erase vault", color = androidx.compose.material3.MaterialTheme.colorScheme.error) },
                    supportingContent = { Text("Permanently deletes all hidden media and resets your PIN. Cannot be undone.") },
                    modifier = Modifier.clickableRow(onFactoryReset)
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
        color = androidx.compose.material3.MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeRow(current: AppTheme, onSelected: (AppTheme) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_theme)) },
        supportingContent = { Text(current.name) },
        modifier = Modifier.clickableRow { expanded = true }
    )
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        AppTheme.entries.forEach { theme ->
            DropdownMenuItem(text = { Text(theme.name) }, onClick = { onSelected(theme); expanded = false })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AutoLockRow(current: AutoLockDuration, onSelected: (AutoLockDuration) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_auto_lock)) },
        supportingContent = { Text(current.name) },
        modifier = Modifier.clickableRow { expanded = true }
    )
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        AutoLockDuration.entries.forEach { duration ->
            DropdownMenuItem(text = { Text(duration.name) }, onClick = { onSelected(duration); expanded = false })
        }
    }
}

private fun Modifier.clickableRow(onClick: () -> Unit): Modifier =
    this.fillMaxWidth().clickable(onClick = onClick)
