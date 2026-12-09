package com.muvi.feature.music

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muvi.feature.music.ui.BPlayerFullScreen
import androidx.media3.common.Player
import com.muvi.core.data.MediaRepository
import com.muvi.core.model.FeatureFlags
import com.muvi.core.model.MusicItem
import com.muvi.core.permissions.hasPermission
import com.muvi.designsystem.components.MuviEmptyState
import com.muvi.designsystem.components.MuviFilterChip
import com.muvi.designsystem.components.MuviGhostButton
import com.muvi.designsystem.components.MuviMediaThumbnail
import com.muvi.designsystem.components.MuviPermissionBanner
import com.muvi.designsystem.components.MuviSearchBar
import com.muvi.designsystem.components.MuviStatusBanner
import com.muvi.designsystem.components.MuviSurfaceCard
import com.muvi.designsystem.components.rememberDerivedBackground
import com.muvi.designsystem.components.MuviTopBar
import com.muvi.designsystem.theme.MuviColors
import com.muvi.designsystem.theme.MuviRadius
import com.muvi.designsystem.theme.MuviSpacing
import com.muvi.feature.music.lyrics.LyricLine
import com.muvi.feature.music.lyrics.LyricsParser
import com.muvi.feature.music.lyrics.LyricsRepository
import com.muvi.feature.music.playback.AudioEffectsManager
import com.muvi.feature.music.playback.MusicPlaybackController
import com.muvi.feature.music.playback.MusicPlaybackState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class MusicCategory(val label: String) {
    SONGS("Songs"),
    PLAYLISTS("Playlists"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    GENRES("Genres"),
    FOLDERS("Folders")
}

private const val RECENTLY_ADDED_PLAYLIST = "Recently added"
private const val RECENTLY_ADDED_LIMIT = 20

private enum class MusicSort(val label: String) {
    RECENT("Recent"),
    TITLE("Title"),
    ARTIST("Artist")
}

@Composable
fun MusicScreen(
    repository: MediaRepository,
    music: MusicPlaybackController,
    featureFlags: FeatureFlags = FeatureFlags(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<MusicItem>>(emptyList()) }
    var hasPermission by remember { mutableStateOf(context.hasPermission(repository.requiredAudioPermission())) }
    val state by music.state.collectAsStateWithLifecycle()
    val sleepState by music.sleep.collectAsStateWithLifecycle()
    val eqState by AudioEffectsManager.state.collectAsStateWithLifecycle()

    var category by rememberSaveable { mutableStateOf(MusicCategory.SONGS) }
    var sort by rememberSaveable { mutableStateOf(MusicSort.RECENT) }
    var selectedGroup by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedPlaylistId by rememberSaveable { mutableStateOf<String?>(null) }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var showFullPlayer by rememberSaveable { mutableStateOf(false) }
    var showEq by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var playlists by remember { mutableStateOf<List<com.muvi.core.model.MusicPlaylist>>(emptyList()) }
    var playlistSongs by remember { mutableStateOf<List<MusicItem>>(emptyList()) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var newPlaylistName by rememberSaveable { mutableStateOf("") }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var actionSong by remember { mutableStateOf<MusicItem?>(null) }
    var showRenamePlaylist by remember { mutableStateOf(false) }
    var renameDraft by remember { mutableStateOf("") }
    var showReorder by remember { mutableStateOf(false) }

    val lyrics by produceState<List<LyricLine>>(
        initialValue = emptyList(),
        key1 = state.current?.id,
        key2 = featureFlags.enableLyrics,
    ) {
        val current = state.current
        value = if (featureFlags.enableLyrics && current != null) LyricsRepository.loadForTrack(current) else emptyList()
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (granted) scope.launch { items = repository.scanMusic() }
    }

    LaunchedEffect(hasPermission) {
        // Paint the stored library at once, then refresh from the device in the background.
        items = repository.music()
        if (hasPermission) items = repository.scanMusic()
    }
    LaunchedEffect(hasPermission) { playlists = if (hasPermission) repository.playlists() else emptyList() }
    LaunchedEffect(selectedPlaylistId) { playlistSongs = selectedPlaylistId?.let { repository.playlistMusic(it) } ?: emptyList() }
    LaunchedEffect(state.isPlaying) { while (state.isPlaying) { delay(500); music.refreshProgress() } }

    val filteredSongs by rememberDerivedBackground(
        emptyList<MusicItem>(),
        items, playlistSongs, category, sort, selectedGroup, selectedPlaylistId, query,
    ) {
        val base = when {
            category == MusicCategory.PLAYLISTS && selectedPlaylistId != null -> playlistSongs
            category == MusicCategory.PLAYLISTS && selectedGroup == RECENTLY_ADDED_PLAYLIST ->
                items.sortedByDescending { it.dateAdded }.take(RECENTLY_ADDED_LIMIT)
            selectedGroup == null -> items
            category == MusicCategory.ALBUMS -> items.filter { it.album.ifBlank { "Unknown album" } == selectedGroup }
            category == MusicCategory.ARTISTS -> items.filter { it.artist.ifBlank { "Unknown artist" } == selectedGroup }
            category == MusicCategory.GENRES -> items.filter { genreOf(it) == selectedGroup }
            category == MusicCategory.FOLDERS -> items.filter { folderOf(it) == selectedGroup }
            else -> items
        }
        val searched = if (query.isBlank()) base else base.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.artist.contains(query, ignoreCase = true) ||
                it.album.contains(query, ignoreCase = true)
        }
        // A playlist keeps the order the user set, unless a search is running.
        if (category == MusicCategory.PLAYLISTS && selectedPlaylistId != null) {
            searched
        } else {
            when (sort) {
                MusicSort.RECENT -> searched.sortedByDescending { it.dateAdded }
                MusicSort.TITLE -> searched.sortedBy { it.title.lowercase() }
                MusicSort.ARTIST -> searched.sortedBy { it.artist.lowercase() }
            }
        }
    }

    val groups by rememberDerivedBackground(emptyList<Pair<String, List<MusicItem>>>(), items, category) {
        when (category) {
            MusicCategory.PLAYLISTS -> if (items.isEmpty()) emptyList() else listOf(
                RECENTLY_ADDED_PLAYLIST to items.sortedByDescending { it.dateAdded }.take(RECENTLY_ADDED_LIMIT)
            )
            MusicCategory.ALBUMS -> items.groupBy { it.album.ifBlank { "Unknown album" } }.entries.sortedBy { it.key.lowercase() }.map { it.key to it.value }
            MusicCategory.ARTISTS -> items.groupBy { it.artist.ifBlank { "Unknown artist" } }.entries.sortedBy { it.key.lowercase() }.map { it.key to it.value }
            MusicCategory.GENRES -> items.groupBy { genreOf(it) }.entries.sortedBy { it.key.lowercase() }.map { it.key to it.value }
            MusicCategory.FOLDERS -> items.groupBy { folderOf(it) }.entries.sortedBy { it.key.lowercase() }.map { it.key to it.value }
            MusicCategory.SONGS -> emptyList()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.padding(horizontal = MuviSpacing.md)) {
                MuviTopBar(
                    title = "Music",
                    subtitle = if (hasPermission) "${items.size} tracks · ${sort.label}" else "Permission needed",
                    actions = {
                        IconButton(onClick = { showSearch = !showSearch; if (!showSearch) query = "" }) {
                            Icon(
                                imageVector = if (showSearch) Icons.Outlined.Close else Icons.Outlined.Search,
                                contentDescription = "Search music",
                                tint = MuviColors.TextSecondary
                            )
                        }
                        IconButton(onClick = {
                            sort = MusicSort.entries[(sort.ordinal + 1) % MusicSort.entries.size]
                        }) {
                            Icon(Icons.AutoMirrored.Outlined.Sort, contentDescription = "Sort music", tint = MuviColors.TextSecondary)
                        }
                    }
                )
                if (showSearch) {
                    Spacer(Modifier.height(MuviSpacing.xs))
                    MuviSearchBar(query = query, onQueryChange = { query = it }, placeholder = "Search songs, albums, artists")
                }
                Spacer(Modifier.height(MuviSpacing.sm))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(MuviSpacing.sm)) {
                    items(MusicCategory.entries) { cat ->
                        MuviFilterChip(
                            label = cat.label,
                            selected = category == cat,
                            onClick = {
                                category = cat
                                selectedGroup = null
                            }
                        )
                    }
                }
                val activeGroupLabel = selectedGroup ?: playlists.firstOrNull { it.id == selectedPlaylistId }?.name
                if (activeGroupLabel != null) {
                    Spacer(Modifier.height(MuviSpacing.sm))
                    MuviFilterChip(
                        label = "$activeGroupLabel  ×",
                        selected = true,
                        onClick = { selectedGroup = null; selectedPlaylistId = null }
                    )
                }
            }

            Spacer(Modifier.height(MuviSpacing.sm))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = MuviSpacing.md, vertical = MuviSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(MuviSpacing.sm)
            ) {
                state.current?.let { current ->
                    item {
                        NowPlayingSummaryCard(
                            track = current,
                            isPlaying = state.isPlaying,
                            onTogglePlay = { music.togglePlayPause() },
                            onOpenFullPlayer = { showFullPlayer = true }
                        )
                    }
                }

                if (!hasPermission) {
                    item {
                        MuviPermissionBanner(
                            icon = Icons.Outlined.LibraryMusic,
                            title = "Allow music access",
                            message = "Grant audio access to scan local songs and album artwork.",
                            buttonLabel = "Allow music access",
                            onGrantClick = { launcher.launch(repository.requiredAudioPermission()) }
                        )
                    }
                }

                val showingGroupDetail = selectedGroup != null || (category == MusicCategory.PLAYLISTS && selectedPlaylistId != null)
                if (category != MusicCategory.SONGS && !showingGroupDetail) {
                    if (category == MusicCategory.PLAYLISTS) {
                        item {
                            MuviSurfaceCard(modifier = Modifier.fillMaxWidth().clickable { showCreatePlaylist = true }, padding = 12.dp) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.size(48.dp).clip(RoundedCornerShape(MuviRadius.sm)).background(MuviColors.AccentDim), contentAlignment = Alignment.Center) {
                                        Icon(Icons.AutoMirrored.Outlined.QueueMusic, contentDescription = null, tint = MuviColors.Accent, modifier = Modifier.size(22.dp))
                                    }
                                    Spacer(Modifier.width(MuviSpacing.md))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("New playlist", style = MaterialTheme.typography.titleMedium, color = MuviColors.Accent)
                                        Text("Create your own playlist", style = MaterialTheme.typography.bodySmall, color = MuviColors.TextSecondary)
                                    }
                                }
                            }
                        }
                    }
                    if (groups.isEmpty() && category != MusicCategory.PLAYLISTS) {
                        item {
                            MuviSurfaceCard {
                                MuviEmptyState(Icons.Outlined.LibraryMusic, "No items found", "Scan local music to browse by ${category.label.lowercase()}.")
                            }
                        }
                    } else {
                        items(groups, key = { it.first }) { (name, list) ->
                            val icon = when (category) {
                                MusicCategory.PLAYLISTS -> Icons.AutoMirrored.Outlined.QueueMusic
                                MusicCategory.ALBUMS -> Icons.Outlined.Album
                                MusicCategory.ARTISTS -> Icons.Outlined.Person
                                MusicCategory.GENRES -> Icons.Outlined.GraphicEq
                                else -> Icons.Outlined.Folder
                            }
                            MuviSurfaceCard(
                                modifier = Modifier.fillMaxWidth().clickable { selectedGroup = name },
                                padding = 10.dp
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    MuviMediaThumbnail(
                                        uri = list.firstOrNull()?.uri.orEmpty(),
                                        isVideo = false,
                                        fallbackIcon = icon,
                                        modifier = Modifier.size(48.dp),
                                        cornerRadius = MuviRadius.sm
                                    )
                                    Spacer(Modifier.width(MuviSpacing.md))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(name, style = MaterialTheme.typography.titleMedium, color = MuviColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${list.size} track(s)", style = MaterialTheme.typography.bodySmall, color = MuviColors.TextSecondary)
                                    }
                                }
                            }
                        }
                        if (category == MusicCategory.PLAYLISTS) {
                            items(playlists, key = { "pl:${it.id}" }) { pl ->
                                MuviSurfaceCard(
                                    modifier = Modifier.fillMaxWidth().clickable { selectedPlaylistId = pl.id; selectedGroup = null },
                                    padding = 10.dp
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(modifier = Modifier.size(48.dp).clip(RoundedCornerShape(MuviRadius.sm)).background(MuviColors.SurfaceElevated), contentAlignment = Alignment.Center) {
                                            Icon(Icons.Outlined.LibraryMusic, contentDescription = null, tint = MuviColors.TextSecondary, modifier = Modifier.size(22.dp))
                                        }
                                        Spacer(Modifier.width(MuviSpacing.md))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(pl.name, style = MaterialTheme.typography.titleMedium, color = MuviColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${pl.trackCount} track(s)", style = MaterialTheme.typography.bodySmall, color = MuviColors.TextSecondary)
                                        }
                                        IconButton(onClick = {
                                            scope.launch {
                                                repository.deletePlaylist(pl.id)
                                                playlists = repository.playlists()
                                                if (selectedPlaylistId == pl.id) selectedPlaylistId = null
                                            }
                                        }) { Icon(Icons.Outlined.Close, contentDescription = "Delete playlist", tint = MuviColors.TextMuted) }
                                    }
                                }
                            }
                        }
                    }
                } else if (filteredSongs.isEmpty()) {
                    item {
                        MuviSurfaceCard {
                            MuviEmptyState(
                                icon = Icons.Outlined.LibraryMusic,
                                title = "No music found",
                                message = if (hasPermission) "No audio tracks matched your filter." else "Grant audio access to scan local music."
                            )
                            if (category == MusicCategory.PLAYLISTS && selectedPlaylistId != null) {
                                Spacer(Modifier.height(MuviSpacing.sm))
                                MuviGhostButton(onClick = { showAddToPlaylist = true }) { Text("Add songs") }
                            }
                        }
                    }
                } else {
                    if (category == MusicCategory.PLAYLISTS && selectedPlaylistId != null) {
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MuviSpacing.xs)) {
                                MuviGhostButton(onClick = { showAddToPlaylist = true }) { Text("Add songs") }
                                MuviGhostButton(onClick = {
                                    renameDraft = playlists.firstOrNull { it.id == selectedPlaylistId }?.name.orEmpty()
                                    showRenamePlaylist = true
                                }) { Text("Rename") }
                                MuviGhostButton(onClick = { showReorder = true }) { Text("Reorder") }
                            }
                        }
                    }
                    itemsIndexed(filteredSongs, key = { _, item -> item.id }) { index, song ->
                        val playingThis = state.current?.id == song.id
                        MuviSurfaceCard(
                            modifier = Modifier.fillMaxWidth().clickable {
                                music.play(filteredSongs, index)
                                showFullPlayer = true
                            },
                            containerColor = if (playingThis) MuviColors.SurfaceElevated else MuviColors.Surface,
                            borderColor = if (playingThis) MuviColors.Accent.copy(alpha = 0.45f) else MuviColors.BorderSubtle,
                            padding = 10.dp
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                MuviMediaThumbnail(
                                    uri = song.uri,
                                    isVideo = false,
                                    fallbackIcon = Icons.Filled.MusicNote,
                                    modifier = Modifier.size(48.dp),
                                    cornerRadius = MuviRadius.sm
                                )
                                Spacer(Modifier.width(MuviSpacing.md))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = song.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (playingThis) MuviColors.Accent else MuviColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = listOfNotNull(
                                            song.artist.takeIf { it.isNotBlank() },
                                            formatDuration(song.durationMs).takeIf { song.durationMs > 0L }
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MuviColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { actionSong = song }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Outlined.MoreVert, contentDescription = "More actions", tint = MuviColors.TextMuted)
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }

        if (showFullPlayer && state.current != null) {
            Dialog(
                onDismissRequest = { showFullPlayer = false },
                properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
            ) {
                BPlayerFullScreen(
                    state = state,
                    featureFlags = featureFlags,
                    onCollapse = { showFullPlayer = false },
                    onTogglePlay = { music.togglePlayPause() },
                    onPrevious = { music.previous() },
                    onNext = { music.next() },
                    onSeekTo = { music.seekTo(it) },
                    onToggleShuffle = { music.toggleShuffle() },
                    onCycleRepeat = { music.cycleRepeatMode() },
                    onPlayAt = { music.playAt(it) },
                    onRemoveFromQueue = { music.removeFromQueue(it) },
                    onClearQueue = { music.clearQueue(); showFullPlayer = false },
                    onSetPlaybackSpeed = { music.setPlaybackSpeed(it) },
                    sleepEndsAtMs = sleepState.endsAtMs,
                    sleepFading = sleepState.fading,
                    onStartSleep = { music.startSleepTimer(it) },
                    onCancelSleep = { music.cancelSleepTimer() }
                )
            }
        }
    }

    actionSong?.let { song ->
        AlertDialog(
            onDismissRequest = { actionSong = null },
            containerColor = MuviColors.Surface,
            title = { Text(song.title, color = MuviColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    SongAction("Play next") { music.playNext(song); actionSong = null }
                    SongAction("Add to queue") { music.addToQueue(song); actionSong = null }
                    if (category == MusicCategory.PLAYLISTS && selectedPlaylistId != null) {
                        SongAction("Remove from playlist") {
                            val pid = selectedPlaylistId!!
                            scope.launch {
                                repository.removeFromPlaylist(pid, song.id)
                                playlistSongs = repository.playlistMusic(pid)
                                playlists = repository.playlists()
                            }
                            actionSong = null
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { actionSong = null }) { Text("Close", color = MuviColors.TextSecondary) } }
        )
    }

    if (showRenamePlaylist && selectedPlaylistId != null) {
        val pid = selectedPlaylistId!!
        AlertDialog(
            onDismissRequest = { showRenamePlaylist = false },
            containerColor = MuviColors.Surface,
            title = { Text("Rename playlist", color = MuviColors.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    placeholder = { Text("Playlist name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = renameDraft.trim()
                    if (name.isNotEmpty()) {
                        scope.launch {
                            repository.renamePlaylist(pid, name)
                            playlists = repository.playlists()
                        }
                    }
                    showRenamePlaylist = false
                }) { Text("Save", color = MuviColors.Accent) }
            },
            dismissButton = { TextButton(onClick = { showRenamePlaylist = false }) { Text("Cancel", color = MuviColors.TextSecondary) } }
        )
    }

    if (showReorder && selectedPlaylistId != null) {
        val pid = selectedPlaylistId!!
        PlaylistReorderDialog(
            title = playlists.firstOrNull { it.id == pid }?.name.orEmpty(),
            songs = playlistSongs,
            onMove = { musicId, target ->
                scope.launch {
                    repository.movePlaylistItem(pid, musicId, target)
                    playlistSongs = repository.playlistMusic(pid)
                }
            },
            onDismiss = { showReorder = false }
        )
    }

    if (showCreatePlaylist) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false; newPlaylistName = "" },
            containerColor = MuviColors.Surface,
            title = { Text("New playlist", color = MuviColors.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    singleLine = true,
                    placeholder = { Text("Playlist name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = newPlaylistName.trim().ifBlank { "Playlist ${playlists.size + 1}" }
                    scope.launch {
                        repository.createPlaylist(name)
                        playlists = repository.playlists()
                    }
                    newPlaylistName = ""
                    showCreatePlaylist = false
                }) { Text("Create", color = MuviColors.Accent) }
            },
            dismissButton = { TextButton(onClick = { showCreatePlaylist = false; newPlaylistName = "" }) { Text("Cancel", color = MuviColors.TextSecondary) } }
        )
    }

    if (showAddToPlaylist && selectedPlaylistId != null) {
        val pid = selectedPlaylistId!!
        val inPlaylist = playlistSongs.map { it.id }.toSet()
        AlertDialog(
            onDismissRequest = { showAddToPlaylist = false },
            containerColor = MuviColors.Surface,
            title = { Text("Add songs", color = MuviColors.TextPrimary) },
            text = {
                LazyColumn {
                    items(items, key = { it.id }) { song ->
                        val added = song.id in inPlaylist
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                scope.launch {
                                    if (added) repository.removeFromPlaylist(pid, song.id) else repository.addToPlaylist(pid, song.id)
                                    playlistSongs = repository.playlistMusic(pid)
                                    playlists = repository.playlists()
                                }
                            }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(song.title, color = MuviColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(song.artist, color = MuviColors.TextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            }
                            Text(if (added) "Remove" else "Add", color = if (added) MuviColors.TextMuted else MuviColors.Accent, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAddToPlaylist = false }) { Text("Done", color = MuviColors.Accent) } }
        )
    }

    if (showQueue) {
        AlertDialog(
            onDismissRequest = { showQueue = false },
            containerColor = MuviColors.Surface,
            title = { Text("Playback Queue (${state.queue.size})", color = MuviColors.TextPrimary) },
            text = {
                if (state.queue.isEmpty()) {
                    Text("Queue is empty.", color = MuviColors.TextSecondary)
                } else {
                    LazyColumn(modifier = Modifier.height(280.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(state.queue) { idx, track ->
                            val active = idx == state.currentIndex
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(MuviRadius.sm))
                                    .background(if (active) MuviColors.AccentContainer else Color.Transparent)
                                    .clickable {
                                        music.playAt(idx)
                                        showQueue = false
                                    }
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${idx + 1}. ${track.title}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (active) MuviColors.Accent else MuviColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MuviColors.TextSecondary,
                                    maxLines = 1,
                                    modifier = Modifier.padding(start = 8.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showQueue = false }) { Text("Close") } }
        )
    }

    if (showEq) {
        AlertDialog(
            onDismissRequest = { showEq = false },
            containerColor = MuviColors.Surface,
            title = {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Equalizer", color = MuviColors.TextPrimary)
                    Switch(checked = eqState.enabled, onCheckedChange = { AudioEffectsManager.setEnabled(it) }, enabled = eqState.available)
                }
            },
            text = {
                if (!eqState.available) {
                    Text("Start audio playback to attach the device Equalizer.", color = MuviColors.TextSecondary)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(MuviSpacing.xs)) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(MuviSpacing.xs)
                        ) {
                            AudioEffectsManager.presetNames.forEach { name ->
                                TextButton(onClick = { AudioEffectsManager.applyNamedPreset(name) }) { Text(name) }
                            }
                        }
                        eqState.bands.forEach { band ->
                            Text("${band.centerFreqHz} Hz (${band.levelMb / 100} dB)", style = MaterialTheme.typography.bodySmall, color = MuviColors.TextSecondary)
                            Slider(
                                value = band.levelMb.toFloat(),
                                onValueChange = { AudioEffectsManager.setBandLevel(band.index, it.toInt().toShort()) },
                                valueRange = eqState.minLevelMb.toFloat()..eqState.maxLevelMb.toFloat(),
                                enabled = eqState.enabled,
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showEq = false }) { Text("Close") } }
        )
    }

    if (showLyrics) {
        val activeIdx = LyricsParser.activeLineIndex(lyrics, state.positionMs)
        AlertDialog(
            onDismissRequest = { showLyrics = false },
            containerColor = MuviColors.Surface,
            title = { Text(state.current?.title ?: "Lyrics", color = MuviColors.TextPrimary) },
            text = {
                if (lyrics.isEmpty()) {
                    Text("No sidecar .lrc lyrics file found next to this track.", color = MuviColors.TextSecondary)
                } else {
                    LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(MuviSpacing.xs)) {
                        itemsIndexed(lyrics) { idx, line ->
                            val active = idx == activeIdx
                            Text(
                                text = line.text,
                                color = if (active) MuviColors.Accent else MuviColors.TextSecondary,
                                style = if (active) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLyrics = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun NowPlayingSummaryCard(
    track: MusicItem,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onOpenFullPlayer: () -> Unit
) {
    MuviSurfaceCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenFullPlayer),
        containerColor = MuviColors.SurfaceElevated,
        borderColor = MuviColors.Border,
        padding = 10.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MuviMediaThumbnail(
                uri = track.uri,
                isVideo = false,
                fallbackIcon = Icons.Filled.MusicNote,
                modifier = Modifier.size(48.dp),
                cornerRadius = MuviRadius.sm
            )
            Spacer(Modifier.width(MuviSpacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text("Now Playing", style = MaterialTheme.typography.labelSmall, color = MuviColors.Accent)
                Text(track.title, style = MaterialTheme.typography.titleMedium, color = MuviColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, style = MaterialTheme.typography.bodySmall, color = MuviColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onTogglePlay) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = MuviColors.Accent
                )
            }
        }
    }
}

@Composable
private fun SongAction(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(MuviRadius.sm)).clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MuviColors.TextPrimary)
    }
}

/** A plain list where a long press lifts a row and a drag changes its place. */
@Composable
private fun PlaylistReorderDialog(
    title: String,
    songs: List<MusicItem>,
    onMove: (String, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val rowHeightPx = with(LocalDensity.current) { 56.dp.toPx() }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MuviColors.Surface,
        title = { Text("Reorder · $title", color = MuviColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            if (songs.isEmpty()) {
                Text("This playlist has no songs yet.", color = MuviColors.TextSecondary)
            } else {
                Column(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        "Hold a row, then drag it up or down.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MuviColors.TextSecondary,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    songs.forEachIndexed { index, song ->
                        val dragging = dragId == song.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .zIndex(if (dragging) 1f else 0f)
                                .offset { IntOffset(0, if (dragging) dragOffset.roundToInt() else 0) }
                                .clip(RoundedCornerShape(MuviRadius.sm))
                                .background(if (dragging) MuviColors.SurfaceElevated else Color.Transparent)
                                .pointerInput(song.id, songs.size) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { dragId = song.id; dragOffset = 0f },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragOffset += amount.y
                                        },
                                        onDragEnd = {
                                            val shift = (dragOffset / rowHeightPx).roundToInt()
                                            val target = (index + shift).coerceIn(0, songs.size - 1)
                                            dragId = null
                                            dragOffset = 0f
                                            if (target != index) onMove(song.id, target)
                                        },
                                        onDragCancel = { dragId = null; dragOffset = 0f }
                                    )
                                }
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.DragHandle, contentDescription = null, tint = MuviColors.TextMuted, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "${index + 1}. ${song.title}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MuviColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = MuviColors.Accent) } }
    )
}

private fun genreOf(item: MusicItem): String = item.genre.ifBlank { "Unknown genre" }

private fun folderOf(item: MusicItem): String {
    val path = runCatching { Uri.parse(item.uri).path }.getOrNull().orEmpty()
    val parent = path.substringBeforeLast('/', "")
    return parent.substringAfterLast('/', "").ifBlank { item.album.ifBlank { "Device" } }
}

private fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val m = total / 60
    val s = total % 60
    return "%d:%02d".format(m, s)
}
