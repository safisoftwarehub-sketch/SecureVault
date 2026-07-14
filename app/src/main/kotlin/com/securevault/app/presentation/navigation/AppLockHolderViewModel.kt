package com.securevault.app.presentation.navigation

import androidx.lifecycle.ViewModel
import com.securevault.app.core.util.AppLockManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * Thin bridge so the singleton [AppLockManager] (a plain @Singleton class, not
 * a ViewModel) can be obtained via `hiltViewModel()` inside Compose without
 * threading it through every screen's constructor.
 */
@HiltViewModel
class AppLockHolderViewModel @Inject constructor(
    val appLockManager: AppLockManager
) : ViewModel()
