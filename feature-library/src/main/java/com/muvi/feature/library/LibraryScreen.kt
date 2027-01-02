package com.muvi.feature.library

import android.content.Intent
import android.net.Uri
import android.os.StatFs
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muvi.core.common.SortPreferences
import com.muvi.core.common.parseCleanTitle
import com.muvi.core.common.naturalNameComparator
import com.muvi.core.data.MediaRepository
import com.muvi.core.model.LibraryItem
import com.muvi.core.model.MediaKind
import com.muvi.core.model.SourceType
import com.muvi.core.permissions.hasPermission
import com.muvi.designsystem.backdrop.recordGlassContent
import com.muvi.designsystem.components.MuviCirclePlayButton
import com.muvi.designsystem.components.MuviEmptyState
import com.muvi.designsystem.components.MuviGradientProgressBar
import com.muvi.designsystem.components.MuviMediaThumbnail
import com.muvi.designsystem.components.MuviPermissionBanner
import com.muvi.designsystem.components.MuviSearchBar
import com.muvi.designsystem.components.MuviSecondaryButton
import com.muvi.designsystem.components.MuviSegmentedTabs
import com.muvi.designsystem.components.rememberDerivedBackground
import com.muvi.designsystem.theme.MuviColors
import com.muvi.designsystem.theme.MuviRadius
import com.muvi.designsystem.theme.MuviSpacing
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Follows the active MUVI theme.
private val LibraryShellTop: Color
    @Composable get() = MaterialTheme.colorScheme.surfaceContainerLow
private val LibraryShellBottom: Color
    @Composable get() = MaterialTheme.colorScheme.background

private enum class LibraryFilter(val label: String) {
    ALL("All"),
    VIDEOS("Videos"),
    DOWNLOADS("Downloads")
}

private enum class LibrarySort(val label: String) {
    RECENT("Newest"),
    NAME("Name"),
    SIZE("Size")
}

/**
 * The Library tab: storage overview, All/Videos/Downloads filters, search, sort,
 * date groups. Downloaded audio stays visible under All/Downloads and opens externally.
 */
@Composable
fun LibraryScreen(
    backdrop: com.muvi.designsystem.backdrop.GlassBackdrop? = null,
    repository: MediaRepository,
    onPlayVideo: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<LibraryItem>>(emptyList()) }
    var filter by rememberSaveable { mutableStateOf(LibraryFilter.ALL) }
    // Restored from durable prefs so the chosen sort survives app close.
    var sort by rememberSaveable {
        mutableStateOf(
            LibrarySort.valueOf(
                SortPreferences.load(
                    context, SortPreferences.KEY_LIBRARY_SORT,
                    LibrarySort.entries.map { it.name }.toSet(), LibrarySort.RECENT.name,
                )
            )
        )
    }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf<LibraryItem?>(null) }
    var openFolder by rememberSaveable { mutableStateOf<String?>(null) }

    // One back press = one step: close detail/search before leaving the tab.
    BackHandler(enabled = selected != null || showSearch || openFolder != null) {
        when {
            selected != null -> selected = null
            openFolder != null -> openFolder = null
            else -> { showSearch = false; query = "" }
        }
    }

    val videoPerm = repository.requiredVideoPermission()
    var hasVideo by remember { mutableStateOf(context.hasPermission(videoPerm)) }

    fun refresh() = scope.launch {
        items = repository.library()
        if (hasVideo) repository.scanVideos()
        items = repository.library()
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        hasVideo = result[videoPerm] == true || context.hasPermission(videoPerm)
        refresh()
    }

    LaunchedEffect(hasVideo) { refresh() }

    val shown by rememberDerivedBackground(emptyList<LibraryItem>(), items, filter, sort, query) {
        val base = items.filter {
            when (filter) {
                LibraryFilter.ALL -> it.kind != MediaKind.MUSIC
                LibraryFilter.VIDEOS -> it.kind == MediaKind.VIDEO
                LibraryFilter.DOWNLOADS -> it.source == SourceType.DOWNLOAD && it.kind != MediaKind.MUSIC
            }
        }
        val searched = if (query.isBlank()) base else base.filter {
            it.title.contains(query, ignoreCase = true)
        }
        when (sort) {
            LibrarySort.RECENT -> searched.sortedByDescending { it.dateAdded }
            LibrarySort.NAME -> searched.sortedWith(naturalNameComparator { it.title })
            LibrarySort.SIZE -> searched.sortedByDescending { it.sizeBytes }
        }
    }

    val folderGroups = remember(shown) {
        shown.groupBy { it.folder.ifBlank { "Device videos" } }
            .map { (name, list) -> name to list.sortedByDescending { it.dateAdded } }
            .sortedByDescending { (_, list) -> list.maxOfOrNull { it.dateAdded } ?: 0L }
    }

    val storage by rememberDerivedBackground(StorageEstimate(), items) {
        val used = items.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        val total = runCatching { StatFs(context.filesDir.absolutePath) }.getOrNull()
            ?.totalBytes?.coerceAtLeast(1L) ?: (16L * 1024L * 1024L * 1024L)
        StorageEstimate(used, total)
    }

    fun play(item: LibraryItem) {
        when (item.kind) {
            MediaKind.VIDEO -> onPlayVideo(item.id)
            // Downloaded audio has no in-app player anymore: hand it to the
            // user's chosen audio app instead of a dead end.
            MediaKind.AUDIO -> runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW)
                        .setDataAndType(Uri.parse(item.uri), "audio/*")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                )
            }.onFailure { selected = item }
            else -> selected = item
        }
    }

    if (selected != null) {
        val item = selected!!
        AlertDialog(
            onDismissRequest = { selected = null },
            containerColor = MuviColors.Surface,
            confirmButton = {
                TextButton(onClick = {
                    when (item.kind) {
                        MediaKind.VIDEO -> onPlayVideo(item.id)
                        else -> play(item)
                    }
                    selected = null
                }) { Text("Open") }
            },
            dismissButton = { TextButton(onClick = { selected = null }) { Text("Close") } },
            title = { Text(parseCleanTitle(item.title).title, color = MuviColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    Text(
                        text = "${formatEnum(item.kind.name)} • ${formatEnum(item.source.name)}" +
                            if (item.sizeBytes > 0L) " • ${formatSize(item.sizeBytes)}" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MuviColors.TextSecondary
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(item.title, style = MaterialTheme.typography.bodySmall, color = MuviColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Text(item.uri, style = MaterialTheme.typography.bodySmall, color = MuviColors.TextMuted, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(14.dp))
                    MuviSecondaryButton(onClick = {
                        scope.launch {
                            // Only delete local app-downloaded files we own
                            if (item.source == SourceType.DOWNLOAD) {
                                runCatching {
                                    File(Uri.parse(item.uri).path ?: "")
                                        .takeIf { f -> f.exists() && f.absolutePath.contains("com.muvi.player") }
                                        ?.delete()
                                }
                            }
                            repository.deleteMedia(item.id)
                            selected = null
                            refresh()
                        }
                    }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Remove from library")
                    }
                }
            }
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(LibraryShellTop, LibraryShellBottom)))
            .then(if (backdrop != null) Modifier.recordGlassContent(backdrop) else Modifier)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = MuviSpacing.md, end = MuviSpacing.md, top = 10.dp, bottom = 132.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                LibraryHeader(
                    count = folderGroups.size,
                    sortLabel = sort.label,
                    searchOpen = showSearch,
                    onToggleSearch = { showSearch = !showSearch; if (!showSearch) query = "" },
                    onCycleSort = {
                        sort = LibrarySort.entries[(sort.ordinal + 1) % LibrarySort.entries.size]
                        SortPreferences.save(context, SortPreferences.KEY_LIBRARY_SORT, sort.name)
                    },
                )
            }

            if (showSearch) {
                item {
                    MuviSearchBar(query = query, onQueryChange = { query = it }, placeholder = "Search downloads & library")
                }
            }

            item {
                val primaryTabs = listOf(LibraryFilter.ALL, LibraryFilter.VIDEOS, LibraryFilter.DOWNLOADS)
                val primaryIndex = primaryTabs.indexOf(filter).takeIf { it >= 0 } ?: 0
                MuviSegmentedTabs(
                    tabs = listOf("All", "Videos", "Downloads"),
                    selectedIndex = primaryIndex,
                    onSelect = { idx -> filter = primaryTabs[idx] }
                )
            }

            item { StorageCard(storage = storage) }

            if (!hasVideo) {
                item {
                    MuviPermissionBanner(
                        icon = Icons.Outlined.Folder,
                        title = "Scan device media",
                        message = "Grant video permission to show videos from this device.",
                        buttonLabel = "Grant media access",
                        onGrantClick = { launcher.launch(arrayOf(videoPerm)) }
                    )
                }
            }

            if (shown.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(MuviColors.Surface)
                            .border(1.dp, MuviColors.BorderSubtle, RoundedCornerShape(20.dp)),
                    ) {
                        MuviEmptyState(
                            icon = Icons.Outlined.Folder,
                            title = "No items in ${filter.label}",
                            message = "Scanned media and MUVI downloads will appear here."
                        )
                    }
                }
            } else if (openFolder == null && query.isBlank()) {
                // Actual folders first: icon, name, count, size, latest thumb.
                items(folderGroups, key = { "f-${it.first}" }) { (name, list) ->
                    FolderCard(name = name, items = list, onClick = { openFolder = name })
                }
            } else {
                val list = if (openFolder != null) {
                    folderGroups.firstOrNull { it.first == openFolder }?.second ?: shown
                } else shown
                if (openFolder != null) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LibraryCircleAction(Icons.AutoMirrored.Outlined.ArrowBack, "Back to folders") { openFolder = null }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(openFolder.orEmpty(), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MuviColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${list.size} videos · ${formatSize(list.sumOf { it.sizeBytes })}", style = MaterialTheme.typography.labelSmall, color = MuviColors.TextSecondary)
                            }
                        }
                    }
                }
                items(list, key = { it.id }) { item ->
                    LibraryCard(item = item, onClick = { play(item) }, onPlay = { play(item) },
                        onInfo = { selected = item },
                        onShare = {
                            runCatching {
                                context.startActivity(Intent.createChooser(
                                    Intent(Intent.ACTION_SEND).setType("video/*")
                                        .putExtra(Intent.EXTRA_STREAM, Uri.parse(item.uri))
                                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share video"))
                            }
                        },
                        onDelete = { selected = item })
                }
            }
        }
    }
}

private data class StorageEstimate(val usedBytes: Long = 0L, val totalBytes: Long = 1L)

@Composable
private fun LibraryHeader(
    count: Int,
    sortLabel: String,
    searchOpen: Boolean,
    onToggleSearch: () -> Unit,
    onCycleSort: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(CircleShape).background(MuviColors.Accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Folders",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MuviColors.TextPrimary,
                maxLines = 1,
            )
            Text(
                "$count folders · $sortLabel",
                style = MaterialTheme.typography.labelSmall,
                color = MuviColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        LibraryCircleAction(
            icon = if (searchOpen) Icons.Outlined.Close else Icons.Outlined.Search,
            description = "Search library",
            onClick = onToggleSearch,
        )
        Spacer(Modifier.width(7.dp))
        LibraryCircleAction(
            icon = Icons.AutoMirrored.Outlined.Sort,
            description = "Sort library",
            onClick = onCycleSort,
        )
    }
}

@Composable
private fun LibraryCircleAction(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(MuviColors.Glass)
            .border(1.dp, MuviColors.GlassBorder, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = MuviColors.TextPrimary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun StorageCard(storage: StorageEstimate) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MuviColors.Surface)
            .border(1.dp, MuviColors.BorderSubtle, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Storage used",
                style = MaterialTheme.typography.titleSmall,
                color = MuviColors.TextPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${formatSize(storage.usedBytes)} of ${formatSize(storage.totalBytes)}",
                style = MaterialTheme.typography.labelMedium,
                color = MuviColors.TextSecondary,
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(MuviColors.SurfaceElevated)) {
            Box(Modifier.fillMaxWidth((storage.usedBytes.toFloat() / storage.totalBytes.toFloat()).coerceIn(0.01f, 1f))
                .height(5.dp).clip(RoundedCornerShape(3.dp)).background(MuviColors.Accent))
        }
    }
}

@Composable
private fun LibraryDateHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MuviColors.TextSecondary,
        modifier = Modifier.padding(top = 6.dp, bottom = 1.dp),
    )
}

@Composable
private fun FolderCard(name: String, items: List<LibraryItem>, onClick: () -> Unit) {
    val latest = items.firstOrNull()
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier.fillMaxWidth().clip(shape)
            .background(MuviColors.Surface.copy(alpha = 0.72f))
            .border(1.dp, MuviColors.BorderSubtle, shape)
            .clickable(onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            if (latest != null) {
                MuviMediaThumbnail(uri = latest.uri, isVideo = latest.kind == MediaKind.VIDEO,
                    fallbackIcon = Icons.Outlined.Folder, fallbackBrush = MuviColors.VideoGradient,
                    modifier = Modifier.size(54.dp), cornerRadius = MuviRadius.sm)
            }
            Box(Modifier.align(Alignment.BottomEnd).size(22.dp).clip(CircleShape)
                .background(MuviColors.Accent), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Folder, contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(13.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MuviColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text("${items.size} videos · ${formatSize(items.sumOf { it.sizeBytes })}",
                style = MaterialTheme.typography.labelSmall, color = MuviColors.TextSecondary, maxLines = 1)
        }
        Icon(Icons.Outlined.ChevronRight, contentDescription = "Open folder",
            tint = MuviColors.TextSecondary, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun LibraryCard(item: LibraryItem, onClick: () -> Unit, onPlay: () -> Unit,
    onInfo: () -> Unit = onClick, onShare: () -> Unit = {}, onDelete: () -> Unit = {}) {
    val icon = when (item.kind) {
        MediaKind.VIDEO -> Icons.Outlined.VideoLibrary
        MediaKind.MUSIC, MediaKind.AUDIO -> Icons.Outlined.AudioFile
        MediaKind.DOCUMENT -> Icons.Outlined.Description
        MediaKind.OTHER -> Icons.Outlined.Download
    }
    val isVideo = item.kind == MediaKind.VIDEO
    val isAudio = item.kind == MediaKind.MUSIC || item.kind == MediaKind.AUDIO
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MuviColors.Surface)
            .border(1.dp, MuviColors.BorderSubtle, shape)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MuviMediaThumbnail(
            uri = item.uri,
            isVideo = isVideo,
            fallbackIcon = icon,
            fallbackBrush = if (isAudio) MuviColors.AudioGradient else MuviColors.VideoGradient,
            modifier = Modifier.size(52.dp),
            cornerRadius = MuviRadius.sm
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            val clean = remember(item.title) { parseCleanTitle(item.title) }
            Text(
                text = clean.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MuviColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = listOfNotNull(
                    clean.detailsLine().takeIf { it.isNotBlank() },
                    formatEnum(item.kind.name),
                    formatSize(item.sizeBytes).takeIf { item.sizeBytes > 0L }
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MuviColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        // Front actions, no hidden menu.
        LibraryCircleAction(Icons.Outlined.Info, "Details", onInfo)
        Spacer(Modifier.width(5.dp))
        LibraryCircleAction(Icons.Outlined.Share, "Share", onShare)
        Spacer(Modifier.width(5.dp))
        LibraryCircleAction(Icons.Outlined.DeleteOutline, "Remove", onDelete)
        Spacer(Modifier.width(5.dp))
        MuviCirclePlayButton(onClick = onPlay)
    }
}

private fun formatEnum(raw: String): String =
    raw.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> "%.1f GB".format(bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    else -> "${bytes / 1024} KB"
}

private fun dateLabel(epochMs: Long): String =
    SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(epochMs))
