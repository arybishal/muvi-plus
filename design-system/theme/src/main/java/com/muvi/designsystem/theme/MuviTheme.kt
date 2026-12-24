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
    tertiary = Color(0xFF7ED491),
    onTertiary = Color(0xFF06340F),
    tertiaryContainer = Color(0xFF14401D),
    onTertiaryContainer = Color(0xFFC6F2CE),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF4F2EF),
    surface = Color(0xFF141416),
    onSurface = Color(0xFFF4F2EF),
    surfaceVariant = Color(0xFF23232C),
    onSurfaceVariant = Color(0xFFB8B4AE),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0D0D0F),
    surfaceContainer = Color(0xFF141416),
    surfaceContainerHigh = Color(0xFF1E1E21),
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
    surfaceContainerHigh = Color(0xFF121212),
    surfaceContainerHighest = Color(0xFF1A1A1A),
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFFD95D00),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE3CC),
    onPrimaryContainer = Color(0xFF4A2600),
    secondary = Color(0xFF8A5A2B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE3CC),
    onSecondaryContainer = Color(0xFF331A00),
    tertiary = Color(0xFF1E7A34),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC6F2CE),
    onTertiaryContainer = Color(0xFF06340F),
    background = Color(0xFFFFFBF7),
    onBackground = Color(0xFF1B1712),
    surface = Color.White,
    onSurface = Color(0xFF1B1712),
    surfaceVariant = Color(0xFFF1E8DE),
    onSurfaceVariant = Color(0xFF5C554C),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFF6EC),
    surfaceContainer = Color(0xFFFBF1E6),
    surfaceContainerHigh = Color(0xFFF6E9D9),
    surfaceContainerHighest = Color(0xFFF0DFC9),
    outline = Color(0xFF8A7F72),
    outlineVariant = Color(0xFFDDD2C4),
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
    val scheme = when {
        // Dynamic (wallpaper) color only in light mode: dark mode is the
        // cinema black/orange identity from the logo, never wallpaper purple.
        dynamicColor && !dark && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            dynamicLightColorScheme(context)
        mode == MuviThemeMode.AMOLED -> AmoledScheme
        dark -> DarkScheme
        else -> LightScheme
    }
    CompositionLocalProvider(LocalReducedEffects provides reducedEffects) {
        MaterialTheme(
            colorScheme = scheme,
            typography = MuviTypography,
            shapes = MuviShapes,
            content = content,
        )
    }
}
