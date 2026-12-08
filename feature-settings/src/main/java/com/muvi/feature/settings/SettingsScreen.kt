package com.muvi.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.muvi.core.model.FeatureFlags
import com.muvi.designsystem.components.MuviGlassCard
import com.muvi.designsystem.components.MuviListRow
import com.muvi.designsystem.components.MuviSectionHeader
import com.muvi.designsystem.components.MuviSectionTitle
import com.muvi.designsystem.theme.MuviColors
import com.muvi.designsystem.theme.MuviSpacing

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
    modifier: Modifier = Modifier
) {
    LazyColumn(modifier = modifier.fillMaxSize().padding(horizontal = MuviSpacing.md), verticalArrangement = Arrangement.spacedBy(MuviSpacing.md)) {
        item { Spacer(Modifier.height(MuviSpacing.sm)) }
        item { MuviSectionTitle("Settings", "Control appearance, playback, downloads, and privacy.") }
        item { MuviSectionHeader("Appearance") }
        item {
            MuviGlassCard {
                SettingToggle("Reduced glass effects", "Use simpler surfaces for better performance or accessibility.", reducedEffects, onSetReducedEffects)
            }
        }
        item { MuviSectionHeader("Playback & downloads") }
        item {
            MuviGlassCard {
                SettingToggle("Resume video playback", "Continue local videos from the last saved position.", resumePlayback, onSetResumePlayback)
                Spacer(Modifier.height(MuviSpacing.md))
                SettingToggle("Wi-Fi only downloads", "Block new direct downloads when not on Wi-Fi.", wifiOnlyDownloads, onSetWifiOnlyDownloads)
            }
        }
        item { MuviSectionHeader("Experimental & Advanced (Beta)") }
        item {
            MuviGlassCard {
                SettingToggle(
                    "Extractor adapters",
                    "Enable compliant metadata extraction adapters before direct download.",
                    featureFlags.enableExperimentalExtractor
                ) { onSetFeatureFlags(featureFlags.copy(enableExperimentalExtractor = it)) }
                Spacer(Modifier.height(MuviSpacing.md))
                SettingToggle(
                    "HLS / DASH streams",
                    "Recognize .m3u8 and .mpd manifest links in extractor spike.",
                    featureFlags.enableHlsDash
                ) { onSetFeatureFlags(featureFlags.copy(enableHlsDash = it)) }
                Spacer(Modifier.height(MuviSpacing.md))
                SettingToggle(
                    "Audio equalizer",
                    "Show 5-band Equalizer controls in Music player.",
                    featureFlags.enableAudioEqualizer
                ) { onSetFeatureFlags(featureFlags.copy(enableAudioEqualizer = it)) }
                Spacer(Modifier.height(MuviSpacing.md))
                SettingToggle(
                    "Synced lyrics (.lrc)",
                    "Load local sidecar .lrc lyrics in Music player.",
                    featureFlags.enableLyrics
                ) { onSetFeatureFlags(featureFlags.copy(enableLyrics = it)) }
            }
        }
        item { MuviSectionHeader("App sections") }
        item {
            MuviGlassCard {
                MuviListRow(Icons.Outlined.Palette, "Playback & UI", "Local video/music playback with dark glass UI")
                MuviListRow(Icons.Outlined.Storage, "Downloads & storage", "Direct downloads to app storage; library scan active")
                MuviListRow(Icons.Outlined.Notifications, "Notifications", "Music playback + download foreground notifications")
                MuviListRow(Icons.Outlined.Security, "Privacy", "Local-first data. No DRM/cookie bypass.")
                MuviListRow(Icons.Outlined.Info, "About MUVI", "Version 0.1.0 (Step 7 hardening)")
            }
        }
        item { Spacer(Modifier.height(120.dp)) }
    }
}

@Composable
private fun SettingToggle(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = MuviColors.TextPrimary)
            Spacer(Modifier.height(MuviSpacing.xs))
            Text(subtitle, color = MuviColors.TextSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, colors = SwitchDefaults.colors(checkedThumbColor = MuviColors.Canvas, checkedTrackColor = MuviColors.Accent))
    }
}
