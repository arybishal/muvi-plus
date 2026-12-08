package com.muvi.designsystem.backdrop

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muvi.designsystem.theme.LocalReducedEffects
import com.muvi.designsystem.theme.MuviColors

/**
 * Backdrop handle placeholder. MUVI features use this wrapper API only,
 * so real Backdrop capture can be wired in when the toolchain is upgraded.
 */
class MuviBackdrop internal constructor()

val LocalMuviBackdrop = staticCompositionLocalOf<MuviBackdrop?> { null }

@Composable
fun rememberMuviBackdrop(): MuviBackdrop = MuviBackdrop()

@Composable
fun MuviBackdropHost(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.(MuviBackdrop) -> Unit
) {
    val backdrop = rememberMuviBackdrop()
    CompositionLocalProvider(LocalMuviBackdrop provides backdrop) {
        Box(modifier = modifier) { content(backdrop) }
    }
}

@Composable
fun Modifier.muviGlassSurface(
    shape: Shape,
    backdrop: MuviBackdrop? = null,
    tint: Color = MuviColors.Glass,
    border: Color = MuviColors.GlassBorder,
    blurRadius: Dp = 24.dp,
    lensHeight: Dp = 10.dp,
    lensAmount: Dp = 14.dp,
): Modifier {
    val reduced = LocalReducedEffects.current
    val surfaceTint = if (reduced) MuviColors.GlassStrong else tint
    // Blur/lens capture from Backdrop requires compatible AGP+Compose toolchain.
    // This keeps the same wrapper API and provides a premium translucent fallback.
    return this
        .clip(shape)
        .background(surfaceTint)
        .border(1.dp, if (Build.VERSION.SDK_INT >= 26) border else border.copy(alpha = 0.5f), shape)
}
