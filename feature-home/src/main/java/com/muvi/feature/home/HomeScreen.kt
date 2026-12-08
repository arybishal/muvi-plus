package com.muvi.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muvi.core.model.DownloadJob
import com.muvi.core.model.DownloadState
import com.muvi.core.model.FeatureFlags
import com.muvi.designsystem.components.MuviEmptyState
import com.muvi.designsystem.components.MuviGlassCard
import com.muvi.designsystem.components.MuviGhostButton
import com.muvi.designsystem.components.MuviPrimaryButton
import com.muvi.designsystem.components.MuviSecondaryButton
import com.muvi.designsystem.components.MuviSectionHeader
import com.muvi.designsystem.components.MuviSectionTitle
import com.muvi.designsystem.components.MuviStatChip
import com.muvi.designsystem.theme.MuviColors
import com.muvi.designsystem.theme.MuviSpacing
import com.muvi.feature.downloader.DownloadManager
import com.muvi.feature.downloader.extractor.ExtractionResult

@Composable
fun HomeScreen(
    sharedUrl: String?,
    onConsumeSharedUrl: () -> Unit,
    downloads: DownloadManager,
    wifiOnlyDownloads: Boolean = false,
    featureFlags: FeatureFlags = FeatureFlags(),
    modifier: Modifier = Modifier
) {
    var url by rememberSaveable(sharedUrl) { mutableStateOf(sharedUrl ?: "") }
    if (sharedUrl != null && sharedUrl != url) { url = sharedUrl; onConsumeSharedUrl() }
    var status by rememberSaveable { mutableStateOf("Paste a direct http/https file link to download.") }
    val jobs by downloads.jobs.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current

    LazyColumn(modifier = modifier.fillMaxSize().padding(horizontal = MuviSpacing.md), verticalArrangement = Arrangement.spacedBy(MuviSpacing.md)) {
        item { Spacer(Modifier.height(MuviSpacing.sm)) }
        item { MuviSectionTitle("Home", "Download direct media links into MUVI.") }
        item {
            MuviGlassCard {
                Text("Download source", color = MuviColors.TextPrimary)
                Spacer(Modifier.height(MuviSpacing.sm))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Paste media URL") },
                    leadingIcon = { Icon(Icons.Outlined.Link, contentDescription = null) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MuviColors.TextPrimary,
                        unfocusedTextColor = MuviColors.TextPrimary,
                        focusedBorderColor = MuviColors.Accent,
                        unfocusedBorderColor = MuviColors.GlassBorder,
                        focusedLabelColor = MuviColors.Accent,
                        unfocusedLabelColor = MuviColors.TextSecondary,
                        cursorColor = MuviColors.Accent,
                        focusedContainerColor = MuviColors.CanvasDeep.copy(alpha = 0.25f),
                        unfocusedContainerColor = MuviColors.CanvasDeep.copy(alpha = 0.2f)
                    )
                )
                Spacer(Modifier.height(MuviSpacing.md))
                Row(horizontalArrangement = Arrangement.spacedBy(MuviSpacing.sm)) {
                    MuviSecondaryButton(onClick = { clipboard.getText()?.text?.let { url = it } }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.ContentPaste, contentDescription = null); Spacer(Modifier.padding(4.dp)); Text("Paste")
                    }
                    MuviSecondaryButton(onClick = { status = "Share text/URL to MUVI from Android share sheet." }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Share, contentDescription = null); Spacer(Modifier.padding(4.dp)); Text("Share tip")
                    }
                }
                Spacer(Modifier.height(MuviSpacing.md))
                MuviPrimaryButton(onClick = {
                    if (wifiOnlyDownloads && !downloads.isWifiConnected()) {
                        status = "Wi-Fi only downloads is enabled. Connect to Wi-Fi to start."
                    } else if (featureFlags.enableExperimentalExtractor) {
                        when (val res = downloads.inspectUrl(url, featureFlags)) {
                            is ExtractionResult.Unsupported -> status = res.reason
                            is ExtractionResult.Supported -> {
                                if (res.isAdaptiveStream) {
                                    status = "${res.formatLabel} manifest detected (${res.title}). Segment download is not yet enabled."
                                } else {
                                    val id = downloads.enqueue(res.resolvedUrl)
                                    status = if (id != null) "Download queued via ${res.adapterId}." else "Enter a valid http/https URL."
                                    if (id != null) url = ""
                                }
                            }
                        }
                    } else {
                        val id = downloads.enqueue(url)
                        status = if (id != null) "Download queued." else "Enter a valid http/https URL."
                        if (id != null) url = ""
                    }
                }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.Download, contentDescription = null); Spacer(Modifier.padding(4.dp)); Text("Download")
                }
            }
        }
        item {
            MuviGlassCard {
                MuviSectionHeader("Download status")
                Spacer(Modifier.height(MuviSpacing.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(MuviSpacing.sm)) {
                    MuviStatChip("Queue: ${jobs.count { it.state == DownloadState.QUEUED }}")
                    MuviStatChip("Active: ${jobs.count { it.state == DownloadState.RUNNING }}")
                    MuviStatChip("Done: ${jobs.count { it.state == DownloadState.COMPLETED }}")
                }
                Spacer(Modifier.height(MuviSpacing.md))
                Text(status, color = MuviColors.TextSecondary)
            }
        }
        item { MuviSectionHeader("Downloads") }
        if (jobs.isEmpty()) {
            item { MuviGlassCard { MuviEmptyState(icon = Icons.Outlined.Download, title = "No downloads yet", message = "Completed downloads will appear here and in Library.") } }
        } else {
            items(jobs, key = { it.id }) { job ->
                MuviGlassCard {
                    Text(job.fileName, color = MuviColors.TextPrimary)
                    Text(statusLine(job), color = MuviColors.TextSecondary)
                    Spacer(Modifier.height(MuviSpacing.sm))
                    Row(horizontalArrangement = Arrangement.spacedBy(MuviSpacing.sm)) {
                        when (job.state) {
                            DownloadState.RUNNING, DownloadState.QUEUED -> MuviSecondaryButton(onClick = { downloads.pause(job.id) }) { Icon(Icons.Outlined.Pause, null); Spacer(Modifier.padding(4.dp)); Text("Pause") }
                            DownloadState.PAUSED, DownloadState.FAILED -> MuviSecondaryButton(onClick = { downloads.resume(job.id) }) { Icon(Icons.Outlined.PlayArrow, null); Spacer(Modifier.padding(4.dp)); Text("Resume") }
                            else -> {}
                        }
                        if (job.state != DownloadState.COMPLETED) MuviGhostButton("Cancel", onClick = { downloads.cancel(job.id) })
                    }
                }
            }
        }
        item { Spacer(Modifier.height(120.dp)) }
    }
}

private fun statusLine(job: DownloadJob): String {
    val total = job.totalBytes; val size = if (total != null && total > 0) "${job.bytesDownloaded / 1024} / ${total / 1024} KB" else "${job.bytesDownloaded / 1024} KB"
    return when (job.state) {
        DownloadState.QUEUED -> "Queued • $size"
        DownloadState.RUNNING -> "Downloading • $size"
        DownloadState.PAUSED -> "Paused • $size"
        DownloadState.COMPLETED -> "Completed • $size"
        DownloadState.FAILED -> "Failed • ${job.error ?: "unknown error"}"
        DownloadState.CANCELED -> "Canceled"
    }
}
