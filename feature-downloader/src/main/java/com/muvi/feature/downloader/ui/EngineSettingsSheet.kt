package com.muvi.feature.downloader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muvi.designsystem.components.MuviGlassSwitch
import com.muvi.feature.downloader.engine.DownloadPreset
import com.muvi.feature.downloader.engine.EngineSettings
import com.muvi.feature.downloader.engine.MediaEngine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Download-engine settings sheet. This overload is the public entry Settings (and Downloads)
 * should open: `EngineSettingsSheet(engine, onDismiss)`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EngineSettingsSheet(engine: MediaEngine, onDismiss: () -> Unit) {
    val settings by engine.settings.collectAsStateWithLifecycle()
    EngineSettingsSheet(engine = engine, settings = settings, onDismiss = onDismiss)
}

/** Download settings: engines + update channel, speed, quality, extras defaults, cookies, diagnostics. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EngineSettingsSheet(engine: MediaEngine, settings: EngineSettings, onDismiss: () -> Unit) {
    val tools by engine.tools.collectAsStateWithLifecycle()
    val engineState by engine.engineState.collectAsStateWithLifecycle()
    val hasCookies by engine.hasCookies.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    var cookieFeedback by remember { mutableStateOf<String?>(null) }
    var cookieError by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.97f)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Download settings", style = MaterialTheme.typography.titleMedium)
            Text(
                "Downloads are saved to Download/MUVI and appear in Gallery and Library.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(8.dp))
            SectionTitle("Download engine")
            tools.forEach { tool ->
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Text(tool.name, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        listOfNotNull(tool.version?.let { "v$it" }, tool.state, tool.message).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (tool.state == "error" || tool.state == "unavailable") {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            Text(
                if (engineState.lastUpdatedAt > 0) {
                    "Engine last updated " + SimpleDateFormat("MMM d, yyyy HH:mm", Locale.US)
                        .format(Date(engineState.lastUpdatedAt))
                } else {
                    "Engine has not been updated yet — the first download checks for an update."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            engineState.updateError?.let { error ->
                SelectionContainer {
                    Text(
                        "Engine problem: $error",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Text("Update channel", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("stable" to "Stable", "nightly" to "Nightly").forEach { (value, label) ->
                    FilterChip(
                        selected = settings.channel == value,
                        onClick = { engine.updateSettings { it.copy(channel = value) } },
                        label = { Text(label) },
                    )
                }
            }
            Text(
                "Nightly gets site fixes sooner; switch to it if downloads suddenly break, then update.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = { engine.updateTools(force = true) },
                enabled = engineState.phase != "updating" && engineState.phase != "checking",
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                Text(
                    when (engineState.phase) {
                        "updating" -> "Updating engine…"
                        "checking" -> "Preparing engine…"
                        "error" -> "Retry engine update"
                        else -> "Update download engine"
                    },
                )
            }
            SettingSwitch("Keep the engine up to date automatically", settings.autoUpdate) { value ->
                engine.updateSettings { it.copy(autoUpdate = value) }
            }

            Spacer(Modifier.height(8.dp))
            SectionTitle("Speed")
            Text(
                "Parallel downloads: ${settings.concurrency}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = settings.concurrency.toFloat(),
                onValueChange = { value -> engine.updateSettings { it.copy(concurrency = value.toInt().coerceAtLeast(1)) } },
                valueRange = 1f..4f,
                steps = 2,
            )
            Text(
                "Connections per download: ${settings.fragments}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = settings.fragments.toFloat(),
                onValueChange = { value -> engine.updateSettings { it.copy(fragments = value.toInt().coerceAtLeast(1)) } },
                valueRange = 1f..8f,
                steps = 6,
            )
            SettingSwitch("Multi-connection transfers (aria2c)", settings.turbo) { value ->
                engine.updateSettings { it.copy(turbo = value) }
            }
            Text(
                "Off by default and never used for YouTube — bursts can trigger site blocks. " +
                    "If it fails, the download retries once with the standard downloader.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SettingSwitch("Download on Wi-Fi only", settings.wifiOnly) { value ->
                engine.updateSettings { it.copy(wifiOnly = value) }
            }
            SettingSwitch("Organise downloads by site", settings.organization == "platform") { value ->
                engine.updateSettings { it.copy(organization = if (value) "platform" else "flat") }
            }

            Spacer(Modifier.height(8.dp))
            SectionTitle("Default quality")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DownloadPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = settings.defaultPreset == preset,
                        onClick = { engine.updateSettings { it.copy(defaultPreset = preset) } },
                        label = { Text(preset.label) },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            SectionTitle("Extras (defaults for new downloads)")
            SettingSwitch("Embed cover art", settings.options.embedThumbnail) { value ->
                engine.updateOptionsDefaults(settings.options.copy(embedThumbnail = value))
            }
            SettingSwitch("Embed metadata", settings.options.embedMetadata) { value ->
                engine.updateOptionsDefaults(settings.options.copy(embedMetadata = value))
            }
            SettingSwitch("Embed chapters", settings.options.embedChapters) { value ->
                engine.updateOptionsDefaults(settings.options.copy(embedChapters = value))
            }
            SettingSwitch("Subtitles", settings.options.subtitles.enabled) { value ->
                engine.updateOptionsDefaults(
                    settings.options.copy(subtitles = settings.options.subtitles.copy(enabled = value)),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Sponsor segments",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                listOf("off" to "Off", "mark" to "Mark", "remove" to "Remove").forEach { (value, label) ->
                    FilterChip(
                        selected = settings.options.sponsorBlock == value,
                        onClick = { engine.updateOptionsDefaults(settings.options.copy(sponsorBlock = value)) },
                        label = { Text(label) },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            SectionTitle("Sign-in cookies")
            Text(
                if (hasCookies) {
                    "Cookies are loaded: private, age-restricted and members-only links use them."
                } else {
                    "For private, age-restricted or login-only links, export a Netscape cookies.txt " +
                        "from your browser, copy it, and paste it here."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            cookieFeedback?.let { feedback ->
                Text(
                    feedback,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (cookieError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val text = clipboard.getText()?.text.orEmpty()
                        runCatching { engine.importCookies(text) }
                            .onSuccess { count ->
                                cookieError = false
                                cookieFeedback = "Cookies loaded ($count cookies). Retry the link."
                            }
                            .onFailure { error ->
                                cookieError = true
                                cookieFeedback = error.message ?: "Couldn't import those cookies."
                            }
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Paste cookies") }
                if (hasCookies) {
                    OutlinedButton(
                        onClick = {
                            engine.clearCookies()
                            cookieError = false
                            cookieFeedback = "Cookies cleared."
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Clear") }
                }
            }

            engineState.lastError?.let { lastError ->
                Spacer(Modifier.height(8.dp))
                SectionTitle("Diagnostics")
                Text(
                    "Engine ${engineState.version?.let { "v$it" } ?: "version unknown"} · last error:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SelectionContainer {
                    Text(
                        lastError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 140.dp).verticalScroll(rememberScrollState()),
                    )
                }
                OutlinedButton(
                    onClick = {
                        clipboard.setText(
                            AnnotatedString(
                                "MUVI download engine ${engineState.version ?: "unknown"}\n$lastError",
                            ),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Copy diagnostics") }
            }

            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = { engine.clearHistory() }, modifier = Modifier.fillMaxWidth()) {
                Text("Clear finished downloads")
            }
            Text(
                "Removing a row never deletes the saved file. Delete removes the file itself.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun SettingSwitch(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        MuviGlassSwitch(checked = checked, onCheckedChange = onChange)
    }
}
