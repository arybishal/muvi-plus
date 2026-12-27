package com.muvi.designsystem.backdrop

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp

/**
 * Adapters to the exact-copy LiquidGlassKit v3 Glass.kt (FileSpace
 * v0.3.0, user-verified). No values changed here — all glass math,
 * tokens, blur, AGSL lens and rim live verbatim in Glass.kt.
 */
typealias MuviBackdrop = GlassBackdrop

@Composable
fun rememberMuviBackdrop(): MuviBackdrop = rememberGlassBackdrop()

fun Modifier.muviRecordBackdrop(backdrop: MuviBackdrop): Modifier =
    recordGlassContent(backdrop)

@Composable
fun Modifier.muviGlassSurface(
    shape: Shape,
    backdrop: MuviBackdrop? = null,
    @Suppress("UNUSED_PARAMETER") tint: Color = Color.Unspecified,
    @Suppress("UNUSED_PARAMETER") border: Color = Color.Unspecified,
    blurRadius: Dp = GlassTokens.BlurRadius,
    lensHeight: Dp = GlassTokens.LensHeight,
    lensAmount: Dp = GlassTokens.LensAmount,
    surfaceAlpha: Float = GlassTokens.SurfaceAlpha,
): Modifier = glassSurface(
    backdrop = backdrop,
    shape = shape,
    blurRadius = blurRadius,
    lensHeight = lensHeight,
    lensAmount = lensAmount,
    surfaceAlpha = surfaceAlpha,
)
