package com.muvi.feature.downloader.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.muvi.feature.downloader.engine.DownloadPreset
import com.muvi.feature.downloader.engine.ErrorMessages
import com.muvi.feature.downloader.engine.InspectResult
import com.muvi.feature.downloader.engine.Job
import com.muvi.feature.downloader.engine.JobStatus
import com.muvi.feature.downloader.engine.MediaEngine
import com.muvi.feature.downloader.engine.MediaKind
import com.muvi.feature.downloader.engine.Providers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job as CoroutineJob
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Sheet-level hard deadline: engine budget (120 s) plus slack for engine warm-up. */
private const val INSPECT_UI_TIMEOUT_MS = 150_000L

private enum class DownloadFilter(val label: String) {
    ALL("All"), ACTIVE("Active"), FINISHED("Complete"), FAILED("Failed"),
}

/** The preview of the pasted link: nothing yet, reading (with phase), the review, or why it failed. */
sealed interface PreviewState {
    data object None : PreviewState
    data class Inspecting(val phase: String = "Reading link…") : PreviewState
    data class Ready(val result: InspectResult) : PreviewState
    data class Failed(val message: String, val detail: String? = null, val url: String? = null) : PreviewState
}

/**
 * Downloads tab (approved prototype): paste-link field + Download button prominent at the top,
 * quality chips, active downloads with progress and pause/cancel, then history grouped by date.
 * Dark-first via the app theme (MUVI orange primary); all colors come from MaterialTheme.
 */
@Composable
fun DownloadsScreen(
    engine: MediaEngine,
    sharedUrl: String?,
    onConsumeSharedUrl: () -> Unit,
    modifier: Modifier = Modifier,
    onPlayDownload: (Job) -> Unit = {},
) {
    val jobs by engine.jobs.collectAsStateWithLifecycle()
    val settings by engine.settings.collectAsStateWithLifecycle()
    val engineState by engine.engineState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val focus = LocalFocusManager.current
    val context = LocalContext.current
    val listState = rememberLazyListState()

    var draft by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(DownloadFilter.ALL) }
    var preview by remember { mutableStateOf<PreviewState>(PreviewState.None) }
    var reviewOpen by remember { mutableStateOf(false) }
    var inspectSession by remember { mutableStateOf<String?>(null) }
    var inspectJob by remember { mutableStateOf<CoroutineJob?>(null) }

    // Contextual notification permission: asked when the user starts their first download flow,
    // not at app launch. Downloads proceed either way; the permission only affects notifications.
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* result only affects whether progress/complete notifications can show */ }
    fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }

    fun inspectLink(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        ensureNotificationPermission()
        inspectSession?.let { engine.cancelInspection(it) }
        val session = UUID.randomUUID().toString()
        inspectSession = session
        preview = PreviewState.Inspecting()
        reviewOpen = true
        inspectJob?.cancel()
        inspectJob = scope.launch {
            // Stage text with elapsed time, so a slow read visibly progresses instead of
            // looking frozen; engine phase updates take precedence between ticks.
            var enginePhase = "Reading link…"
            val startedAt = System.currentTimeMillis()
            val phaseJob = launch {
                while (true) {
                    delay(5_000)
                    if (preview is PreviewState.Inspecting) {
                        val seconds = (System.currentTimeMillis() - startedAt) / 1000
                        preview = PreviewState.Inspecting("$enginePhase (${seconds}s)")
                    }
                }
            }
            // Hard UI deadline above the engine's own budget: even if a native process ignores
            // being destroyed, the sheet always lands on an error with Download anyway/Retry.
            val timed = withTimeoutOrNull(INSPECT_UI_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        engine.inspect(text, session) { phase ->
                            enginePhase = phase
                            scope.launch {
                                if (preview is PreviewState.Inspecting) preview = PreviewState.Inspecting(phase)
                            }
                        }
                    }
                }
            }
            if (timed == null) engine.cancelInspection(session)
            val result = timed ?: Result.failure(
                IllegalStateException("Reading this link timed out. Check your connection, then retry or download anyway."),
            )
            phaseJob.cancel()
            if (inspectSession != session) return@launch
            preview = result.fold(
                onSuccess = { PreviewState.Ready(it) },
                onFailure = {
                    PreviewState.Failed(
                        ErrorMessages.friendly(it.message),
                        ErrorMessages.detail(it.message).takeIf { detail -> detail.isNotBlank() },
                        url = text,
                    )
                },
            )
        }
    }

    fun submit() {
        focus.clearFocus()
        inspectLink(draft)
    }

    // React to every new shared link, including while the app is already running (onNewIntent
    // re-delivers via state); consuming clears it so the same link can be shared again.
    LaunchedEffect(sharedUrl) {
        if (sharedUrl != null) {
            draft = Providers.extractUrl(sharedUrl) ?: sharedUrl
            onConsumeSharedUrl()
            inspectLink(sharedUrl)
        }
    }

    val active = remember(jobs) {
        jobs.filter { it.status.active || it.status == JobStatus.PAUSED }.sortedBy { it.createdAt }
    }
    val attention = remember(jobs) {
        jobs.filter { it.status == JobStatus.FAILED || it.status == JobStatus.CANCELLED }
            .sortedByDescending { it.createdAt }
    }
    val saved = remember(jobs) {
        jobs.filter { it.status == JobStatus.COMPLETED }.sortedByDescending { it.completedAt ?: it.createdAt }
    }
    val savedGroups = remember(saved) {
        saved.groupBy { dayLabel(it.completedAt ?: it.createdAt) }.toList()
    }
    val reading = preview is PreviewState.Inspecting

    // Fixed top section (title, paste box, quality chips, Download button, filter tabs)
    // stays put like Videos/Library; only the downloads list below scrolls.
    Column(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column {
                Text("Downloads", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Paste a link from YouTube, TikTok, Instagram and more",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Engine status: visible while checking/updating or after an update failure.
            if (engineState.phase != "ready" || engineState.updateError != null) {
                Surface(
                    color = if (engineState.phase == "error") {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (engineState.phase == "checking" || engineState.phase == "updating") {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(
                            when {
                                engineState.phase == "updating" -> "Updating download engine…"
                                engineState.phase == "checking" -> "Preparing download engine…"
                                engineState.updateError != null ->
                                    "Engine update failed — downloads use the built-in engine. " +
                                        "Retry from Settings, Download settings."
                                else -> "Download engine ready"
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("Paste link here") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { submit() }),
                    trailingIcon = {
                        if (draft.isNotEmpty()) {
                            IconButton(onClick = { draft = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear link")
                            }
                        } else {
                            IconButton(onClick = {
                                val text = clipboard.getText()?.text.orEmpty().trim()
                                if (text.isNotEmpty()) {
                                    draft = Providers.extractUrl(text) ?: text
                                    inspectLink(text)
                                }
                            }) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste link")
                            }
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.66f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f),
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(
                        DownloadPreset.P1080 to "1080p",
                        DownloadPreset.P720 to "720p",
                        DownloadPreset.P480 to "480p",
                        DownloadPreset.MP3 to "Audio",
                    ).forEach { (preset, label) ->
                        FilterChip(
                            selected = settings.defaultPreset == preset,
                            onClick = { engine.updateSettings { it.copy(defaultPreset = preset) } },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true, selected = settings.defaultPreset == preset,
                                borderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
                                selectedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
                Button(
                    onClick = ::submit,
                    enabled = draft.isNotBlank() && !reading,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) {
                    if (reading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Reading link…")
                    } else {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Download", style = MaterialTheme.typography.titleSmall)
                    }
                }
                Text(
                    "Saved to Download/MUVI · Respect creators' work and intellectual property rights.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            (preview as? PreviewState.Failed)?.let { failed ->
                if (!reviewOpen) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.ErrorOutline, contentDescription = null,
                                tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                failed.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Your downloads",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (saved.isNotEmpty() || attention.isNotEmpty()) {
                    Text(
                        "Clear finished",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clip(RoundedCornerShape(50))
                            .clickable { engine.clearHistory() }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            FilterPills(selected = filter, onSelect = { filter = it })
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
        when (filter) {
            DownloadFilter.ALL -> {
                if (jobs.isEmpty()) {
                    item {
                        EmptyDownloads(onPaste = {
                            val text = clipboard.getText()?.text.orEmpty().trim()
                            if (text.isNotEmpty()) {
                                draft = Providers.extractUrl(text) ?: text
                                inspectLink(text)
                            }
                        })
                    }
                }
                if (active.isNotEmpty()) {
                    item { GroupHeader("In progress · ${active.size}") }
                    items(active, key = { "a-${it.id}" }) { job -> JobCard(engine, job, onPlayDownload) }
                }
                if (attention.isNotEmpty()) {
                    item { GroupHeader("Needs attention · ${attention.size}") }
                    items(attention, key = { "f-${it.id}" }) { job -> JobCard(engine, job, onPlayDownload) }
                }
                savedGroups.forEach { (label, list) ->
                    item(key = "d-$label") { DateHeader(label) }
                    items(list, key = { "s-${it.id}" }) { job -> JobCard(engine, job, onPlayDownload) }
                }
            }

            DownloadFilter.ACTIVE -> {
                if (active.isEmpty()) item { Note("Nothing is downloading", "Paste a link to start one.") }
                items(active, key = { it.id }) { job -> JobCard(engine, job, onPlayDownload) }
            }

            DownloadFilter.FAILED -> {
                if (attention.isEmpty()) {
                    item { Note("No failed downloads", "Failed and cancelled downloads show up here with Retry.") }
                }
                items(attention, key = { it.id }) { job -> JobCard(engine, job, onPlayDownload) }
            }

            DownloadFilter.FINISHED -> {
                if (saved.isEmpty()) {
                    item {
                        Note(
                            "Nothing saved yet",
                            "Finished downloads appear here and in Download/MUVI. Removing a row never deletes the file.",
                        )
                    }
                }
                savedGroups.forEach { (label, list) ->
                    item(key = "d-$label") { DateHeader(label) }
                    items(list, key = { it.id }) { job -> JobCard(engine, job, onPlayDownload) }
                }
            }
        }
    }

    }

    if (reviewOpen) {
        PreviewSheet(
            engine = engine,
            settings = settings,
            state = preview,
            onDismiss = {
                // Dismissing (or Cancel on the loading sheet) stops the inspection work.
                inspectSession?.let { engine.cancelInspection(it) }
                inspectJob?.cancel()
                inspectSession = null
                reviewOpen = false
                preview = PreviewState.None
            },
            onRetry = {
                val failedUrl = (preview as? PreviewState.Failed)?.url
                if (!failedUrl.isNullOrBlank()) inspectLink(failedUrl)
            },
            onQueued = {
                inspectSession = null
                reviewOpen = false
                preview = PreviewState.None
                draft = ""
            },
        )
    }

}

@Composable
private fun FilterPills(selected: DownloadFilter, onSelect: (DownloadFilter) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f), RoundedCornerShape(50))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        DownloadFilter.entries.forEach { option ->
            val isActive = selected == option
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (isActive) MaterialTheme.colorScheme.primary
                        else androidx.compose.ui.graphics.Color.Transparent,
                    )
                    .clickable { onSelect(option) }
                    .padding(vertical = 9.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    option.label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (isActive) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun GroupHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp, bottom = 1.dp),
    )
}

@Composable
private fun DateHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp, bottom = 1.dp),
    )
}

@Composable
private fun JobCard(engine: MediaEngine, job: Job, onPlayDownload: (Job) -> Unit) {
    val inFlight = job.status.active || job.status == JobStatus.PAUSED
    val playable = job.status == JobStatus.COMPLETED && job.file != null && job.kind != MediaKind.PHOTOS
    val clipboard = LocalClipboardManager.current
    var detailOpen by remember(job.id) { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .then(if (playable) Modifier.clickable { onPlayDownload(job) } else Modifier)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            JobThumb(job = job)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    job.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    listOfNotNull(job.provider, job.label, job.group?.title?.takeIf { it != job.title })
                        .joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    statusLine(job),
                    style = MaterialTheme.typography.labelSmall,
                    color = when (job.status) {
                        JobStatus.FAILED -> MaterialTheme.colorScheme.error
                        JobStatus.COMPLETED -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.primary
                    },
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            JobMenu(engine = engine, job = job, playable = playable, onPlayDownload = onPlayDownload)
        }

        if (inFlight) {
            Spacer(Modifier.height(10.dp))
            val fraction by animateFloatAsState(
                targetValue = (job.percent / 100f).coerceIn(0f, 1f),
                label = "downloadProgress",
            )
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                color = if (job.status == JobStatus.PAUSED) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                },
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${job.percent.toInt()}%",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                if (job.status == JobStatus.PAUSED) {
                    OutlinedButton(onClick = { engine.resume(job.id) }) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Resume")
                    }
                } else if (job.status.active) {
                    OutlinedButton(onClick = { engine.pause(job.id) }) {
                        Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Pause")
                    }
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = { engine.cancel(job.id) }) { Text("Cancel") }
            }
        }

        if (job.status == JobStatus.FAILED || job.status == JobStatus.CANCELLED) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { engine.retry(job.id) }) { Text("Retry") }
                if (!job.errorDetail.isNullOrBlank()) {
                    OutlinedButton(onClick = { detailOpen = !detailOpen }) {
                        Text(if (detailOpen) "Hide details" else "Error details")
                    }
                }
            }
        }

        if (detailOpen && !job.errorDetail.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            SelectionContainer {
                Text(
                    job.errorDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 160.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = { clipboard.setText(AnnotatedString(job.errorDetail)) },
            ) { Text("Copy error details") }
        }
    }
}

@Composable
private fun JobThumb(job: Job) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier.size(64.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        AsyncImage(
            model = job.thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (job.status == JobStatus.COMPLETED) {
            Box(
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).size(18.dp)
                    .clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Check, contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(11.dp),
                )
            }
        }
    }
}

@Composable
private fun JobMenu(engine: MediaEngine, job: Job, playable: Boolean, onPlayDownload: (Job) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(32.dp)) {
            Icon(
                Icons.Rounded.MoreVert, contentDescription = "Download actions",
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (playable) {
                DropdownMenuItem(
                    text = { Text("Play", style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.PlayArrow, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp),
                        )
                    },
                    onClick = { open = false; onPlayDownload(job) },
                )
            }
            when (job.status) {
                JobStatus.QUEUED, JobStatus.PREPARING, JobStatus.DOWNLOADING, JobStatus.PROCESSING ->
                    MenuAction("Pause") { open = false; engine.pause(job.id) }
                JobStatus.PAUSED -> MenuAction("Resume") { open = false; engine.resume(job.id) }
                JobStatus.FAILED, JobStatus.CANCELLED -> MenuAction("Retry") { open = false; engine.retry(job.id) }
                JobStatus.COMPLETED -> Unit
            }
            if (job.status.active || job.status == JobStatus.PAUSED) {
                MenuAction("Cancel") { open = false; engine.cancel(job.id) }
            } else {
                MenuAction(
                    if (job.status == JobStatus.COMPLETED && job.file != null) "Delete file" else "Remove from list",
                ) {
                    open = false
                    if (job.status == JobStatus.COMPLETED && job.file != null) {
                        engine.deleteFile(job.id)
                    } else {
                        engine.remove(job.id)
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuAction(label: String, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(label, style = MaterialTheme.typography.bodyMedium) }, onClick = onClick)
}

private fun statusLine(job: Job): String {
    if (job.status == JobStatus.PAUSED) {
        return job.percent.takeIf { it > 0 }?.let { "Paused · ${it.toInt()}%" } ?: "Paused"
    }
    if (job.status == JobStatus.FAILED) return job.error ?: "Failed"
    if (job.status == JobStatus.CANCELLED) return "Cancelled"
    if (job.status == JobStatus.COMPLETED) {
        val saved = listOfNotNull(
            "Saved to Download/MUVI", job.fileSize?.let { sizeText(it) },
            job.folder?.takeIf { it != "MUVI Downloads" },
        ).joinToString(" · ")
        // Surface publish/library-registration warnings instead of hiding them behind "Saved".
        return job.error?.let { "$saved\n$it" } ?: saved
    }
    val parts = mutableListOf<String>()
    job.phase?.let { parts += it }
    val downloaded = job.downloadedBytes
    val total = job.totalBytes
    if (downloaded != null && total != null && total > 0) {
        parts += "${sizeText(downloaded)} / ${sizeText(total)}"
    } else {
        job.totalBytes?.takeIf { it > 0 }?.let { parts += sizeText(it) }
    }
    job.speed?.takeIf { it > 0 }?.let { parts += "${it / 1024} KB/s" }
    job.eta?.takeIf { it > 0 }?.let { parts += "${it}s left" }
    return parts.joinToString(" · ").ifBlank { "Starting…" }
}

internal fun sizeText(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return when {
        mb >= 1024 -> String.format(Locale.US, "%.1f GB", mb / 1024)
        mb >= 1 -> String.format(Locale.US, "%.0f MB", mb)
        else -> "${bytes / 1024} KB"
    }
}

private fun dayLabel(epochMs: Long): String =
    SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(epochMs))

@Composable
private fun Note(title: String, body: String) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(3.dp))
        Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyDownloads(onPaste: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp, bottom = 8.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(56.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.CloudDownload, contentDescription = null,
                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "Nothing downloading yet",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            "Paste a video, playlist or photo post link — or share one to MUVI from any app — " +
                "and it saves to Download/MUVI.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 6.dp),
        )
        Spacer(Modifier.height(8.dp))
        Button(onClick = onPaste) {
            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
            Text("Paste link")
        }
    }
}
