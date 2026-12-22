package com.myapps.apexfiles.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.myapps.apexfiles.data.AppSettings
import com.myapps.apexfiles.data.ThemeMode

val AccentPalettes = listOf(
    "Sky Blue" to Color(0xFF0284C7),
    "Emerald" to Color(0xFF059669),
    "Amber Gold" to Color(0xFFD97706),
    "Crimson" to Color(0xFFDC2626),
    "Violet" to Color(0xFF7C3AED),
    "Teal" to Color(0xFF0D9488)
)

@Composable
fun ApexTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = when (settings.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val accent = AccentPalettes.getOrElse(settings.accentIndex) { AccentPalettes[0] }.second

    val baseScheme = when {
        settings.useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        dark -> darkColorScheme(primary = accent, secondary = accent)
        else -> lightColorScheme(primary = accent, secondary = accent)
    }

    val finalScheme = if (settings.themeMode == ThemeMode.AMOLED) {
        baseScheme.copy(
            background = Color.Black,
            surface = Color(0xFF0A0A0A),
            surfaceVariant = Color(0xFF141414)
        )
    } else baseScheme

    MaterialTheme(colorScheme = finalScheme, content = content)
}
