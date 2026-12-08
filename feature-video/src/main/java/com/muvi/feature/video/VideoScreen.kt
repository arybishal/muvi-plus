package com.muvi.feature.video

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.VideoLibrary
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
import com.muvi.core.model.VideoItem
import com.muvi.core.permissions.hasPermission
import com.muvi.designsystem.components.MuviEmptyState
import com.muvi.designsystem.components.MuviGlassCard
import com.muvi.designsystem.components.MuviListRow
import com.muvi.designsystem.components.MuviPrimaryButton
import com.muvi.designsystem.components.MuviSectionHeader
import com.muvi.designsystem.components.MuviSectionTitle
import com.muvi.designsystem.theme.MuviSpacing
import kotlinx.coroutines.launch

@Composable
fun VideoScreen(repository: MediaRepository, onPlay: (String) -> Unit = {}, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var hasPermission by remember { mutableStateOf(context.hasPermission(repository.requiredVideoPermission())) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (granted) scope.launch { items = repository.scanVideos() }
    }

    LaunchedEffect(hasPermission) {
        items = if (hasPermission) repository.scanVideos() else repository.videos()
    }

    LazyColumn(modifier = modifier.fillMaxSize().padding(horizontal = MuviSpacing.md), verticalArrangement = Arrangement.spacedBy(MuviSpacing.md)) {
        item { Spacer(Modifier.height(MuviSpacing.sm)) }
        item { MuviSectionTitle("Video", "Local device videos. Tap a video to play.") }
        item { MuviSectionHeader("Library") }
        item {
            MuviGlassCard {
                MuviListRow(Icons.Outlined.VideoLibrary, "All videos", if (hasPermission) "${items.size} video(s) found" else "Permission needed to scan device videos")
                MuviListRow(Icons.Outlined.Folder, "Folders", "Folder grouping comes after core playback")
                MuviListRow(Icons.Outlined.History, "History", "Playback history comes in Step 3")
                if (!hasPermission) {
                    Spacer(Modifier.height(MuviSpacing.sm))
                    MuviPrimaryButton(onClick = { launcher.launch(repository.requiredVideoPermission()) }) { androidx.compose.material3.Text("Allow video access") }
                }
            }
        }
        item { MuviSectionHeader(if (items.isEmpty()) "Recently added" else "Videos") }
        if (items.isEmpty()) {
            item { MuviGlassCard { MuviEmptyState(Icons.Outlined.PlayCircle, "No videos found", if (hasPermission) "No video files were found on this device." else "Grant video access to scan local videos.") } }
        } else {
            items(items, key = { it.id }) { video ->
                MuviGlassCard(modifier = Modifier.clickable { onPlay(video.id) }) {
                    MuviListRow(Icons.Outlined.VideoLibrary, video.title, listOfNotNull(video.folder.takeIf { it.isNotBlank() }, formatDuration(video.durationMs), resumeLabel(video)).joinToString(" • "))
                }
            }
        }
        item { Spacer(Modifier.height(120.dp)) }
    }
}

private fun resumeLabel(video: VideoItem): String? = if (video.positionMs > 10_000) "Resume ${formatDuration(video.positionMs)}" else null

private fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
