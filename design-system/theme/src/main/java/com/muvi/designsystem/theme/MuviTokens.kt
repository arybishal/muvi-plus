package com.muvi.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/** MUVI colour tokens, resolved from the active MUVI theme. */
object MuviColors {
    val Canvas: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.background
    val CanvasRaised: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerLowest
    val Surface: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f) // TechKura glass tint, system-wide
    val SurfaceElevated: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHigh
    val CanvasDeep: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainer

    val Border: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant
    val BorderSubtle: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)

    val Glass: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.68f)
    val GlassStrong: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f)
    val GlassBorder: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)

    val TextPrimary: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurface
    val TextSecondary: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val TextMuted: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.88f)

    val Accent: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
    val AccentPink: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
    val AccentCoral: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
    val AccentOrange: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
    val AccentPressed: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
    val AccentContainer: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primaryContainer
    val AccentDim: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)

    // Semantic status colours, contrast-safe per theme (WCAG AA on surface):
    // bright on black, deep on white. Status is never colour alone in UI.
    val Success: Color @Composable @ReadOnlyComposable get() =
        if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFF5FD08A) else Color(0xFF146C2E)
    val SuccessContainer: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.tertiaryContainer
    val Warning: Color @Composable @ReadOnlyComposable get() =
        if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFFFFB84D) else Color(0xFF8A4B00)
    val Focus: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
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

/** Playbook spacing scale: 4/8/12/16/24/32. Related = small, sections = large. */
object MuviSpacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val sm12 = 12.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    val screen = 16.dp
    val touchTarget = 48.dp
}

/** One icon family (Material), standard optical sizes. */
object MuviIconSize {
    val sm = 18.dp
    val md = 20.dp
    val lg = 24.dp
}

/** Image ratio by role; never stretch, always reserve the box. */
object MuviImageRatio {
    const val feature = 16f / 9f
    const val shelf = 16f / 9f
    const val thumb = 4f / 3f
    const val avatar = 1f
}

/** Restrained micro-interaction timing (playbook: 100-250ms). */
object MuviMotion {
    const val pressMs = 120
    const val standardMs = 200
    const val maxMs = 250
    const val enterMs = 200
    const val exitMs = 150
    // emil/apple: press feedback is subtle, on pointer-down, no bounce.
    const val pressScale = 0.97f
    // Bounce is only for momentum/flick release, never plain taps.
    const val tapDamping = 1f
    const val flickDamping = 0.85f
    const val springStiffness = 420f
}

object MuviRadius {
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val xl = 24.dp
    val pill = 999.dp
}
