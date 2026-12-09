package com.muvi.feature.video

import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muvi.core.data.MediaRepository
import com.muvi.core.model.VideoItem
import com.muvi.core.permissions.hasPermission
import com.muvi.designsystem.components.MuviEmptyState
import com.muvi.designsystem.components.MuviFilterChip
import com.muvi.designsystem.components.MuviMediaThumbnail
import com.muvi.designsystem.components.MuviPermissionBanner
import com.muvi.designsystem.components.MuviSearchBar
import com.muvi.designsystem.components.MuviSurfaceCard
import com.muvi.designsystem.components.rememberDerivedBackground
import com.muvi.designsystem.theme.MuviColors
import com.muvi.designsystem.theme.MuviRadius
import com.muvi.designsystem.theme.MuviSpacing
import kotlinx.coroutines.launch

private enum class VideoFilter(val label: String) {
    ALL("All"),
    CONTINUE("Continue"),
    PLAYLISTS("Playlists"),
    STREAMS("Streams"),
    NETWORK("Network"),
    FOLDERS("Folders"),
    HISTORY("History")
}

private enum class VideoSort(val label: String) {
    RECENT("Newest"),
    NAME("Name"),
    DURATION("Duration"),
    SIZE("Size")
}

@Composable
fun VideoScreen(repository: MediaRepository, onPlay: (String) -> Unit = {}, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var hasPermission by remember { mutableStateOf(context.hasPermission(repository.requiredVideoPermission())) }
    var filter by rememberSaveable { mutableStateOf(VideoFilter.ALL) }
    var sort by rememberSaveable { mutableStateOf(VideoSort.RECENT) }
    var selectedFolder by rememberSaveable { mutableStateOf<String?>(null) }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var gridMode by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (granted) scope.launch { items = repository.scanVideos() }
    }

    LaunchedEffect(hasPermission) {
        // Show the stored rows immediately, then rescan the device on a worker thread.
        items = repository.videos()
        if (hasPermission) items = repository.scanVideos()
    }

    val filtered by rememberDerivedBackground(
        emptyList<VideoItem>(),
        items, filter, sort, selectedFolder, query,
    ) {
        val base = when (filter) {
            VideoFilter.ALL -> items
            VideoFilter.CONTINUE -> items.filter { isInProgress(it) }
            VideoFilter.HISTORY -> items.filter { it.positionMs > 0L }
            VideoFilter.FOLDERS ->
                if (selectedFolder != null) items.filter { it.folder.ifBlank { "Device" } == selectedFolder } else items
            VideoFilter.PLAYLISTS, VideoFilter.STREAMS, VideoFilter.NETWORK -> emptyList()
        }
        val searched = if (query.isBlank()) base else base.filter {
            it.title.contains(query, ignoreCase = true) || it.folder.contains(query, ignoreCase = true)
        }
        when (sort) {
            VideoSort.RECENT -> searched.sortedByDescending { it.dateAdded }
            VideoSort.NAME -> searched.sortedBy { it.title.lowercase() }
            VideoSort.DURATION -> searched.sortedByDescending { it.durationMs }
            VideoSort.SIZE -> searched.sortedByDescending { it.sizeBytes }
        }
    }

    val folders by rememberDerivedBackground(emptyList<Map.Entry<String, List<VideoItem>>>(), items) {
        items.groupBy { it.folder.ifBlank { "Device" } }
            .entries
            .sortedByDescending { it.value.size }
    }

    val continueWatching by rememberDerivedBackground(emptyList<VideoItem>(), items) {
        items.filter { isInProgress(it) }.sortedByDescending { it.dateAdded }
    }
    val hero = continueWatching.firstOrNull() ?: items.maxByOrNull { it.dateAdded }
    val recentlyAdded = remember(items) { items.sortedByDescending { it.dateAdded }.take(10) }
    val isBrowsingAll = filter == VideoFilter.ALL && query.isBlank()

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            VideoHeader(
                count = items.size,
                hasPermission = hasPermission,
                sort = sort,
                gridMode = gridMode,
                searchOpen = showSearch,
                onToggleSearch = { showSearch = !showSearch; if (!showSearch) query = "" },
                onCycleSort = { sort = VideoSort.entries[(sort.ordinal + 1) % VideoSort.entries.size] },
                onToggleGrid = { gridMode = !gridMode }
            )
            if (showSearch) {
                MuviSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = "Search videos or folders",
                    modifier = Modifier.padding(horizontal = MuviSpacing.md)
                )
                Spacer(Modifier.height(MuviSpacing.sm))
            }

            if (!hasPermission && items.isEmpty()) {
                MuviPermissionBanner(
                    icon = Icons.Outlined.VideoLibrary,
                    title = "Allow video access",
                    message = "Grant media access to scan and play local videos.",
                    buttonLabel = "Allow video access",
                    onGrantClick = { launcher.launch(repository.requiredVideoPermission()) },
                    modifier = Modifier.padding(horizontal = MuviSpacing.md)
                )
                return@Column
            }

            FilterRow(
                filter = filter,
                selectedFolder = selectedFolder,
                onSelect = { f -> filter = f; if (f != VideoFilter.FOLDERS) selectedFolder = null },
                onClearFolder = { selectedFolder = null }
            )

            if (filter == VideoFilter.PLAYLISTS) {
                PlaylistsSection(repository = repository, allVideos = items, onPlay = onPlay)
                return@Column
            }

            if (filter == VideoFilter.STREAMS) {
                StreamsSection(repository = repository, onPlay = onPlay)
                return@Column
            }

            if (filter == VideoFilter.NETWORK) {
                NetworkSection(repository = repository, onPlay = onPlay)
                return@Column
            }

            when {
                filter == VideoFilter.FOLDERS && selectedFolder == null -> FolderList(
                    folders = folders,
                    onPick = { selectedFolder = it }
                )

                filtered.isEmpty() -> Box(modifier = Modifier.padding(horizontal = MuviSpacing.md)) {
                    MuviSurfaceCard {
                        MuviEmptyState(
                            icon = Icons.Outlined.PlayCircle,
                            title = when (filter) {
                                VideoFilter.CONTINUE -> "Nothing to resume"
                                VideoFilter.HISTORY -> "No playback history"
                                else -> "No videos found"
                            },
                            message = "Try another filter, or add videos to your device."
                        )
                    }
                }

                gridMode -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 158.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = MuviSpacing.md, vertical = MuviSpacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(MuviSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(MuviSpacing.sm)
                ) {
                    items(filtered, key = { it.id }) { video ->
                        VideoPosterCard(video = video, onClick = { onPlay(video.id) })
                    }
                    item { Spacer(Modifier.height(72.dp)) }
                }

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = MuviSpacing.md, vertical = MuviSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(MuviSpacing.sm)
                ) {
                    if (isBrowsingAll && hero != null) {
                        item {
                            HeroCard(video = hero, onPlay = { onPlay(hero.id) })
                        }
                    }
                    if (isBrowsingAll && recentlyAdded.size > 1) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = MuviSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Recently added",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MuviColors.TextPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    Icons.Outlined.PlayCircle,
                                    contentDescription = null,
                                    tint = MuviColors.TextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(MuviSpacing.sm)) {
                                items(recentlyAdded, key = { "shelf-${it.id}" }) { video ->
                                    VideoShelfCard(video = video, onClick = { onPlay(video.id) })
                                }
                            }
                        }
                        item {
                            Text(
                                text = "All videos · ${filtered.size}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MuviColors.TextPrimary,
                                modifier = Modifier.padding(top = MuviSpacing.sm)
                            )
                        }
                    }
                    items(filtered, key = { it.id }) { video ->
                        VideoListItem(video = video, onClick = { onPlay(video.id) })
                    }
                    item { Spacer(Modifier.height(76.dp)) }
                }
            }
        }
    }
}

@Composable
private fun VideoHeader(
    count: Int,
    hasPermission: Boolean,
    sort: VideoSort,
    gridMode: Boolean,
    searchOpen: Boolean,
    onToggleSearch: () -> Unit,
    onCycleSort: () -> Unit,
    onToggleGrid: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = MuviSpacing.md, end = MuviSpacing.sm, top = MuviSpacing.md, bottom = MuviSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Video",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MuviColors.TextPrimary
            )
            Text(
                text = if (hasPermission) "$count videos • ${sort.label}" else "Permission needed",
                style = MaterialTheme.typography.bodySmall,
                color = MuviColors.TextSecondary
            )
        }
        IconButton(onClick = onToggleSearch) {
            Icon(
                imageVector = if (searchOpen) Icons.Outlined.Close else Icons.Outlined.Search,
                contentDescription = "Search videos",
                tint = MuviColors.TextSecondary
            )
        }
        IconButton(onClick = onCycleSort) {
            Icon(Icons.AutoMirrored.Outlined.Sort, contentDescription = "Sort videos: ${sort.label}", tint = MuviColors.TextSecondary)
        }
        IconButton(onClick = onToggleGrid) {
            Icon(
                imageVector = if (gridMode) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,
                contentDescription = "Toggle grid or list view",
                tint = MuviColors.TextSecondary
            )
        }
    }
}

@Composable
private fun FilterRow(
    filter: VideoFilter,
    selectedFolder: String?,
    onSelect: (VideoFilter) -> Unit,
    onClearFolder: () -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = MuviSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(MuviSpacing.sm)
    ) {
        items(VideoFilter.entries) { f ->
            MuviFilterChip(label = f.label, selected = filter == f, onClick = { onSelect(f) })
        }
        if (filter == VideoFilter.FOLDERS && selectedFolder != null) {
            item {
                MuviFilterChip(label = "$selectedFolder ×", selected = true, onClick = onClearFolder)
            }
        }
    }
    Spacer(Modifier.height(MuviSpacing.sm))
}

@Composable
private fun HeroCard(video: VideoItem, onPlay: () -> Unit) {
    val resumed = isInProgress(video)
    val progress = resumeFraction(video)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 10f)
            .clip(RoundedCornerShape(MuviRadius.xl))
            .clickable(onClick = onPlay)
    ) {
        MuviMediaThumbnail(
            uri = video.uri,
            isVideo = true,
            fallbackIcon = Icons.Outlined.PlayCircle,
            cornerRadius = MuviRadius.xl,
            // The hero spans the screen, so request a sharp frame once and cache it.
            requestedSize = Size(720, 450),
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x22000000), Color(0x66000000), Color(0xF2101018))
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(MuviSpacing.md)
        ) {
            Surface(
                shape = RoundedCornerShape(MuviRadius.pill),
                color = MuviColors.Accent.copy(alpha = 0.92f)
            ) {
                Text(
                    text = if (resumed) "CONTINUE WATCHING" else "LATEST VIDEO",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = listOfNotNull(
                    formatDuration(video.durationMs).takeIf { video.durationMs > 0L },
                    video.folder.takeIf { it.isNotBlank() },
                    if (resumed) "${formatDuration(video.positionMs)} watched" else null
                ).joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.82f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (progress != null) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = MuviColors.AccentPink,
                    trackColor = Color.White.copy(alpha = 0.25f)
                )
            }
        }
        Surface(
            shape = CircleShape,
            color = Color(0xE6FFFFFF),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = MuviSpacing.md)
                .size(56.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = "Play ${video.title}",
                    tint = MuviColors.AccentPressed,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
    }
}

@Composable
private fun VideoShelfCard(video: VideoItem, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(176.dp)
            .clip(RoundedCornerShape(MuviRadius.md))
            .clickable(onClick = onClick)
    ) {
        VideoThumbnailBox(
            video = video,
            progress = resumeFraction(video),
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = video.title,
            style = MaterialTheme.typography.titleSmall,
            color = MuviColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = formatDuration(video.durationMs).takeIf { video.durationMs > 0L } ?: "Video",
            style = MaterialTheme.typography.labelSmall,
            color = MuviColors.TextMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun FolderList(
    folders: List<Map.Entry<String, List<VideoItem>>>,
    onPick: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = MuviSpacing.md, vertical = MuviSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(MuviSpacing.sm)
    ) {
        if (folders.isEmpty()) {
            item {
                MuviSurfaceCard {
                    MuviEmptyState(Icons.Outlined.Folder, "No folders", "Scan local videos to browse by folder.")
                }
            }
        } else {
            items(folders, key = { it.key }) { (folderName, list) ->
                MuviSurfaceCard(
                    modifier = Modifier.fillMaxWidth().clickable { onPick(folderName) },
                    padding = 12.dp
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(MuviRadius.sm),
                            color = MuviColors.AccentContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.Folder, contentDescription = null, tint = MuviColors.Accent)
                            }
                        }
                        Spacer(Modifier.width(MuviSpacing.md))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = folderName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MuviColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = listOfNotNull(
                                    "${list.size} videos",
                                    list.sumOf { it.sizeBytes }.takeIf { it > 0L }?.let { formatSize(it) }
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MuviColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun VideoListItem(video: VideoItem, onClick: () -> Unit) {
    val progress = resumeFraction(video)
    MuviSurfaceCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        padding = 10.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            VideoThumbnailBox(
                video = video,
                progress = progress,
                modifier = Modifier.width(132.dp).aspectRatio(16f / 9f)
            )
            Spacer(Modifier.width(MuviSpacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MuviColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (video.durationMs > 0L) VideoInfoPill(formatDuration(video.durationMs))
                    if (video.sizeBytes > 0L) VideoInfoPill(formatSize(video.sizeBytes))
                    if (video.positionMs > 10_000L) {
                        VideoInfoPill("Resume ${formatDuration(video.positionMs)}", highlighted = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoPosterCard(video: VideoItem, onClick: () -> Unit) {
    MuviSurfaceCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        padding = 8.dp
    ) {
        VideoThumbnailBox(
            video = video,
            progress = resumeFraction(video),
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = video.title,
            style = MaterialTheme.typography.titleSmall,
            color = MuviColors.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = formatDuration(video.durationMs).takeIf { video.durationMs > 0L } ?: "Local video",
            style = MaterialTheme.typography.bodySmall,
            color = MuviColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun VideoInfoPill(text: String, highlighted: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (highlighted) MuviColors.AccentContainer else MuviColors.SurfaceElevated,
        border = BorderStroke(1.dp, if (highlighted) MuviColors.Accent.copy(alpha = 0.3f) else MuviColors.BorderSubtle)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlighted) MuviColors.Accent else MuviColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun VideoThumbnailBox(video: VideoItem, progress: Float?, modifier: Modifier = Modifier) {
    MuviMediaThumbnail(
        uri = video.uri,
        isVideo = true,
        fallbackIcon = Icons.Filled.PlayArrow,
        modifier = modifier,
        cornerRadius = MuviRadius.sm,
        overlay = {
            if (video.durationMs > 0L) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xCC000000))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = formatDuration(video.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
                    color = MuviColors.Accent,
                    trackColor = Color(0x66000000)
                )
            }
        }
    )
}

private fun isInProgress(video: VideoItem): Boolean {
    if (video.positionMs <= 10_000L) return false
    val dur = video.durationMs.takeIf { it > 0L } ?: video.durationSeenMs
    return dur <= 0L || video.positionMs < dur - 10_000L
}

private fun resumeFraction(video: VideoItem): Float? {
    if (video.positionMs <= 10_000L) return null
    val dur = video.durationMs.takeIf { it > 0L } ?: video.durationSeenMs
    if (dur <= 0L) return null
    return (video.positionMs.toFloat() / dur.toFloat()).coerceIn(0.02f, 1f)
}

internal fun formatSize(bytes: Long): String =
    if (bytes >= 1024L * 1024L * 1024L) "%.1f GB".format(bytes / (1024.0 * 1024.0 * 1024.0))
    else "${bytes / (1024L * 1024L)} MB"

internal fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
