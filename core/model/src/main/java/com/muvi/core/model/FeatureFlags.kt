package com.muvi.core.model

/**
 * Post-MVP feature flags persisted in DataStore. All experimental capabilities default to off.
 */
data class FeatureFlags(
    val enableExperimentalExtractor: Boolean = false,
    val enableHlsDash: Boolean = false,
    val enableAudioEqualizer: Boolean = false,
    val enableLyrics: Boolean = false,
)
