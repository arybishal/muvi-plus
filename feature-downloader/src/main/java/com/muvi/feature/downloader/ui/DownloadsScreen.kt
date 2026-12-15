package com.muvi.feature.downloader.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.muvi.designsystem.components.MuviPrimaryButton
import com.muvi.designsystem.components.rememberDerivedBackground
import com.muvi.designsystem.theme.MuviColors
import com.muvi.designsystem.theme.MuviRadius
import com.muvi.designsystem.theme.MuviSpacing
import com.muvi.feature.downloader.engine.ErrorMessages
import com.muvi.feature.downloader.engine.InspectResult
import com.muvi.feature.downloader.engine.Job
import com.muvi.feature.downloader.engine.JobStatus
import com.muvi.feature.downloader.engine.MediaEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

// Follows the active theme (the Music section's palette) instead of a fixed
// lavender wash, so the screen looks the same in light, dark and artwork themes.
private val ShellTop: Color
    @Composable get() = MaterialTheme.colorScheme.surfaceContainerLow
private val ShellBottom: Color
    @Composable get() = MaterialTheme.colorScheme.background

private enum class DownloadFilter(val label: String) { ALL("All"), ACTIVE("Active"), FINISHED("Complete"), FAILED("Failed") }

/** The preview of the pasted link: nothing yet, reading, the review, or why it could not be read. */
sealed interface PreviewState {
    data object None : PreviewState
    data object Inspecting : PreviewState
    data class Ready(val result: InspectResult) : PreviewState
    data class Failed(val message: String) : PreviewState
}

private data class SocialApp(val label: String, val color: Color, val icon: ImageVector)

private val SocialApps = listOf(
    SocialApp("TikTok", Color(0xFF141418), Icons.Rounded.MusicNote),
    SocialApp("Instagram", Color(0xFFE1306C), Icons.Rounded.CameraAlt),
    SocialApp("Facebook", Color(0xFF1877F2), Icons.Rounded.ThumbUp),
    SocialApp("X", Color(0xFF141418), Icons.Rounded.Close),
    SocialApp("Pinterest", Color(0xFFE60023), Icons.Rounded.PushPin),
)

/**
 * The Downloads tab in the reference style: soft lavender shell, white rounded cards,
 * pill tabs, date groups and one purple Download button at the bottom.
 * Every existing action (pause, resume, retry, cancel, delete, settings, preview) is kept.
 */
@Composable
fun DownloadsScreen(
    engine: MediaEngine,
    sharedUrl: String?,
    onConsumeSharedUrl: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val jobs by engine.jobs.collectAsStateWithLifecycle()
    val settings by engine.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val focus = LocalFocusManager.current
    val listState = rememberLazyListState()
    val linkFocus = remember { FocusRequester() }

    var draft by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(DownloadFilter.ALL) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var preview by remember { mutableStateOf<PreviewState>(PreviewState.None) }
    var reviewOpen by remember { mutableStateOf(false) }

    fun inspectLink() {
        val text = draft.trim()
        if (text.isEmpty()) return
        val session = UUID.randomUUID().toString()
        preview = PreviewState.Inspecting
        reviewOpen = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { engine.inspect(text, session) } }
            preview = result.fold(
                onSuccess = { PreviewState.Ready(it) },
                onFailure = { PreviewState.Failed(ErrorMessages.friendly(it.message)) },
            )
        }
    }

    fun submit() {
        focus.clearFocus()
        inspectLink()
    }

    LaunchedEffect(sharedUrl) {
        if (sharedUrl != null) {
            draft = sharedUrl
            onConsumeSharedUrl()
            inspectLink()
        }
    }

    val sections by rememberDerivedBackground(QueueSections(emptyList(), emptyList(), emptyList()), jobs) {
        QueueSections(
            active = jobs.filter { it.status.active || it.status == JobStatus.PAUSED }.sortedBy { it.createdAt },
            attention = jobs.filter { it.status == JobStatus.FAILED || it.status == JobStatus.CANCELLED }.sortedByDescending { it.createdAt },
            saved = jobs.filter { it.status == JobStatus.COMPLETED }.sortedByDescending { it.completedAt ?: it.createdAt },
        )
    }
    val savedGroups = remember(sections.saved) {
        sections.saved.groupBy { dayLabel(it.completedAt ?: it.createdAt) }.toList()
    }
    val recent = jobs.maxByOrNull { it.createdAt }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(ShellTop, ShellBottom)))
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = MuviSpacing.md, end = MuviSpacing.md, top = 10.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { DownloadHeader(onSettings = { settingsOpen = true }) }

            item {
                PasteLinkField(
                    value = draft,
                    onValueChange = { draft = it },
                    onPaste = {
                        val text = clipboard.getText()?.text.orEmpty().trim()
                        if (text.isNotEmpty()) { draft = text; submit() }
                    },
                    onSubmit = ::submit,
                    onClear = { draft = "" },
                    reading = preview is PreviewState.Inspecting,
                    focusRequester = linkFocus,
                )
            }

            item {
                Text(
                    "Respect creators' work and intellectual property rights.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MuviColors.TextMuted,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                )
            }

            if ((preview as? PreviewState.Failed) != null) {
                item {
                    Surface(
                        color = MuviColors.Danger.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(MuviRadius.sm),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MuviColors.Danger, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text((preview as PreviewState.Failed).message, style = MaterialTheme.typography.bodySmall, color = MuviColors.Danger)
                        }
                    }
                }
            }

            item { SocialCopyRow() }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Recently Download",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MuviColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    if (jobs.isNotEmpty()) {
                        Text(
                            "View all",
                            style = MaterialTheme.typography.labelMedium,
                            color = MuviColors.Accent,
                            modifier = Modifier.clip(RoundedCornerShape(MuviRadius.pill)).clickable {
                                filter = DownloadFilter.ALL
                                scope.launch { listState.animateScrollToItem(6) }
                            }.padding(horizontal = 6.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            item {
                if (recent != null) {
                    JobCard(engine = engine, job = recent)
                } else {
                    EmptyRecentCard()
                }
            }

            item {
                FilterPills(selected = filter, onSelect = { filter = it })
            }

            when (filter) {
                DownloadFilter.ALL -> {
                    if (jobs.isEmpty()) {
                        item {
                            EmptyDownloads(onPaste = {
                                val text = clipboard.getText()?.text.orEmpty().trim()
                                if (text.isNotEmpty()) { draft = text; submit() }
                            })
                        }
                    }
                    if (sections.active.isNotEmpty()) {
                        item { GroupHeader("In progress · ${sections.active.size}") }
                        items(sections.active, key = { "a-${it.id}" }) { job -> JobCard(engine, job) }
                    }
                    if (sections.attention.isNotEmpty()) {
                        item { GroupHeader("Needs attention · ${sections.attention.size}") }
                        items(sections.attention, key = { "f-${it.id}" }) { job -> JobCard(engine, job) }
                    }
                    savedGroups.forEach { (label, list) ->
                        item(key = "d-$label") { DateHeader(label) }
                        items(list, key = { "s-${it.id}" }) { job -> JobCard(engine, job) }
                    }
                }

                DownloadFilter.ACTIVE -> {
                    if (sections.active.isEmpty()) item { Note("Nothing is downloading", "Paste a link to start one.") }
                    items(sections.active, key = { it.id }) { job -> JobCard(engine, job) }
                }

                DownloadFilter.FAILED -> {
                    if (sections.attention.isEmpty()) item { Note("No failed downloads", "Failed and cancelled downloads show up here with Retry.") }
                    items(sections.attention, key = { it.id }) { job -> JobCard(engine, job) }
                }

                DownloadFilter.FINISHED -> {
                    if (sections.saved.isEmpty()) item { Note("Nothing saved yet", "Finished downloads appear here. Removing a row never deletes the file.") }
                    savedGroups.forEach { (label, list) ->
                        item(key = "d-$label") { DateHeader(label) }
                        items(list, key = { it.id }) { job -> JobCard(engine, job) }
                    }
                }
            }
        }

        BottomDownloadButton(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 16.dp),
            onClick = {
                if (draft.isNotBlank()) {
                    submit()
                } else {
                    // The link field may be off screen; bring it back before asking for focus.
                    scope.launch {
                        listState.animateScrollToItem(1)
                        delay(120)
                        runCatching { linkFocus.requestFocus() }
                    }
                }
            },
        )
    }

    if (reviewOpen) {
        PreviewSheet(
            engine = engine,
            settings = settings,
            state = preview,
            onDismiss = { reviewOpen = false; preview = PreviewState.None },
            onQueued = { reviewOpen = false; preview = PreviewState.None; draft = "" },
        )
    }

    if (settingsOpen) {
        EngineSettingsSheet(
            engine = engine,
            settings = settings,
            onDismiss = { settingsOpen = false },
        )
    }
}

private data class QueueSections(val active: List<Job>, val attention: List<Job>, val saved: List<Job>)

@Composable
private fun DownloadHeader(onSettings: () -> Unit) {
    // Music-section header: one big title, a quiet line under it, actions on the right.
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = MuviSpacing.sm, bottom = MuviSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Downloads",
                style = MaterialTheme.typography.headlineLarge,
                color = MuviColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "Paste a link, download from any platform",
                style = MaterialTheme.typography.bodyMedium,
                color = MuviColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(MuviSpacing.sm))
        CircleIconButton(icon = Icons.Rounded.Settings, description = "Download settings", onClick = onSettings)
    }
}

@Composable
private fun CircleIconButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(MuviColors.Surface)
            .border(1.dp, MuviColors.BorderSubtle, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = MuviColors.TextPrimary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun PasteLinkField(
    value: String,
    onValueChange: (String) -> Unit,
    onPaste: () -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    reading: Boolean,
    focusRequester: FocusRequester,
) {
    val shape = RoundedCornerShape(MuviRadius.pill)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MuviColors.Surface)
            .border(1.dp, MuviColors.BorderSubtle, shape)
            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Link, contentDescription = null, tint = MuviColors.TextMuted, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(9.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    "Paste your link here or auto-detect",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MuviColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MuviColors.TextPrimary),
                cursorBrush = SolidColor(MuviColors.Accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onSubmit() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            )
        }
        if (value.isEmpty()) {
            Icon(
                Icons.Rounded.ContentPaste,
                contentDescription = "Paste link",
                tint = MuviColors.TextMuted,
                modifier = Modifier.size(18.dp).clip(CircleShape).clickable(onClick = onPaste),
            )
            Spacer(Modifier.width(8.dp))
        } else if (!reading) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "Clear link",
                tint = MuviColors.TextMuted,
                modifier = Modifier.size(16.dp).clip(CircleShape).clickable(onClick = onClear),
            )
            Spacer(Modifier.width(6.dp))
        }
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MuviColors.HeroGradient)
                .clickable(enabled = !reading, onClick = onSubmit),
            contentAlignment = Alignment.Center,
        ) {
            if (reading) {
                CircularProgressIndicator(modifier = Modifier.size(17.dp), strokeWidth = 2.dp, color = Color.White)
            } else {
                Icon(Icons.Rounded.Download, contentDescription = "Read this link", tint = Color.White, modifier = Modifier.size(17.dp))
            }
        }
    }
}

@Composable
private fun SocialCopyRow() {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(1.dp).background(MuviColors.BorderSubtle))
            Text(
                "Open Social App to Copy Link",
                style = MaterialTheme.typography.labelSmall,
                color = MuviColors.TextSecondary,
                modifier = Modifier.padding(horizontal = 10.dp),
            )
            Box(Modifier.weight(1f).height(1.dp).background(MuviColors.BorderSubtle))
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SocialApps.forEach { app ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier.size(42.dp).clip(CircleShape).background(app.color),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(app.icon, contentDescription = app.label, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(app.label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = MuviColors.TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun EmptyRecentCard() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MuviColors.Surface)
            .border(1.dp, MuviColors.BorderSubtle, RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.CloudDownload, contentDescription = null, tint = MuviColors.Accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            "Your latest download will appear here.",
            style = MaterialTheme.typography.bodyMedium,
            color = MuviColors.TextSecondary,
        )
    }
}

@Composable
private fun FilterPills(selected: DownloadFilter, onSelect: (DownloadFilter) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(MuviRadius.pill))
            .background(MuviColors.Surface)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        DownloadFilter.entries.forEach { option ->
            val active = selected == option
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(MuviRadius.pill))
                    .background(if (active) MuviColors.HeroGradient else SolidColor(Color.Transparent))
                    .clickable { onSelect(option) }
                    .padding(vertical = 9.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    option.label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                    color = if (active) Color.White else MuviColors.TextSecondary,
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
        color = MuviColors.TextSecondary,
        modifier = Modifier.padding(top = 6.dp, bottom = 1.dp),
    )
}

@Composable
private fun DateHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MuviColors.TextSecondary,
        modifier = Modifier.padding(top = 6.dp, bottom = 1.dp),
    )
}

@Composable
private fun JobCard(engine: MediaEngine, job: Job) {
    val inFlight = job.status.active || job.status == JobStatus.PAUSED
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MuviColors.Surface)
            .border(1.dp, MuviColors.BorderSubtle, shape)
            .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            JobThumb(job = job, inFlight = inFlight)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    job.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MuviColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    listOfNotNull(job.provider, job.label, job.group?.title?.takeIf { it != job.title })
                        .joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MuviColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(7.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        statusLine(job),
                        style = MaterialTheme.typography.labelSmall,
                        color = when (job.status) {
                            JobStatus.FAILED -> MuviColors.Danger
                            JobStatus.COMPLETED -> MuviColors.TextSecondary
                            JobStatus.PAUSED -> MuviColors.TextSecondary
                            else -> MuviColors.Accent
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (inFlight) {
                        Text(
                            "${job.percent.toInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MuviColors.Accent,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }
            JobMenu(engine = engine, job = job)
        }

        if (inFlight) {
            Spacer(Modifier.height(9.dp))
            ProgressBar(job)
        }
    }
}

@Composable
private fun ProgressBar(job: Job) {
    val fraction by animateFloatAsState(
        targetValue = (job.percent / 100f).coerceIn(0f, 1f),
        label = "downloadProgress",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(MuviColors.SurfaceElevated),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .fillMaxHeight()
                .clip(RoundedCornerShape(2.dp))
                .then(
                    if (job.status == JobStatus.PAUSED) {
                        Modifier.background(MuviColors.TextMuted)
                    } else {
                        Modifier.background(MuviColors.HeroGradient)
                    },
                ),
        )
    }
}

@Composable
private fun JobThumb(job: Job, inFlight: Boolean) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(shape)
            .background(MuviColors.SurfaceElevated),
    ) {
        AsyncImage(
            model = job.thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (job.status == JobStatus.COMPLETED) {
            Box(
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).size(18.dp).clip(CircleShape).background(MuviColors.Success),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
            }
        }
        if (inFlight) {
            Box(
                modifier = Modifier.align(Alignment.TopStart).padding(4.dp).size(16.dp).clip(CircleShape).background(MuviColors.Surface),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(MuviColors.Accent))
            }
        }
    }
}

@Composable
private fun JobMenu(engine: MediaEngine, job: Job) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(30.dp)) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "Download actions", tint = MuviColors.TextMuted, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            when (job.status) {
                JobStatus.QUEUED, JobStatus.PREPARING, JobStatus.DOWNLOADING, JobStatus.PROCESSING ->
                    MenuAction("Pause") { open = false; engine.pause(job.id) }
                JobStatus.PAUSED -> MenuAction("Resume") { open = false; engine.resume(job.id) }
                JobStatus.FAILED, JobStatus.CANCELLED -> MenuAction("Retry") { open = false; engine.retry(job.id) }
                JobStatus.COMPLETED -> Unit
            }
            if (job.status.active) {
                MenuAction("Cancel") { open = false; engine.cancel(job.id) }
            } else {
                MenuAction(if (job.status == JobStatus.COMPLETED && job.file != null) "Delete file" else "Remove from list") {
                    open = false
                    if (job.status == JobStatus.COMPLETED && job.file != null) engine.deleteFile(job.id) else engine.remove(job.id)
                }
            }
        }
    }
}

@Composable
private fun BottomDownloadButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(MuviColors.HeroGradient)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.Download,
            contentDescription = "Download",
            tint = Color.White,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun MenuAction(label: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, style = MaterialTheme.typography.bodyMedium) },
        onClick = onClick,
    )
}

private fun statusLine(job: Job): String {
    if (job.status == JobStatus.PAUSED) {
        return job.percent.takeIf { it > 0 }?.let { "Paused · ${it.toInt()}%" } ?: "Paused"
    }
    if (job.status == JobStatus.FAILED) return job.error ?: "failed"
    if (job.status == JobStatus.CANCELLED) return "Cancelled"
    if (job.status == JobStatus.COMPLETED) {
        return listOfNotNull("Saved", job.fileSize?.let { sizeText(it) }, job.folder?.takeIf { it != "MUVI Downloads" })
            .joinToString(" · ")
    }
    val parts = mutableListOf<String>()
    val downloaded = job.downloadedBytes
    val total = job.totalBytes
    if (downloaded != null && total != null && total > 0) {
        parts += "${sizeText(downloaded)} / ${sizeText(total)}"
    } else {
        job.totalBytes?.takeIf { it > 0 }?.let { parts += sizeText(it) }
    }
    job.phase?.let { if (parts.isEmpty()) parts += it }
    job.speed?.takeIf { it > 0 }?.let { parts += "${it / 1024} KB/s" }
    return parts.joinToString(" · ").ifBlank { "Starting…" }
}

internal fun sizeText(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return when {
        mb >= 1024 -> String.format("%.1f GB", mb / 1024)
        mb >= 1 -> String.format("%.0f MB", mb)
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
            .background(MuviColors.Surface)
            .border(1.dp, MuviColors.BorderSubtle, shape)
            .padding(horizontal = 24.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MuviColors.TextPrimary)
        Spacer(Modifier.height(3.dp))
        Text(body, style = MaterialTheme.typography.bodySmall, color = MuviColors.TextSecondary)
    }
}

@Composable
private fun EmptyDownloads(onPaste: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MuviColors.Surface)
            .border(1.dp, MuviColors.BorderSubtle, RoundedCornerShape(20.dp))
            .padding(top = 28.dp, bottom = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(76.dp).clip(CircleShape).background(MuviColors.HeroGradient),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier.size(66.dp).clip(CircleShape).background(MuviColors.Surface),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.CloudDownload, contentDescription = null, tint = MuviColors.Accent, modifier = Modifier.size(30.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "Nothing downloading yet",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MuviColors.TextPrimary,
        )
        Text(
            "Paste a video, song, playlist or photo post and MUVI saves it to your phone.",
            style = MaterialTheme.typography.bodySmall,
            color = MuviColors.TextSecondary,
            modifier = Modifier.padding(horizontal = 28.dp, vertical = 6.dp),
        )
        Spacer(Modifier.height(8.dp))
        MuviPrimaryButton(onClick = onPaste) {
            Icon(Icons.Rounded.ContentPaste, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
            Text("Paste link", style = MaterialTheme.typography.labelLarge)
        }
    }
}
