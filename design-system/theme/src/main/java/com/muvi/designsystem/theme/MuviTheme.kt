package com.muvi.designsystem.theme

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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** MUVI's own theme: dark-first, MUVI orange accent. */
val LocalReducedEffects = staticCompositionLocalOf { false }

enum class MuviThemeMode { SYSTEM, LIGHT, DARK, AMOLED }

val MuviOrange = Color(0xFFFF7A1A)

private val DarkScheme = darkColorScheme(
    primary = MuviOrange,
    onPrimary = Color(0xFF1A0E00),
    primaryContainer = Color(0xFF4A2600),
    onPrimaryContainer = Color(0xFFFFDCC2),
    secondary = Color(0xFFFFB37A),
    onSecondary = Color(0xFF331A00),
    secondaryContainer = Color(0xFF3A2A1C),
    onSecondaryContainer = Color(0xFFFFE3CC),
    tertiary = Color(0xFFFF9A3D),
    onTertiary = Color(0xFF331A00),
    tertiaryContainer = Color(0xFF3A2408),
    onTertiaryContainer = Color(0xFFFFDCC2),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF4F2EF),
    surface = Color(0xFF121212).copy(alpha = 0.97f), // TechKura DialogAlpha glass container
    onSurface = Color(0xFFF4F2EF),
    surfaceVariant = Color(0xFF23232C),
    onSurfaceVariant = Color(0xFFB8B4AE),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF232328),
    surfaceContainer = Color(0xFF121212).copy(alpha = 0.97f),
    surfaceContainerHigh = Color(0xFF121212).copy(alpha = 0.97f), // DialogAlpha
    surfaceContainerHighest = Color(0xFF2A2A2E),
    outline = Color(0xFF8A8680),
    outlineVariant = Color(0xFF2E2E33),
    error = Color(0xFFFF6B5E),
    onError = Color(0xFF3A0903),
    errorContainer = Color(0xFF571B12),
    onErrorContainer = Color(0xFFFFDAD2),
    scrim = Color.Black,
)

private val AmoledScheme = DarkScheme.copy(
    background = Color.Black,
    surface = Color(0xFF050505),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF070707),
    surfaceContainer = Color(0xFF0A0A0A),
    surfaceContainerHigh = Color(0xFF121212).copy(alpha = 0.95f),
    surfaceContainerHighest = Color(0xFF1A1A1A),
)

private val LightScheme = lightColorScheme(
    // Prototype A light: white/lavender surfaces, purple accent,
    // orange only as the secondary brand colour. No cream/yellow.
    primary = Color(0xFF55478C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE7E2F7),
    onPrimaryContainer = Color(0xFF2E2456),
    secondary = Color(0xFFE85D00),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE3CC),
    onSecondaryContainer = Color(0xFF4A2600),
    tertiary = Color(0xFF7A6BC2),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE7E2F7),
    onTertiaryContainer = Color(0xFF2E2456),
    background = Color(0xFFF7F6FB),
    onBackground = Color(0xFF1B1830),
    surface = Color(0xFFFAFAFA).copy(alpha = 0.97f), // TechKura DialogAlpha glass container
    onSurface = Color(0xFF1B1830),
    surfaceVariant = Color(0xFFEDEAF6),
    onSurfaceVariant = Color(0xFF5B5570),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF3F1FA),
    surfaceContainer = Color(0xFFFAFAFA).copy(alpha = 0.97f),
    surfaceContainerHigh = Color(0xFFFAFAFA).copy(alpha = 0.97f), // DialogAlpha
    surfaceContainerHighest = Color(0xFFDFD8F0),
    outline = Color(0xFF8B84A8),
    outlineVariant = Color(0xFFD9D2EC),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    scrim = Color.Black,
)

private val MuviShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private val MuviTypography = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 27.sp, lineHeight = 33.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 21.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.5.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp),
)

@Composable
fun MuviTheme(
    mode: MuviThemeMode = MuviThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    reducedEffects: Boolean = false,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (mode) {
        MuviThemeMode.SYSTEM -> systemDark
        MuviThemeMode.LIGHT -> false
        MuviThemeMode.DARK, MuviThemeMode.AMOLED -> true
    }
    val context = LocalContext.current
    // Wallpaper/dynamic colour is never used: it leaked green/purple
    // gradients into Library and broke the locked Cinema Poster palette
    // (dark black/orange, light white/lavender/purple).
    val scheme = when {
        mode == MuviThemeMode.AMOLED -> AmoledScheme
        dark -> DarkScheme
        else -> LightScheme
    }
    CompositionLocalProvider(
        LocalReducedEffects provides reducedEffects,
        // Root cause of invisible dark-mode text ("Nothing downloading
        // yet" black on black): bare Text() inherited the default black
        // LocalContentColor because no Surface provided one.
        androidx.compose.material3.LocalContentColor provides scheme.onBackground,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = MuviTypography,
            shapes = MuviShapes,
            content = content,
        )
    }
}
