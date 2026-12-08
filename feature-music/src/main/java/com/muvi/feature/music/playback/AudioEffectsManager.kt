package com.muvi.feature.music.playback

import android.media.audiofx.Equalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EqBand(
    val index: Short,
    val centerFreqHz: Int,
    val levelMb: Short,
)

data class EqualizerState(
    val available: Boolean = false,
    val enabled: Boolean = false,
    val minLevelMb: Short = -1500,
    val maxLevelMb: Short = 1500,
    val bands: List<EqBand> = emptyList(),
)

/**
 * Manages an Android [Equalizer] attached to the active ExoPlayer audio session.
 */
object AudioEffectsManager {
    private var equalizer: Equalizer? = null
    private var attachedSessionId: Int = 0
    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    fun attachAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == attachedSessionId) return
        release()
        attachedSessionId = audioSessionId
        runCatching {
            val eq = Equalizer(0, audioSessionId)
            equalizer = eq
            publish(eq)
        }.onFailure {
            _state.value = EqualizerState(available = false)
        }
    }

    fun setEnabled(enabled: Boolean) {
        val eq = equalizer ?: return
        runCatching {
            eq.enabled = enabled
            publish(eq)
        }
    }

    fun setBandLevel(band: Short, levelMb: Short) {
        val eq = equalizer ?: return
        runCatching {
            val range = eq.bandLevelRange
            val clamped = levelMb.coerceIn(range[0], range[1])
            eq.setBandLevel(band, clamped)
            publish(eq)
        }
    }

    fun applyPreset(levelsMb: List<Short>) {
        val eq = equalizer ?: return
        runCatching {
            val range = eq.bandLevelRange
            val count = eq.numberOfBands.toInt()
            for (i in 0 until minOf(count, levelsMb.size)) {
                eq.setBandLevel(i.toShort(), levelsMb[i].coerceIn(range[0], range[1]))
            }
            if (!eq.enabled) eq.enabled = true
            publish(eq)
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        equalizer = null
        attachedSessionId = 0
        _state.value = EqualizerState(available = false)
    }

    private fun publish(eq: Equalizer) {
        val range = eq.bandLevelRange
        val bands = (0 until eq.numberOfBands.toInt()).map { idx ->
            val s = idx.toShort()
            EqBand(
                index = s,
                centerFreqHz = eq.getCenterFreq(s) / 1000,
                levelMb = eq.getBandLevel(s),
            )
        }
        _state.value = EqualizerState(
            available = true,
            enabled = eq.enabled,
            minLevelMb = range[0],
            maxLevelMb = range[1],
            bands = bands,
        )
    }
}
