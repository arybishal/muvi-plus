package com.muvi.designsystem.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object MuviColors {
    // Light clean surfaces inspired by VidSnap reference
    val Canvas = Color(0xFFF6F6FB)
    val CanvasRaised = Color(0xFFFFFFFF)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceElevated = Color(0xFFF0F0F8)
    val CanvasDeep = Color(0xFFECECF5)

    // Borders
    val Border = Color(0xFFE2E3EE)
    val BorderSubtle = Color(0xFFEEEEF6)

    // Restrained floating surface tokens
    val Glass = Color(0xF5FFFFFF)
    val GlassStrong = Color(0xFAFFFFFF)
    val GlassBorder = Color(0xFFE5E6F0)

    // Text hierarchy
    val TextPrimary = Color(0xFF161622)
    val TextSecondary = Color(0xFF6B6E82)
    val TextMuted = Color(0xFF9A9DB0)

    // Vibrant Purple -> Pink -> Coral brand accents
    val Accent = Color(0xFF7C5CFF)
    val AccentPink = Color(0xFFEC4899)
    val AccentCoral = Color(0xFFFF6B8B)
    val AccentOrange = Color(0xFFFF8A5B)
    val AccentPressed = Color(0xFF6444E8)
    val AccentContainer = Color(0x1A7C5CFF)
    val AccentDim = Color(0x1F7C5CFF)

    // Semantic states
    val Success = Color(0xFF16A34A)
    val SuccessContainer = Color(0xFFE7F8EF)
    val Warning = Color(0xFFD97706)
    val Danger = Color(0xFFEF4444)
    val Scrim = Color(0x80101018)

    val HeroGradient = Brush.linearGradient(listOf(Color(0xFF7C5CFF), Color(0xFFEC4899)))
    val VideoGradient = Brush.linearGradient(listOf(Color(0xFF7C5CFF), Color(0xFF5B6CFF)))
    val AudioGradient = Brush.linearGradient(listOf(Color(0xFFFF5E7E), Color(0xFFFF8A5B)))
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
