package com.lastwave.app.ui.common

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Set only when LastWave is hosted inside MUVI's Music tab. The headers then
 * show a close button that returns to MUVI's own tabs (Downloads, Video, ...).
 * Standalone LastWave leaves this null, so its headers stay unchanged.
 */
val LocalMusicExitAction = staticCompositionLocalOf<(() -> Unit)?> { null }
