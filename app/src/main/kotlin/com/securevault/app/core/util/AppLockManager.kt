package com.securevault.app.core.util

import com.securevault.app.data.local.datastore.SettingsDataStore
import com.securevault.app.domain.model.AutoLockDuration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single source of truth for "should the app be showing the PIN screen right now".
 * MainActivity calls [onBackgrounded] / [onForegrounded] from onStop/onStart;
 * the navigation graph observes [isLocked] and jumps back to Destinations.AUTH
 * whenever it flips to true.
 */
@Singleton
class AppLockManager @Inject constructor(
    private val settingsDataStore: SettingsDataStore
) {
    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked

    private var backgroundedAtMillis: Long? = null

    fun onBackgrounded() {
        backgroundedAtMillis = System.currentTimeMillis()
    }

    suspend fun onForegrounded() {
        val since = backgroundedAtMillis ?: return
        val duration = settingsDataStore.autoLockDuration.first()
        if (duration == AutoLockDuration.NEVER) return
        val elapsedSeconds = (System.currentTimeMillis() - since) / 1000
        if (elapsedSeconds >= duration.seconds) {
            _isLocked.value = true
        }
    }

    /** Called by the nav graph once it has actually navigated back to the PIN screen. */
    fun consumeLockEvent() {
        _isLocked.value = false
    }

    /** Called immediately whenever the user backgrounds the app with IMMEDIATE lock configured. */
    fun forceLockNow() {
        _isLocked.value = true
    }
}
