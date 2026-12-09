package com.muvi.feature.music.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muvi.designsystem.theme.LocalReducedEffects
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.intellij.lang.annotations.Language
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

enum class SeekbarStyle(val label: String) {
    WAVY("Wavy"),
    WAVEFORM("Waveform"),
    DEFAULT("Classic")
}

data class ArtworkColors(
    val primary: Color = Color(0xFF7C5CFF),
    val secondary: Color = Color(0xFFEC4899),
    val tertiary: Color = Color(0xFFFF8A5B),
)

internal fun Color.ensureLuminousForDarkBackground(minLuminance: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.RGBToHSV(
        (red * 255).toInt().coerceIn(0, 255),
        (green * 255).toInt().coerceIn(0, 255),
        (blue * 255).toInt().coerceIn(0, 255),
        hsv,
    )
    if (hsv[2] < minLuminance) hsv[2] = minLuminance
    if (hsv[1] > 0.05f && hsv[1] < 0.35f) hsv[1] = 0.35f
    return Color(android.graphics.Color.HSVToColor(hsv))
}

internal fun Color.shiftTonal(lightnessDelta: Float, saturationScale: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.RGBToHSV(
        (red * 255).toInt().coerceIn(0, 255),
        (green * 255).toInt().coerceIn(0, 255),
        (blue * 255).toInt().coerceIn(0, 255),
        hsv,
    )
    val originalSaturation = hsv[1]
    hsv[1] = (hsv[1] * saturationScale).coerceIn(if (originalSaturation > 0.05f) 0.15f else 0f, 1f)
    hsv[2] = (hsv[2] + lightnessDelta).coerceIn(0.25f, 1f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

@Composable
fun rememberTrackArtwork(uri: String?): Pair<Bitmap?, ArtworkColors> {
    val context = LocalContext.current
    var result by remember(uri) { mutableStateOf<Pair<Bitmap?, ArtworkColors>>(null to ArtworkColors()) }

    LaunchedEffect(uri) {
        if (uri.isNullOrBlank()) {
            result = null to ArtworkColors()
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    val parsed = Uri.parse(uri)
                    if (parsed.scheme == "content" || parsed.scheme == "file") {
                        retriever.setDataSource(context, parsed)
                    } else {
                        retriever.setDataSource(uri)
                    }
                    val bytes = retriever.embeddedPicture
                    if (bytes != null) {
                        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }
                        val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                        val colors = if (bmp != null) extractPalette(bmp) else ArtworkColors()
                        bmp to colors
                    } else {
                        null to ArtworkColors()
                    }
                } finally {
                    runCatching { retriever.release() }
                }
            }.getOrDefault(null to ArtworkColors())
        }
        result = loaded
    }
    return result
}

private fun extractPalette(bitmap: Bitmap): ArtworkColors {
    val scaled = Bitmap.createScaledBitmap(bitmap, 24, 24, true)
    val buckets = HashMap<Int, Int>()
    val hsv = FloatArray(3)
    for (y in 0 until scaled.height) {
        for (x in 0 until scaled.width) {
            val px = scaled.getPixel(x, y)
            android.graphics.Color.colorToHSV(px, hsv)
            if (hsv[2] < 0.15f || hsv[2] > 0.95f) continue
            val hueBucket = ((hsv[0] / 30f).toInt().coerceIn(0, 11))
            val score = (hsv[1] * 10f).toInt().coerceAtLeast(1)
            buckets[hueBucket] = (buckets[hueBucket] ?: 0) + score
        }
    }
    if (scaled != bitmap) scaled.recycle()
    if (buckets.isEmpty()) return ArtworkColors()
    val sorted = buckets.entries.sortedByDescending { it.value }.map { entry ->
        val hue = entry.key * 30f + 15f
        Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.72f, 0.82f)))
    }
    val c0 = sorted.getOrElse(0) { Color(0xFF7C5CFF) }
    val c1 = sorted.getOrElse(1) { c0.shiftTonal(0.12f, 0.9f) }
    val c2 = sorted.getOrElse(2) { c1.shiftTonal(-0.10f, 1.1f) }
    return ArtworkColors(c0, c1, c2)
}

@Language("AGSL")
private val FLUID_BG_AGSL = """
    uniform shader art;
    uniform float2 artSize;
    uniform float time;
    float2 rot(float2 p, float a) {
        float c = cos(a); float s = sin(a);
        return float2(p.x * c - p.y * s, p.x * s + p.y * c);
    }
    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / max(artSize, float2(1.0, 1.0));
        float2 c = rot(uv - 0.5, time * 0.12) + 0.5;
        float2 wave = float2(sin(c.y * 3.1 + time * 0.25), cos(c.x * 2.7 - time * 0.2)) * 0.14;
        float2 sampleUv = clamp(c + wave, 0.05, 0.95);
        half4 col = art.eval(sampleUv * artSize);
        return half4(col.rgb * 0.48, 1.0);
    }
""".trimIndent()

/**
 * BPlayer-style ambient fluid artwork background with AGSL shader on API 33+
 * and smooth animated multi-stop gradient fallback on older devices.
 */
@Composable
fun FluidArtworkBackground(
    artwork: Bitmap?,
    colors: ArtworkColors,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val c0 by animateColorAsState(colors.primary.copy(alpha = 0.75f), tween(600), label = "bg0")
    val c1 by animateColorAsState(colors.secondary.copy(alpha = 0.55f), tween(600), label = "bg1")
    val c2 by animateColorAsState(colors.tertiary.copy(alpha = 0.45f), tween(600), label = "bg2")

    val reduced = LocalReducedEffects.current
    // The shader and blur path is costly. Keep it off when the user asks for reduced effects.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && artwork != null && !reduced) {
        FluidShaderLayer(artwork = artwork, isPlaying = isPlaying, fallbackBrush = Brush.verticalGradient(listOf(c0, c1, Color(0xFF0E1016))), modifier = modifier)
    } else {
        // Reduced effects draw one still frame instead of a full-screen animation.
        val drift = if (reduced) 0f else {
            val transition = rememberInfiniteTransition(label = "fluidFallback")
            val value by transition.animateFloat(
                initialValue = 0f,
                targetValue = (2 * PI).toFloat(),
                animationSpec = infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Restart),
                label = "drift"
            )
            value
        }
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color(0xFF0C0D12))
                .background(
                    Brush.radialGradient(
                        colors = listOf(c0, c1.copy(alpha = 0.35f), Color.Transparent),
                        center = Offset(300f + cos(drift) * 140f, 380f + sin(drift) * 120f),
                        radius = 950f
                    )
                )
                .background(
                    Brush.radialGradient(
                        colors = listOf(c2, Color.Transparent),
                        center = Offset(720f - sin(drift) * 160f, 1100f + cos(drift) * 140f),
                        radius = 850f
                    )
                )
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun FluidShaderLayer(
    artwork: Bitmap,
    isPlaying: Boolean,
    fallbackBrush: Brush,
    modifier: Modifier = Modifier
) {
    val shader = remember { RuntimeShader(FLUID_BG_AGSL) }
    val artShader = remember(artwork) { BitmapShader(artwork, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
    // Build the effect once. A new RenderEffect per frame allocates and adds GPU work.
    val shaderEffect = remember(shader, artShader) {
        shader.setInputShader("art", artShader)
        RenderEffect.createRuntimeShaderEffect(shader, "art").asComposeRenderEffect()
    }
    var elapsed by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var last = -1L
        while (true) {
            withFrameNanos { now ->
                if (last > 0L) elapsed += (now - last) / 1_000_000_000f
                last = now
            }
            delay(33L)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(fallbackBrush)
            .graphicsLayer {
                shader.setFloatUniform("artSize", artwork.width.toFloat(), artwork.height.toFloat())
                shader.setFloatUniform("time", elapsed)
                renderEffect = shaderEffect
            }
    )
}

/**
 * BPlayer's 3-wave rolling gradient seekbar (WavyProgressTrack).
 */
@Composable
fun WavySeekBar(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    isPlaying: Boolean,
    colors: ArtworkColors,
    modifier: Modifier = Modifier,
) {
    val range = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1f)
    val fraction = ((value - valueRange.start) / range).coerceIn(0f, 1f)
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(fraction) }
    val activeFraction = if (dragging) dragFraction else fraction

    val primary = remember(colors.primary) { colors.primary.ensureLuminousForDarkBackground(0.45f) }
    val secondary = remember(colors.secondary) { colors.secondary.ensureLuminousForDarkBackground(0.38f) }
    val tertiary = remember(colors.tertiary) { colors.tertiary.ensureLuminousForDarkBackground(0.32f) }

    val layer1 = remember(tertiary) {
        listOf(tertiary.shiftTonal(+0.18f, 0.85f).copy(alpha = 0.42f), tertiary.shiftTonal(-0.06f, 1.15f).copy(alpha = 0.32f))
    }
    val layer2 = remember(secondary) {
        listOf(secondary.shiftTonal(-0.08f, 1.15f).copy(alpha = 0.72f), secondary.shiftTonal(+0.18f, 0.85f).copy(alpha = 0.62f))
    }
    val layer3 = remember(primary) {
        listOf(primary.shiftTonal(+0.20f, 0.90f).copy(alpha = 0.96f), primary.shiftTonal(-0.05f, 1.15f).copy(alpha = 0.90f))
    }
    val thumbColor = remember(primary) { primary.shiftTonal(+0.06f, 1.05f) }
    val inactiveColor = Color.White.copy(alpha = 0.24f)

    var waveClock by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying, dragging) {
        if (!isPlaying || dragging) return@LaunchedEffect
        var startNanos = -1L
        while (true) {
            withFrameNanos { now ->
                if (startNanos < 0L) startNanos = now
                waveClock = ((now - startNanos) % 60_000_000_000L) / 1_000_000_000f
            }
            delay(33L)
        }
    }

    val amp1 by animateFloatAsState(if (dragging) 1.2f else 11f, tween(180), label = "amp1")
    val amp2 by animateFloatAsState(if (dragging) 1.2f else 8.5f, tween(180), label = "amp2")
    val amp3 by animateFloatAsState(if (dragging) 1.2f else 6f, tween(180), label = "amp3")

    val path1 = remember { Path() }
    val path2 = remember { Path() }
    val path3 = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .pointerInput(range) {
                detectTapGestures { offset ->
                    val f = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onValueChange(valueRange.start + f * range)
                    onValueChangeFinished?.invoke()
                }
            }
            .pointerInput(range) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + dragFraction * range)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + dragFraction * range)
                    },
                    onDragEnd = {
                        dragging = false
                        onValueChangeFinished?.invoke()
                    },
                    onDragCancel = { dragging = false }
                )
            }
    ) {
        val width = size.width
        val centerY = size.height / 2f + 4.dp.toPx()
        val thumbX = (activeFraction * width).coerceIn(0f, width)
        val trackPx = 4.5.dp.toPx()
        val half = trackPx / 2f

        drawLine(inactiveColor, Offset(0f, centerY), Offset(width, centerY), trackPx, StrokeCap.Round)

        if (thumbX > 0f) {
            val step = 4.dp.toPx()
            fun buildWave(path: Path, ampDp: Float, freq: Float, phase: Float) {
                path.reset()
                val ampPx = ampDp.dp.toPx()
                path.moveTo(0f, centerY)
                var x = 0f
                while (x <= thumbX) {
                    val y = centerY - ampPx * kotlin.math.abs(sin(x / width * freq * PI.toFloat() + phase))
                    path.lineTo(x, y)
                    x += step
                }
                path.lineTo(thumbX, centerY)
                path.close()
            }

            clipRect(0f, 0f, thumbX, centerY - half) {
                buildWave(path1, amp1, 3.2f, waveClock * 1.4f)
                drawPath(path1, Brush.horizontalGradient(layer1, 0f, thumbX.coerceAtLeast(1f)))
                drawPath(path1, Brush.horizontalGradient(layer1, 0f, thumbX.coerceAtLeast(1f)), style = Stroke(1.5.dp.toPx(), join = StrokeJoin.Round))

                buildWave(path2, amp2, 4.4f, -waveClock * 1.9f + 1.1f)
                drawPath(path2, Brush.horizontalGradient(layer2, 0f, thumbX.coerceAtLeast(1f)))

                buildWave(path3, amp3, 5.6f, waveClock * 2.3f + 2.4f)
                drawPath(path3, Brush.horizontalGradient(layer3, 0f, thumbX.coerceAtLeast(1f)))
            }
            drawLine(Brush.horizontalGradient(layer3, 0f, thumbX.coerceAtLeast(1f)), Offset(0f, centerY), Offset(thumbX, centerY), trackPx, StrokeCap.Round)
        }

        val thumbR = if (dragging) 9.dp.toPx() else 7.dp.toPx()
        drawCircle(Color.White.copy(alpha = 0.28f), thumbR + 4.dp.toPx(), Offset(thumbX, centerY))
        drawCircle(Color.White, thumbR, Offset(thumbX, centerY))
        drawCircle(thumbColor, thumbR - 2.dp.toPx(), Offset(thumbX, centerY))
    }
}

/**
 * BPlayer's Samsung One UI 6 style liquid WaveformSlider with 2-wave depth & glowing thumb.
 */
@Composable
fun WaveformSeekBar(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    isPlaying: Boolean,
    colors: ArtworkColors,
    modifier: Modifier = Modifier,
) {
    val range = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1f)
    val fraction = ((value - valueRange.start) / range).coerceIn(0f, 1f)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(fraction) }
    val currentFraction = if (isDragging) dragFraction else fraction

    val primary = remember(colors.primary) { colors.primary.ensureLuminousForDarkBackground(0.45f) }
    val secondary = remember(colors.secondary) { colors.secondary.ensureLuminousForDarkBackground(0.38f) }

    val activeColors = remember(primary) {
        listOf(primary.shiftTonal(+0.20f, 0.90f).copy(alpha = 0.96f), primary.shiftTonal(-0.05f, 1.15f).copy(alpha = 0.90f))
    }
    val phantomColors = remember(secondary) {
        listOf(secondary.shiftTonal(+0.16f, 0.85f).copy(alpha = 0.58f), secondary.shiftTonal(-0.08f, 1.15f).copy(alpha = 0.42f))
    }
    val knobColor = remember(primary) { primary.shiftTonal(+0.06f, 1.05f) }

    // Animate only while the track moves or the user drags, and not at all under reduced effects.
    val reduced = LocalReducedEffects.current
    var waveClock by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying, isDragging, reduced) {
        if (reduced || (!isPlaying && !isDragging)) return@LaunchedEffect
        var startNanos = -1L
        while (true) {
            withFrameNanos { now ->
                if (startNanos < 0L) startNanos = now
                waveClock = ((now - startNanos) % 6_000_000_000L) / 1_000_000_000f
            }
            delay(33L)
        }
    }
    val phase = if (isPlaying || isDragging) waveClock else 0f
    val activeAmp by animateFloatAsState(if (isPlaying || isDragging) 1f else 0.15f, tween(300), label = "waveAmp")
    val thumbScale by animateFloatAsState(if (isDragging) 1.25f else 1f, tween(150), label = "thumbScale")

    val wavePath = remember { Path() }
    val phantomPath = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .pointerInput(range) {
                detectTapGestures { offset ->
                    val f = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onValueChange(valueRange.start + f * range)
                    onValueChangeFinished?.invoke()
                }
            }
            .pointerInput(range) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + dragFraction * range)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + dragFraction * range)
                    },
                    onDragEnd = {
                        isDragging = false
                        onValueChangeFinished?.invoke()
                    },
                    onDragCancel = { isDragging = false }
                )
            }
    ) {
        val w = size.width
        val h = size.height
        val cy = h / 2f
        val thumbX = (currentFraction * w).coerceIn(0f, w)
        val trackHeight = 4.dp.toPx()

        drawRoundRect(
            color = Color.White.copy(alpha = 0.22f),
            topLeft = Offset(0f, cy - trackHeight / 2f),
            size = Size(w, trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f)
        )

        if (thumbX > 2f) {
            val waveHeight = (h * 0.38f) * activeAmp
            phantomPath.reset()
            wavePath.reset()
            phantomPath.moveTo(0f, cy)
            wavePath.moveTo(0f, cy)
            val step = 4.dp.toPx()
            var x = 0f
            while (x <= thumbX) {
                val norm = x / w
                val env = sin((x / thumbX) * PI).toFloat().pow(0.55f)
                val yPhantom = cy - waveHeight * 0.85f * env * kotlin.math.abs(sin(norm * 14f - phase * 1.2f))
                val yMain = cy - waveHeight * env * kotlin.math.abs(sin(norm * 18f + phase))
                phantomPath.lineTo(x, yPhantom)
                wavePath.lineTo(x, yMain)
                x += step
            }
            phantomPath.lineTo(thumbX, cy)
            phantomPath.close()
            wavePath.lineTo(thumbX, cy)
            wavePath.close()

            drawPath(phantomPath, Brush.horizontalGradient(phantomColors, 0f, thumbX.coerceAtLeast(1f)), style = Fill)
            drawPath(wavePath, Brush.horizontalGradient(activeColors, 0f, thumbX.coerceAtLeast(1f)), style = Fill)

            val trackClip = Path().apply {
                addRoundRect(RoundRect(Rect(0f, cy - trackHeight / 2f, thumbX, cy + trackHeight / 2f), CornerRadius(trackHeight / 2f)))
            }
            clipPath(trackClip, ClipOp.Intersect) {
                drawRect(Brush.horizontalGradient(activeColors, 0f, thumbX.coerceAtLeast(1f)), Offset(0f, cy - trackHeight / 2f), Size(thumbX, trackHeight))
            }
        }

        val r = 7.dp.toPx() * thumbScale
        drawCircle(knobColor.copy(alpha = 0.35f), r + 4.dp.toPx(), Offset(thumbX, cy))
        drawCircle(Color.White, r, Offset(thumbX, cy))
        drawCircle(knobColor, r - 2.dp.toPx(), Offset(thumbX, cy))
    }
}
