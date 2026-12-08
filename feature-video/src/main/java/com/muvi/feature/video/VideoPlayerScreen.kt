package com.muvi.feature.video

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.muvi.core.data.MediaRepository
import com.muvi.core.model.VideoItem
import com.muvi.designsystem.components.MuviGlassCard
import com.muvi.designsystem.theme.MuviColors
import com.muvi.designsystem.theme.MuviSpacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class TrackOption(val label: String, val groupIndex: Int, val trackIndex: Int)

@Composable
fun VideoPlayerScreen(repository: MediaRepository, videoId: String, resumePlayback: Boolean = true, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var item by remember { mutableStateOf<VideoItem?>(null) }
    var showAudio by remember { mutableStateOf(false) }
    var showSubs by remember { mutableStateOf(false) }
    var trackTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(videoId) { item = repository.video(videoId) }

    val player = remember { ExoPlayer.Builder(context).build().apply { playWhenReady = true } }

    fun saveProgress() {
        val current = item ?: return
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration.takeIf { it > 0 } ?: current.durationMs
        scope.launch { repository.saveVideoProgress(current.id, pos, dur) }
    }

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) { if (playbackState == Player.STATE_ENDED) saveProgress() }
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) { trackTick++ }
        }
        player.addListener(listener)
        onDispose {
            saveProgress()
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(item?.id, resumePlayback) {
        val video = item ?: return@LaunchedEffect
        val startPos = if (resumePlayback) video.positionMs else 0L
        player.setMediaItem(MediaItem.fromUri(Uri.parse(video.uri)), startPos)
        player.prepare()
    }

    LaunchedEffect(item?.id) {
        while (true) { delay(2000); if (player.isPlaying) saveProgress() }
    }

    BackHandler { saveProgress(); onBack() }

    val audioOptions = remember(trackTick) { trackOptions(player, C.TRACK_TYPE_AUDIO) }
    val subOptions = remember(trackTick) { trackOptions(player, C.TRACK_TYPE_TEXT) }

    if (showAudio) {
        TrackDialog("Audio track", audioOptions, onDismiss = { showAudio = false }) { option: TrackOption? ->
            if (option != null) applyTrack(player, C.TRACK_TYPE_AUDIO, option)
            showAudio = false
        }
    }
    if (showSubs) {
        TrackDialog("Subtitles", subOptions, allowOff = true, onDismiss = { showSubs = false }) { option: TrackOption? ->
            if (option == null) {
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
            } else {
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
                applyTrack(player, C.TRACK_TYPE_TEXT, option)
            }
            showSubs = false
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = MuviSpacing.sm, vertical = MuviSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { saveProgress(); onBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White) }
            Text(item?.title ?: "Video", style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, modifier = Modifier.weight(1f))
        }
        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            AndroidView(factory = {
                PlayerView(it).apply {
                    this.player = player
                    useController = true
                    layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                }
            }, modifier = Modifier.fillMaxSize())
            if (item == null) Text("Loading video...", color = Color.White)
        }
        MuviGlassCard(modifier = Modifier.padding(MuviSpacing.md), tint = MuviColors.GlassStrong) {
            val v = item
            Text(v?.title ?: "", style = MaterialTheme.typography.titleMedium, color = MuviColors.TextPrimary)
            Text(listOfNotNull(v?.folder?.takeIf { it.isNotBlank() }, v?.let { formatDuration(it.durationMs) }).joinToString(" â€¢ ").ifBlank { "Local video" }, style = MaterialTheme.typography.bodyMedium, color = MuviColors.TextSecondary)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Audio tracks (${audioOptions.size})", color = MuviColors.Accent, modifier = Modifier.clickable { showAudio = true }.padding(vertical = 8.dp))
                Text("Subtitles (${subOptions.size})", color = MuviColors.Accent, modifier = Modifier.clickable { showSubs = true }.padding(vertical = 8.dp))
            }
            Text("Media3 ExoPlayer â€¢ progress saves automatically", style = MaterialTheme.typography.bodySmall, color = MuviColors.TextSecondary)
        }
    }
}

private fun trackOptions(player: ExoPlayer, type: Int): List<TrackOption> {
    val out = mutableListOf<TrackOption>()
    player.currentTracks.groups.forEachIndexed { groupIndex, group ->
        if (group.type != type) return@forEachIndexed
        for (i in 0 until group.length) {
            val format = group.getTrackFormat(i)
            val label = format.label ?: format.language ?: "${if (type == C.TRACK_TYPE_AUDIO) "Audio" else "Subtitle"} ${out.size + 1}"
            val selected = if (group.isTrackSelected(i)) " (selected)" else ""
            out += TrackOption(label + selected, groupIndex, i)
        }
    }
    return out
}

private fun applyTrack(player: ExoPlayer, type: Int, option: TrackOption) {
    val group = player.currentTracks.groups.getOrNull(option.groupIndex)?.mediaTrackGroup ?: return
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .setOverrideForType(TrackSelectionOverride(group, option.trackIndex))
        .build()
}

@Composable
private fun TrackDialog(title: String, options: List<TrackOption>, allowOff: Boolean = false, onDismiss: () -> Unit, onSelect: (TrackOption?) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text(title) },
        text = {
            LazyColumn {
                if (allowOff) item { Text("Off", modifier = Modifier.fillMaxWidth().clickable { onSelect(null) }.padding(vertical = 12.dp)) }
                if (options.isEmpty()) item { Text("No tracks available for this file.", color = MuviColors.TextSecondary) }
                itemsIndexed(options) { _, option ->
                    Text(option.label, modifier = Modifier.fillMaxWidth().clickable { onSelect(option) }.padding(vertical = 12.dp))
                }
            }
        }
    )
}

private fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

