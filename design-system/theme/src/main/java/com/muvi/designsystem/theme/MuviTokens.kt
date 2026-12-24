package com.muvi.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** MUVI colour tokens, resolved from the active MUVI theme. */
object MuviColors {
    val Canvas: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.background
    val CanvasRaised: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerLowest
    val Surface: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surface
    val SurfaceElevated: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHigh
    val CanvasDeep: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainer

    val Border: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant
    val BorderSubtle: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)

    val Glass: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.68f)
    val GlassStrong: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f)
    val GlassBorder: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)

    val TextPrimary: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurface
    val TextSecondary: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val TextMuted: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)

    val Accent: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
    val AccentPink: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
    val AccentCoral: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
    val AccentOrange: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
    val AccentPressed: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
    val AccentContainer: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primaryContainer
    val AccentDim: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)

    val Success: Color @Composable @ReadOnlyComposable get() = Color(0xFF2E9E4F)
    val SuccessContainer: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.tertiaryContainer
    val Warning: Color @Composable @ReadOnlyComposable get() = Color(0xFFE8A13A)
    val Danger: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.error
    val Scrim: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f)

    // In-palette only (dark: orange shades; light: purple shades).
    // primary->tertiary used to be orange->green in dark mode.
    val HeroGradient: Brush @Composable @ReadOnlyComposable get() =
        Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary))
    val VideoGradient: Brush @Composable @ReadOnlyComposable get() =
        Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary))
    val AudioGradient: Brush @Composable @ReadOnlyComposable get() =
        Brush.linearGradient(listOf(MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.primary))
}

object MuviSpacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
}

object MuviRadius {
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val xl = 24.dp
    val pill = 999.dp
}
