package com.muvi.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.muvi.core.datastore.MuviPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Observable state of [UpdateController], shared by the launch popup and Settings. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val lastCheckEpochMs: Long) : UpdateState

    /** A newer release exists. [dismissed] hides the launch popup, not Settings. */
    data class Available(val release: AppRelease, val dismissed: Boolean = false) : UpdateState

    /** [progress] is 0..100, or -1 while the size is unknown. */
    data class Downloading(val release: AppRelease, val progress: Int) : UpdateState
    data class Installing(val release: AppRelease) : UpdateState

    /**
     * Something failed. When [release] is non-null the failure came from a
     * download/install attempt and the popup stays up so the user can retry;
     * check failures carry no release and are shown only where requested.
     */
    data class Failed(val message: String, val release: AppRelease? = null) : UpdateState
}

/**
 * Stateful app-update controller (DigiRoom/BFPT pattern): throttled silent
 * check on launch, persisted result, popup, in-app download + install.
 *
 * Create ONE instance at the app root and share it:
 * ```
 * val updateChecker = remember {
 *     UpdateController(context.applicationContext, container.preferences, BuildConfig.VERSION_NAME)
 * }
 * MuviUpdateHost(updateChecker)                       // silent check + popup
 * SettingsScreen(preferences = ..., updateController = updateController, ...)
 * ```
 */
class UpdateController(
    context: Context,
    private val preferences: MuviPreferences,
    val currentVersion: String,
    private val repo: String = AppUpdate.DEFAULT_REPO,
) {
    private val appContext = context.applicationContext
    private val mutex = Mutex()
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    /** Loads the persisted result of the last check into [state] (no network). */
    suspend fun restore() {
        if (_state.value !is UpdateState.Idle) return
        val saved = preferences.updateStateFlow.first()
        val version = saved.availableVersion
        _state.value = when {
            version != null && AppUpdate.isNewerVersion(version, currentVersion) ->
                UpdateState.Available(
                    release = AppRelease(
                        version = version,
                        notes = saved.availableNotes,
                        apkUrl = saved.availableApkUrl,
                        pageUrl = saved.availablePageUrl.ifBlank {
                            "https://github.com/$repo/releases/latest"
                        },
                        apkName = saved.availableApkName,
                    ),
                    dismissed = saved.dismissedVersion == version,
                )
            saved.lastCheckEpochMs > 0L -> UpdateState.UpToDate(saved.lastCheckEpochMs)
            else -> UpdateState.Idle
        }
    }

    /**
     * Silent launch check: returns the available release (for the popup) or
     * null. Skips the network when the last check is younger than
     * [minIntervalMs], never surfaces errors, and stays quiet for a version
     * the user already dismissed.
     */
    suspend fun checkOnLaunch(
        minIntervalMs: Long = DEFAULT_LAUNCH_CHECK_INTERVAL_MS,
    ): AppRelease? {
        restore()
        val saved = preferences.updateStateFlow.first()
        val fresh = System.currentTimeMillis() - saved.lastCheckEpochMs < minIntervalMs
        if (!fresh) {
            val before = _state.value
            checkNow()
            if (_state.value is UpdateState.Failed) _state.value = before
        }
        val available = _state.value as? UpdateState.Available ?: return null
        return if (available.dismissed) null else available.release
    }

    /** Manual check (Settings button). Always hits the network; failures land in [state]. */
    suspend fun checkNow(): AppRelease? = mutex.withLock {
        if (_state.value is UpdateState.Downloading) return null
        _state.value = UpdateState.Checking
        val result = AppUpdate.check(repo, currentVersion)
        result.fold(
            onSuccess = { release ->
                preferences.saveUpdateCheck(
                    checkedAtEpochMs = System.currentTimeMillis(),
                    availableVersion = release?.version,
                    notes = release?.notes ?: "",
                    apkUrl = release?.apkUrl ?: "",
                    apkName = release?.apkName ?: "",
                    pageUrl = release?.pageUrl ?: "",
                )
                _state.value = if (release == null) {
                    UpdateState.UpToDate(System.currentTimeMillis())
                } else {
                    val dismissed =
                        preferences.updateStateFlow.first().dismissedVersion == release.version
                    UpdateState.Available(release, dismissed = dismissed)
                }
                release
            },
            onFailure = { error ->
                _state.value = UpdateState.Failed(
                    error.message ?: "Couldn't check for updates. Check your connection.",
                )
                null
            },
        )
    }

    /**
     * Downloads [release] in-app (progress in [state]) and hands it to the
     * system installer. Opens the release page instead when there is no APK
     * asset, and the system permission screen when installs are not allowed yet.
     */
    suspend fun downloadAndInstall(release: AppRelease) {
        if (release.apkUrl.isBlank()) {
            runCatching {
                appContext.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(release.pageUrl))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.onFailure {
                _state.value = UpdateState.Failed("Couldn't open the release page.", release)
            }
            return
        }
        if (!AppUpdate.canInstallPackages(appContext)) {
            _state.value = UpdateState.Failed(
                "Allow MUVI Plus to install apps, then tap Download & install again.",
                release,
            )
            runCatching { AppUpdate.openInstallPermissionSettings(appContext) }
            return
        }
        mutex.withLock {
            _state.value = UpdateState.Downloading(release, -1)
            val result = AppUpdate.download(appContext, release) { progress ->
                _state.value = UpdateState.Downloading(release, progress)
            }
            result.fold(
                onSuccess = { file ->
                    _state.value = UpdateState.Installing(release)
                    runCatching { AppUpdate.install(appContext, file) }
                        .onSuccess {
                            // Installer is showing; keep the offer so a cancelled
                            // install can be retried from Settings/popup.
                            _state.value = UpdateState.Available(release)
                        }
                        .onFailure { error ->
                            _state.value = UpdateState.Failed(
                                error.message ?: "Couldn't start the installer.",
                                release,
                            )
                        }
                },
                onFailure = { error ->
                    _state.value = UpdateState.Failed(
                        error.message ?: "Download failed. Check your connection and retry.",
                        release,
                    )
                },
            )
        }
    }

    /** Hides the launch popup for this version (Settings still offers it). */
    suspend fun dismiss(release: AppRelease) {
        preferences.setDismissedUpdateVersion(release.version)
        val current = _state.value
        if (current is UpdateState.Available && current.release.version == release.version) {
            _state.value = current.copy(dismissed = true)
        } else if (current is UpdateState.Failed && current.release?.version == release.version) {
            _state.value = UpdateState.Available(release, dismissed = true)
        }
    }

    companion object {
        const val DEFAULT_LAUNCH_CHECK_INTERVAL_MS = 12L * 60 * 60 * 1000 // 12 hours
    }
}
