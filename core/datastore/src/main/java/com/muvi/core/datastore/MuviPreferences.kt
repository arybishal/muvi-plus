package com.muvi.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.muviDataStore by preferencesDataStore("muvi_settings")

/** Appearance settings snapshot (theme + accent + visual effects). */
data class AppearanceSettings(
    /** One of [MuviPreferences.THEME_SYSTEM]/LIGHT/DARK/AMOLED. */
    val themeMode: String = MuviPreferences.THEME_SYSTEM,
    /** Wallpaper-based dynamic accent (Android 12+). Off = MUVI orange accent. */
    val dynamicColor: Boolean = false,
    val reducedEffects: Boolean = false,
)

/** Playback settings snapshot for the video player. */
data class PlaybackSettings(
    val resumePlayback: Boolean = true,
    val backgroundPlay: Boolean = false,
    val doubleTapSeekSeconds: Int = MuviPreferences.DEFAULT_DOUBLE_TAP_SEEK_SECONDS,
    val rememberSpeedAspect: Boolean = true,
    /** One of [MuviPreferences.SUBTITLE_SMALL]/MEDIUM/LARGE. */
    val subtitleSize: String = MuviPreferences.SUBTITLE_MEDIUM,
)

/**
 * Persisted app-update state so the update prompt survives leaving Settings
 * and the silent launch check can be throttled.
 */
data class MuviUpdateState(
    val lastCheckEpochMs: Long = 0L,
    /** Newer version found by the last check, or null when up to date / never checked. */
    val availableVersion: String? = null,
    val availableNotes: String = "",
    val availableApkUrl: String = "",
    val availableApkName: String = "",
    val availablePageUrl: String = "",
    /** Version the user dismissed from the launch popup; manual check still offers it. */
    val dismissedVersion: String? = null,
)

/**
 * Single DataStore ("muvi_settings") for app preferences.
 *
 * Key names are stable: `reduced_glass_effects` and `resume_playback` predate
 * the overhaul and keep their exact names/defaults. New keys are additive.
 * Dead keys (Wi-Fi duplicate, HLS/DASH, equalizer, lyrics, experimental
 * extractor) were removed with their Settings UI; any values left in old
 * installs are simply ignored.
 */
class MuviPreferences(private val context: Context) {
    // Corrupt/old settings file must never crash launch: fall back to defaults.
    private val safeData = context.muviDataStore.data.catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
    // Appearance / onboarding
    private val themeMode = stringPreferencesKey("theme_mode")
    private val dynamicColor = booleanPreferencesKey("dynamic_color")
    private val reducedEffects = booleanPreferencesKey("reduced_glass_effects")
    private val onboardingDone = booleanPreferencesKey("onboarding_done")

    // Playback
    private val resumePlayback = booleanPreferencesKey("resume_playback")
    private val backgroundPlay = booleanPreferencesKey("background_play")
    private val doubleTapSeekSeconds = intPreferencesKey("double_tap_seek_seconds")
    private val rememberSpeedAspect = booleanPreferencesKey("remember_speed_aspect")
    private val subtitleSize = stringPreferencesKey("subtitle_size")

    // App update
    private val updateLastCheck = longPreferencesKey("update_last_check_epoch_ms")
    private val updateAvailableVersion = stringPreferencesKey("update_available_version")
    private val updateAvailableNotes = stringPreferencesKey("update_available_notes")
    private val updateAvailableApkUrl = stringPreferencesKey("update_available_apk_url")
    private val updateAvailableApkName = stringPreferencesKey("update_available_apk_name")
    private val updateAvailablePageUrl = stringPreferencesKey("update_available_page_url")
    private val updateDismissedVersion = stringPreferencesKey("update_dismissed_version")

    // ---- Appearance ----
    /** "system" / "light" / "dark" / "amoled"; defaults to "system" (follows the phone theme). */
    val themeModeFlow: Flow<String> = safeData.map { prefs ->
        prefs[themeMode]?.takeIf { it in THEME_MODES } ?: THEME_SYSTEM
    }
    val dynamicColorFlow: Flow<Boolean> =
        safeData.map { it[dynamicColor] ?: false }
    val reducedEffectsFlow: Flow<Boolean> =
        safeData.map { it[reducedEffects] ?: false }
    val onboardingDoneFlow: Flow<Boolean> =
        safeData.map { it[onboardingDone] ?: false }
    val appearanceFlow: Flow<AppearanceSettings> = safeData.map { prefs ->
        AppearanceSettings(
            themeMode = prefs[themeMode]?.takeIf { it in THEME_MODES } ?: THEME_SYSTEM,
            dynamicColor = prefs[dynamicColor] ?: false,
            reducedEffects = prefs[reducedEffects] ?: false,
        )
    }

    suspend fun setThemeMode(mode: String) {
        val value = mode.takeIf { it in THEME_MODES } ?: THEME_SYSTEM
        context.muviDataStore.edit { it[themeMode] = value }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.muviDataStore.edit { it[dynamicColor] = enabled }
    }

    suspend fun setReducedEffects(enabled: Boolean) {
        context.muviDataStore.edit { it[reducedEffects] = enabled }
    }

    suspend fun setOnboardingDone(done: Boolean) {
        context.muviDataStore.edit { it[onboardingDone] = done }
    }

    // ---- Playback ----
    val resumePlaybackFlow: Flow<Boolean> =
        safeData.map { it[resumePlayback] ?: true }
    val backgroundPlayFlow: Flow<Boolean> =
        safeData.map { it[backgroundPlay] ?: false }
    val doubleTapSeekSecondsFlow: Flow<Int> = safeData.map { prefs ->
        (prefs[doubleTapSeekSeconds] ?: DEFAULT_DOUBLE_TAP_SEEK_SECONDS)
            .takeIf { it in DOUBLE_TAP_SEEK_OPTIONS }
            ?: DEFAULT_DOUBLE_TAP_SEEK_SECONDS
    }
    val rememberSpeedAspectFlow: Flow<Boolean> =
        safeData.map { it[rememberSpeedAspect] ?: true }
    /** "small" / "medium" / "large"; defaults to "medium". */
    val subtitleSizeFlow: Flow<String> = safeData.map { prefs ->
        prefs[subtitleSize]?.takeIf { it in SUBTITLE_SIZES } ?: SUBTITLE_MEDIUM
    }
    val playbackSettingsFlow: Flow<PlaybackSettings> = safeData.map { prefs ->
        PlaybackSettings(
            resumePlayback = prefs[resumePlayback] ?: true,
            backgroundPlay = prefs[backgroundPlay] ?: false,
            doubleTapSeekSeconds = (prefs[doubleTapSeekSeconds]
                ?: DEFAULT_DOUBLE_TAP_SEEK_SECONDS)
                .takeIf { it in DOUBLE_TAP_SEEK_OPTIONS }
                ?: DEFAULT_DOUBLE_TAP_SEEK_SECONDS,
            rememberSpeedAspect = prefs[rememberSpeedAspect] ?: true,
            subtitleSize = prefs[subtitleSize]?.takeIf { it in SUBTITLE_SIZES }
                ?: SUBTITLE_MEDIUM,
        )
    }

    suspend fun setResumePlayback(enabled: Boolean) {
        context.muviDataStore.edit { it[resumePlayback] = enabled }
    }

    suspend fun setBackgroundPlay(enabled: Boolean) {
        context.muviDataStore.edit { it[backgroundPlay] = enabled }
    }

    suspend fun setDoubleTapSeekSeconds(seconds: Int) {
        val value = seconds.takeIf { it in DOUBLE_TAP_SEEK_OPTIONS }
            ?: DEFAULT_DOUBLE_TAP_SEEK_SECONDS
        context.muviDataStore.edit { it[doubleTapSeekSeconds] = value }
    }

    suspend fun setRememberSpeedAspect(enabled: Boolean) {
        context.muviDataStore.edit { it[rememberSpeedAspect] = enabled }
    }

    suspend fun setSubtitleSize(size: String) {
        val value = size.takeIf { it in SUBTITLE_SIZES } ?: SUBTITLE_MEDIUM
        context.muviDataStore.edit { it[subtitleSize] = value }
    }

    // ---- App update ----
    val updateStateFlow: Flow<MuviUpdateState> = safeData.map { prefs ->
        MuviUpdateState(
            lastCheckEpochMs = prefs[updateLastCheck] ?: 0L,
            availableVersion = prefs[updateAvailableVersion],
            availableNotes = prefs[updateAvailableNotes] ?: "",
            availableApkUrl = prefs[updateAvailableApkUrl] ?: "",
            availableApkName = prefs[updateAvailableApkName] ?: "",
            availablePageUrl = prefs[updateAvailablePageUrl] ?: "",
            dismissedVersion = prefs[updateDismissedVersion],
        )
    }

    /** Records a completed check. Pass [availableVersion] = null when up to date. */
    suspend fun saveUpdateCheck(
        checkedAtEpochMs: Long,
        availableVersion: String?,
        notes: String = "",
        apkUrl: String = "",
        apkName: String = "",
        pageUrl: String = "",
    ) {
        context.muviDataStore.edit { prefs ->
            prefs[updateLastCheck] = checkedAtEpochMs
            if (availableVersion == null) {
                prefs.remove(updateAvailableVersion)
                prefs.remove(updateAvailableNotes)
                prefs.remove(updateAvailableApkUrl)
                prefs.remove(updateAvailableApkName)
                prefs.remove(updateAvailablePageUrl)
            } else {
                prefs[updateAvailableVersion] = availableVersion
                prefs[updateAvailableNotes] = notes
                prefs[updateAvailableApkUrl] = apkUrl
                prefs[updateAvailableApkName] = apkName
                prefs[updateAvailablePageUrl] = pageUrl
            }
        }
    }

    suspend fun setDismissedUpdateVersion(version: String?) {
        context.muviDataStore.edit { prefs ->
            if (version == null) prefs.remove(updateDismissedVersion)
            else prefs[updateDismissedVersion] = version
        }
    }

    companion object {
        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"
        const val THEME_AMOLED = "amoled"
        val THEME_MODES = listOf(THEME_SYSTEM, THEME_LIGHT, THEME_DARK, THEME_AMOLED)

        const val SUBTITLE_SMALL = "small"
        const val SUBTITLE_MEDIUM = "medium"
        const val SUBTITLE_LARGE = "large"
        val SUBTITLE_SIZES = listOf(SUBTITLE_SMALL, SUBTITLE_MEDIUM, SUBTITLE_LARGE)

        /** Player multiplies its default subtitle text size by this factor. */
        fun subtitleScale(size: String): Float = when (size) {
            SUBTITLE_SMALL -> 0.85f
            SUBTITLE_LARGE -> 1.25f
            else -> 1.0f
        }

        const val DEFAULT_DOUBLE_TAP_SEEK_SECONDS = 10
        val DOUBLE_TAP_SEEK_OPTIONS = listOf(5, 10, 15, 20, 30)
    }
}
