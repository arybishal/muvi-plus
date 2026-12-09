package com.muvi.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.muvi.core.model.FeatureFlags
import com.muvi.designsystem.components.MuviDivider
import com.muvi.designsystem.components.MuviGhostButton
import com.muvi.designsystem.components.MuviListRow
import com.muvi.designsystem.components.MuviSectionHeader
import com.muvi.designsystem.components.MuviSettingsToggleRow
import com.muvi.designsystem.components.MuviSurfaceCard
import com.muvi.designsystem.components.MuviTopBar
import com.muvi.designsystem.theme.MuviSpacing
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    reducedEffects: Boolean,
    onSetReducedEffects: (Boolean) -> Unit,
    resumePlayback: Boolean,
    onSetResumePlayback: (Boolean) -> Unit,
    wifiOnlyDownloads: Boolean,
    onSetWifiOnlyDownloads: (Boolean) -> Unit,
    featureFlags: FeatureFlags = FeatureFlags(),
    onSetFeatureFlags: (FeatureFlags) -> Unit = {},
    currentVersion: String = "0.1.0",
    updateRepo: String = "arybishal/muvi-plus",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var updateStatus by remember { mutableStateOf("Check GitHub for a newer version.") }
    var checking by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var available by remember { mutableStateOf<AppRelease?>(null) }
    var downloadProgress by remember { mutableStateOf(-1) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = MuviSpacing.md, vertical = MuviSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(MuviSpacing.md)
    ) {
        item { MuviTopBar("Settings", "Playback, downloads, flags, and app info") }

        item { MuviSectionHeader("Playback") }
        item {
            MuviSurfaceCard(padding = 0.dp) {
                MuviSettingsToggleRow(
                    title = "Resume video playback",
                    subtitle = "Continue local videos from the last saved position.",
                    checked = resumePlayback,
                    onCheckedChange = onSetResumePlayback
                )
                MuviDivider()
                Column(modifier = Modifier.padding(horizontal = MuviSpacing.md, vertical = 8.dp)) {
                    MuviListRow(Icons.Outlined.PlayCircle, "Playback engine", "Media3 ExoPlayer - background audio session")
                }
            }
        }

        item { MuviSectionHeader("Downloads") }
        item {
            MuviSurfaceCard(padding = 0.dp) {
                MuviSettingsToggleRow(
                    title = "Wi-Fi only downloads",
                    subtitle = "Block new direct downloads when not on Wi-Fi.",
                    checked = wifiOnlyDownloads,
                    onCheckedChange = onSetWifiOnlyDownloads
                )
                MuviDivider()
                Column(modifier = Modifier.padding(horizontal = MuviSpacing.md, vertical = 8.dp)) {
                    MuviListRow(Icons.Outlined.Storage, "Download destination", "App external Downloads directory")
                }
            }
        }

        item { MuviSectionHeader("Experimental & Advanced") }
        item {
            MuviSurfaceCard(padding = 0.dp) {
                MuviSettingsToggleRow(
                    title = "HLS / DASH streams",
                    subtitle = "Recognize .m3u8 and .mpd manifest links in extractor spike.",
                    checked = featureFlags.enableHlsDash,
                    onCheckedChange = { onSetFeatureFlags(featureFlags.copy(enableHlsDash = it)) }
                )
                MuviDivider()
                MuviSettingsToggleRow(
                    title = "Audio equalizer",
                    subtitle = "Show 5-band Equalizer controls in Music player.",
                    checked = featureFlags.enableAudioEqualizer,
                    onCheckedChange = { onSetFeatureFlags(featureFlags.copy(enableAudioEqualizer = it)) }
                )
                MuviDivider()
                MuviSettingsToggleRow(
                    title = "Synced lyrics (.lrc)",
                    subtitle = "Load local sidecar .lrc lyrics in Music player.",
                    checked = featureFlags.enableLyrics,
                    onCheckedChange = { onSetFeatureFlags(featureFlags.copy(enableLyrics = it)) }
                )
            }
        }

        item { MuviSectionHeader("Storage & Scanning") }
        item {
            MuviSurfaceCard(padding = 12.dp) {
                MuviListRow(Icons.Outlined.Storage, "Media library", "Local MediaStore video & audio scan + MUVI downloads")
            }
        }

        item { MuviSectionHeader("Appearance") }
        item {
            MuviSurfaceCard(padding = 0.dp) {
                MuviSettingsToggleRow(
                    title = "Reduced visual effects",
                    subtitle = "Use solid surfaces and disable transitions for lower-end devices.",
                    checked = reducedEffects,
                    onCheckedChange = onSetReducedEffects
                )
                MuviDivider()
                Column(modifier = Modifier.padding(horizontal = MuviSpacing.md, vertical = 8.dp)) {
                    MuviListRow(Icons.Outlined.Palette, "Theme", "Dark Cinematic (#090B10)")
                }
            }
        }

        item { MuviSectionHeader("App update") }
        item {
            MuviSurfaceCard(padding = 12.dp) {
                MuviListRow(Icons.Outlined.SystemUpdate, "Updates", "Current version $currentVersion")
                Spacer(Modifier.height(8.dp))
                Text(updateStatus, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))
                if (available == null) {
                    MuviGhostButton(onClick = {
                        if (checking) return@MuviGhostButton
                        checking = true
                        updateStatus = "Checking for updates..."
                        scope.launch {
                            val res = AppUpdate.check(updateRepo, currentVersion)
                            checking = false
                            res.onSuccess { rel ->
                                available = rel
                                updateStatus = if (rel == null) "You're on the latest version ($currentVersion)."
                                else "New version ${rel.version} is available.${if (rel.notes.isNotBlank()) "\n\n${rel.notes.take(300)}" else ""}"
                            }.onFailure { e ->
                                updateStatus = e.message ?: "Couldn't check for updates."
                            }
                        }
                    }) {
                        Text(if (checking) "Checking..." else "Check for updates")
                    }
                } else {
                    val rel = available!!
                    MuviGhostButton(onClick = {
                        if (downloading) return@MuviGhostButton
                        if (rel.apkUrl.isBlank()) {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rel.pageUrl)))
                            return@MuviGhostButton
                        }
                        downloading = true
                        downloadProgress = -1
                        updateStatus = "Downloading update ${rel.version}..."
                        scope.launch {
                            val res = AppUpdate.download(context, rel) { p -> downloadProgress = p }
                            downloading = false
                            res.onSuccess { file ->
                                updateStatus = "Download complete. Installing..."
                                runCatching { AppUpdate.install(context, file) }
                                    .onFailure { e -> updateStatus = e.message ?: "Couldn't start installer." }
                            }.onFailure { e ->
                                updateStatus = e.message ?: "Download failed."
                            }
                        }
                    }) {
                        Text(
                            when {
                                downloading && downloadProgress >= 0 -> "Downloading $downloadProgress%"
                                downloading -> "Downloading..."
                                rel.apkUrl.isBlank() -> "Open release page"
                                else -> "Download & install"
                            }
                        )
                    }
                }
            }
        }

        item { MuviSectionHeader("About") }
        item {
            MuviSurfaceCard(padding = 12.dp) {
                MuviListRow(Icons.Outlined.Security, "Privacy", "Local-first data. No DRM/cookie bypass.")
                MuviDivider()
                MuviListRow(Icons.Outlined.Info, "MUVI", "Version $currentVersion")
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}
