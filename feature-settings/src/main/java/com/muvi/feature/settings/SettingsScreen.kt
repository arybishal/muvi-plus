package com.muvi.feature.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muvi.core.datastore.MuviPreferences
import com.muvi.designsystem.backdrop.recordGlassContent
import com.muvi.designsystem.components.MuviGlassSwitch
import com.muvi.designsystem.components.MuviDivider
import com.muvi.designsystem.components.MuviLogo
import com.muvi.designsystem.components.MuviGhostButton
import com.muvi.designsystem.components.MuviPrimaryButton
import com.muvi.designsystem.components.MuviSectionHeader
import com.muvi.designsystem.components.MuviSurfaceCard
import com.muvi.designsystem.components.MuviTopBar
import com.muvi.designsystem.theme.MuviColors
import com.muvi.designsystem.theme.MuviRadius
import com.muvi.designsystem.theme.MuviSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Summary of the download-engine settings, shown in Settings → Downloads.
 * The engine settings themselves live in feature-downloader; the coordinator
 * fills this from the engine and wires [SettingsScreen]'s
 * onOpenDownloadSettings to open that sheet/screen.
 */
data class DownloadSettingsSummary(
    val defaultQuality: String,
    val wifiOnly: Boolean,
    val destinationLabel: String,
)

/**
 * Settings tab: Appearance, Downloads, Playback, Library & storage,
 * App update, About, Creator (last). Every control is wired to
 * [MuviPreferences] or to a real callback/intent — no dead toggles.
 *
 * Preferred wiring: pass [preferences] (flows are read inside) plus the
 * three callbacks. [reducedEffects]/[resumePlayback] and their setters are
 * kept for signature compatibility with the old call site; when
 * [preferences] is provided it is the source of truth for those too.
 * [updateController] can be shared with the app root so the launch popup
 * and this screen show the same update state.
 */
@Composable
fun SettingsScreen(
    backdrop: com.muvi.designsystem.backdrop.GlassBackdrop? = null,
    reducedEffects: Boolean = false,
    onSetReducedEffects: (Boolean) -> Unit = {},
    resumePlayback: Boolean = true,
    onSetResumePlayback: (Boolean) -> Unit = {},
    currentVersion: String = "0.1.0",
    updateRepo: String = AppUpdate.DEFAULT_REPO,
    preferences: MuviPreferences? = null,
    onOpenDownloadSettings: () -> Unit = {},
    onRescanLibrary: () -> Unit = {},
    onClearDownloadHistory: () -> Unit = {},
    downloadSummary: DownloadSettingsSummary? = null,
    downloadsDir: File? = null,
    updateController: UpdateController? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fallbackPrefs = remember(context) { MuviPreferences(context.applicationContext) }
    val prefs = preferences ?: fallbackPrefs
    val fallbackController = remember(prefs, currentVersion, updateRepo) {
        UpdateController(context.applicationContext, prefs, currentVersion, updateRepo)
    }
    val controller = updateController ?: fallbackController
    LaunchedEffect(controller) { controller.restore() }

    val themeMode by prefs.themeModeFlow.collectAsStateWithLifecycle(
        initialValue = MuviPreferences.THEME_SYSTEM,
    )
    val dynamicColor by prefs.dynamicColorFlow.collectAsStateWithLifecycle(initialValue = false)
    val reduced by prefs.reducedEffectsFlow.collectAsStateWithLifecycle(
        initialValue = reducedEffects,
    )
    val resume by prefs.resumePlaybackFlow.collectAsStateWithLifecycle(
        initialValue = resumePlayback,
    )
    val backgroundPlay by prefs.backgroundPlayFlow.collectAsStateWithLifecycle(initialValue = false)
    val seekSeconds by prefs.doubleTapSeekSecondsFlow.collectAsStateWithLifecycle(
        initialValue = MuviPreferences.DEFAULT_DOUBLE_TAP_SEEK_SECONDS,
    )
    val rememberSpeedAspect by prefs.rememberSpeedAspectFlow.collectAsStateWithLifecycle(
        initialValue = true,
    )
    val subtitleSize by prefs.subtitleSizeFlow.collectAsStateWithLifecycle(
        initialValue = MuviPreferences.SUBTITLE_MEDIUM,
    )
    val updateState by controller.state.collectAsStateWithLifecycle()

    var libraryFeedback by remember { mutableStateOf<String?>(null) }
    var showClearHistoryConfirm by remember { mutableStateOf(false) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }
    var storageRefreshTick by remember { mutableIntStateOf(0) }

    val effectiveDownloadsDir = downloadsDir
        ?: context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        ?: File(context.filesDir, "Download")
    val storageSizes by produceState<Pair<Long, Long>?>(null, storageRefreshTick) {
        value = withContext(Dispatchers.IO) {
            dirSizeBytes(effectiveDownloadsDir) to dirSizeBytes(context.cacheDir)
        }
    }

    fun openUrl(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure {
                Toast.makeText(context, "Couldn't open link", Toast.LENGTH_SHORT).show()
            }
    }

    // Fixed top bar like Videos/Library; only the settings list below scrolls.
    Column(modifier = modifier.fillMaxSize()
        .then(if (backdrop != null) Modifier.recordGlassContent(backdrop) else Modifier)) {
        Box(
            modifier = Modifier.fillMaxWidth()
                .padding(horizontal = MuviSpacing.md, vertical = MuviSpacing.sm),
        ) {
            MuviTopBar("Settings", "Appearance, downloads, playback and more")
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = MuviSpacing.md, end = MuviSpacing.md, top = MuviSpacing.sm, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(MuviSpacing.md),
        ) {

        // ---------- Appearance ----------
        item(key = "header-Appearance", contentType = "header") { MuviSectionHeader("Appearance") }
        item(key = "card-1", contentType = "card") {
            MuviSurfaceCard(padding = 0.dp) {
                ChoiceRow(
                    icon = Icons.Outlined.DarkMode,
                    title = "Theme",
                    subtitle = "System follows your phone theme. Dark is cinema black with orange; AMOLED is true black.",
                    options = THEME_OPTIONS,
                    selected = themeMode,
                    onSelect = { scope.launch { prefs.setThemeMode(it) } },
                )
                MuviDivider()
                ToggleRow(
                    icon = Icons.Outlined.ColorLens,
                    title = "Dynamic color",
                    subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        "Use wallpaper colors in light mode. Dark stays cinema black/orange."
                    } else {
                        "Needs Android 12 or newer."
                    },
                    checked = dynamicColor,
                    enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                    onCheckedChange = { scope.launch { prefs.setDynamicColor(it) } },
                )
                MuviDivider()
                ToggleRow(
                    icon = Icons.Outlined.AutoAwesome,
                    title = "Reduce visual effects",
                    subtitle = "Less blur and animation; easier on the battery.",
                    checked = reduced,
                    onCheckedChange = { enabled ->
                        onSetReducedEffects(enabled)
                        scope.launch { prefs.setReducedEffects(enabled) }
                    },
                )
            }
        }

        // ---------- Downloads ----------
        item(key = "header-Downloads", contentType = "header") { MuviSectionHeader("Downloads") }
        item(key = "card-2", contentType = "card") {
            MuviSurfaceCard(padding = 0.dp) {
                if (downloadSummary != null) {
                    NavRow(
                        icon = Icons.Outlined.HighQuality,
                        title = "Default quality",
                        subtitle = downloadSummary.defaultQuality,
                        onClick = onOpenDownloadSettings,
                    )
                    MuviDivider()
                    NavRow(
                        icon = Icons.Outlined.Wifi,
                        title = "Wi-Fi only downloads",
                        subtitle = if (downloadSummary.wifiOnly) "On" else "Off",
                        onClick = onOpenDownloadSettings,
                    )
                    MuviDivider()
                    NavRow(
                        icon = Icons.Outlined.Folder,
                        title = "Download destination",
                        subtitle = downloadSummary.destinationLabel,
                        onClick = onOpenDownloadSettings,
                    )
                    MuviDivider()
                }
                NavRow(
                    icon = Icons.Outlined.Download,
                    title = "Download settings",
                    subtitle = "Quality, speed, engine, cookies and more",
                    onClick = onOpenDownloadSettings,
                )
            }
        }

        // ---------- Playback ----------
        item(key = "header-Playback", contentType = "header") { MuviSectionHeader("Playback") }
        item(key = "card-3", contentType = "card") {
            MuviSurfaceCard(padding = 0.dp) {
                ToggleRow(
                    title = "Resume playback",
                    subtitle = "Continue videos from the last saved position.",
                    checked = resume,
                    onCheckedChange = { enabled ->
                        onSetResumePlayback(enabled)
                        scope.launch { prefs.setResumePlayback(enabled) }
                    },
                )
                MuviDivider()
                ToggleRow(
                    title = "Background play",
                    subtitle = "Keep audio playing when you leave the app.",
                    checked = backgroundPlay,
                    onCheckedChange = { scope.launch { prefs.setBackgroundPlay(it) } },
                )
                MuviDivider()
                ToggleRow(
                    title = "Remember speed & aspect",
                    subtitle = "Keep each video's playback speed and aspect ratio.",
                    checked = rememberSpeedAspect,
                    onCheckedChange = { scope.launch { prefs.setRememberSpeedAspect(it) } },
                )
                MuviDivider()
                ChoiceRow(
                    title = "Double-tap seek",
                    subtitle = "Jump forward or back by this much.",
                    options = SEEK_OPTIONS,
                    selected = seekSeconds.toString(),
                    onSelect = {
                        scope.launch { prefs.setDoubleTapSeekSeconds(it.toInt()) }
                    },
                )
                MuviDivider()
                ChoiceRow(
                    title = "Subtitle size",
                    subtitle = "Text size for subtitles in the player.",
                    options = SUBTITLE_OPTIONS,
                    selected = subtitleSize,
                    onSelect = { scope.launch { prefs.setSubtitleSize(it) } },
                )
            }
        }

        // ---------- Library & storage ----------
        item(key = "header-Library & storage", contentType = "header") { MuviSectionHeader("Library & storage") }
        item(key = "card-4", contentType = "card") {
            MuviSurfaceCard(padding = 0.dp) {
                NavRow(
                    icon = Icons.Outlined.Refresh,
                    title = "Rescan library",
                    subtitle = "Look for new videos on this device.",
                    onClick = {
                        onRescanLibrary()
                        libraryFeedback = "Library rescan started."
                    },
                )
                MuviDivider()
                InfoRow(
                    icon = Icons.Outlined.Storage,
                    title = "Storage used by downloads",
                    subtitle = storageSizes?.let { formatBytes(it.first) }
                        ?: "Calculating…",
                )
                MuviDivider()
                NavRow(
                    icon = Icons.Outlined.History,
                    title = "Clear download history",
                    subtitle = "Removes the list only; downloaded files stay.",
                    onClick = { showClearHistoryConfirm = true },
                )
                MuviDivider()
                NavRow(
                    icon = Icons.Outlined.DeleteSweep,
                    title = "Clear cache",
                    subtitle = storageSizes?.let { "Cache is using ${formatBytes(it.second)}." }
                        ?: "Frees temporary files.",
                    onClick = { showClearCacheConfirm = true },
                )
                libraryFeedback?.let { feedback ->
                    MuviDivider()
                    Text(
                        feedback,
                        style = MaterialTheme.typography.bodySmall,
                        color = MuviColors.TextSecondary,
                        modifier = Modifier.padding(
                            horizontal = MuviSpacing.md,
                            vertical = 10.dp,
                        ),
                    )
                }
            }
        }

        // ---------- App update ----------
        item(key = "header-App update", contentType = "header") { MuviSectionHeader("App update") }
        item(key = "card-5", contentType = "card") {
            MuviSurfaceCard(padding = MuviSpacing.md) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Outlined.SystemUpdate)
                    Spacer(Modifier.width(MuviSpacing.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "MUVI Plus $currentVersion",
                            style = MaterialTheme.typography.titleMedium,
                            color = MuviColors.TextPrimary,
                        )
                        Text(
                            updateStatusText(updateState, currentVersion),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (updateState is UpdateState.Failed) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MuviColors.TextSecondary
                            },
                        )
                    }
                }
                val downloading = updateState as? UpdateState.Downloading
                if (downloading != null) {
                    Spacer(Modifier.height(12.dp))
                    if (downloading.progress >= 0) {
                        LinearProgressIndicator(
                            progress = { downloading.progress / 100f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
                Spacer(Modifier.height(12.dp))
                val availableRelease = when (val s = updateState) {
                    is UpdateState.Available -> s.release
                    is UpdateState.Failed -> s.release
                    else -> null
                }
                if (availableRelease != null) {
                    MuviPrimaryButton(
                        onClick = {
                            scope.launch { controller.downloadAndInstall(availableRelease) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (availableRelease.apkUrl.isBlank()) {
                                "Open release page"
                            } else {
                                "Download & install ${availableRelease.version}"
                            },
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    MuviGhostButton(
                        text = "Check again",
                        onClick = { scope.launch { controller.checkNow() } },
                    )
                } else {
                    MuviPrimaryButton(
                        onClick = { scope.launch { controller.checkNow() } },
                        enabled = updateState !is UpdateState.Checking &&
                            updateState !is UpdateState.Downloading &&
                            updateState !is UpdateState.Installing,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (updateState is UpdateState.Checking) {
                                "Checking…"
                            } else {
                                "Check for updates"
                            },
                        )
                    }
                }
            }
        }

        // ---------- About ----------
        item(key = "header-About", contentType = "header") { MuviSectionHeader("About") }
        item(key = "card-6", contentType = "card") {
            MuviSurfaceCard(padding = 0.dp) {
                Row(
                    modifier = Modifier.padding(horizontal = MuviSpacing.md, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MuviLogo(size = 52.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("MUVI Plus", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Version $currentVersion · Download it. Watch it. Yours.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MuviColors.TextSecondary,
                        )
                    }
                }
                MuviDivider()
                InfoRow(
                    icon = Icons.Outlined.Info,
                    title = "MUVI Plus",
                    subtitle = "Version $currentVersion · Download it. Watch it. Yours.",
                )
                MuviDivider()
                NavRow(
                    icon = Icons.Outlined.PrivacyTip,
                    title = "Privacy policy",
                    subtitle = "Local-first. No accounts, no tracking.",
                    onClick = { showPrivacy = !showPrivacy },
                )
                if (showPrivacy) {
                    Text(
                        PRIVACY_POLICY_TEXT,
                        style = MaterialTheme.typography.bodySmall,
                        color = MuviColors.TextSecondary,
                        modifier = Modifier.padding(
                            horizontal = MuviSpacing.md,
                            vertical = 10.dp,
                        ),
                    )
                }
                MuviDivider()
                NavRow(
                    icon = Icons.Outlined.Description,
                    title = "Licenses & credits",
                    subtitle = "Open-source components used by MUVI Plus",
                    onClick = { showLicenses = !showLicenses },
                )
                if (showLicenses) {
                    Text(
                        LICENSES_TEXT,
                        style = MaterialTheme.typography.bodySmall,
                        color = MuviColors.TextSecondary,
                        modifier = Modifier.padding(
                            horizontal = MuviSpacing.md,
                            vertical = 10.dp,
                        ),
                    )
                }
            }
        }

        // ---------- Creator (always last) ----------
        item(key = "header-Creator", contentType = "header") { MuviSectionHeader("Creator") }
        item(key = "card-7", contentType = "card") {
            MuviSurfaceCard(padding = 0.dp) {
                InfoRow(
                    icon = Icons.Outlined.Person,
                    title = "Bishal Aryal",
                    subtitle = "Creator of MUVI Plus",
                )
                MuviDivider()
                NavRow(
                    icon = Icons.Outlined.Language,
                    title = "bishalaryal.com.np",
                    subtitle = "Website",
                    external = true,
                    onClick = { openUrl("https://bishalaryal.com.np") },
                )
                MuviDivider()
                NavRow(
                    icon = Icons.Outlined.Email,
                    title = "mail@bishalaryal.com.np",
                    subtitle = "Email",
                    external = true,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_SENDTO,
                                    Uri.parse("mailto:mail@bishalaryal.com.np"),
                                ),
                            )
                        }.onFailure {
                            Toast.makeText(
                                context,
                                "No email app found",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                )
                MuviDivider()
                NavRow(
                    icon = Icons.Outlined.Coffee,
                    title = "Buy me a coffee",
                    subtitle = "Help me grow this project",
                    external = true,
                    onClick = { openUrl("https://paypal.me/vishalaryal") },
                )
                MuviDivider()
                NavRow(
                    icon = Icons.Outlined.Star,
                    title = "Give a star on GitHub",
                    subtitle = "arybishal/muvi-plus",
                    external = true,
                    onClick = { openUrl("https://github.com/arybishal/muvi-plus") },
                )
            }
        }

        item(key = "bottom-spacer", contentType = "spacer") { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showClearHistoryConfirm) {
        AlertDialog(
            onDismissRequest = { showClearHistoryConfirm = false },
            title = { Text("Clear download history?") },
            text = {
                Text("The download list will be cleared. Downloaded files stay on your device.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearHistoryConfirm = false
                    onClearDownloadHistory()
                    libraryFeedback = "Download history cleared."
                    storageRefreshTick++
                }) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showClearCacheConfirm) {
        AlertDialog(
            onDismissRequest = { showClearCacheConfirm = false },
            title = { Text("Clear cache?") },
            text = {
                Text("Temporary files (thumbnails, update downloads) will be deleted.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearCacheConfirm = false
                    scope.launch {
                        val freed = withContext(Dispatchers.IO) {
                            clearDirectoryContents(context.cacheDir)
                        }
                        libraryFeedback = "Cache cleared (${formatBytes(freed)} freed)."
                        storageRefreshTick++
                    }
                }) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

// Stable option lists: allocated once, so ChoiceRow never sees a new list identity
// on recomposition while scrolling (scroll jitter fix).
private val THEME_OPTIONS = listOf(
    MuviPreferences.THEME_SYSTEM to "System",
    MuviPreferences.THEME_LIGHT to "Light",
    MuviPreferences.THEME_DARK to "Dark",
    MuviPreferences.THEME_AMOLED to "AMOLED",
)
private val SEEK_OPTIONS = MuviPreferences.DOUBLE_TAP_SEEK_OPTIONS.map { it.toString() to "${it}s" }
private val SUBTITLE_OPTIONS = listOf(
    MuviPreferences.SUBTITLE_SMALL to "Small",
    MuviPreferences.SUBTITLE_MEDIUM to "Medium",
    MuviPreferences.SUBTITLE_LARGE to "Large",
)

private val PRIVACY_POLICY_TEXT = """
MUVI Plus privacy policy (in-app, v1.0.29)

Local-first: MUVI Plus has no accounts and no analytics or advertising SDKs. Your library, playlists, watch progress, settings and download history are stored only on this device.

Network use: the app connects to the internet only for features you start — downloading media from links you paste, checking GitHub for app updates, searching subtitles online (opens your browser), and connecting to LAN servers (SMB/FTP/SFTP/DLNA) you add. Cleartext HTTP is scoped to local-network hosts; internet traffic uses HTTPS.

Saved server passwords are encrypted with an Android Keystore-backed key and are excluded from cloud backup and device transfer, together with the app database and settings.

Permissions are requested in context (media, notifications, install updates) and can be denied or revoked in Android settings; the related feature then simply stays off.

Deleting the app deletes its local data. Downloaded files in shared storage remain until you delete them.

Contact: mail@bishalaryal.com.np
""".trimIndent()

private const val LICENSES_TEXT =
    "MUVI Plus is built with open-source components:\n\n" +
        "• libVLC — LGPL-2.1-or-later (VideoLAN). Source: videolan.org\n" +
        "• yt-dlp — Unlicense (public domain). Bundled builds include Python " +
        "(PSF License) and other components under their own licenses.\n" +
        "• FFmpeg — LGPL-2.1-or-later, with GPL components in some builds. " +
        "Source: ffmpeg.org\n" +
        "• aria2 — GPL-2.0-or-later.\n\n" +
        "Each component's license text and source offer apply to that component."

private fun updateStatusText(state: UpdateState, currentVersion: String): String =
    when (state) {
        is UpdateState.Idle -> "Check GitHub for a newer version."
        is UpdateState.Checking -> "Checking for updates…"
        is UpdateState.UpToDate -> {
            val whenText = SimpleDateFormat("d MMM, h:mm a", Locale.getDefault())
                .format(Date(state.lastCheckEpochMs))
            "You're on the latest version. Last checked $whenText."
        }
        is UpdateState.Available ->
            "Version ${state.release.version} is available (you have $currentVersion)."
        is UpdateState.Downloading ->
            if (state.progress >= 0) {
                "Downloading ${state.release.version}… ${state.progress}%"
            } else {
                "Downloading ${state.release.version}…"
            }
        is UpdateState.Installing -> "Download complete. Opening installer…"
        is UpdateState.Failed -> state.message
    }

private fun dirSizeBytes(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    return runCatching {
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)
}

/** Deletes everything inside [dir]; returns bytes freed. */
private fun clearDirectoryContents(dir: File): Long {
    var freed = 0L
    dir.listFiles()?.forEach { child ->
        freed += dirSizeBytes(child)
        runCatching { child.deleteRecursively() }
    }
    return freed
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = "B"
    for (next in units) {
        value /= 1024
        unit = next
        if (value < 1024) break
    }
    return if (value >= 100) "%.0f %s".format(value, unit)
    else "%.1f %s".format(value, unit)
}

// ---------- Rows ----------

@Composable
private fun IconBadge(icon: ImageVector) {
    Surface(
        shape = RoundedCornerShape(MuviRadius.sm),
        color = MuviColors.AccentContainer,
        modifier = Modifier.size(40.dp),
    ) {
        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = null,
                tint = MuviColors.Accent,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = MuviSpacing.md, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            IconBadge(icon)
            Spacer(Modifier.width(MuviSpacing.md))
        }
        Column(modifier = Modifier.weight(1f).padding(end = MuviSpacing.md)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) MuviColors.TextPrimary else MuviColors.TextMuted,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MuviColors.TextSecondary,
            )
        }
        MuviGlassSwitch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun NavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    external: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = MuviSpacing.md, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon)
        Spacer(Modifier.width(MuviSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MuviColors.TextPrimary,
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MuviColors.TextSecondary,
                )
            }
        }
        Icon(
            if (external) Icons.AutoMirrored.Outlined.OpenInNew
            else Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = MuviColors.TextMuted,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun InfoRow(icon: ImageVector, title: String, subtitle: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MuviSpacing.md, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon)
        Spacer(Modifier.width(MuviSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MuviColors.TextPrimary,
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MuviColors.TextSecondary,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceRow(
    title: String,
    subtitle: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    icon: ImageVector? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MuviSpacing.md, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                IconBadge(icon)
                Spacer(Modifier.width(MuviSpacing.md))
            }
            Column {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MuviColors.TextPrimary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MuviColors.TextSecondary,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        // One equal-weight row: all options always fit on a single line (no wrapping),
        // even System/Light/Dark/AMOLED on a ~360dp phone.
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            options.forEach { (value, label) ->
                val isSelected = value == selected
                Surface(
                    shape = RoundedCornerShape(MuviRadius.pill),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier.weight(1f).clickable { onSelect(value) },
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MuviColors.TextSecondary
                        },
                        maxLines = 1,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}
