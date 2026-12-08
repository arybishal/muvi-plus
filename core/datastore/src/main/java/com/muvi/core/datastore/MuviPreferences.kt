package com.muvi.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.muvi.core.model.FeatureFlags
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.muviDataStore by preferencesDataStore("muvi_settings")

class MuviPreferences(private val context: Context) {
    private val reducedEffects = booleanPreferencesKey("reduced_glass_effects")
    private val resumePlayback = booleanPreferencesKey("resume_playback")
    private val wifiOnlyDownloads = booleanPreferencesKey("wifi_only_downloads")
    private val experimentalExtractor = booleanPreferencesKey("enable_experimental_extractor")
    private val hlsDash = booleanPreferencesKey("enable_hls_dash")
    private val audioEqualizer = booleanPreferencesKey("enable_audio_equalizer")
    private val lyrics = booleanPreferencesKey("enable_lyrics")

    val reducedEffectsFlow: Flow<Boolean> = context.muviDataStore.data.map { it[reducedEffects] ?: false }
    val resumePlaybackFlow: Flow<Boolean> = context.muviDataStore.data.map { it[resumePlayback] ?: true }
    val wifiOnlyDownloadsFlow: Flow<Boolean> = context.muviDataStore.data.map { it[wifiOnlyDownloads] ?: false }
    val featureFlagsFlow: Flow<FeatureFlags> = context.muviDataStore.data.map { prefs ->
        FeatureFlags(
            enableExperimentalExtractor = prefs[experimentalExtractor] ?: false,
            enableHlsDash = prefs[hlsDash] ?: false,
            enableAudioEqualizer = prefs[audioEqualizer] ?: false,
            enableLyrics = prefs[lyrics] ?: false,
        )
    }

    suspend fun setReducedEffects(enabled: Boolean) { context.muviDataStore.edit { it[reducedEffects] = enabled } }
    suspend fun setResumePlayback(enabled: Boolean) { context.muviDataStore.edit { it[resumePlayback] = enabled } }
    suspend fun setWifiOnlyDownloads(enabled: Boolean) { context.muviDataStore.edit { it[wifiOnlyDownloads] = enabled } }
    suspend fun setFeatureFlags(flags: FeatureFlags) {
        context.muviDataStore.edit {
            it[experimentalExtractor] = flags.enableExperimentalExtractor
            it[hlsDash] = flags.enableHlsDash
            it[audioEqualizer] = flags.enableAudioEqualizer
            it[lyrics] = flags.enableLyrics
        }
    }
}
