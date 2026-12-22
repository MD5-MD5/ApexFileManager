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

private val LightPrimary = Color(0xFF375A9B)
private val DarkPrimary = Color(0xFFB9C8F5)

private fun lightScheme(accent: Color) = lightColorScheme(
    primary = accent,
    onPrimary = Color.White,
    primaryContainer = accent.copy(alpha = 0.12f),
    onPrimaryContainer = accent.darken(0.35f),
    secondary = Color(0xFF565F71),
    surface = Color(0xFFFDFBFF),
    surfaceVariant = Color(0xFFE7E0EC),
    onSurface = Color(0xFF1B1B21),
    onSurfaceVariant = Color(0xFF46464F)
)

private fun darkScheme(accent: Color) = darkColorScheme(
    primary = accent.brighten(0.35f),
    onPrimary = Color(0xFF082F49),
    primaryContainer = accent.darken(0.45f),
    onPrimaryContainer = accent.brighten(0.45f),
    secondary = Color(0xFFBAC4D9),
    surface = Color(0xFF131316),
    surfaceVariant = Color(0xFF46464F),
    onSurface = Color(0xFFE2E2E9),
    onSurfaceVariant = Color(0xFFCAC4D0)
)

private fun Color.darken(factor: Float): Color =
    Color(red * (1f - factor), green * (1f - factor), blue * (1f - factor), alpha)

private fun Color.brighten(factor: Float): Color =
    Color(
        (red + (1f - red) * factor).coerceAtMost(1f),
        (green + (1f - green) * factor).coerceAtMost(1f),
        (blue + (1f - blue) * factor).coerceAtMost(1f),
        alpha
    )

@Composable
fun ApexTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = when (settings.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val accent = if (settings.accentIndex in AccentPalettes.indices) {
        AccentPalettes[settings.accentIndex].second
    } else {
        if (dark) DarkPrimary else LightPrimary
    }

    val baseScheme = when {
        settings.useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        dark -> darkScheme(accent)
        else -> lightScheme(accent)
    }

    val colorScheme = if (settings.themeMode == ThemeMode.AMOLED) {
        baseScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceVariant = Color(0xFF1A1A1A),
            surfaceContainerLow = Color(0xFF0D0D0D),
            surfaceContainer = Color(0xFF141414),
            surfaceContainerHigh = Color(0xFF1F1F1F)
        )
    } else {
        baseScheme
    }

    MaterialTheme(colorScheme = colorScheme, content = content)
}
