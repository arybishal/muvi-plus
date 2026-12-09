package com.muvi.designsystem.backdrop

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
 * Restrained glass backdrop handle for floating navigation, mini-player, and overlays.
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
    border: Color = MuviColors.BorderSubtle,
    blurRadius: Dp = 20.dp,
    lensHeight: Dp = 8.dp,
    lensAmount: Dp = 10.dp,
): Modifier {
    val reduced = LocalReducedEffects.current
    val surfaceTint = if (reduced) MuviColors.Surface else tint
    val borderColor = if (reduced) MuviColors.Border else border
    return this
        .clip(shape)
        .background(surfaceTint)
        .border(1.dp, borderColor, shape)
}
