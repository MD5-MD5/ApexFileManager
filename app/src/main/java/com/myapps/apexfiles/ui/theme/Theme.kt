package com.myapps.apexfiles.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myapps.apexfiles.R
import com.myapps.apexfiles.data.AppSettings
import com.myapps.apexfiles.data.ThemeMode

val PlusJakartaSans = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val JetBrainsMono = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

// Signature ES File Explorer Classic Pro color tokens
object EsColors {
    val ClassicBlue = Color(0xFF1976D2)
    val ClassicBlueDark = Color(0xFF0D47A1)
    val ClassicBlueLight = Color(0xFF42A5F5)
    val ClassicSkyTint = Color(0xFFE3F2FD)
    val ClassicCanvas = Color(0xFFF0F4F8)
    val ProGold = Color(0xFFFFB300)
    val ProGoldDark = Color(0xFFF57C00)
    val ProGoldContainer = Color(0xFFFFF8E1)

    // Category / File Type Colors
    val FolderAmber = Color(0xFFF59E0B)
    val ImageColor = Color(0xFFEC4899)
    val VideoColor = Color(0xFFE11D48)
    val AudioColor = Color(0xFF10B981)
    val DocumentColor = Color(0xFF2563EB)
    val ApkColor = Color(0xFF0D9488)
    val ArchiveColor = Color(0xFFEA580C)
    val DownloadColor = Color(0xFF0284C7)
    val ScreenshotColor = Color(0xFF8B5CF6)
    val RecentColor = Color(0xFF6366F1)
    val VaultColor = Color(0xFF7C3AED)
    val NetworkColor = Color(0xFF0891B2)
    val TrashColor = Color(0xFFDC2626)
    val SyncColor = Color(0xFF059669)
    val RootColor = Color(0xFF475569)
    val CodeColor = Color(0xFF0284C7)
    val DbColor = Color(0xFF9333EA)
    val EncryptedColor = Color(0xFFB45309)

    // Dark Surface Tokens
    val DarkBg = Color(0xFF0E1420)
    val DarkSurface = Color(0xFF161F30)
    val DarkSurfaceVariant = Color(0xFF1E2A3F)
    val DarkBorder = Color(0xFF2A3852)
    val LightBorder = Color(0xFFE2E8F0)
}

val AccentPalettes = listOf(
    "ES Classic Blue" to Color(0xFF1976D2),
    "Deep Sapphire" to Color(0xFF1D4ED8),
    "Emerald" to Color(0xFF059669),
    "Amber Gold" to Color(0xFFD97706),
    "Crimson" to Color(0xFFDC2626),
    "Violet" to Color(0xFF7C3AED),
    "Teal" to Color(0xFF0D9488)
)

val ApexTypography = Typography(
    displayLarge = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.25).sp),
    headlineSmall = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    titleLarge = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp),
    titleSmall = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.1.sp),
    bodyLarge = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.Normal, fontSize = 11.sp, lineHeight = 15.sp),
    labelLarge = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.Medium, fontSize = 10.sp, lineHeight = 12.sp, letterSpacing = 0.4.sp)
)

val ApexShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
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
        dark -> darkColorScheme(
            primary = if (settings.accentIndex == 0) EsColors.ClassicBlueLight else accent,
            onPrimary = Color(0xFF062038),
            primaryContainer = accent.copy(alpha = 0.25f),
            onPrimaryContainer = Color(0xFFDBEAFE),
            secondary = EsColors.ProGold,
            onSecondary = Color(0xFF2B1D00),
            secondaryContainer = EsColors.ProGold.copy(alpha = 0.20f),
            onSecondaryContainer = Color(0xFFFFECB3),
            background = EsColors.DarkBg,
            onBackground = Color(0xFFF1F5F9),
            surface = EsColors.DarkSurface,
            onSurface = Color(0xFFF1F5F9),
            surfaceVariant = EsColors.DarkSurfaceVariant,
            onSurfaceVariant = Color(0xFF94A3B8),
            outline = EsColors.DarkBorder,
            outlineVariant = Color(0xFF233047)
        )
        else -> lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accent.copy(alpha = 0.14f),
            onPrimaryContainer = Color(0xFF0D47A1),
            secondary = EsColors.ProGoldDark,
            onSecondary = Color.White,
            secondaryContainer = EsColors.ProGoldContainer,
            onSecondaryContainer = Color(0xFF5D3A00),
            background = EsColors.ClassicCanvas,
            onBackground = Color(0xFF1E293B),
            surface = Color.White,
            onSurface = Color(0xFF1E293B),
            surfaceVariant = Color(0xFFEBF0F5),
            onSurfaceVariant = Color(0xFF64748B),
            outline = Color(0xFFCBD5E1),
            outlineVariant = EsColors.LightBorder
        )
    }

    val finalScheme = if (settings.themeMode == ThemeMode.AMOLED) {
        baseScheme.copy(
            background = Color.Black,
            surface = Color(0xFF0B0D12),
            surfaceVariant = Color(0xFF141821),
            outlineVariant = Color(0xFF1F2633)
        )
    } else baseScheme

    MaterialTheme(
        colorScheme = finalScheme,
        typography = ApexTypography,
        shapes = ApexShapes,
        content = content
    )
}
