package com.muvi.feature.music.playback

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.exp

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
    val bassBoostAvailable: Boolean = false,
    val bassBoostStrength: Int = 0,
    val virtualizerAvailable: Boolean = false,
    val virtualizerStrength: Int = 0,
    val reverbAvailable: Boolean = false,
    val reverbPreset: Int = 0,
)

/**
 * Manages the device audio effects (equalizer, bass boost, virtualizer, reverb) attached to the
 * active player audio session. Settings are saved and restored on the next session.
 */
object AudioEffectsManager {
    const val REVERB_NONE = 0
    val reverbOptions = listOf(REVERB_NONE to "Off", 1 to "Room", 4 to "Hall", 6 to "Plate")
    val presetNames = listOf("Flat", "Bass", "Vocal", "Rock", "Pop")

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var reverb: PresetReverb? = null
    private var attachedSessionId: Int = 0
    private var prefs: SharedPreferences? = null
    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    fun attachContext(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("muvi_audio_fx", Context.MODE_PRIVATE)
    }

    fun attachAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == attachedSessionId) return
        release()
        attachedSessionId = audioSessionId
        runCatching {
            equalizer = Equalizer(0, audioSessionId)
            publish()
        }.onFailure {
            _state.value = EqualizerState(available = false)
        }
        bassBoost = runCatching { BassBoost(0, audioSessionId) }.getOrNull()
        virtualizer = runCatching { Virtualizer(0, audioSessionId) }.getOrNull()
        reverb = runCatching { PresetReverb(0, audioSessionId) }.getOrNull()
        restoreSaved()
        publish()
    }

    fun setEnabled(enabled: Boolean) {
        val eq = equalizer ?: return
        runCatching {
            eq.enabled = enabled
            prefs?.edit()?.putBoolean("eq_enabled", enabled)?.apply()
            publish()
        }
    }

    fun setBandLevel(band: Short, levelMb: Short) {
        val eq = equalizer ?: return
        runCatching {
            val range = eq.bandLevelRange
            eq.setBandLevel(band, levelMb.coerceIn(range[0], range[1]))
            saveBands(eq)
            publish()
        }
    }

    /** Applies a saved preset by name. Works with any number of bands. */
    fun applyNamedPreset(name: String) {
        val eq = equalizer ?: return
        runCatching {
            val range = eq.bandLevelRange
            for (i in 0 until eq.numberOfBands.toInt()) {
                val freq = eq.getCenterFreq(i.toShort()) / 1000f
                val db = when (name) {
                    "Bass" -> 8f * (1f - (freq / 300f).coerceIn(0f, 1f))
                    "Vocal" -> 5f * bell(freq, 1500f, 900f) - 3f * bell(freq, 80f, 80f)
                    "Rock" -> 5f * bell(freq, 100f, 100f) - 2f * bell(freq, 1200f, 700f) + 4f * bell(freq, 6000f, 3000f)
                    "Pop" -> 2f * (1f - (freq / 120f).coerceIn(0f, 1f)) + 4f * bell(freq, 2500f, 1500f)
                    else -> 0f
                }
                eq.setBandLevel(i.toShort(), (db * 100f).toInt().toShort().coerceIn(range[0], range[1]))
            }
            if (!eq.enabled) eq.enabled = true
            prefs?.edit()?.putBoolean("eq_enabled", true)?.apply()
            saveBands(eq)
            publish()
        }
    }

    /** Kept for the old call sites that pass five band levels. */
    fun applyPreset(levelsMb: List<Short>) {
        val eq = equalizer ?: return
        runCatching {
            val range = eq.bandLevelRange
            val count = eq.numberOfBands.toInt()
            for (i in 0 until minOf(count, levelsMb.size)) {
                eq.setBandLevel(i.toShort(), levelsMb[i].coerceIn(range[0], range[1]))
            }
            if (!eq.enabled) eq.enabled = true
            saveBands(eq)
            publish()
        }
    }

    fun setBassBoost(strength: Int) {
        val effect = bassBoost ?: return
        runCatching {
            val value = strength.coerceIn(0, 1000)
            effect.setStrength(value.toShort())
            effect.enabled = value > 0
            prefs?.edit()?.putInt("bass", value)?.apply()
            publish()
        }
    }

    fun setVirtualizer(strength: Int) {
        val effect = virtualizer ?: return
        runCatching {
            val value = strength.coerceIn(0, 1000)
            effect.setStrength(value.toShort())
            effect.enabled = value > 0
            prefs?.edit()?.putInt("virt", value)?.apply()
            publish()
        }
    }

    /** Preset id from [reverbOptions]; 0 turns the reverb off. */
    fun setReverbPreset(preset: Int) {
        val effect = reverb ?: return
        runCatching {
            effect.preset = preset.toShort()
            effect.enabled = preset != REVERB_NONE
            prefs?.edit()?.putInt("reverb", preset)?.apply()
            publish()
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { reverb?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        reverb = null
        attachedSessionId = 0
        _state.value = EqualizerState()
    }

    private fun saveBands(eq: Equalizer) {
        val levels = (0 until eq.numberOfBands.toInt()).joinToString(",") { eq.getBandLevel(it.toShort()).toString() }
        prefs?.edit()?.putString("eq_bands", levels)?.apply()
    }

    private fun restoreSaved() {
        val p = prefs ?: return
        val savedLevels = p.getString("eq_bands", null)?.split(',')?.mapNotNull { it.toShortOrNull() }
        equalizer?.let { eq ->
            runCatching {
                savedLevels?.forEachIndexed { index, level ->
                    if (index < eq.numberOfBands) eq.setBandLevel(index.toShort(), level)
                }
                eq.enabled = p.getBoolean("eq_enabled", false)
            }
        }
        val bass = p.getInt("bass", 0)
        bassBoost?.let { effect ->
            runCatching {
                effect.setStrength(bass.coerceIn(0, 1000).toShort())
                effect.enabled = bass > 0
            }
        }
        val virt = p.getInt("virt", 0)
        virtualizer?.let { effect ->
            runCatching {
                effect.setStrength(virt.coerceIn(0, 1000).toShort())
                effect.enabled = virt > 0
            }
        }
        val preset = p.getInt("reverb", REVERB_NONE)
        reverb?.let { effect ->
            runCatching {
                effect.preset = preset.toShort()
                effect.enabled = preset != REVERB_NONE
            }
        }
    }

    private fun bell(freq: Float, center: Float, width: Float): Float {
        val x = (freq - center) / width
        return exp(-(x * x))
    }

    private fun publish() {
        val eq = equalizer
        val range = eq?.bandLevelRange
        val bands = if (eq == null) emptyList() else (0 until eq.numberOfBands.toInt()).map { idx ->
            val s = idx.toShort()
            EqBand(index = s, centerFreqHz = eq.getCenterFreq(s) / 1000, levelMb = eq.getBandLevel(s))
        }
        _state.value = EqualizerState(
            available = eq != null,
            enabled = eq?.enabled == true,
            minLevelMb = range?.get(0) ?: -1500,
            maxLevelMb = range?.get(1) ?: 1500,
            bands = bands,
            bassBoostAvailable = bassBoost != null,
            bassBoostStrength = runCatching { bassBoost?.roundedStrength?.toInt() }.getOrNull() ?: 0,
            virtualizerAvailable = virtualizer != null,
            virtualizerStrength = runCatching { virtualizer?.roundedStrength?.toInt() }.getOrNull() ?: 0,
            reverbAvailable = reverb != null,
            reverbPreset = runCatching { reverb?.preset?.toInt() }.getOrNull() ?: 0,
        )
    }
}
