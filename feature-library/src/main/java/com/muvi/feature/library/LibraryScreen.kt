package com.muvi.feature.library

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.muvi.core.data.MediaRepository
import com.muvi.core.model.LibraryItem
import com.muvi.core.model.MediaKind
import com.muvi.core.model.SourceType
import com.muvi.core.permissions.hasPermission
import com.muvi.designsystem.components.MuviEmptyState
import com.muvi.designsystem.components.MuviGlassCard
import com.muvi.designsystem.components.MuviListRow
import com.muvi.designsystem.components.MuviPrimaryButton
import com.muvi.designsystem.components.MuviSecondaryButton
import com.muvi.designsystem.components.MuviSectionHeader
import com.muvi.designsystem.components.MuviSectionTitle
import com.muvi.designsystem.components.MuviStatChip
import com.muvi.designsystem.theme.MuviSpacing
import kotlinx.coroutines.launch
import java.io.File

private enum class LibraryFilter(val label: String) { ALL("All"), VIDEOS("Videos"), MUSIC("Music"), DOWNLOADS("Downloads") }

@Composable
fun LibraryScreen(
    repository: MediaRepository,
    onPlayVideo: (String) -> Unit,
    onPlayAudioUri: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<LibraryItem>>(emptyList()) }
    var filter by remember { mutableStateOf(LibraryFilter.ALL) }
    var selected by remember { mutableStateOf<LibraryItem?>(null) }
    val videoPerm = repository.requiredVideoPermission()
    val audioPerm = repository.requiredAudioPermission()
    var hasVideo by remember { mutableStateOf(context.hasPermission(videoPerm)) }
    var hasAudio by remember { mutableStateOf(context.hasPermission(audioPerm)) }

    fun refresh() = scope.launch {
        if (hasVideo) repository.scanVideos()
        if (hasAudio) repository.scanMusic()
        items = repository.library()
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        hasVideo = result[videoPerm] == true || context.hasPermission(videoPerm)
        hasAudio = result[audioPerm] == true || context.hasPermission(audioPerm)
        refresh()
    }

    LaunchedEffect(hasVideo, hasAudio) { refresh() }

    val videos = items.count { it.kind == MediaKind.VIDEO }
    val music = items.count { it.kind == MediaKind.MUSIC || it.kind == MediaKind.AUDIO }
    val downloads = items.count { it.source == SourceType.DOWNLOAD }
    val shown = items.filter {
        when (filter) {
            LibraryFilter.ALL -> true
            LibraryFilter.VIDEOS -> it.kind == MediaKind.VIDEO
            LibraryFilter.MUSIC -> it.kind == MediaKind.MUSIC || it.kind == MediaKind.AUDIO
            LibraryFilter.DOWNLOADS -> it.source == SourceType.DOWNLOAD
        }
    }

    if (selected != null) {
        val item = selected!!
        AlertDialog(
            onDismissRequest = { selected = null },
            confirmButton = {
                TextButton(onClick = {
                    when (item.kind) {
                        MediaKind.VIDEO -> onPlayVideo(item.id)
                        MediaKind.MUSIC, MediaKind.AUDIO -> onPlayAudioUri(item.uri, item.title)
                        else -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.uri))) }
                    }
                    selected = null
                }) { Text("Open") }
            },
            dismissButton = { TextButton(onClick = { selected = null }) { Text("Close") } },
            title = { Text(item.title) },
            text = {
                androidx.compose.foundation.layout.Column {
                    Text("${item.kind.name.lowercase().replaceFirstChar { it.uppercase() }} • ${item.source.name.lowercase().replaceFirstChar { it.uppercase() }}")
                    Spacer(Modifier.height(8.dp))
                    Text(item.uri, maxLines = 3)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MuviSecondaryButton(onClick = {
                            scope.launch {
                                // only delete local app-downloaded files we own
                                if (item.source == SourceType.DOWNLOAD) runCatching { File(Uri.parse(item.uri).path ?: "").takeIf { f -> f.exists() && f.absolutePath.contains("com.muvi.player") }?.delete() }
                                repository.deleteMedia(item.id)
                                selected = null
                                refresh()
                            }
                        }) { androidx.compose.material3.Icon(Icons.Outlined.DeleteOutline, null); Spacer(Modifier.padding(4.dp)); Text("Remove from library") }
                    }
                }
            }
        )
    }

    LazyColumn(modifier = modifier.fillMaxSize().padding(horizontal = MuviSpacing.md), verticalArrangement = Arrangement.spacedBy(MuviSpacing.md)) {
        item { Spacer(Modifier.height(MuviSpacing.sm)) }
        item { MuviSectionTitle("Library", "Scanned local media and MUVI-managed items.") }
        item { MuviSectionHeader("Collections") }
        item {
            MuviGlassCard {
                MuviListRow(Icons.Outlined.VideoLibrary, "Videos", "$videos item(s)")
                MuviListRow(Icons.Outlined.AudioFile, "Music & audio", "$music item(s)")
                MuviListRow(Icons.Outlined.Download, "Downloads", "$downloads item(s)")
                MuviListRow(Icons.Outlined.Description, "Documents", "Document indexing comes later")
                MuviListRow(Icons.Outlined.Folder, "All files", "File browser comes later")
                if (!hasVideo || !hasAudio) {
                    Spacer(Modifier.height(MuviSpacing.sm))
                    MuviPrimaryButton(onClick = { val perms = buildList { if (!hasVideo) add(videoPerm); if (!hasAudio && audioPerm != videoPerm) add(audioPerm) }.distinct().toTypedArray(); launcher.launch(perms) }) { Text("Allow media access") }
                }
            }
        }
        item { MuviSectionHeader("Browse") }
        item {
            MuviGlassCard {
                Row(horizontalArrangement = Arrangement.spacedBy(MuviSpacing.sm), modifier = Modifier.fillMaxWidth()) {
                    LibraryFilter.entries.forEach { f ->
                        MuviStatChip(if (filter == f) "• ${f.label}" else f.label, modifier = Modifier.clickable { filter = f })
                    }
                }
            }
        }
        item { MuviSectionHeader(if (shown.isEmpty()) "Status" else "Items (${shown.size})") }
        if (shown.isEmpty()) {
            item { MuviGlassCard { MuviEmptyState(Icons.Outlined.Folder, "No items", if (hasVideo || hasAudio) "Nothing in this filter yet." else "Grant media access to scan local videos and music.") } }
        } else {
            items(shown.take(50), key = { it.id }) { item ->
                MuviGlassCard(modifier = Modifier.clickable { selected = item }) {
                    MuviListRow(
                        when (item.kind) { MediaKind.VIDEO -> Icons.Outlined.VideoLibrary; MediaKind.MUSIC, MediaKind.AUDIO -> Icons.Outlined.AudioFile; else -> Icons.Outlined.Description },
                        item.title,
                        "${item.kind.name.lowercase().replaceFirstChar { it.uppercase() }} • ${item.source.name.lowercase().replaceFirstChar { it.uppercase() }}"
                    )
                }
            }
        }
        item { Spacer(Modifier.height(120.dp)) }
    }
}
