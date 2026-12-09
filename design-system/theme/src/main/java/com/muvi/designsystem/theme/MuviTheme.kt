package com.muvi.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

/**
 * App shell theme.
 *
 * The colours, typography and shapes come from LastWave's theme, which the
 * activity installs above this composable, so every MUVI screen looks like the
 * Music section. This wrapper only carries MUVI's own settings that are not part
 * of a Material theme.
 */
val LocalReducedEffects = staticCompositionLocalOf { false }

private val MuviShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun MuviTheme(reducedEffects: Boolean = false, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalReducedEffects provides reducedEffects) {
        // Re-state the scheme so MaterialTheme is always present even in
        // previews; inside the app this is LastWave's active scheme.
        MaterialTheme(
            colorScheme = MaterialTheme.colorScheme,
            typography = MaterialTheme.typography,
            shapes = MuviShapes,
            content = content,
        )
    }
}
