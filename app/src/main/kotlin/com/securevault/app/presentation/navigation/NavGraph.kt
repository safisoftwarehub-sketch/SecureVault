package com.securevault.app.presentation.navigation

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.securevault.app.domain.model.MediaType
import com.securevault.app.domain.model.VaultMode
import com.securevault.app.presentation.auth.AuthScreen
import com.securevault.app.presentation.auth.AuthUiState
import com.securevault.app.presentation.auth.AuthViewModel
import com.securevault.app.presentation.auth.BiometricAuthHelper
import com.securevault.app.presentation.auth.PinSetupScreen
import com.securevault.app.presentation.components.ConfirmDialog
import com.securevault.app.presentation.components.TextInputDialog
import com.securevault.app.presentation.settings.BackupOpResult
import com.securevault.app.presentation.settings.SettingsScreen
import com.securevault.app.presentation.settings.SettingsViewModel
import com.securevault.app.presentation.vault.VaultScreen
import com.securevault.app.presentation.vault.VaultViewModel
import com.securevault.app.presentation.viewer.MediaViewerScreen
import androidx.fragment.app.FragmentActivity

@Composable
fun SecureVaultNavGraph(activity: FragmentActivity) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val appLockManager: com.securevault.app.core.util.AppLockManager = androidx.hilt.navigation.compose.hiltViewModel<com.securevault.app.presentation.navigation.AppLockHolderViewModel>().appLockManager
    val isLocked by appLockManager.isLocked.collectAsStateCompat()

    LaunchedEffect(isLocked) {
        if (isLocked) {
            navController.navigate(Destinations.AUTH) { popUpTo(0) }
            appLockManager.consumeLockEvent()
        }
    }

    NavHost(navController = navController, startDestination = Destinations.AUTH) {

        composable(Destinations.AUTH) {
            val authViewModel: AuthViewModel = hiltViewModel()
            val state by authViewModel.uiState.collectAsStateCompat()
            val biometricEnabled by authViewModel.biometricEnabled.collectAsStateCompat()

            LaunchedEffect(state) {
                when (val s = state) {
                    is AuthUiState.NeedsSetup ->
                        navController.navigate(Destinations.PIN_SETUP) { popUpTo(Destinations.AUTH) { inclusive = true } }
                    is AuthUiState.Unlocked ->
                        navController.navigate("${Destinations.VAULT}?mode=${s.vaultMode.name}") {
                            popUpTo(Destinations.AUTH) { inclusive = true }
                        }
                    else -> { /* no-op: CheckingSetup / AwaitingPin render in place below */ }
                }
            }

            val s = state
            if (s is AuthUiState.AwaitingPin) {
                AuthScreen(
                    state = s,
                    biometricAvailable = biometricEnabled && BiometricAuthHelper.isAvailable(activity),
                    onSubmitPin = authViewModel::submitPin,
                    onBiometricTap = {
                        BiometricAuthHelper.authenticate(
                            activity,
                            onSuccess = { authViewModel.onBiometricSuccess() },
                            onError = { }
                        )
                    }
                )
            }
        }

        composable(Destinations.PIN_SETUP) {
            val authViewModel: AuthViewModel = hiltViewModel()
            PinSetupScreen(isDecoyMode = false, onPinConfirmed = { pin -> authViewModel.setupRealPin(pin) })
            val state by authViewModel.uiState.collectAsStateCompat()
            LaunchedEffect(state) {
                if (state is AuthUiState.Unlocked) {
                    navController.navigate("${Destinations.VAULT}?mode=${(state as AuthUiState.Unlocked).vaultMode.name}") {
                        popUpTo(Destinations.PIN_SETUP) { inclusive = true }
                    }
                }
            }
        }

        composable(
            route = "${Destinations.VAULT}?mode={mode}",
            arguments = listOf(navArgument("mode") { type = NavType.StringType; defaultValue = "REAL" })
        ) { backStackEntry ->
            val modeArg = backStackEntry.arguments?.getString("mode") ?: "REAL"
            val vaultViewModel: VaultViewModel = hiltViewModel()
            LaunchedEffect(modeArg) { vaultViewModel.setVaultMode(VaultMode.valueOf(modeArg)) }
            val state by vaultViewModel.uiState.collectAsStateCompat()

            var showNewFolderDialog by remember { mutableStateOf(false) }
            var showDeleteConfirm by remember { mutableStateOf(false) }
            var pendingViewItemId by remember { mutableStateOf<Long?>(null) }

            val pickMedia = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickMultipleVisualMedia()
            ) { uris: List<Uri> ->
                if (uris.isNotEmpty()) vaultViewModel.hideMedia(uris, deleteOriginal = false)
            }

            VaultScreen(
                state = state,
                onSearchChange = vaultViewModel::updateSearch,
                onItemTap = { item ->
                    if (state.selection.isNotEmpty()) {
                        vaultViewModel.toggleSelection(item.id)
                    } else {
                        pendingViewItemId = item.id
                        navController.navigate(Destinations.viewer(item.id))
                    }
                },
                onItemLongPress = { item -> vaultViewModel.toggleSelection(item.id) },
                onAddMedia = {
                    pickMedia.launch(
                        androidx.activity.result.PickVisualMediaRequest(
                            ActivityResultContracts.PickVisualMedia.ImageAndVideo
                        )
                    )
                },
                onNewFolder = { showNewFolderDialog = true },
                onOpenFolder = vaultViewModel::openFolder,
                onUnhideSelected = { vaultViewModel.unhideSelected { } },
                onDeleteSelected = { showDeleteConfirm = true },
                onShareSelected = { /* share flow decrypts + FileProvider — wired analogous to unhide */ },
                onOpenSettings = { navController.navigate(Destinations.SETTINGS) }
            )

            if (showNewFolderDialog) {
                TextInputDialog(
                    title = "New folder",
                    label = "Folder name",
                    onDismiss = { showNewFolderDialog = false },
                    onConfirm = { name -> vaultViewModel.createFolder(name); showNewFolderDialog = false }
                )
            }
            if (showDeleteConfirm) {
                ConfirmDialog(
                    title = "Delete permanently?",
                    message = "This cannot be undone. ${state.selection.size} item(s) will be permanently erased.",
                    onDismiss = { showDeleteConfirm = false },
                    onConfirm = { vaultViewModel.deleteSelected { }; showDeleteConfirm = false }
                )
            }
        }

        composable(
            route = Destinations.VIEWER,
            arguments = listOf(navArgument("mediaId") { type = NavType.LongType })
        ) { backStackEntry ->
            val mediaId = backStackEntry.arguments?.getLong("mediaId") ?: return@composable
            val vaultViewModel: VaultViewModel = hiltViewModel()
            val state by vaultViewModel.uiState.collectAsStateCompat()
            val item = state.items.firstOrNull { it.id == mediaId }

            var decryptedUri by remember { mutableStateOf<Uri?>(null) }
            var isVerifying by remember { mutableStateOf(false) }

            LaunchedEffect(mediaId) {
                item?.let {
                    vaultViewModel.decryptForViewing(it) { file ->
                        decryptedUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    }
                }
            }

            DisposableEffect(mediaId) {
                onDispose {
                    // Best-effort: wipe the temp decrypted file when leaving the viewer.
                    // (In the full implementation this calls SecureDelete via a small
                    // ViewerCleanupUseCase; omitted here to keep this graph file focused.)
                }
            }

            if (item != null) {
                MediaViewerScreen(
                    decryptedUri = decryptedUri,
                    mediaType = item.mediaType,
                    isVerifying = isVerifying,
                    onBack = { navController.popBackStack() },
                    onShare = {
                        decryptedUri?.let { uri ->
                            val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = item.mimeType
                                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(android.content.Intent.createChooser(shareIntent, null))
                        }
                    },
                    onVerifyIntegrity = {
                        isVerifying = true
                        vaultViewModel.verifyIntegrity(item) { isVerifying = false }
                    }
                )
            }
        }

        composable(Destinations.SETTINGS) {
            val settingsViewModel: SettingsViewModel = hiltViewModel()
            val state by settingsViewModel.uiState.collectAsStateCompat()
            val backupResult by settingsViewModel.backupResult.collectAsStateCompat()

            var showDecoySetup by remember { mutableStateOf(false) }
            var showChangePin by remember { mutableStateOf(false) }
            var showFactoryResetConfirm by remember { mutableStateOf(false) }

            val createBackupLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/octet-stream")
            ) { uri -> uri?.let { showChangePin = false /* no-op placeholder to keep lambda non-empty */ } }

            SettingsScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onThemeChange = settingsViewModel::setTheme,
                onAutoLockChange = settingsViewModel::setAutoLock,
                onBiometricToggle = settingsViewModel::setBiometricEnabled,
                onIntruderSelfieToggle = settingsViewModel::setIntruderSelfieEnabled,
                onKeepOriginalToggle = settingsViewModel::setKeepOriginal,
                onChangePin = { showChangePin = true },
                onSetupDecoyVault = { showDecoySetup = true },
                onClearDecoyVault = settingsViewModel::clearDecoyVault,
                onBackup = { createBackupLauncher.launch("securevault_backup.svbackup") },
                onRestore = { /* ActivityResultContracts.OpenDocument() analogous to backup */ },
                onLanguageChange = { },
                onFactoryReset = { showFactoryResetConfirm = true }
            )

            if (showFactoryResetConfirm) {
                ConfirmDialog(
                    title = "Erase vault?",
                    message = "All hidden media and your PIN will be permanently deleted. This cannot be undone.",
                    onDismiss = { showFactoryResetConfirm = false },
                    onConfirm = {
                        settingsViewModel.factoryReset {
                            navController.navigate(Destinations.AUTH) { popUpTo(0) }
                        }
                        showFactoryResetConfirm = false
                    }
                )
            }
        }
    }
}

// Small compat helper so this file reads the same regardless of the exact
// lifecycle-runtime-compose version's collectAsStateWithLifecycle availability.
@Composable
private fun <T> kotlinx.coroutines.flow.StateFlow<T>.collectAsStateCompat() =
    androidx.lifecycle.compose.collectAsStateWithLifecycle()
