@file:OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)

package com.muvi.feature.video

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.util.Size
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.withStyle
import androidx.core.content.FileProvider
import com.muvi.core.common.SortPreferences
import com.muvi.core.common.ViewPreferences
import com.muvi.core.common.naturalNameComparator
import com.muvi.core.data.MediaRepository
import com.muvi.core.data.VideoFileResult
import com.muvi.core.model.VideoItem
import com.muvi.core.permissions.hasPermission
import com.muvi.designsystem.backdrop.GlassIconButton
import com.muvi.designsystem.components.MuviGlassSegmented
import com.muvi.designsystem.components.MuviLogo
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
import java.io.File

private enum class VideoFilter(val label: String) {
    ALL("All"),
    CONTINUE("Continue"),
    PLAYLISTS("Playlists"),
    STREAMS("Streams"),
    NETWORK("Network"),
    FOLDERS("Folders"),
    HISTORY("History")
}

/** List / Grid / Compact file views (approved prototype design). */
private enum class VideoViewMode(val label: String) {
    LIST("List"), GRID("Grid"), COMPACT("Compact")
}

private enum class VideoSort(val label: String, val group: String) {
    NEWEST("Newest", "Date"),
    OLDEST("Oldest", "Date"),
    NAME_AZ("Name A–Z", "Name"),
    NAME_ZA("Name Z–A", "Name"),
    DURATION_DESC("Longest", "Duration"),
    DURATION_ASC("Shortest", "Duration"),
    SIZE_DESC("Largest", "Size"),
    SIZE_ASC("Smallest", "Size"),
    FOLDER_AZ("Folder A–Z", "Folder")
}

private fun List<VideoItem>.applySort(sort: VideoSort): List<VideoItem> = when (sort) {
    VideoSort.NEWEST -> sortedByDescending { it.dateAdded }
    VideoSort.OLDEST -> sortedBy { it.dateAdded }
    // Natural name order so series episodes stay E1, E2, ... E10.
    VideoSort.NAME_AZ -> sortedWith(naturalNameComparator<VideoItem> { it.title }.thenByDescending { it.dateAdded })
    VideoSort.NAME_ZA -> sortedWith(naturalNameComparator<VideoItem> { it.title }.reversed().thenByDescending { it.dateAdded })
    VideoSort.DURATION_DESC -> sortedWith(compareByDescending<VideoItem> { it.durationMs }.then(naturalNameComparator { it.title }))
    VideoSort.DURATION_ASC -> sortedWith(compareBy<VideoItem> { it.durationMs }.then(naturalNameComparator { it.title }))
    VideoSort.SIZE_DESC -> sortedWith(compareByDescending<VideoItem> { it.sizeBytes }.then(naturalNameComparator { it.title }))
    VideoSort.SIZE_ASC -> sortedWith(compareBy<VideoItem> { it.sizeBytes }.then(naturalNameComparator { it.title }))
    VideoSort.FOLDER_AZ -> sortedWith(
        naturalNameComparator<VideoItem> { it.folder.ifBlank { "Device" } }
            .then(naturalNameComparator { it.title })
    )
}

@Composable
fun VideoScreen(repository: MediaRepository, onPlay: (String) -> Unit = {}, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var hasPermission by remember { mutableStateOf(context.hasPermission(repository.requiredVideoPermission())) }
    var filter by rememberSaveable { mutableStateOf(VideoFilter.ALL) }
    // Restored from durable prefs so the chosen sort survives app close /
    // process death (rememberSaveable alone reset it to Newest).
    var sort by rememberSaveable {
        mutableStateOf(
            VideoSort.valueOf(
                SortPreferences.load(
                    context, SortPreferences.KEY_VIDEO_SORT,
                    VideoSort.entries.map { it.name }.toSet(), VideoSort.NEWEST.name,
                )
            )
        )
    }
    var selectedFolder by rememberSaveable { mutableStateOf<String?>(null) }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    // View choice: per-folder inside a folder, one global choice for the
    // other tabs. Loaded synchronously so the saved view shows at once.
    var viewMode by remember(filter, selectedFolder) {
        mutableStateOf(
            runCatching {
                VideoViewMode.valueOf(
                    if (filter == VideoFilter.FOLDERS && selectedFolder != null) {
                        ViewPreferences.loadForFolder(context, selectedFolder.orEmpty())
                    } else {
                        ViewPreferences.loadGlobal(context)
                    }
                )
            }.getOrDefault(VideoViewMode.LIST)
        )
    }
    var detailsFor by remember { mutableStateOf<VideoItem?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var sortDialogOpen by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<VideoItem?>(null) }
    var folderOptions by remember { mutableStateOf<Pair<String, List<VideoItem>>?>(null) }
    var renamingFolder by remember { mutableStateOf<Pair<String, List<VideoItem>>?>(null) }
    var deletingFolder by remember { mutableStateOf<Pair<String, List<VideoItem>>?>(null) }
    var deleting by remember { mutableStateOf<List<VideoItem>?>(null) }
    var pendingRetry by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingDenied by remember { mutableStateOf<(() -> Unit)?>(null) }
    var initialLoadDone by remember { mutableStateOf(false) }

    // One back press = one step back. Without this the system back pops the
    // whole Videos tab to the Downloads home, even from inside a folder.
    BackHandler(enabled = selectionMode || selectedFolder != null || showSearch) {
        when {
            selectionMode -> { selectionMode = false; selectedIds = emptySet() }
            selectedFolder != null -> selectedFolder = null
            else -> { showSearch = false; query = "" }
        }
    }

    fun showToast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun refresh() {
        refreshTick++
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (granted) scope.launch { items = repository.scanVideos() }
    }

    val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val retry = pendingRetry
        val denied = pendingDenied
        pendingRetry = null
        pendingDenied = null
        if (result.resultCode == Activity.RESULT_OK && retry != null) {
            retry()
        } else if (denied != null) {
            denied()
        } else {
            showToast("Permission denied")
            refresh()
        }
    }

    fun renameVideo(video: VideoItem, newName: String, allowConsent: Boolean = true) {
        scope.launch {
            when (val result = repository.renameVideo(video, newName)) {
                is VideoFileResult.Success -> {
                    // Live update first, then rescan reconciles with storage.
                    items = items.map { if (it.id == video.id) it.copy(title = newName.trim()) else it }
                    renaming = null
                    refresh()
                }
                is VideoFileResult.NeedsConsent -> if (allowConsent) {
                    pendingRetry = { renameVideo(video, newName, allowConsent = false) }
                    consentLauncher.launch(IntentSenderRequest.Builder(result.intentSender).build())
                } else {
                    showToast("Permission denied")
                }
                is VideoFileResult.Failure -> showToast(result.message)
            }
        }
    }

    fun deleteVideos(targets: List<VideoItem>, allowConsent: Boolean = true) {
        if (targets.isEmpty()) {
            deleting = null
            selectedIds = emptySet()
            selectionMode = false
            refresh()
            return
        }
        val head = targets.first()
        val rest = targets.drop(1)
        scope.launch {
            when (val result = repository.deleteVideo(head)) {
                is VideoFileResult.Success -> {
                    items = items.filterNot { it.id == head.id }
                    deleteVideos(rest, allowConsent)
                }
                is VideoFileResult.NeedsConsent -> if (allowConsent) {
                    pendingRetry = { deleteVideos(targets, allowConsent = false) }
                    consentLauncher.launch(IntentSenderRequest.Builder(result.intentSender).build())
                } else {
                    showToast("Permission denied")
                    deleteVideos(rest, allowConsent)
                }
                is VideoFileResult.Failure -> {
                    showToast(result.message)
                    deleteVideos(rest, allowConsent)
                }
            }
        }
    }

    fun renameFolder(folder: String, videos: List<VideoItem>, newName: String, allowConsent: Boolean = true) {
        val trimmed = newName.trim()
        scope.launch {
            when (val result = repository.renameFolder(videos, trimmed)) {
                is VideoFileResult.Success -> {
                    // Live rename in the list, then rescan reconciles with storage.
                    val ids = videos.map { it.id }.toSet()
                    items = items.map { if (it.id in ids) it.copy(folder = trimmed) else it }
                    if (selectedFolder == folder) selectedFolder = trimmed
                    renamingFolder = null
                    showToast("Folder renamed to \"$trimmed\"")
                    refresh()
                }
                is VideoFileResult.NeedsConsent -> if (allowConsent) {
                    pendingRetry = { renameFolder(folder, videos, trimmed, allowConsent = false) }
                    consentLauncher.launch(IntentSenderRequest.Builder(result.intentSender).build())
                } else {
                    showToast("Permission denied — folder not renamed")
                }
                is VideoFileResult.Failure -> showToast(result.message)
            }
        }
    }

    fun deleteFolder(folder: String, videos: List<VideoItem>, consentRoundsLeft: Int = 4) {
        // Optimistic: the folder disappears from the list immediately; a denied consent
        // or failure restores it via rescan below. Consent is requested before anything
        // is deleted, so denying it leaves every file in place.
        val ids = videos.map { it.id }.toSet()
        items = items.filterNot { it.id in ids }
        if (selectedFolder == folder) selectedFolder = null
        scope.launch {
            when (val result = repository.deleteFolder(videos)) {
                is VideoFileResult.Success -> {
                    repository.invalidateVideoScan()
                    showToast("Folder \"$folder\" deleted (${result.deletedCount} videos)")
                    refresh()
                }
                is VideoFileResult.NeedsConsent -> if (consentRoundsLeft > 0) {
                    // One consent round per storage volume; retry may ask for the next.
                    pendingRetry = { deleteFolder(folder, videos, consentRoundsLeft - 1) }
                    pendingDenied = {
                        repository.invalidateVideoScan()
                        showToast("Permission denied — folder not deleted")
                        refresh()
                    }
                    consentLauncher.launch(IntentSenderRequest.Builder(result.intentSender).build())
                } else {
                    repository.invalidateVideoScan()
                    showToast("Permission denied — folder not deleted")
                    refresh()
                }
                is VideoFileResult.Failure -> {
                    repository.invalidateVideoScan()
                    showToast(result.message)
                    refresh()
                }
            }
        }
    }

    fun shareVideos(videos: List<VideoItem>) {
        val uris = ArrayList<Uri>()
        videos.forEach { video ->
            val uri = Uri.parse(video.uri)
            when (uri.scheme?.lowercase()) {
                "content" -> uris.add(uri)
                "file" -> runCatching {
                    val path = uri.path ?: return@runCatching null
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(path))
                }.getOrNull()?.let { uris.add(it) }
            }
        }
        if (uris.isEmpty()) {
            showToast("These videos cannot be shared")
            return
        }
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = "video/*"
                putExtra(Intent.EXTRA_STREAM, uris.first())
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "video/*"
                putExtra(Intent.EXTRA_STREAM, uris)
            }
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { context.startActivity(Intent.createChooser(intent, "Share video")) }
            .onFailure { showToast("No app can share this file") }
    }

    fun toggleSelection(id: String) {
        selectedIds = toggleSelectionSet(selectedIds, id)
    }

    fun enterSelection(id: String) {
        selectionMode = true
        selectedIds = setOf(id)
    }

    fun exitSelection() {
        selectionMode = false
        selectedIds = emptySet()
    }

    fun toggleWatched(video: VideoItem) {
        val dur = video.durationMs.takeIf { it > 0L } ?: video.durationSeenMs
        val watched = isWatched(video)
        val newPos = if (watched) 0L else dur
        // Optimistic local update; DB save keeps Continue Watching
        // consistent (finished drops out, unmarked drops out too).
        items = items.map { if (it.id == video.id) it.copy(positionMs = newPos) else it }
        detailsFor = detailsFor?.copy(positionMs = newPos)
        scope.launch {
            runCatching { repository.saveVideoProgress(video.id, newPos, dur) }
        }
        showToast(if (watched) "Marked as not watched" else "Marked as watched")
    }

    fun refreshLibrary() {
        if (refreshing) return
        refreshing = true
        exitSelection()
        scope.launch {
            try {
                // Read the device again so files deleted in another app disappear here.
                repository.invalidateVideoScan()
                items = repository.scanVideos(force = true)
                showToast("Library refreshed")
            } finally {
                refreshing = false
            }
        }
    }

    LaunchedEffect(hasPermission, refreshTick) {
        // Show the stored rows immediately, then rescan the device on a worker thread.
        items = repository.videos()
        if (hasPermission) items = repository.scanVideos()
        initialLoadDone = true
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
        // Continue Watching / History are always most-recently-watched first,
        // independent of the library sort choice.
        if (filter == VideoFilter.CONTINUE || filter == VideoFilter.HISTORY) {
            searched.sortedWith(
                compareByDescending<VideoItem> { it.lastPlayedAt }.thenByDescending { it.dateAdded },
            )
        } else {
            searched.applySort(sort)
        }
    }

    val folders by rememberDerivedBackground(emptyList<Map.Entry<String, List<VideoItem>>>(), items, sort) {
        val grouped = items.groupBy { it.folder.ifBlank { "Device" } }
        when (sort) {
            VideoSort.NAME_AZ, VideoSort.FOLDER_AZ -> grouped.entries.sortedWith(naturalNameComparator { it.key })
            VideoSort.SIZE_ASC -> grouped.entries.sortedBy { it.value.sumOf { v -> v.sizeBytes } }
            VideoSort.SIZE_DESC -> grouped.entries.sortedByDescending { it.value.sumOf { v -> v.sizeBytes } }
            else -> grouped.entries.sortedByDescending { it.value.size }
        }
    }

    val continueWatching by rememberDerivedBackground(emptyList<VideoItem>(), items) {
        // Most recently watched first — not newest file. Watching from a
        // folder (or anywhere) stamps lastPlayedAt, so it leads here.
        continueWatchingOrder(items)
    }
    val hero = continueWatching.firstOrNull() ?: items.maxByOrNull { it.dateAdded }
    val recentlyAdded = remember(items) { items.sortedByDescending { it.dateAdded }.take(10) }
    // Trending Now shelf (Prototype A): most recently watched first,
    // then newest — local library only, no fake streaming data.
    val trendingNow = remember(items) {
        items.sortedWith(
            compareByDescending<VideoItem> { it.lastPlayedAt }
                .thenByDescending { it.dateAdded }
        ).take(10)
    }
    val shelves = remember(hero, continueWatching, trendingNow, recentlyAdded) {
        dedupeShelves(hero?.id, continueWatching, trendingNow, recentlyAdded)
    }
    val selectedVideos = remember(items, selectedIds) { items.filter { it.id in selectedIds } }
    val isListFilter = filter == VideoFilter.ALL || filter == VideoFilter.CONTINUE ||
        filter == VideoFilter.HISTORY || filter == VideoFilter.FOLDERS
    // Hero tile shows on All whatever the saved sort is — gating it on
    // Newest made it vanish once sort-by-name persisted.
    // Hero+shelves stay during selection: removing them shifted the whole
    // list, hid the selected shelf item and lost the scroll spot.
    val isBrowsingAll = filter == VideoFilter.ALL && query.isBlank()
    val listBottomSpace = if (selectionMode) 210.dp else 132.dp
    // One shared LazyColumn state carried the scroll offset across tabs
    // (Continue -> Folders -> back landed mid-list). A fresh state per
    // tab/folder starts each at the top; the folder list keeps its own
    // state so Back from a folder returns to the same place.
    val listState = remember(filter, selectedFolder) { LazyListState() }
    // Separate state per view: sharing one LazyListState between List and
    // Compact (different item heights) caused overlap glitches on switch.
    val compactState = remember(filter, selectedFolder) { LazyListState() }
    val gridState = remember(filter, selectedFolder) { LazyGridState() }
    val folderListState = rememberLazyListState()
    // Single view-mode switch (v1.0.28): lives below Continue Watching on
    // Home (sticky while scrolling the library below it), never duplicated
    // at the top. Choice persists globally / per folder as before.
    val selectViewMode: (VideoViewMode) -> Unit = { mode ->
        if (mode != viewMode) {
            // Home All is one column: switching only re-renders the library
            // section below the toggle, scroll spot stays put. Other tabs
            // keep their per-view scroll index.
            if (!isBrowsingAll) {
                val index = when (viewMode) {
                    VideoViewMode.GRID -> gridState.firstVisibleItemIndex
                    VideoViewMode.COMPACT -> compactState.firstVisibleItemIndex
                    VideoViewMode.LIST -> listState.firstVisibleItemIndex
                }
                scope.launch {
                    runCatching {
                        when (mode) {
                            VideoViewMode.GRID -> gridState.scrollToItem(index)
                            VideoViewMode.COMPACT -> compactState.scrollToItem(index)
                            VideoViewMode.LIST -> listState.scrollToItem(index)
                        }
                    }
                }
            }
            viewMode = mode
        }
        if (filter == VideoFilter.FOLDERS && selectedFolder != null) {
            ViewPreferences.saveForFolder(context, selectedFolder.orEmpty(), mode.name)
        } else {
            ViewPreferences.saveGlobal(context, mode.name)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (selectionMode && isListFilter) {
                SelectionHeader(
                    count = selectedVideos.size,
                    allSelected = filtered.isNotEmpty() && selectedVideos.size == filtered.size,
                    onClose = { exitSelection() },
                    onToggleAll = {
                        selectedIds = if (selectedVideos.size == filtered.size) emptySet() else filtered.map { it.id }.toSet()
                    }
                )
            } else {
                VideoHeader(
                    count = items.size,
                    hasPermission = hasPermission,
                    sort = sort,
                    searchOpen = showSearch,
                    refreshing = refreshing,
                    showSelect = isListFilter && filtered.isNotEmpty(),
                    onRefresh = { refreshLibrary() },
                    onToggleSearch = { showSearch = !showSearch; if (!showSearch) query = "" },
                    onOpenSort = { sortDialogOpen = true },
                    onSelect = { selectionMode = true }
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
                onSelect = { f ->
                    filter = f
                    if (f != VideoFilter.FOLDERS) selectedFolder = null
                    exitSelection()
                },
                onClearFolder = { selectedFolder = null }
            )

            if (filter == VideoFilter.FOLDERS && selectedFolder != null && !selectionMode) {
                Box(modifier = Modifier.padding(horizontal = MuviSpacing.md)) {
                    FolderBar(
                        folder = selectedFolder.orEmpty(),
                        videos = filtered,
                        onBack = { selectedFolder = null }
                    )
                }
            }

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
                    state = folderListState,
                    loading = !initialLoadDone,
                    onPick = { selectedFolder = it },
                    onOptions = { name, list -> folderOptions = name to list }
                )

                filtered.isEmpty() && (!initialLoadDone ||
                    (items.isNotEmpty() && query.isBlank() && filter == VideoFilter.ALL)) ->
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(MuviSpacing.lg),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 3.dp,
                                color = MuviColors.Accent
                            )
                            Spacer(Modifier.height(MuviSpacing.sm))
                            Text(
                                text = "Loading videos…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MuviColors.TextSecondary
                            )
                        }
                    }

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

                // Home (All): hero + Continue Watching first, then the
                // List/Grid/Compact switch sticky below them; only the
                // library section under it changes with the mode.
                isBrowsingAll -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = MuviSpacing.md, vertical = MuviSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(MuviSpacing.sm)
                ) {
                    if (hero != null) {
                        item(key = "continue-hero", contentType = "hero") {
                            HeroCard(video = hero, selected = hero.id in selectedIds,
                                selectionMode = selectionMode,
                                onPlay = { if (selectionMode) toggleSelection(hero.id) else onPlay(hero.id) },
                                onLongClick = { if (selectionMode) toggleSelection(hero.id) else enterSelection(hero.id) })
                        }
                        item(key = "continue-shelf", contentType = "shelves") {
                            CinemaShelves(shelves.first, shelves.second, shelves.third,
                                selectedIds, selectionMode,
                                onVideoClick = { if (selectionMode) toggleSelection(it.id) else onPlay(it.id) },
                                onLongClick = { if (selectionMode) toggleSelection(it.id) else enterSelection(it.id) },
                                showRest = false)
                        }
                    }
                    stickyHeader(key = "view-mode-toggle", contentType = "toggle") {
                        ViewModeToggle(
                            mode = viewMode,
                            inFolder = false,
                            onSelect = selectViewMode
                        )
                    }
                    if (hero != null) {
                        item(key = "cinema-shelves", contentType = "shelves") {
                            CinemaShelves(shelves.first, shelves.second, shelves.third,
                                selectedIds, selectionMode,
                                onVideoClick = { if (selectionMode) toggleSelection(it.id) else onPlay(it.id) },
                                onLongClick = { if (selectionMode) toggleSelection(it.id) else enterSelection(it.id) },
                                showContinue = false)
                        }
                    }
                    item(key = "all-videos-header", contentType = "header") {
                        Text(
                            text = "All videos · ${filtered.size}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MuviColors.TextPrimary,
                            modifier = Modifier.padding(top = MuviSpacing.sm)
                        )
                    }
                    when (viewMode) {
                        VideoViewMode.GRID -> items(
                            filtered.chunked(2),
                            key = { row -> row.joinToString("-") { it.id } },
                            contentType = { "video-row" }
                        ) { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                row.forEach { video ->
                                    Box(modifier = Modifier.weight(1f)) {
                                        VideoPosterCard(
                                            video = video,
                                            selected = video.id in selectedIds,
                                            selectionMode = selectionMode,
                                            onClick = { if (selectionMode) toggleSelection(video.id) else onPlay(video.id) },
                                            onLongClick = { if (selectionMode) toggleSelection(video.id) else enterSelection(video.id) },
                                            onDetails = { detailsFor = video },
                                            onRename = { renaming = video },
                                            onDelete = { deleting = listOf(video) },
                                            onShare = { shareVideos(listOf(video)) }
                                        )
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                        VideoViewMode.COMPACT -> itemsIndexed(
                            filtered, key = { _, it -> it.id }, contentType = { _, _ -> "video" }
                        ) { index, video ->
                            VideoCompactRow(
                                video = video,
                                selected = video.id in selectedIds,
                                selectionMode = selectionMode,
                                first = index == 0,
                                last = index == filtered.lastIndex,
                                onClick = { if (selectionMode) toggleSelection(video.id) else onPlay(video.id) },
                                onLongClick = {
                                    if (selectionMode) toggleSelection(video.id) else detailsFor = video
                                }
                            )
                        }
                        VideoViewMode.LIST -> items(
                            filtered, key = { it.id }, contentType = { "video" }
                        ) { video ->
                            VideoListItem(
                                video = video,
                                selected = video.id in selectedIds,
                                selectionMode = selectionMode,
                                onClick = { if (selectionMode) toggleSelection(video.id) else onPlay(video.id) },
                                onLongClick = { if (selectionMode) toggleSelection(video.id) else enterSelection(video.id) },
                                onDetails = { detailsFor = video },
                                onRename = { renaming = video },
                                onDelete = { deleting = listOf(video) },
                                onShare = { shareVideos(listOf(video)) }
                            )
                        }
                    }
                    item { Spacer(Modifier.height(listBottomSpace)) }
                }

                viewMode == VideoViewMode.GRID -> LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = MuviSpacing.md, vertical = MuviSpacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    stickyHeader(key = "view-mode-toggle", contentType = "toggle") {
                        ViewModeToggle(
                            mode = viewMode,
                            inFolder = filter == VideoFilter.FOLDERS && selectedFolder != null,
                            onSelect = selectViewMode
                        )
                    }
                    if (isBrowsingAll) {
                        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                            Text("All videos · ${filtered.size}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MuviColors.TextPrimary)
                        }
                    }
                    items(filtered, key = { it.id }, contentType = { "video" }) { video ->
                        VideoPosterCard(
                            video = video,
                            selected = video.id in selectedIds,
                            selectionMode = selectionMode,
                            onClick = { if (selectionMode) toggleSelection(video.id) else onPlay(video.id) },
                            onLongClick = { if (selectionMode) toggleSelection(video.id) else enterSelection(video.id) },
                            onDetails = { detailsFor = video },
                            onRename = { renaming = video },
                            onDelete = { deleting = listOf(video) },
                            onShare = { shareVideos(listOf(video)) }
                        )
                    }
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        Spacer(Modifier.height(listBottomSpace))
                    }
                }

                viewMode == VideoViewMode.COMPACT -> LazyColumn(
                    state = compactState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = MuviSpacing.md, vertical = MuviSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    stickyHeader(key = "view-mode-toggle", contentType = "toggle") {
                        ViewModeToggle(
                            mode = viewMode,
                            inFolder = filter == VideoFilter.FOLDERS && selectedFolder != null,
                            onSelect = selectViewMode
                        )
                    }
                    if (isBrowsingAll) {
                        item {
                            Text("All videos · ${filtered.size}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MuviColors.TextPrimary,
                                modifier = Modifier.padding(bottom = MuviSpacing.sm))
                        }
                    }
                    itemsIndexed(filtered, key = { _, it -> it.id }, contentType = { _, _ -> "video" }) { index, video ->
                        VideoCompactRow(
                            video = video,
                            selected = video.id in selectedIds,
                            selectionMode = selectionMode,
                            first = index == 0,
                            last = index == filtered.lastIndex,
                            onClick = { if (selectionMode) toggleSelection(video.id) else onPlay(video.id) },
                            // Compact has no ⋮: long-press opens Details
                            // (selection long-press stays in other views).
                            onLongClick = {
                                if (selectionMode) toggleSelection(video.id) else detailsFor = video
                            }
                        )
                    }
                    item { Spacer(Modifier.height(listBottomSpace)) }
                }

                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = MuviSpacing.md, vertical = MuviSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(MuviSpacing.sm)
                ) {
                    stickyHeader(key = "view-mode-toggle", contentType = "toggle") {
                        ViewModeToggle(
                            mode = viewMode,
                            inFolder = filter == VideoFilter.FOLDERS && selectedFolder != null,
                            onSelect = selectViewMode
                        )
                    }
                    if (isBrowsingAll && hero != null) {
                        item(key = "continue-hero", contentType = "hero") {
                            HeroCard(video = hero, selected = hero.id in selectedIds,
                                selectionMode = selectionMode,
                                onPlay = { if (selectionMode) toggleSelection(hero.id) else onPlay(hero.id) },
                                onLongClick = { if (selectionMode) toggleSelection(hero.id) else enterSelection(hero.id) })
                        }
                    }
                    if (isBrowsingAll && hero != null) {
                        item(key = "cinema-shelves", contentType = "shelves") {
                            CinemaShelves(shelves.first, shelves.second, shelves.third,
                                selectedIds, selectionMode,
                                onVideoClick = { if (selectionMode) toggleSelection(it.id) else onPlay(it.id) },
                                onLongClick = { if (selectionMode) toggleSelection(it.id) else enterSelection(it.id) })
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
                    items(filtered, key = { it.id }, contentType = { "video" }) { video ->
                        VideoListItem(
                            video = video,
                            selected = video.id in selectedIds,
                            selectionMode = selectionMode,
                            onClick = { if (selectionMode) toggleSelection(video.id) else onPlay(video.id) },
                            onLongClick = { if (selectionMode) toggleSelection(video.id) else enterSelection(video.id) },
                            onDetails = { detailsFor = video },
                            onRename = { renaming = video },
                            onDelete = { deleting = listOf(video) },
                            onShare = { shareVideos(listOf(video)) }
                        )
                    }
                    item { Spacer(Modifier.height(listBottomSpace)) }
                }
            }
        }

        if (selectionMode && isListFilter) {
            SelectionActionBar(
                selectedCount = selectedVideos.size,
                onRename = { selectedVideos.singleOrNull()?.let { renaming = it } },
                onDelete = { deleting = selectedVideos },
                onShare = { shareVideos(selectedVideos) },
                // Above the floating glass dock (58dp + margins), never under it.
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 0.dp)
                    .padding(bottom = 92.dp)
            )
        }
    }

    detailsFor?.let { video ->
        VideoDetailsSheet(
            video = video,
            onDismiss = { detailsFor = null },
            onPlay = { detailsFor = null; onPlay(video.id) },
            onToggleWatched = { toggleWatched(video) }
        )
    }

    if (sortDialogOpen) {
        SortDialog(
            current = sort,
            onSelect = { sort = it; SortPreferences.save(context, SortPreferences.KEY_VIDEO_SORT, it.name); sortDialogOpen = false },
            onDismiss = { sortDialogOpen = false }
        )
    }

    renaming?.let { video ->
        RenameVideoDialog(
            video = video,
            onDismiss = { renaming = null },
            onConfirm = { newName -> renameVideo(video, newName) }
        )
    }

    deleting?.let { targets ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(if (targets.size == 1) "Delete video?" else "Delete ${targets.size} videos?") },
            text = {
                Text(
                    if (targets.size == 1) {
                        "\"${targets.first().title}\" will be deleted from your phone storage. This cannot be undone."
                    } else {
                        "These videos will be deleted from your phone storage. This cannot be undone."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val toDelete = targets
                    deleting = null
                    deleteVideos(toDelete)
                }) { Text("Delete", color = MuviColors.Danger) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }

    folderOptions?.let { (folder, videos) ->
        FolderOptionsSheet(
            folder = folder,
            videos = videos,
            onDismiss = { folderOptions = null },
            onRename = { folderOptions = null; renamingFolder = folder to videos },
            onDelete = { folderOptions = null; deletingFolder = folder to videos }
        )
    }

    renamingFolder?.let { (folder, videos) ->
        RenameFolderDialog(
            folder = folder,
            onDismiss = { renamingFolder = null },
            onConfirm = { newName -> renameFolder(folder, videos, newName) }
        )
    }

    deletingFolder?.let { (folder, videos) ->
        val size = videos.sumOf { it.sizeBytes }
        AlertDialog(
            onDismissRequest = { deletingFolder = null },
            title = { Text("Delete folder?") },
            text = {
                Text(
                    "\"$folder\" and its ${videos.size} ${if (videos.size == 1) "video" else "videos"}" +
                        (if (size > 0) " (${formatSize(size)})" else "") +
                        " will be deleted from your phone storage. This cannot be undone."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    deletingFolder = null
                    deleteFolder(folder, videos)
                }) { Text("Delete folder", color = MuviColors.Danger) }
            },
            dismissButton = { TextButton(onClick = { deletingFolder = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SelectionHeader(
    count: Int,
    allSelected: Boolean,
    onClose: () -> Unit,
    onToggleAll: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = MuviSpacing.sm, end = MuviSpacing.sm, top = MuviSpacing.sm, bottom = MuviSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onClose) {
            Icon(Icons.Outlined.Close, contentDescription = "Close selection", tint = MuviColors.TextPrimary)
        }
        Text(
            text = if (count == 1) "1 video selected" else "$count videos selected",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MuviColors.TextPrimary,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onToggleAll) {
            Text(if (allSelected) "Clear all" else "Select all")
        }
    }
}

@Composable
private fun SelectionActionBar(
    selectedCount: Int,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        // Tint only: selection bar lives inside recorded content, so
        // real backdrop blur there would self-record (kit topology).
        color = MuviColors.Surface.copy(alpha = 0.92f),
        shape = RoundedCornerShape(24.dp),
        shadowElevation = 10.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SelectionAction(
                icon = Icons.Outlined.Edit,
                label = "Rename",
                enabled = selectedCount == 1,
                onClick = onRename
            )
            SelectionAction(
                icon = Icons.Outlined.Delete,
                label = "Delete",
                enabled = selectedCount > 0,
                onClick = onDelete
            )
            SelectionAction(
                icon = Icons.Outlined.Share,
                label = "Share",
                enabled = selectedCount > 0,
                onClick = onShare
            )
        }
    }
}

@Composable
private fun SelectionAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val tint = if (enabled) MuviColors.TextPrimary else MuviColors.TextMuted.copy(alpha = 0.5f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(MuviRadius.md))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 6.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint)
    }
}

@Composable
private fun FolderBar(folder: String, videos: List<VideoItem>, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to folders", tint = MuviColors.TextPrimary)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MuviColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = listOfNotNull(
                    if (videos.size == 1) "1 video" else "${videos.size} videos",
                    videos.sumOf { it.sizeBytes }.takeIf { it > 0L }?.let { formatSize(it) }
                ).joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MuviColors.TextSecondary
            )
        }
    }
}

@Composable
private fun VideoHeader(
    count: Int,
    hasPermission: Boolean,
    sort: VideoSort,
    searchOpen: Boolean,
    refreshing: Boolean,
    showSelect: Boolean,
    onRefresh: () -> Unit,
    onToggleSearch: () -> Unit,
    onOpenSort: () -> Unit,
    onSelect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = MuviSpacing.md, end = MuviSpacing.sm, top = MuviSpacing.md, bottom = MuviSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MuviLogo(size = 40.dp)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = androidx.compose.ui.text.buildAnnotatedString {
                    append("MUV")
                    withStyle(androidx.compose.ui.text.SpanStyle(color = MuviColors.Accent)) { append("I") }
                },
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Black,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    letterSpacing = 1.sp,
                ),
                color = MuviColors.TextPrimary,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = if (hasPermission) "$count videos" else "Permission needed",
                style = MaterialTheme.typography.bodySmall,
                color = MuviColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        // All front icons same compact glass circle, refresh included.
        GlassIconButton(Icons.Filled.Refresh, "Refresh library and folders",
            onClick = { if (!refreshing) onRefresh() }, size = 42.dp)
        Spacer(Modifier.width(6.dp))
        if (showSelect) {
            GlassIconButton(Icons.Outlined.Checklist, "Select videos", onSelect, size = 42.dp)
            Spacer(Modifier.width(6.dp))
        }
        GlassIconButton(
            Icons.AutoMirrored.Outlined.Sort,
            "Sort videos: ${sort.label}", onOpenSort, size = 42.dp,
        )
        Spacer(Modifier.width(6.dp))
        GlassIconButton(
            if (searchOpen) Icons.Outlined.Close else Icons.Outlined.Search,
            "Search videos", onToggleSearch, size = 42.dp,
        )
    }
}

@Composable
private fun SortDialog(current: VideoSort, onSelect: (VideoSort) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sort videos") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                var lastGroup = ""
                VideoSort.entries.forEach { option ->
                    if (option.group != lastGroup) {
                        lastGroup = option.group
                        Text(
                            text = option.group.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MuviColors.TextMuted,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(MuviRadius.sm))
                            .clickable { onSelect(option) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = current == option, onClick = { onSelect(option) })
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MuviColors.TextPrimary
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun RenameVideoDialog(video: VideoItem, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember(video.id) { mutableStateOf(video.title) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename video") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MuviSpacing.sm)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("File name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "The file on your phone gets the same new name.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MuviColors.TextSecondary
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text("Rename") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun SelectionBadge(selected: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (selected) MuviColors.Accent else Color(0x99000000)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (selected) Icons.Filled.Check else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = if (selected) "Selected" else "Not selected",
            tint = Color.White,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun VideoItemMenu(
    video: VideoItem,
    onDetails: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Filled.MoreVert, contentDescription = "Actions for ${video.title}", tint = MuviColors.TextMuted, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Details") },
                leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                onClick = { open = false; onDetails() }
            )
            DropdownMenuItem(
                text = { Text("Rename") },
                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                onClick = { open = false; onRename() }
            )
            DropdownMenuItem(
                text = { Text("Share") },
                leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                onClick = { open = false; onShare() }
            )
            DropdownMenuItem(
                text = { Text("Delete") },
                leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                onClick = { open = false; onDelete() }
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
    val rowState = rememberLazyListState()
    LaunchedEffect(filter, selectedFolder) {
        // Keep the selected chip on screen (Folders/Network sit off-edge).
        // Instant scroll (not animate): entering a folder recomposes the
        // row and cancelled the animation, leaving Folders hidden.
        val target = if (filter == VideoFilter.FOLDERS && selectedFolder != null) {
            VideoFilter.entries.size // the "folder ×" chip
        } else {
            VideoFilter.entries.indexOf(filter)
        }
        if (target >= 0) {
            runCatching { rowState.scrollToItem(target) }
            // Retry once after layout settles (chip widths known).
            kotlinx.coroutines.delay(80L)
            runCatching { rowState.scrollToItem(target) }
        }
    }
    LazyRow(
        state = rowState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = MuviSpacing.md, end = MuviSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(MuviSpacing.sm)
    ) {
        items(VideoFilter.entries, key = { it.name }) { f ->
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


/** Cinema shelves (Prototype A): shown in All in every view mode. */
@Composable
private fun CinemaShelves(
    continueWatching: List<VideoItem>,
    trendingNow: List<VideoItem>,
    recentlyAdded: List<VideoItem>,
    selectedIds: Set<String>,
    selectionMode: Boolean,
    onVideoClick: (VideoItem) -> Unit,
    onLongClick: (VideoItem) -> Unit,
    showContinue: Boolean = true,
    showRest: Boolean = true,
) {
    Column(verticalArrangement = Arrangement.spacedBy(MuviSpacing.sm)) {
        if (showContinue && continueWatching.isNotEmpty()) {
            ShelfTitle("Continue Watching")
            ShelfRow(continueWatching, "cw", selectedIds, selectionMode, onVideoClick, onLongClick)
        }
        if (showRest && trendingNow.isNotEmpty()) {
            ShelfTitle("Trending Now")
            ShelfRow(trendingNow, "trend", selectedIds, selectionMode, onVideoClick, onLongClick)
        }
        if (showRest && recentlyAdded.isNotEmpty()) {
            ShelfTitle("Recently added")
            ShelfRow(recentlyAdded, "shelf", selectedIds, selectionMode, onVideoClick, onLongClick)
        }
        if (showRest) MuviSurfaceCard(modifier = Modifier.fillMaxWidth(), corner = 18.dp, padding = 16.dp) {
            Text(
                text = "Streaming",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MuviColors.TextPrimary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Coming soon — movies and shows will live here.",
                style = MaterialTheme.typography.bodySmall,
                color = MuviColors.TextSecondary
            )
        }
    }
}

@Composable
private fun ShelfTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MuviColors.TextPrimary,
        modifier = Modifier.padding(top = MuviSpacing.sm)
    )
}

@Composable
private fun ShelfRow(
    videos: List<VideoItem>,
    keyPrefix: String,
    selectedIds: Set<String>,
    selectionMode: Boolean,
    onVideoClick: (VideoItem) -> Unit,
    onLongClick: (VideoItem) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(start = 2.dp, end = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(MuviSpacing.sm)
    ) {
        items(videos, key = { "$keyPrefix-${it.id}" }) { video ->
            VideoShelfCard(
                video = video,
                selected = video.id in selectedIds,
                selectionMode = selectionMode,
                onClick = { onVideoClick(video) },
                onLongClick = { onLongClick(video) }
            )
        }
    }
}

@Composable
private fun HeroCard(video: VideoItem, selected: Boolean, selectionMode: Boolean, onPlay: () -> Unit, onLongClick: () -> Unit) {
    val resumed = isInProgress(video)
    val progress = resumeFraction(video)
    // Full-bleed edge-to-edge (Prototype A): expand past the list's
    // 16dp horizontal padding, square corners, no orange border card.
    Box(
        modifier = Modifier
            .layout { measurable, constraints ->
                val extra = 32.dp.roundToPx()
                val placeable = measurable.measure(
                    constraints.copy(maxWidth = constraints.maxWidth + extra)
                )
                layout(constraints.maxWidth, placeable.height) {
                    placeable.place(-extra / 2, 0)
                }
            }
            .fillMaxWidth()
            .aspectRatio(16f / 11f)
            .combinedClickable(onClick = onPlay, onLongClick = onLongClick)
    ) {
        MuviMediaThumbnail(
            uri = video.uri,
            isVideo = true,
            fallbackIcon = Icons.Outlined.PlayCircle,
            cornerRadius = 0.dp,
            requestedSize = Size(720, 495),
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x14000000), Color(0x40000000), Color(0xF2000000))
                    )
                )
        )
        if (selectionMode) {
            SelectionBadge(
                selected = selected,
                modifier = Modifier.align(Alignment.TopStart).padding(16.dp)
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = MuviSpacing.md, vertical = MuviSpacing.md)
        ) {
            Surface(
                shape = RoundedCornerShape(MuviRadius.pill),
                color = MuviColors.Accent.copy(alpha = 0.92f)
            ) {
                Text(
                    text = if (resumed) "CONTINUE WATCHING" else "LATEST VIDEO",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = parseCleanTitle(video.title, video.folder).title,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            // Metadata and Resume share one row: the pill can never
            // overlap/clip the metadata text (v1.0.13 screenshot bug).
            // Metadata full width, wraps — never truncated (v1.0.18
            // screenshot: "9:18 wat..."). Folder is in the title now.
            Text(
                text = listOfNotNull(
                    formatDuration(video.durationMs).takeIf { video.durationMs > 0L },
                    if (resumed) "${formatDuration(video.positionMs)} watched" else null,
                    parseCleanTitle(video.title, video.folder).detailsLine()
                        .takeIf { it.isNotBlank() }
                ).joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 2
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = "Play ${parseCleanTitle(video.title, video.folder).title}",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (resumed) "Resume ${formatDuration(video.positionMs)}" else "Play",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }
            if (progress != null) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = MuviColors.Accent,
                    trackColor = Color.White.copy(alpha = 0.25f)
                )
            }
        }
    }
}

@Composable
private fun VideoShelfCard(
    video: VideoItem,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(176.dp)
            .clip(RoundedCornerShape(MuviRadius.md))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box {
            VideoThumbnailBox(
                video = video,
                progress = resumeFraction(video),
                modifier = Modifier.fillMaxWidth().aspectRatio(com.muvi.designsystem.theme.MuviImageRatio.feature)
            )
            if (selectionMode) {
                SelectionBadge(
                    selected = selected,
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            modifier = Modifier.padding(horizontal = 2.dp),
            text = parseCleanTitle(video.title, video.folder).title,
            style = MaterialTheme.typography.titleSmall,
            color = MuviColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            modifier = Modifier.padding(horizontal = 2.dp),
            // Duration lives on the thumbnail badge only; details here.
            text = parseCleanTitle(video.title, video.folder).detailsLine(
                video.sizeBytes.takeIf { it > 0L }?.let { formatSize(it) }
            ).ifBlank { "Video" },
            style = MaterialTheme.typography.labelSmall,
            color = MuviColors.TextMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun FolderList(
    folders: List<Map.Entry<String, List<VideoItem>>>,
    state: LazyListState,
    loading: Boolean,
    onPick: (String) -> Unit,
    onOptions: (String, List<VideoItem>) -> Unit
) {
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = MuviSpacing.md, vertical = MuviSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(MuviSpacing.sm)
    ) {
        if (folders.isEmpty()) {
            item {
                MuviSurfaceCard {
                    if (loading) {
                        MuviEmptyState(Icons.Outlined.Folder, "Loading folders…", "Scanning your videos.")
                    } else {
                        MuviEmptyState(Icons.Outlined.Folder, "No folders", "Scan local videos to browse by folder.")
                    }
                }
            }
        } else {
            items(folders, key = { it.key }, contentType = { "folder" }) { (folderName, list) ->
                MuviSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(MuviRadius.md))
                        .combinedClickable(
                            onClick = { onPick(folderName) },
                            onLongClick = { onOptions(folderName, list) }
                        ),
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
                                    if (list.size == 1) "1 video" else "${list.size} videos",
                                    list.sumOf { it.sizeBytes }.takeIf { it > 0L }?.let { formatSize(it) }
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MuviColors.TextSecondary
                            )
                        }
                        IconButton(onClick = { onOptions(folderName, list) }) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = "Folder options for $folderName",
                                tint = MuviColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(112.dp)) }
    }
}

@Composable
private fun VideoListItem(
    video: VideoItem,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDetails: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit
) {
    val clean = remember(video.title) { parseCleanTitle(video.title, video.folder) }
    MuviSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        corner = 18.dp,
        borderColor = if (selected) MuviColors.Accent else MuviColors.BorderSubtle,
        padding = 12.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selectionMode) {
                SelectionBadge(selected = selected)
                Spacer(Modifier.width(8.dp))
            }
            VideoThumbnailBox(
                video = video,
                progress = resumeFraction(video),
                modifier = Modifier.width(148.dp).aspectRatio(com.muvi.designsystem.theme.MuviImageRatio.feature)
            )
            Spacer(Modifier.width(MuviSpacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = clean.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.5.sp, fontWeight = FontWeight.Bold
                    ),
                    color = MuviColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val details = clean.detailsLine(
                    video.sizeBytes.takeIf { it > 0L }?.let { formatSize(it) }
                )
                if (details.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = details,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = MuviColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isInProgress(video)) {
                    Spacer(Modifier.height(6.dp))
                    VideoInfoPill(
                        "Resume ${formatDuration(video.positionMs)}",
                        highlighted = true
                    )
                }
            }
            if (!selectionMode) {
                VideoItemMenu(
                    video = video, onDetails = onDetails,
                    onRename = onRename, onDelete = onDelete, onShare = onShare
                )
            }
        }
    }
}

@Composable
private fun VideoPosterCard(
    video: VideoItem,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDetails: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit
) {
    val clean = remember(video.title) { parseCleanTitle(video.title, video.folder) }
    MuviSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        corner = 18.dp,
        borderColor = if (selected) MuviColors.Accent else MuviColors.BorderSubtle,
        padding = 9.dp
    ) {
        Box {
            VideoThumbnailBox(
                video = video,
                progress = resumeFraction(video),
                modifier = Modifier.fillMaxWidth().aspectRatio(com.muvi.designsystem.theme.MuviImageRatio.feature)
            )
            if (selectionMode) {
                SelectionBadge(
                    selected = selected,
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                // Reserve two title lines + one details line so long/short
                // titles and missing metadata never change card height
                // (grid rows stay aligned, no layout shift).
                Text(
                    text = clean.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.5.sp, fontWeight = FontWeight.Bold
                    ),
                    color = MuviColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.heightIn(min = 40.dp)
                )
                val details = clean.detailsLine(
                    video.sizeBytes.takeIf { it > 0L }?.let { formatSize(it) }
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = details.ifBlank { "Video" },
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MuviColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.heightIn(min = 16.dp)
                )
                if (isInProgress(video)) {
                    Spacer(Modifier.height(5.dp))
                    VideoInfoPill(
                        "Resume ${formatDuration(video.positionMs)}",
                        highlighted = true
                    )
                }
            }
            if (!selectionMode) {
                VideoItemMenu(
                    video = video, onDetails = onDetails,
                    onRename = onRename, onDelete = onDelete, onShare = onShare
                )
            }
        }
    }
}

/**
 * Compact row: one white container (rounded ends via [first]/[last]),
 * divided rows, no ⋮ — long-press opens Details.
 */
@Composable
private fun VideoCompactRow(
    video: VideoItem,
    selected: Boolean,
    selectionMode: Boolean,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val clean = remember(video.title) { parseCleanTitle(video.title, video.folder) }
    val shape = RoundedCornerShape(
        topStart = if (first) 18.dp else 0.dp,
        topEnd = if (first) 18.dp else 0.dp,
        bottomStart = if (last) 18.dp else 0.dp,
        bottomEnd = if (last) 18.dp else 0.dp,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (selected) MuviColors.AccentContainer else MuviColors.Surface
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selectionMode) {
                SelectionBadge(selected = selected)
                Spacer(Modifier.width(8.dp))
            }
            VideoThumbnailBox(
                video = video,
                progress = resumeFraction(video),
                showDurationBadge = false,
                showPlayCircle = false,
                modifier = Modifier.width(64.dp).aspectRatio(com.muvi.designsystem.theme.MuviImageRatio.feature)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = clean.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                    ),
                    color = MuviColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val qs = clean.qualitySourceLine()
                if (qs.isNotBlank()) {
                    Text(
                        text = qs,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                        color = MuviColors.TextSecondary,
                        maxLines = 1
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = listOfNotNull(
                        formatDuration(video.durationMs).takeIf { video.durationMs > 0L },
                        video.sizeBytes.takeIf { it > 0L }?.let { formatSize(it) },
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                    color = MuviColors.TextSecondary,
                    maxLines = 1
                )
                when {
                    isWatched(video) -> Text(
                        text = "✓ Watched",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color(0xFF1E8A5A),
                        maxLines = 1
                    )
                    isInProgress(video) -> Text(
                        text = "Resume ${formatDuration(video.positionMs)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = MuviColors.Accent,
                        maxLines = 1
                    )
                }
            }
        }
        if (!last) {
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier.fillMaxWidth().height(1.dp)
                    .background(MuviColors.BorderSubtle)
            )
        }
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
private fun VideoThumbnailBox(
    video: VideoItem,
    progress: Float?,
    modifier: Modifier = Modifier,
    showDurationBadge: Boolean = true,
    showPlayCircle: Boolean = true
) {
    MuviMediaThumbnail(
        uri = video.uri,
        isVideo = true,
        fallbackIcon = Icons.Filled.PlayArrow,
        modifier = modifier,
        cornerRadius = 12.dp,
        overlay = {
            if (isWatched(video)) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFF1E8A5A))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "✓ Watched",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.White
                    )
                }
            }
            if (showPlayCircle) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(0x66000000)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (showDurationBadge && video.durationMs > 0L) {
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
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .fillMaxWidth().height(4.dp),
                    color = MuviColors.Accent,
                    trackColor = Color(0x66000000)
                )
            }
        }
    )
}

private fun isInProgress(video: VideoItem): Boolean =
    isContinueWatching(video.positionMs, video.durationMs, video.durationSeenMs)

/** Finished: last 10s or past 95% (same rule that drops it from Continue Watching). */
private fun isWatched(video: VideoItem): Boolean {
    val dur = video.durationMs.takeIf { it > 0L } ?: video.durationSeenMs
    if (dur <= 0L || video.positionMs <= 3_000L) return false
    return video.positionMs >= dur - 10_000L || video.positionMs >= dur * 95L / 100L
}

private fun resumeFraction(video: VideoItem): Float? {
    if (video.positionMs <= 3_000L || isWatched(video)) return null
    val dur = video.durationMs.takeIf { it > 0L } ?: video.durationSeenMs
    if (dur <= 0L) return null
    return (video.positionMs.toFloat() / dur.toFloat()).coerceIn(0.02f, 1f)
}

internal fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> "%.1f GB".format(bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> "${bytes / (1024L * 1024L)} MB"
    bytes >= 1024L -> "${bytes / 1024L} KB"
    else -> "$bytes B"
}

internal fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}


/**
 * Segmented List/Grid/Compact toggle (approved prototype): track
 * #E8E4F4 radius 14 padding 4, selected white with #55478C bold text,
 * save-note underneath.
 */
@Composable
private fun ViewModeToggle(
    mode: VideoViewMode,
    inFolder: Boolean,
    onSelect: (VideoViewMode) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MuviColors.Canvas.copy(alpha = 0.94f), RoundedCornerShape(16.dp))
            .padding(vertical = MuviSpacing.xs)
    ) {
        MuviGlassSegmented(
            options = VideoViewMode.entries.map { it.label },
            selectedIndex = VideoViewMode.entries.indexOf(mode),
            onSelect = { onSelect(VideoViewMode.entries[it]) }
        )
    }
}

/** Details bottom sheet: clean title, original file name/path, stats, play, watched toggle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoDetailsSheet(
    video: VideoItem,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onToggleWatched: () -> Unit
) {
    val clean = remember(video.title) { parseCleanTitle(video.title, video.folder) }
    val watched = isWatched(video)
    val inProgress = isInProgress(video)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MuviSpacing.md)
                .imePadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            VideoThumbnailBox(
                video = video,
                progress = resumeFraction(video),
                modifier = Modifier.fillMaxWidth().aspectRatio(com.muvi.designsystem.theme.MuviImageRatio.feature)
            )
            Text(
                text = clean.title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MuviColors.TextPrimary
            )
            val status = when {
                watched -> "✓ Watched"
                inProgress -> "Resume ${formatDuration(video.positionMs)}"
                else -> "Not started"
            }
            Text(
                text = listOfNotNull(
                    clean.detailsLine().takeIf { it.isNotBlank() },
                    video.folder.takeIf { it.isNotBlank() },
                    status,
                ).joinToString(" • "),
                style = MaterialTheme.typography.bodyMedium,
                color = MuviColors.TextSecondary
            )
            // Original file name + path, exactly as on storage.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MuviColors.SurfaceElevated)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MuviColors.TextPrimary
                )
                Text(
                    text = Uri.decode(video.uri),
                    style = MaterialTheme.typography.bodySmall,
                    color = MuviColors.TextMuted
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                DetailStat("Duration", formatDuration(video.durationMs).takeIf { video.durationMs > 0L } ?: "—")
                DetailStat("Size", video.sizeBytes.takeIf { it > 0L }?.let { formatSize(it) } ?: "—")
                DetailStat("Quality", listOfNotNull(clean.quality, clean.source).joinToString(" ") .ifBlank { "—" })
                DetailStat(
                    "Progress",
                    if (video.positionMs > 0L) formatDuration(video.positionMs) else "—"
                )
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MuviColors.Accent,
                modifier = Modifier.fillMaxWidth().clickable { onPlay() }
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (inProgress) {
                            "Resume ${formatDuration(video.positionMs)}"
                        } else {
                            "Play"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.White
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onToggleWatched) {
                    Text(if (watched) "Mark as not watched" else "Mark as watched")
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    }
}

@Composable
private fun DetailStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MuviColors.TextPrimary,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MuviColors.TextMuted
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolderOptionsSheet(
    folder: String,
    videos: List<VideoItem>,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().imePadding().padding(horizontal = MuviSpacing.md).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                Column {
                    Text(folder, style = MaterialTheme.typography.titleMedium, color = MuviColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(
                            if (videos.size == 1) "1 video" else "${videos.size} videos",
                            videos.sumOf { it.sizeBytes }.takeIf { it > 0L }?.let { formatSize(it) }
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MuviColors.TextSecondary
                    )
                }
            }
            Spacer(Modifier.height(MuviSpacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(MuviRadius.md)).clickable { onRename() }
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Edit, contentDescription = null, tint = MuviColors.Accent)
                Spacer(Modifier.width(MuviSpacing.md))
                Text("Rename folder", style = MaterialTheme.typography.bodyLarge, color = MuviColors.TextPrimary)
            }
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(MuviRadius.md)).clickable { onDelete() }
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Delete, contentDescription = null, tint = MuviColors.Danger)
                Spacer(Modifier.width(MuviSpacing.md))
                Text("Delete folder", style = MaterialTheme.typography.bodyLarge, color = MuviColors.Danger)
            }
        }
    }
}

@Composable
private fun RenameFolderDialog(folder: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember(folder) { mutableStateOf(folder) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename folder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MuviSpacing.sm)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "The folder on your phone gets the same new name.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MuviColors.TextSecondary
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank() && name.trim() != folder
            ) { Text("Rename") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
