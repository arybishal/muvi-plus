package com.muvi.feature.video

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muvi.core.data.MediaRepository
import com.muvi.core.model.VideoItem
import com.muvi.core.model.VideoPlaylist
import com.muvi.designsystem.components.MuviEmptyState
import com.muvi.designsystem.components.MuviSurfaceCard
import com.muvi.designsystem.theme.MuviColors
import com.muvi.designsystem.theme.MuviRadius
import com.muvi.designsystem.theme.MuviSpacing
import kotlinx.coroutines.launch

private val StreamSchemes = listOf(
    "http://", "https://", "rtsp://", "rtsps://", "rtmp://", "rtmps://",
    "mms://", "mmsh://", "mmst://", "udp://", "tcp://", "ftp://", "sftp://", "smb://", "file://"
)

private fun looksLikeStream(url: String): Boolean =
    StreamSchemes.any { url.trim().startsWith(it, ignoreCase = true) }

private fun hubDuration(ms: Long): String {
    if (ms <= 0L) return "Live"
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
private fun HubHeader(title: String, subtitle: String, actionLabel: String, onAction: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = MuviSpacing.md, end = MuviSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MuviColors.TextPrimary
            )
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MuviColors.TextSecondary)
        }
        Surface(
            shape = RoundedCornerShape(MuviRadius.pill),
            color = MuviColors.Accent.copy(alpha = 0.92f),
            modifier = Modifier.clip(RoundedCornerShape(MuviRadius.pill)).clickable(onClick = onAction)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(actionLabel, style = MaterialTheme.typography.labelMedium, color = Color.White)
            }
        }
    }
    Spacer(Modifier.height(MuviSpacing.sm))
}

// ---------------------------------------------------------------- streams

@Composable
fun StreamsSection(repository: MediaRepository, onPlay: (String) -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var streams by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var tick by remember { mutableIntStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<VideoItem?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(tick) { streams = repository.streams() }

    Column(modifier = modifier.fillMaxSize()) {
        HubHeader("Streams", "${streams.size} saved links", "Add stream") { showAdd = true }

        if (streams.isEmpty()) {
            Box(modifier = Modifier.padding(horizontal = MuviSpacing.md)) {
                MuviSurfaceCard {
                    MuviEmptyState(
                        icon = Icons.Outlined.Link,
                        title = "No streams yet",
                        message = "Paste a link that starts with http://, rtsp://, mms:// or another protocol. It is saved here and opens in the fullscreen player."
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = MuviSpacing.md, vertical = MuviSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(MuviSpacing.sm)
            ) {
                items(streams, key = { it.id }) { stream ->
                    StreamRow(
                        stream = stream,
                        onPlay = { onPlay(stream.id) },
                        onDelete = { pendingDelete = stream }
                    )
                }
                item { Spacer(Modifier.height(76.dp)) }
            }
        }
    }

    if (showAdd) {
        AddStreamDialog(
            onDismiss = { showAdd = false },
            onAdd = { name, url ->
                scope.launch {
                    val id = repository.addStream(name, url)
                    showAdd = false
                    if (id != null) {
                        tick++
                        onPlay(id)
                    } else {
                        error = "That link is already saved."
                    }
                }
            }
        )
    }

    pendingDelete?.let { stream ->
        HubConfirmDialog(
            title = "Delete stream?",
            message = stream.title,
            confirmLabel = "Delete",
            onDismiss = { pendingDelete = null },
            onConfirm = {
                scope.launch {
                    repository.deleteMedia(stream.id)
                    pendingDelete = null
                    tick++
                }
            }
        )
    }

    error?.let { message ->
        HubConfirmDialog(
            title = "Not saved",
            message = message,
            confirmLabel = "OK",
            onDismiss = { error = null },
            onConfirm = { error = null }
        )
    }
}

@Composable
private fun StreamRow(stream: VideoItem, onPlay: () -> Unit, onDelete: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(MuviRadius.md),
        color = MuviColors.Surface,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(MuviRadius.md)).clickable(onClick = onPlay)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MuviColors.Accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = MuviColors.Accent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stream.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MuviColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stream.uri,
                    style = MaterialTheme.typography.bodySmall,
                    color = MuviColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.Delete, contentDescription = "Delete stream", tint = MuviColors.TextMuted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun AddStreamDialog(onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a stream") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MuviSpacing.sm)) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it; invalid = false },
                    label = { Text("Stream link") },
                    placeholder = { Text("http://example.com/live.m3u8") },
                    singleLine = true,
                    isError = invalid,
                    modifier = Modifier.fillMaxWidth()
                )
                if (invalid) {
                    Text(
                        text = "The link must start with a protocol such as http://, rtsp:// or mms://.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (!looksLikeStream(url)) invalid = true else onAdd(name, url)
            }) { Text("Save and play") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// ---------------------------------------------------------------- playlists

@Composable
fun PlaylistsSection(
    repository: MediaRepository,
    allVideos: List<VideoItem>,
    onPlay: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selected by remember { mutableStateOf<VideoPlaylist?>(null) }
    // One back press returns to the playlist list, not home.
    BackHandler(enabled = selected != null) { selected = null }
    val current = selected
    if (current == null) {
        PlaylistList(repository = repository, onOpen = { selected = it }, modifier = modifier)
    } else {
        PlaylistDetail(
            repository = repository,
            playlist = current,
            allVideos = allVideos,
            onPlay = onPlay,
            onBack = { selected = null },
            modifier = modifier
        )
    }
}

@Composable
private fun PlaylistList(repository: MediaRepository, onOpen: (VideoPlaylist) -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var playlists by remember { mutableStateOf<List<VideoPlaylist>>(emptyList()) }
    var tick by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<VideoPlaylist?>(null) }
    var renaming by remember { mutableStateOf<VideoPlaylist?>(null) }
    var pendingDelete by remember { mutableStateOf<VideoPlaylist?>(null) }

    LaunchedEffect(tick) { playlists = repository.videoPlaylists() }

    Column(modifier = modifier.fillMaxSize()) {
        HubHeader("Playlists", "${playlists.size} queues", "New playlist") { editing = VideoPlaylist(name = "") }

        if (playlists.isEmpty()) {
            Box(modifier = Modifier.padding(horizontal = MuviSpacing.md)) {
                MuviSurfaceCard {
                    MuviEmptyState(
                        icon = Icons.Outlined.PlaylistPlay,
                        title = "No video playlists",
                        message = "Make a queue of videos. Each one keeps its own resume position, and the next video plays by itself."
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = MuviSpacing.md, vertical = MuviSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(MuviSpacing.sm)
            ) {
                items(playlists, key = { it.id }) { playlist ->
                    PlaylistRow(
                        playlist = playlist,
                        onOpen = { onOpen(playlist) },
                        onRename = { renaming = playlist },
                        onDelete = { pendingDelete = playlist }
                    )
                }
                item { Spacer(Modifier.height(76.dp)) }
            }
        }
    }

    editing?.let { playlist ->
        PlaylistNameDialog(
            title = "New playlist",
            initial = "",
            onDismiss = { editing = null },
            onConfirm = { name ->
                scope.launch {
                    repository.createVideoPlaylist(name)
                    editing = null
                    tick++
                }
            }
        )
    }

    renaming?.let { playlist ->
        PlaylistNameDialog(
            title = "Rename playlist",
            initial = playlist.name,
            onDismiss = { renaming = null },
            onConfirm = { name ->
                scope.launch {
                    repository.renameVideoPlaylist(playlist.id, name)
                    renaming = null
                    tick++
                }
            }
        )
    }

    pendingDelete?.let { playlist ->
        HubConfirmDialog(
            title = "Delete playlist?",
            message = "The videos stay in your library. Only the queue is removed.",
            confirmLabel = "Delete",
            onDismiss = { pendingDelete = null },
            onConfirm = {
                scope.launch {
                    repository.deleteVideoPlaylist(playlist.id)
                    pendingDelete = null
                    tick++
                }
            }
        )
    }
}

@Composable
private fun PlaylistRow(playlist: VideoPlaylist, onOpen: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(MuviRadius.md),
        color = MuviColors.Surface,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(MuviRadius.md)).clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MuviColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (playlist.itemCount == 1) "1 video" else "${playlist.itemCount} videos",
                    style = MaterialTheme.typography.bodySmall,
                    color = MuviColors.TextSecondary
                )
            }
            IconButton(onClick = onRename) {
                Icon(Icons.Outlined.Edit, contentDescription = "Rename playlist", tint = MuviColors.TextMuted, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.Delete, contentDescription = "Delete playlist", tint = MuviColors.TextMuted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun PlaylistDetail(
    repository: MediaRepository,
    playlist: VideoPlaylist,
    allVideos: List<VideoItem>,
    onPlay: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var tick by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }

    LaunchedEffect(playlist.id, tick) { items = repository.videoPlaylistItems(playlist.id) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = MuviSpacing.sm, end = MuviSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to playlists", tint = MuviColors.TextSecondary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MuviColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (items.isEmpty()) "Empty queue" else "${items.size} videos · plays in this order",
                    style = MaterialTheme.typography.bodySmall,
                    color = MuviColors.TextSecondary
                )
            }
            TextButton(onClick = { adding = true }) { Text("Add videos") }
        }
        Spacer(Modifier.height(MuviSpacing.sm))

        if (items.isEmpty()) {
            Box(modifier = Modifier.padding(horizontal = MuviSpacing.md)) {
                MuviSurfaceCard {
                    MuviEmptyState(
                        icon = Icons.Outlined.PlaylistPlay,
                        title = "This queue is empty",
                        message = "Add videos to this playlist. The first one starts the queue."
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = MuviSpacing.md, vertical = MuviSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(MuviSpacing.sm)
            ) {
                items(items, key = { it.id }) { video ->
                    PlaylistItemRow(
                        index = items.indexOfFirst { it.id == video.id },
                        video = video,
                        onPlay = { onPlay(video.id) },
                        onMoveUp = { scope.launch { repository.moveVideoInPlaylist(playlist.id, video.id, true); tick++ } },
                        onMoveDown = { scope.launch { repository.moveVideoInPlaylist(playlist.id, video.id, false); tick++ } },
                        onRemove = { scope.launch { repository.removeVideoFromPlaylist(playlist.id, video.id); tick++ } }
                    )
                }
                item { Spacer(Modifier.height(76.dp)) }
            }
        }
    }

    if (adding) {
        PickVideosDialog(
            videos = allVideos.filter { video -> items.none { it.id == video.id } },
            onDismiss = { adding = false },
            onPick = { video ->
                scope.launch {
                    repository.addVideoToPlaylist(playlist.id, video.id)
                    tick++
                }
            }
        )
    }
}

@Composable
private fun PlaylistItemRow(
    index: Int,
    video: VideoItem,
    onPlay: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(MuviRadius.md),
        color = MuviColors.Surface,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(MuviRadius.md))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${index + 1}",
                style = MaterialTheme.typography.labelLarge,
                color = MuviColors.TextMuted,
                modifier = Modifier.width(22.dp)
            )
            Column(modifier = Modifier.weight(1f).clickable(onClick = onPlay)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MuviColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (video.positionMs > 0L) "${hubDuration(video.positionMs)} watched · ${hubDuration(video.durationMs)}" else hubDuration(video.durationMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MuviColors.TextSecondary
                )
            }
            IconButton(onClick = onMoveUp) {
                Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "Move up", tint = MuviColors.TextMuted, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onMoveDown) {
                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Move down", tint = MuviColors.TextMuted, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Outlined.Delete, contentDescription = "Remove from playlist", tint = MuviColors.TextMuted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun PickVideosDialog(videos: List<VideoItem>, onDismiss: () -> Unit, onPick: (VideoItem) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add videos") },
        text = {
            if (videos.isEmpty()) {
                Text("Every video is already in this playlist.")
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().height(320.dp)) {
                    items(videos, key = { it.id }) { video ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(video) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.PlayCircle, contentDescription = null, tint = MuviColors.TextMuted, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = video.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
private fun PlaylistNameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Playlist name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onConfirm(name) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun HubConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
