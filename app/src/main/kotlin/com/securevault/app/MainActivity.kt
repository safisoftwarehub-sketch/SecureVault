package com.securevault.app

import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.securevault.app.core.util.AppLockManager
import com.securevault.app.data.local.datastore.SettingsDataStore
import com.securevault.app.presentation.navigation.SecureVaultNavGraph
import com.securevault.app.presentation.theme.SecureVaultTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Uses FragmentActivity (not plain ComponentActivity) because BiometricPrompt
 * requires a FragmentActivity host.
 *
 * Auto-lock: onStop() records a timestamp; if the elapsed time on the next
 * onStart() exceeds the user's configured auto-lock duration, the navigation
 * graph is reset to the AUTH destination. This is deliberately handled with
 * plain Activity lifecycle callbacks rather than a background Service, since
 * a vault app should not run background services that could be inspected or
 * that drain battery — locking only needs to happen when the user returns.
 */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var settingsDataStore: SettingsDataStore

    @Inject
    lateinit var appLockManager: AppLockManager

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val theme by settingsDataStore.theme.collectAsStateWithLifecycle(
                initialValue = com.securevault.app.domain.model.AppTheme.SYSTEM
            )
            SecureVaultTheme(appTheme = theme) {
                SecureVaultNavGraph(activity = this)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        appLockManager.onBackgrounded()
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { appLockManager.onForegrounded() }
    }
}
