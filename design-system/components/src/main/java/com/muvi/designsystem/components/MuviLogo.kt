package com.muvi.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * MUVI Plus logo (Design 1, chosen by Bishal 2026-12-20): bold orange
 * geometric M with a white play triangle in the center valley, on near-black.
 * Same mark as the launcher adaptive icon.
 */
@Composable
fun MuviLogo(size: Dp = 48.dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.24f))
            .background(Color(0xFF111114))
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height
            fun p(x: Float, y: Float) = Offset(w * x, h * y)
            val m = Path().apply {
                moveTo(p(0.20f, 0.80f).x, p(0.20f, 0.80f).y)
                lineTo(p(0.29f, 0.22f).x, p(0.29f, 0.22f).y)
                lineTo(p(0.50f, 0.47f).x, p(0.50f, 0.47f).y)
                lineTo(p(0.71f, 0.22f).x, p(0.71f, 0.22f).y)
                lineTo(p(0.80f, 0.80f).x, p(0.80f, 0.80f).y)
                lineTo(p(0.65f, 0.80f).x, p(0.65f, 0.80f).y)
                lineTo(p(0.61f, 0.53f).x, p(0.61f, 0.53f).y)
                lineTo(p(0.50f, 0.63f).x, p(0.50f, 0.63f).y)
                lineTo(p(0.39f, 0.53f).x, p(0.39f, 0.53f).y)
                lineTo(p(0.35f, 0.80f).x, p(0.35f, 0.80f).y)
                close()
            }
            drawPath(m, Color(0xFFFF7A1A))
            val play = Path().apply {
                moveTo(p(0.44f, 0.55f).x, p(0.44f, 0.55f).y)
                lineTo(p(0.44f, 0.74f).x, p(0.44f, 0.74f).y)
                lineTo(p(0.60f, 0.645f).x, p(0.60f, 0.645f).y)
                close()
            }
            drawPath(play, Color.White)
        }
    }
}
