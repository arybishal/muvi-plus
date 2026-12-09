package com.muvi.feature.downloader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muvi.designsystem.theme.MuviColors
import com.muvi.designsystem.theme.MuviSpacing
import com.muvi.feature.downloader.engine.DownloadPreset
import com.muvi.feature.downloader.engine.EngineSettings
import com.muvi.feature.downloader.engine.MediaEngine

/** Download settings: the engines, their update, speed, quality and the cookie jar. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EngineSettingsSheet(engine: MediaEngine, settings: EngineSettings, onDismiss: () -> Unit) {
    val tools by engine.tools.collectAsStateWithLifecycle()
    val hasCookies by engine.hasCookies.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MuviColors.Canvas) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = MuviSpacing.md)
                .padding(bottom = MuviSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Download settings", style = MaterialTheme.typography.titleMedium, color = MuviColors.TextPrimary)
            Text(
                "Engines: yt-dlp for videos and playlists, gallery-dl for photo posts, ffmpeg for merging and converting, aria2c for multi-connection transfers.",
                style = MaterialTheme.typography.bodySmall,
                color = MuviColors.TextSecondary,
            )

            Spacer(Modifier.height(6.dp))
            Text("Engines", style = MaterialTheme.typography.titleSmall, color = MuviColors.TextPrimary)
            tools.forEach { tool ->
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tool.name, style = MaterialTheme.typography.bodyMedium, color = MuviColors.TextPrimary)
                        Text(
                            listOfNotNull(tool.version, tool.state, tool.message).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (tool.state == "error") MuviColors.Danger else MuviColors.TextSecondary,
                        )
                    }
                }
            }
            OutlinedButton(onClick = { engine.updateTools(force = true) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                Text("Update download engine")
            }

            Spacer(Modifier.height(6.dp))
            Text("Speed", style = MaterialTheme.typography.titleSmall, color = MuviColors.TextPrimary)
            Text("Parallel downloads: ${settings.concurrency}", style = MaterialTheme.typography.bodyMedium, color = MuviColors.TextSecondary)
            Slider(
                value = settings.concurrency.toFloat(),
                onValueChange = { value -> engine.updateSettings { it.copy(concurrency = value.toInt()) } },
                valueRange = 1f..4f,
                steps = 2,
            )
            Text("Connections per download: ${settings.fragments}", style = MaterialTheme.typography.bodyMedium, color = MuviColors.TextSecondary)
            Slider(
                value = settings.fragments.toFloat(),
                onValueChange = { value -> engine.updateSettings { it.copy(fragments = value.toInt()) } },
                valueRange = 1f..16f,
                steps = 14,
            )
            SettingSwitch("Multi-connection transfers (aria2c)", settings.turbo) { value -> engine.updateSettings { it.copy(turbo = value) } }
            SettingSwitch("Download on Wi-Fi only", settings.wifiOnly) { value -> engine.updateSettings { it.copy(wifiOnly = value) } }
            SettingSwitch("Keep the engine up to date", settings.autoUpdate) { value -> engine.updateSettings { it.copy(autoUpdate = value) } }
            SettingSwitch("Organise downloads by site", settings.organization == "platform") { value ->
                engine.updateSettings { it.copy(organization = if (value) "platform" else "flat") }
            }

            Spacer(Modifier.height(6.dp))
            Text("Default quality", style = MaterialTheme.typography.titleSmall, color = MuviColors.TextPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DownloadPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = settings.defaultPreset == preset,
                        onClick = { engine.updateSettings { it.copy(defaultPreset = preset) } },
                        label = { Text(preset.label) },
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Text("Sign-in cookies", style = MaterialTheme.typography.titleSmall, color = MuviColors.TextPrimary)
            Text(
                if (hasCookies) "Cookies are loaded: private and members-only links use them." else "For private or login-only links, copy a Netscape cookies.txt file and paste it here.",
                style = MaterialTheme.typography.bodySmall,
                color = MuviColors.TextSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val text = clipboard.getText()?.text.orEmpty()
                    runCatching { engine.importCookies(text) }
                }, modifier = Modifier.weight(1f)) { Text("Paste cookies") }
                if (hasCookies) {
                    OutlinedButton(onClick = { engine.clearCookies() }, modifier = Modifier.weight(1f)) { Text("Clear") }
                }
            }

            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = { engine.clearHistory() }, modifier = Modifier.fillMaxWidth()) {
                Text("Clear finished downloads")
            }
            Text(
                "Removing a row never deletes the saved file. Delete removes the file itself.",
                style = MaterialTheme.typography.labelSmall,
                color = MuviColors.TextMuted,
            )
        }
    }
}

@Composable
private fun SettingSwitch(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyMedium, color = MuviColors.TextPrimary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
