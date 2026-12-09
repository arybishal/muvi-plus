package com.muvi.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * MUVI colour tokens, resolved from the active theme.
 *
 * The app now wears the same clothes as its Music section: LastWave's theme
 * (system light/dark, artwork colours, AMOLED) supplies the scheme, and these
 * names map onto it. Every screen keeps using the old token names, so the whole
 * app follows one palette instead of MUVI's fixed lavender one.
 */
object MuviColors {
    val Canvas: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.background
    val CanvasRaised: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerLowest
    val Surface: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surface
    val SurfaceElevated: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHigh
    val CanvasDeep: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainer

    val Border: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant
    val BorderSubtle: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)

    val Glass: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
    val GlassStrong: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.99f)
    val GlassBorder: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)

    val TextPrimary: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurface
    val TextSecondary: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val TextMuted: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)

    val Accent: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
    val AccentPink: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.tertiary
    val AccentCoral: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.tertiary
    val AccentOrange: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.secondary
    val AccentPressed: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
    val AccentContainer: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primaryContainer
    val AccentDim: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)

    val Success: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.tertiary
    val SuccessContainer: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.tertiaryContainer
    val Warning: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.secondary
    val Danger: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.error
    val Scrim: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f)

    val HeroGradient: Brush @Composable @ReadOnlyComposable get() =
        Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary))
    val VideoGradient: Brush @Composable @ReadOnlyComposable get() =
        Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary))
    val AudioGradient: Brush @Composable @ReadOnlyComposable get() =
        Brush.linearGradient(listOf(MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.secondary))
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
