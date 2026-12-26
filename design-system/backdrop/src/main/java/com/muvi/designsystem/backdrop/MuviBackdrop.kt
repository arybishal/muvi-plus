package com.muvi.designsystem.backdrop

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.muvi.designsystem.theme.LocalReducedEffects
import com.muvi.designsystem.theme.MuviColors
import kotlin.math.roundToInt

/**
 * LiquidGlassKit tokens (tested values kept; only semantic colours are
 * MUVI's: dark black/orange, light white/purple via Material primary).
 *
 * Path note: Kyant0 backdrop 2.0.2 needs compileSdk 37.2 + Compose UI
 * 1.13; MUVI builds on SDK 37.0 / Compose 1.12, so real blur here is
 * the platform recorded-layer path (GraphicsLayer + RenderEffect blur,
 * API 31+) with the same tokens/topology. Edge lensing is approximated
 * with a scaled edge pass + specular highlight — not true refraction.
 */
object MuviGlassTokens {
    const val SurfaceAlpha = 0.42f
    const val FallbackAlpha = 0.78f
    const val CardAlpha = 0.66f
    const val PanelAlpha = 0.72f
    const val ChipAlpha = 0.58f
    const val DialogAlpha = 0.95f
    const val HighlightAlpha = 0.35f
    const val SelectedAlpha = 0.88f
    val BlurRadius = 10.dp
    val LensHeight = 20.dp
    val LensAmount = 28.dp
    val BarShadow = 12.dp
    const val MinBlurApi = 31
    const val MinLensApi = 33
}

/**
 * Recorded content layer handle. CRASH-SAFE TOPOLOGY (never break):
 * glass elements are siblings ABOVE the recorded content, never inside
 * it. At most two real-blur surfaces per screen (MUVI: the dock only);
 * chips/cards/dialogs/player use translucent tint.
 */
class MuviBackdrop internal constructor(val layer: GraphicsLayer) {
    var contentPosition: IntOffset = IntOffset.Zero
}

val LocalMuviBackdrop = staticCompositionLocalOf<MuviBackdrop?> { null }

@Composable
fun rememberMuviBackdrop(): MuviBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { MuviBackdrop(layer) }
}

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

/** Marks the ONLY recorded content layer. Glass must not live inside it. */
fun Modifier.muviRecordBackdrop(backdrop: MuviBackdrop): Modifier {
    // No recording below API 31: glass falls back to tint there, and
    // old devices must never pay (or crash on) the backdrop path.
    if (Build.VERSION.SDK_INT < MuviGlassTokens.MinBlurApi) return this
    return this
        .onGloballyPositioned { backdrop.contentPosition = it.positionInRoot().round() }
        .drawWithContent {
            runCatching {
                backdrop.layer.record(IntSize(size.width.roundToInt(), size.height.roundToInt())) {
                    this@drawWithContent.drawContent()
                }
            }
            drawContent()
        }
}

private fun Offset.round() = IntOffset(x.roundToInt(), y.roundToInt())

/**
 * Real liquid glass when [backdrop] is given, API 31+ and glass is on;
 * otherwise plain translucent tint (FallbackAlpha). The only place the
 * recorded layer is drawn.
 */
@Composable
fun Modifier.muviGlassSurface(
    shape: Shape,
    backdrop: MuviBackdrop? = null,
    tint: Color = MuviColors.Surface,
    border: Color = MuviColors.GlassBorder,
    blurRadius: Dp = MuviGlassTokens.BlurRadius,
    lensHeight: Dp = MuviGlassTokens.LensHeight,
    lensAmount: Dp = MuviGlassTokens.LensAmount,
    surfaceAlpha: Float = MuviGlassTokens.SurfaceAlpha,
): Modifier {
    val reduced = LocalReducedEffects.current
    val useBackdrop = !reduced && backdrop != null &&
        Build.VERSION.SDK_INT >= MuviGlassTokens.MinBlurApi
    if (!useBackdrop) {
        val alpha = if (reduced) 0.94f else MuviGlassTokens.FallbackAlpha
        return this
            .shadow(MuviGlassTokens.BarShadow, shape, clip = false)
            .clip(shape)
            .background(tint.copy(alpha = alpha), shape)
            .border(1.dp, border, shape)
    }
    var glassPosition by remember { mutableStateOf(IntOffset.Zero) }
    val highlight = Color.White.copy(alpha = MuviGlassTokens.HighlightAlpha)
    return this
        .onGloballyPositioned { glassPosition = it.positionInRoot().round() }
        .shadow(MuviGlassTokens.BarShadow, shape, clip = false)
        .drawWithContent {
            val outline = shape.createOutline(size, layoutDirection, this)
            val path = Path().apply {
                when (outline) {
                    is Outline.Rectangle -> addRect(outline.rect)
                    is Outline.Rounded -> addRoundRect(outline.roundRect)
                    is Outline.Generic -> addPath(outline.path)
                }
            }
            clipPath(path) {
                runCatching {
                    if (Build.VERSION.SDK_INT >= MuviGlassTokens.MinBlurApi) {
                        backdrop.layer.renderEffect =
                            androidx.compose.ui.graphics.BlurEffect(
                                blurRadius.toPx(), blurRadius.toPx(),
                                androidx.compose.ui.graphics.TileMode.Clamp,
                            )
                    }
                    val dx = (backdrop.contentPosition.x - glassPosition.x).toFloat()
                    val dy = (backdrop.contentPosition.y - glassPosition.y).toFloat()
                    withTransform({ translate(dx, dy) }) { drawLayer(backdrop.layer) }
                    // Edge-lensing approximation: a slightly scaled pass
                    // bends content near the rim (lens tokens scale it).
                    if (Build.VERSION.SDK_INT >= MuviGlassTokens.MinLensApi) {
                        val bend = 1f + (lensAmount.value / 1000f)
                        withTransform({
                            translate(size.width / 2f, size.height / 2f)
                            scale(bend, bend, Offset.Zero)
                            translate(-size.width / 2f + dx, -size.height / 2f + dy)
                        }) { drawLayer(backdrop.layer) }
                    }
                }
                drawRect(tint.copy(alpha = surfaceAlpha))
                // Specular top highlight.
                drawRect(
                    Brush.verticalGradient(
                        listOf(highlight, Color.Transparent),
                        startY = 0f,
                        endY = lensHeight.toPx(),
                    )
                )
            }
            drawPath(path, border, style = Stroke(1.dp.toPx()))
            drawContent()
        }
}
