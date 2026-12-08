package com.muvi.core.model

data class MiniPlayerState(
    val title: String,
    val subtitle: String,
    val isPlaying: Boolean = false,
    val kind: MediaKind = MediaKind.MUSIC
)
