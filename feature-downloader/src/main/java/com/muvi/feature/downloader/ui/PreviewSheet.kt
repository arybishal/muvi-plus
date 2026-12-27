package com.muvi.feature.downloader.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.muvi.designsystem.components.MuviGlassSwitch
import com.muvi.feature.downloader.engine.ArgsPolicy
import com.muvi.feature.downloader.engine.AudioOption
import com.muvi.feature.downloader.engine.DownloadOptions
import com.muvi.feature.downloader.engine.DownloadPreset
import com.muvi.feature.downloader.engine.EngineSettings
import com.muvi.feature.downloader.engine.FormatRequest
import com.muvi.feature.downloader.engine.InspectResult
import com.muvi.feature.downloader.engine.MediaEngine
import com.muvi.feature.downloader.engine.MediaInfo
import com.muvi.feature.downloader.engine.PhotoPosts
import com.muvi.feature.downloader.engine.PlaylistEntry
import com.muvi.feature.downloader.engine.SubtitleOptions
import com.muvi.feature.downloader.engine.VideoOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private sealed interface Quality {
    data class Preset(val preset: DownloadPreset) : Quality
    data class Video(val option: VideoOption) : Quality
    data class Audio(val option: AudioOption) : Quality
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreviewSheet(
    engine: MediaEngine,
    settings: EngineSettings,
    state: PreviewState,
    onDismiss: () -> Unit,
    onQueued: () -> Unit,
    onRetry: () -> Unit = {},
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.97f)) {
        when (state) {
            PreviewState.None -> Unit
            is PreviewState.Inspecting -> Loading(state.phase, onCancel = onDismiss)
            is PreviewState.Failed -> Failure(engine, state.message, state.detail, state.url, onQueued, onRetry)
            is PreviewState.Ready -> when (val result = state.result) {
                is InspectResult.Media -> {
                    val media = result.media
                    if (media.gallery != null) GalleryReview(engine, media, onQueued) else MediaReview(engine, settings, media, onQueued)
                }
                is InspectResult.Collection -> CollectionReview(engine, settings, result, onQueued)
            }
        }
    }
}

@Composable
private fun Loading(text: String, onCancel: () -> Unit = {}) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        // Never trap the user on a spinner: cancelling stops the inspection work too.
        androidx.compose.material3.OutlinedButton(onClick = onCancel) { Text("Cancel") }
    }
}

@Composable
private fun Failure(engine: MediaEngine, message: String, detail: String? = null, url: String? = null, onQueued: () -> Unit = {}, onRetry: () -> Unit = {}) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 32.dp)) {
        Text("Couldn't read this link", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(6.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!detail.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            androidx.compose.foundation.text.selection.SelectionContainer {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 160.dp)
                        .verticalScroll(rememberScrollState()),
                )
            }
            Spacer(Modifier.height(8.dp))
            androidx.compose.material3.OutlinedButton(
                onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(detail)) },
            ) { Text("Copy error details") }
        }
        if (!url.isNullOrBlank()) {
            Spacer(Modifier.height(14.dp))
            // Inspection is a preview, never a gate: many links download fine even when the
            // preview read fails, so always offer the direct download.
            Button(
                onClick = {
                    runCatching { engine.enqueueLink(url) }
                    onQueued()
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Download anyway")
            }
            Spacer(Modifier.height(8.dp))
            androidx.compose.material3.OutlinedButton(
                onClick = onRetry,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("Retry reading link") }
        }
    }
}

@Composable
private fun MediaReview(engine: MediaEngine, settings: EngineSettings, media: MediaInfo, onQueued: () -> Unit) {
    val scope = rememberCoroutineScope()
    var audioMode by remember { mutableStateOf(media.video.isEmpty() || settings.defaultPreset.audio) }
    var quality by remember {
        mutableStateOf<Quality>(
            Quality.Preset(
                when {
                    media.video.isEmpty() -> DownloadPreset.MP3
                    settings.defaultPreset.audio && media.audio.isEmpty() -> DownloadPreset.BEST
                    else -> settings.defaultPreset
                },
            ),
        )
    }
    var options by remember { mutableStateOf(settings.options) }
    // Extras edits persist as defaults for the next download.
    fun updateOptions(next: DownloadOptions) {
        options = next
        engine.updateOptionsDefaults(next)
    }
    var subtitlesOpen by remember { mutableStateOf(options.subtitles.enabled) }

    fun request(): FormatRequest = when (val chosen = quality) {
        is Quality.Preset -> ArgsPolicy.preset(chosen.preset)
        is Quality.Video -> FormatRequest.Video(maxHeight = chosen.option.height, formatId = chosen.option.formatId, container = chosen.option.ext.takeIf { it in setOf("mp4", "mkv", "webm") } ?: "mp4")
        is Quality.Audio -> {
            val audio = media.audio.firstOrNull { it.formatId == chosen.option.formatId }
            FormatRequest.Audio(
                target = (audio?.ext ?: "m4a").takeIf { it in setOf("mp3", "m4a", "opus", "flac", "wav") } ?: "m4a",
                formatId = chosen.option.formatId,
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 640.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 32.dp),
    ) {
        MediaHeader(media)
        Spacer(Modifier.height(12.dp))

        if (media.video.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !audioMode, onClick = { audioMode = false; quality = Quality.Preset(DownloadPreset.BEST) }, label = { Text("Video") })
                FilterChip(selected = audioMode, onClick = { audioMode = true; quality = Quality.Preset(DownloadPreset.MP3) }, label = { Text("Audio only") })
            }
            Spacer(Modifier.height(8.dp))
        }

        if (!audioMode) {
            QualityRow("Best quality · MP4", "the highest the site serves", quality is Quality.Preset && (quality as Quality.Preset).preset == DownloadPreset.BEST) {
                quality = Quality.Preset(DownloadPreset.BEST)
            }
            DownloadPreset.entries.filter { !it.audio && it != DownloadPreset.BEST }.forEach { preset ->
                QualityRow(preset.label, null, quality is Quality.Preset && (quality as Quality.Preset).preset == preset) {
                    quality = Quality.Preset(preset)
                }
            }
            media.video.forEach { option ->
                val sub = buildString {
                    append(option.ext.uppercase())
                    option.fps?.let { append(" · ${it} fps") }
                    append(" · ${option.codec}")
                    if (!option.hasAudio) append(" · video + audio")
                    option.size?.let { append(" · ~${sizeText(it)}") }
                }
                QualityRow("${option.height}p", sub, quality is Quality.Video && (quality as Quality.Video).option.formatId == option.formatId) {
                    quality = Quality.Video(option)
                }
            }
        } else {
            DownloadPreset.entries.filter { it.audio }.forEach { preset ->
                QualityRow(preset.label, null, quality is Quality.Preset && (quality as Quality.Preset).preset == preset) {
                    quality = Quality.Preset(preset)
                }
            }
            media.audio.forEach { option ->
                val sub = buildString {
                    append(option.ext.uppercase())
                    option.abr?.let { append(" · ${it.toInt()} kbps") }
                    option.size?.let { append(" · ~${sizeText(it)}") }
                }
                QualityRow("Audio track", sub, quality is Quality.Audio && (quality as Quality.Audio).option.formatId == option.formatId) {
                    quality = Quality.Audio(option)
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("Extras", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        ToggleRow("Embed cover art", options.embedThumbnail) { updateOptions(options.copy(embedThumbnail = it)) }
        ToggleRow("Embed metadata", options.embedMetadata) { updateOptions(options.copy(embedMetadata = it)) }
        ToggleRow("Embed chapters", options.embedChapters) { updateOptions(options.copy(embedChapters = it)) }
        ToggleRow("Subtitles", subtitlesOpen) {
            subtitlesOpen = it
            updateOptions(options.copy(subtitles = options.subtitles.copy(enabled = it)))
        }
        if (subtitlesOpen) {
            OutlinedTextField(
                value = options.subtitles.languages,
                onValueChange = { value -> updateOptions(options.copy(subtitles = options.subtitles.copy(languages = value))) },
                label = { Text("Subtitle languages") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            ToggleRow("Include auto-generated", options.subtitles.auto) {
                updateOptions(options.copy(subtitles = SubtitleOptions(true, options.subtitles.languages, it, options.subtitles.embed)))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("Sponsor segments", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
            listOf("off" to "Off", "mark" to "Mark", "remove" to "Remove").forEach { (value, label) ->
                FilterChip(selected = options.sponsorBlock == value, onClick = { updateOptions(options.copy(sponsorBlock = value)) }, label = { Text(label) })
            }
        }

        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                scope.launch {
                    withContext(Dispatchers.IO) { engine.updateOptionsDefaults(options); runCatching { engine.enqueue(media, request(), options) } }
                    onQueued()
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Download · ${ArgsPolicy.label(request(), media)}", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MediaHeader(media: MediaInfo) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(
            model = media.thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(76.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(media.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(
                    media.provider,
                    media.uploader,
                    media.duration?.let { duration ->
                        val minutes = (duration / 60).toInt()
                        "$minutes:${(duration % 60).toInt().toString().padStart(2, '0')}"
                    },
                    if (media.isLive) "Live" else null,
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun QualityRow(title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable(onClick = onClick),
    ) {
        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                subtitle?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        MuviGlassSwitch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GalleryReview(engine: MediaEngine, media: MediaInfo, onQueued: () -> Unit) {
    val post = media.gallery ?: return
    val scope = rememberCoroutineScope()
    var leftOut by remember { mutableStateOf<Set<Int>>(emptySet()) }
    val chosen = PhotoPosts.chosen(post.count, leftOut)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 640.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 32.dp),
    ) {
        MediaHeader(media)
        Spacer(Modifier.height(8.dp))
        Text(
            PhotoPosts.label(PhotoPosts.request(post.count, chosen)) + " of ${post.count}. Tap a photo to leave it out.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            post.items.forEach { item ->
                val isChosen = item.position in chosen
                Box(
                    modifier = Modifier
                        .size(86.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { leftOut = if (isChosen) leftOut + item.position else leftOut - item.position },
                ) {
                    AsyncImage(
                        model = item.url,
                        contentDescription = "${if (item.photo) "Photo" else "Video"} ${item.position}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(86.dp),
                    )
                    if (isChosen) {
                        Box(
                            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(20.dp)
                                .clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                    if (!item.photo) {
                        Text(
                            "Video",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.align(Alignment.BottomStart).padding(4.dp)
                                .clip(RoundedCornerShape(4.dp)).background(Color(0xAA000000)).padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                scope.launch {
                    withContext(Dispatchers.IO) {
                        runCatching { engine.enqueue(media, PhotoPosts.request(post.count, chosen), engine.settings.value.options) }
                    }
                    onQueued()
                }
            },
            enabled = chosen.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Download ${chosen.size} ${if (chosen.size == 1) "file" else "files"}")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CollectionReview(engine: MediaEngine, settings: EngineSettings, collection: InspectResult.Collection, onQueued: () -> Unit) {
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<PlaylistEntry>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var limit by remember { mutableStateOf(100) }
    var preset by remember { mutableStateOf(settings.defaultPreset) }
    var title by remember { mutableStateOf(collection.title) }

    suspend fun load() {
        loading = true
        error = null
        val session = UUID.randomUUID().toString()
        val result = withContext(Dispatchers.IO) {
            val found = mutableListOf<PlaylistEntry>()
            val discovery = engine.discover(collection.url, session, 1, limit) { found += it }
            found.toList() to discovery
        }
        entries = result.first
        title = result.second.title ?: title
        error = result.second.error
        selected = (selected + result.first.filter { it.unavailable == null }.map { it.url }).intersect(result.first.map { it.url }.toSet())
        if (selected.isEmpty()) selected = result.first.filter { it.unavailable == null }.map { it.url }.toSet()
        loading = false
    }

    LaunchedEffect(collection.url, limit) { load() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 640.dp)
            .padding(horizontal = 20.dp)
            .padding(bottom = 32.dp),
    ) {
        Text(title ?: "Collection", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            "${entries.size} items · choose what to keep",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Quality for all", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DownloadPreset.entries.forEach { option ->
                FilterChip(selected = preset == option, onClick = { preset = option }, label = { Text(option.label) })
            }
        }

        if (loading) {
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalArrangement = Arrangement.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Loading items…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 6.dp)) }

        Column(modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
            entries.forEach { entry ->
                val enabled = entry.unavailable == null
                Row(
                    modifier = Modifier.fillMaxWidth().clickable(enabled = enabled) {
                        selected = if (entry.url in selected) selected - entry.url else selected + entry.url
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = entry.url in selected, onCheckedChange = null, enabled = enabled)
                    AsyncImage(
                        model = entry.thumbnail,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f).padding(vertical = 6.dp)) {
                        Text(
                            entry.title ?: "Untitled",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            entry.unavailable ?: listOfNotNull(entry.uploader, entry.duration?.let { "${it.toInt() / 60}:${(it.toInt() % 60).toString().padStart(2, '0')}" }).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (entries.size >= limit) {
            Text(
                "Load more",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(vertical = 10.dp).clickable { limit += 100 },
            )
        }

        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                val group = com.muvi.feature.downloader.engine.JobGroup(
                    id = UUID.randomUUID().toString(),
                    title = com.muvi.feature.downloader.engine.Formats.cleanTitle(title ?: "Collection"),
                    url = collection.url,
                )
                val chosen = entries.filter { it.url in selected }
                scope.launch {
                    withContext(Dispatchers.IO) { engine.enqueueEntries(chosen, preset, settings.options, group, title) }
                    onQueued()
                }
            },
            enabled = selected.isNotEmpty() && !loading,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Download ${selected.size} items · ${preset.label}", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
