package com.lastwave.app

import androidx.core.content.FileProvider

/**
 * Separate file provider so LastWave's share and APK paths do not collide with
 * MUVI's own provider (both would otherwise declare androidx FileProvider).
 */
class LastWaveFileProvider : FileProvider()
