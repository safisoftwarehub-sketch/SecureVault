package com.securevault.app.data.local.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.securevault.app.domain.model.AppTheme
import com.securevault.app.domain.model.AutoLockDuration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore by preferencesDataStore(name = "securevault_settings")

@Singleton
class SettingsDataStore @Inject constructor(
    private val context: Context
) {
    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val LANGUAGE = stringPreferencesKey("language") // BCP-47 tag, e.g. "en", "es"
        val AUTO_LOCK_SECONDS = intPreferencesKey("auto_lock_seconds")
        val KEEP_ORIGINAL_AFTER_HIDE = booleanPreferencesKey("keep_original_after_hide")
        val GRID_COLUMNS = intPreferencesKey("grid_columns")

        // These flags are read by the app but are informational: the app
        // requests no INTERNET permission at build time, so this is enforced
        // at the manifest level, not just a runtime toggle a user could rely on.
    }

    val theme: Flow<AppTheme> = context.settingsDataStore.data.map {
        AppTheme.valueOf(it[Keys.THEME] ?: AppTheme.SYSTEM.name)
    }

    val language: Flow<String?> = context.settingsDataStore.data.map { it[Keys.LANGUAGE] }

    val autoLockDuration: Flow<AutoLockDuration> = context.settingsDataStore.data.map { prefs ->
        val seconds = prefs[Keys.AUTO_LOCK_SECONDS] ?: AutoLockDuration.ONE_MINUTE.seconds
        AutoLockDuration.entries.firstOrNull { it.seconds == seconds } ?: AutoLockDuration.ONE_MINUTE
    }

    val keepOriginalAfterHide: Flow<Boolean> = context.settingsDataStore.data.map { it[Keys.KEEP_ORIGINAL_AFTER_HIDE] ?: false }

    val gridColumns: Flow<Int> = context.settingsDataStore.data.map { it[Keys.GRID_COLUMNS] ?: 3 }

    suspend fun setTheme(theme: AppTheme) {
        context.settingsDataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setLanguage(tag: String) {
        context.settingsDataStore.edit { it[Keys.LANGUAGE] = tag }
    }

    suspend fun setAutoLockDuration(duration: AutoLockDuration) {
        context.settingsDataStore.edit { it[Keys.AUTO_LOCK_SECONDS] = duration.seconds }
    }

    suspend fun setKeepOriginalAfterHide(keep: Boolean) {
        context.settingsDataStore.edit { it[Keys.KEEP_ORIGINAL_AFTER_HIDE] = keep }
    }

    suspend fun setGridColumns(columns: Int) {
        context.settingsDataStore.edit { it[Keys.GRID_COLUMNS] = columns }
    }
}
