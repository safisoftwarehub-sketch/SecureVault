package com.securevault.app.presentation.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.securevault.app.domain.model.AppTheme

private val DarkColors = darkColorScheme(
    primary = TealPrimary,
    onPrimary = GraphiteBackground,
    secondary = TealPrimaryDark,
    background = GraphiteBackground,
    surface = GraphiteSurface,
    onBackground = OnDark,
    onSurface = OnDark,
    error = ErrorRed
)

private val LightColors = lightColorScheme(
    primary = TealPrimaryDark,
    onPrimary = LightSurface,
    secondary = TealPrimary,
    background = LightBackground,
    surface = LightSurface,
    onBackground = OnLight,
    onSurface = OnLight,
    error = ErrorRed
)

@Composable
fun SecureVaultTheme(
    appTheme: AppTheme = AppTheme.SYSTEM,
    dynamicColor: Boolean = false, // off by default: consistent branding matters more than per-device theming for a security app
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (appTheme) {
        AppTheme.LIGHT -> false
        AppTheme.DARK -> true
        AppTheme.SYSTEM -> isSystemInDarkTheme()
    }

    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (useDarkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        useDarkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SecureVaultTypography,
        content = content
    )
}
