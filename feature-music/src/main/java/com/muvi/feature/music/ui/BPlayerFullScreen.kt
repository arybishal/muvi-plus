@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.muvi.feature.music.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FormatAlignCenter
import androidx.compose.material.icons.outlined.FormatAlignLeft
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.muvi.core.model.FeatureFlags
import com.muvi.core.model.MusicItem
import com.muvi.designsystem.theme.MuviColors
import com.muvi.feature.music.lyrics.LyricLine
import com.muvi.feature.music.lyrics.LyricsParser
import com.muvi.feature.music.lyrics.LyricsRepository
import com.muvi.feature.music.playback.AudioEffectsManager
import com.muvi.feature.music.playback.MusicPlaybackState
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

enum class FullPlayerTab(val label: String) {
    NOW_PLAYING("Now Playing"),
    LYRICS("Lyrics"),
    QUEUE("Queue")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BPlayerFullScreen(
    state: MusicPlaybackState,
    featureFlags: FeatureFlags,
    onCollapse: () -> Unit,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onPlayAt: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    sleepEndsAtMs: Long = 0L,
    sleepFading: Boolean = false,
    onStartSleep: (Int) -> Unit = {},
    onCancelSleep: () -> Unit = {},
) {
    BackHandler(onBack = onCollapse)

    val track = state.current ?: return
    val context = LocalContext.current
    val (artworkBitmap, artworkColors) = rememberTrackArtwork(track.uri)
    val luminousPrimary = remember(artworkColors.primary) {
        artworkColors.primary.ensureLuminousForDarkBackground(0.45f)
    }

    var currentTab by rememberSaveable { mutableStateOf(FullPlayerTab.NOW_PLAYING) }
    var seekbarStyle by rememberSaveable { mutableStateOf(SeekbarStyle.WAVY) }
    var showAudioControls by remember { mutableStateOf(false) }
    var isLiked by rememberSaveable(track.id) { mutableStateOf(false) }
    var dismissDragY by remember { mutableFloatStateOf(0f) }
    var isDismissDragging by remember { mutableStateOf(false) }
    val animatedDismissY by animateFloatAsState(
        targetValue = dismissDragY,
        animationSpec = if (isDismissDragging) snap() else spring(dampingRatio = 0.85f, stiffness = 420f),
        label = "dismissY"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, animatedDismissY.roundToInt()) }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { isDismissDragging = true },
                    onVerticalDrag = { _, dragAmount ->
                        dismissDragY = (dismissDragY + dragAmount).coerceAtLeast(0f)
                    },
                    onDragEnd = {
                        isDismissDragging = false
                        if (dismissDragY > 220f) onCollapse()
                        dismissDragY = 0f
                    },
                    onDragCancel = {
                        isDismissDragging = false
                        dismissDragY = 0f
                    }
                )
            }
    ) {
        FluidArtworkBackground(
            artwork = artworkBitmap,
            colors = artworkColors,
            isPlaying = state.isPlaying,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.35f),
                            Color.Black.copy(alpha = 0.45f),
                            Color.Black.copy(alpha = 0.72f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top BPlayer Glass Bar: Collapse | Tab Pill Switcher | Audio Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                GlassCircleButton(onClick = onCollapse) {
                    Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Collapse", tint = Color.White)
                }

                // Glass segmented pill
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    FullPlayerTab.entries.forEach { tab ->
                        if (tab == FullPlayerTab.LYRICS && !featureFlags.enableLyrics) return@forEach
                        val selected = currentTab == tab
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (selected) Color.White.copy(alpha = 0.24f) else Color.Transparent)
                                .clickable { currentTab = tab }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.7f),
                                maxLines = 1
                            )
                        }
                    }
                }

                GlassCircleButton(onClick = { showAudioControls = true }) {
                    Icon(Icons.Outlined.Tune, contentDescription = "Audio controls", tint = Color.White)
                }
            }

            Spacer(Modifier.height(12.dp))

            AnimatedContent(
                targetState = currentTab,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(180)) },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                label = "fullPlayerTab"
            ) { tab ->
                when (tab) {
                    FullPlayerTab.NOW_PLAYING -> NowPlayingTabContent(
                        track = track,
                        state = state,
                        artworkBitmap = artworkBitmap,
                        artworkColors = artworkColors,
                        luminousPrimary = luminousPrimary,
                        seekbarStyle = seekbarStyle,
                        isLiked = isLiked,
                        onToggleLike = { isLiked = !isLiked },
                        onTogglePlay = onTogglePlay,
                        onPrevious = onPrevious,
                        onNext = onNext,
                        onSeekTo = onSeekTo,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeat = onCycleRepeat,
                        onCycleSeekbar = {
                            val entries = SeekbarStyle.entries
                            seekbarStyle = entries[(seekbarStyle.ordinal + 1) % entries.size]
                        },
                        onOpenLyrics = { currentTab = FullPlayerTab.LYRICS },
                        onOpenQueue = { currentTab = FullPlayerTab.QUEUE },
                        onOpenAudioControls = { showAudioControls = true },
                        showLyricsButton = featureFlags.enableLyrics
                    )

                    FullPlayerTab.LYRICS -> LyricsTabContent(
                        track = track,
                        positionMs = state.positionMs,
                        accentColor = luminousPrimary,
                        onSeekTo = onSeekTo
                    )

                    FullPlayerTab.QUEUE -> QueueTabContent(
                        queue = state.queue,
                        currentIndex = state.currentIndex,
                        accentColor = luminousPrimary,
                        onPlayAt = onPlayAt,
                        onRemoveAt = onRemoveFromQueue,
                        onClear = onClearQueue
                    )
                }
            }
        }
    }

    if (showAudioControls) {
        ModalBottomSheet(
            onDismissRequest = { showAudioControls = false },
            containerColor = Color(0xFF161822),
            contentColor = Color.White
        ) {
            BPlayerAudioControlsSheet(
                seekbarStyle = seekbarStyle,
                onSelectSeekbarStyle = { seekbarStyle = it },
                playbackSpeed = state.playbackSpeed,
                onSetPlaybackSpeed = onSetPlaybackSpeed,
                showEqualizer = featureFlags.enableAudioEqualizer,
                accentColor = luminousPrimary,
                sleepEndsAtMs = sleepEndsAtMs,
                sleepFading = sleepFading,
                onStartSleep = onStartSleep,
                onCancelSleep = onCancelSleep
            )
        }
    }
}

@Composable
private fun NowPlayingTabContent(
    track: MusicItem,
    state: MusicPlaybackState,
    artworkBitmap: android.graphics.Bitmap?,
    artworkColors: ArtworkColors,
    luminousPrimary: Color,
    seekbarStyle: SeekbarStyle,
    isLiked: Boolean,
    onToggleLike: () -> Unit,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onCycleSeekbar: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenAudioControls: () -> Unit,
    showLyricsButton: Boolean
) {
    var artworkDragX by remember { mutableFloatStateOf(0f) }
    var isDraggingArt by remember { mutableStateOf(false) }
    val shownArtX by animateFloatAsState(
        targetValue = artworkDragX,
        animationSpec = if (isDraggingArt) snap() else spring(dampingRatio = 0.85f, stiffness = 420f),
        label = "artX"
    )
    var seekPulseText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(seekPulseText) {
        if (seekPulseText != null) {
            delay(850)
            seekPulseText = null
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.weight(0.35f))

        // Hero Artwork Stage with swipe-to-skip & double-tap-to-seek
        Box(
            modifier = Modifier
                .widthIn(max = 310.dp)
                .fillMaxWidth(0.84f)
                .aspectRatio(1f)
                .offset { IntOffset(shownArtX.roundToInt(), 0) }
                .shadow(24.dp, RoundedCornerShape(26.dp), ambientColor = Color.Black.copy(alpha = 0.5f))
                .clip(RoundedCornerShape(26.dp))
                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(26.dp))
                .pointerInput(track.id) {
                    detectHorizontalDragGestures(
                        onDragStart = { isDraggingArt = true },
                        onHorizontalDrag = { _, delta -> artworkDragX = (artworkDragX + delta).coerceIn(-160f, 160f) },
                        onDragEnd = {
                            isDraggingArt = false
                            if (artworkDragX < -90f) onNext()
                            else if (artworkDragX > 90f) onPrevious()
                            artworkDragX = 0f
                        },
                        onDragCancel = { isDraggingArt = false; artworkDragX = 0f }
                    )
                }
                .pointerInput(state.positionMs) {
                    detectTapGestures(
                        onDoubleTap = { offset ->
                            if (offset.x < size.width / 2f) {
                                onSeekTo((state.positionMs - 10_000L).coerceAtLeast(0L))
                                seekPulseText = "-10s"
                            } else {
                                onSeekTo((state.positionMs + 10_000L).coerceAtMost(state.durationMs))
                                seekPulseText = "+10s"
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            if (artworkBitmap != null) {
                Image(
                    bitmap = artworkBitmap.asImageBitmap(),
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(artworkColors.primary, artworkColors.secondary))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.MusicNote, contentDescription = null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(84.dp))
                }
            }

            // Format / quality badge in top-right of artwork
            val ext = track.uri.substringAfterLast('.', "").uppercase().takeIf { it.length in 2..4 } ?: "AUDIO"
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.52f))
                    .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(ext, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = seekPulseText != null,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(200))
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Text(seekPulseText.orEmpty(), style = MaterialTheme.typography.titleMedium, color = Color.White)
                }
            }
        }

        Spacer(Modifier.weight(0.45f))

        // Track Title + Artist + Like Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee()
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString(" • "),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.74f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            GlassCircleButton(onClick = onToggleLike) {
                Icon(
                    imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "Like",
                    tint = if (isLiked) Color(0xFFFF5E7E) else Color.White
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Switchable Seekbar (Wavy / Waveform / Classic)
        val durationFloat = state.durationMs.coerceAtLeast(1L).toFloat()
        val posFloat = state.positionMs.toFloat().coerceIn(0f, durationFloat)
        when (seekbarStyle) {
            SeekbarStyle.WAVY -> WavySeekBar(
                value = posFloat,
                valueRange = 0f..durationFloat,
                onValueChange = { onSeekTo(it.toLong()) },
                isPlaying = state.isPlaying,
                colors = artworkColors,
                modifier = Modifier.fillMaxWidth()
            )
            SeekbarStyle.WAVEFORM -> WaveformSeekBar(
                value = posFloat,
                valueRange = 0f..durationFloat,
                onValueChange = { onSeekTo(it.toLong()) },
                isPlaying = state.isPlaying,
                colors = artworkColors,
                modifier = Modifier.fillMaxWidth()
            )
            SeekbarStyle.DEFAULT -> Slider(
                value = posFloat,
                onValueChange = { onSeekTo(it.toLong()) },
                valueRange = 0f..durationFloat,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = luminousPrimary,
                    inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(state.positionMs), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.72f))
            Text(formatTime(state.durationMs), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.72f))
        }

        Spacer(Modifier.height(14.dp))

        // Hero Transport Controls (72dp morphing play/pause)
        val playRadius by animateDpAsState(if (state.isPlaying) 24.dp else 36.dp, tween(220), label = "playRadius")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    Icons.Filled.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (state.shuffleEnabled) luminousPrimary else Color.White.copy(alpha = 0.55f)
                )
            }
            IconButton(onClick = onPrevious, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(34.dp))
            }
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .shadow(16.dp, RoundedCornerShape(playRadius))
                    .clip(RoundedCornerShape(playRadius))
                    .background(Color.White)
                    .clickable(onClick = onTogglePlay),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                    tint = Color(0xFF101318),
                    modifier = Modifier.size(36.dp)
                )
            }
            IconButton(onClick = onNext, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Filled.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(34.dp))
            }
            IconButton(onClick = onCycleRepeat) {
                val icon = if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat
                val tint = if (state.repeatMode == Player.REPEAT_MODE_OFF) Color.White.copy(alpha = 0.55f) else luminousPrimary
                Icon(icon, contentDescription = "Repeat", tint = tint)
            }
        }

        Spacer(Modifier.height(16.dp))

        // Bottom Frosted Action Dock
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color.White.copy(alpha = 0.12f))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showLyricsButton) {
                TextButton(onClick = onOpenLyrics) {
                    Icon(Icons.Outlined.Lyrics, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Lyrics", color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
            TextButton(onClick = onCycleSeekbar) {
                Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = luminousPrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(seekbarStyle.label, color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
            TextButton(onClick = onOpenAudioControls) {
                Icon(Icons.Outlined.Tune, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("EQ", color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
            TextButton(onClick = onOpenQueue) {
                Icon(Icons.AutoMirrored.Outlined.QueueMusic, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Queue", color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun LyricsTabContent(
    track: MusicItem,
    positionMs: Long,
    accentColor: Color,
    onSeekTo: (Long) -> Unit
) {
    val context = LocalContext.current
    var lines by remember(track.uri) { mutableStateOf<List<LyricLine>>(emptyList()) }
    var centered by rememberSaveable { mutableStateOf(true) }
    var fontScale by rememberSaveable { mutableFloatStateOf(1f) }
    val listState = rememberLazyListState()

    LaunchedEffect(track.uri) {
        lines = LyricsRepository.loadForTrack(track)
    }

    val activeIndex = remember(lines, positionMs) {
        LyricsParser.activeLineIndex(lines, positionMs)
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && activeIndex < lines.size) {
            listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f), maxLines = 1)
            }
            Row {
                IconButton(onClick = { fontScale = if (fontScale >= 1.25f) 0.9f else fontScale + 0.15f }) {
                    Icon(Icons.Outlined.FormatSize, contentDescription = "Font size", tint = Color.White)
                }
                IconButton(onClick = { centered = !centered }) {
                    Icon(
                        if (centered) Icons.Outlined.FormatAlignCenter else Icons.Outlined.FormatAlignLeft,
                        contentDescription = "Alignment",
                        tint = Color.White
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (lines.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.Lyrics, contentDescription = null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(44.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("No synced lyrics found", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Place a matching .lrc file alongside this audio track.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                itemsIndexed(lines) { index, line ->
                    val isActive = index == activeIndex
                    val alpha by animateFloatAsState(if (isActive) 1f else 0.48f, tween(220), label = "lyricAlpha")
                    Text(
                        text = line.text,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = (20f * fontScale).sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isActive) accentColor.copy(alpha = alpha) else Color.White.copy(alpha = alpha),
                        textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSeekTo(line.timeMs) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueTabContent(
    queue: List<MusicItem>,
    currentIndex: Int,
    accentColor: Color,
    onPlayAt: (Int) -> Unit,
    onRemoveAt: (Int) -> Unit,
    onClear: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val totalMs = queue.sumOf { it.durationMs.coerceAtLeast(0L) }
            Text(
                text = "Up Next • ${queue.size} tracks (${formatTime(totalMs)})",
                style = MaterialTheme.typography.titleSmall,
                color = Color.White.copy(alpha = 0.86f)
            )
            if (queue.isNotEmpty()) {
                TextButton(onClick = onClear) {
                    Icon(Icons.Outlined.DeleteSweep, contentDescription = null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clear", color = Color.White.copy(alpha = 0.8f))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            itemsIndexed(queue, key = { idx, item -> "${item.id}_$idx" }) { index, item ->
                val active = index == currentIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (active) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.10f))
                        .border(
                            width = 1.dp,
                            color = if (active) accentColor.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable { onPlayAt(index) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (active) "▶" else "${index + 1}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) accentColor else Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.width(26.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${item.artist} • ${formatTime(item.durationMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.68f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { onRemoveAt(index) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Remove", tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun BPlayerAudioControlsSheet(
    seekbarStyle: SeekbarStyle,
    onSelectSeekbarStyle: (SeekbarStyle) -> Unit,
    playbackSpeed: Float,
    onSetPlaybackSpeed: (Float) -> Unit,
    showEqualizer: Boolean,
    accentColor: Color,
    sleepEndsAtMs: Long,
    sleepFading: Boolean,
    onStartSleep: (Int) -> Unit,
    onCancelSleep: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Audio & Player Controls", style = MaterialTheme.typography.titleLarge, color = Color.White)

        // Seekbar Style Picker
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Seekbar Style", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.72f))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SeekbarStyle.entries.forEach { style ->
                    val selected = seekbarStyle == style
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectSeekbarStyle(style) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) accentColor.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, if (selected) accentColor else Color.White.copy(alpha = 0.14f))
                    ) {
                        Text(
                            text = style.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    }
                }
            }
        }

        // Playback Speed
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Playback Speed", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.72f))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0.75f, 1.0f, 1.25f, 1.5f).forEach { speed ->
                    val selected = kotlin.math.abs(playbackSpeed - speed) < 0.05f
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSetPlaybackSpeed(speed) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) accentColor.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, if (selected) accentColor else Color.White.copy(alpha = 0.14f))
                    ) {
                        Text(
                            text = "${speed}x",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    }
                }
            }
        }

        // Sleep timer with fade-out
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Sleep timer", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.72f))
                if (sleepEndsAtMs > 0L) {
                    TextButton(onClick = onCancelSleep) { Text("Stop", color = Color.White) }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 45, 60).forEach { minutes ->
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onStartSleep(minutes) },
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                    ) {
                        Text(
                            text = "${minutes}m",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    }
                }
            }
            if (sleepEndsAtMs > 0L) {
                var now by remember { androidx.compose.runtime.mutableLongStateOf(System.currentTimeMillis()) }
                LaunchedEffect(sleepEndsAtMs) {
                    while (true) {
                        now = System.currentTimeMillis()
                        delay(1_000)
                    }
                }
                val remainingSec = ((sleepEndsAtMs - now) / 1000L).coerceAtLeast(0L)
                Text(
                    if (sleepFading) "Fading out, then pause" else "Pauses in %d:%02d".format(remainingSec / 60, remainingSec % 60),
                    style = MaterialTheme.typography.bodySmall,
                    color = accentColor
                )
            }
        }

        // Equalizer, bass boost, virtualizer and reverb
        if (showEqualizer) {
            val eqState by AudioEffectsManager.state.collectAsStateWithLifecycle()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (eqState.bands.isEmpty()) "Equalizer" else "${eqState.bands.size}-Band Equalizer",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Switch(
                        checked = eqState.enabled,
                        onCheckedChange = { AudioEffectsManager.setEnabled(it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = accentColor)
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AudioEffectsManager.presetNames.forEach { name ->
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { AudioEffectsManager.applyNamedPreset(name) },
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                        ) {
                            Text(
                                text = name,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }

                if (eqState.bands.isNotEmpty()) {
                    eqState.bands.forEach { band ->
                        val freqLabel = if (band.centerFreqHz >= 1000) "${band.centerFreqHz / 1000}k" else "${band.centerFreqHz}"
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = freqLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.width(38.dp)
                            )
                            Slider(
                                value = band.levelMb.toFloat(),
                                onValueChange = { AudioEffectsManager.setBandLevel(band.index, it.toInt().toShort()) },
                                valueRange = eqState.minLevelMb.toFloat()..eqState.maxLevelMb.toFloat(),
                                enabled = eqState.enabled,
                                colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                EffectSlider(
                    label = "Bass boost",
                    strength = eqState.bassBoostStrength,
                    enabled = eqState.bassBoostAvailable,
                    accentColor = accentColor,
                    onChange = { AudioEffectsManager.setBassBoost(it) }
                )
                EffectSlider(
                    label = "Virtualizer",
                    strength = eqState.virtualizerStrength,
                    enabled = eqState.virtualizerAvailable,
                    accentColor = accentColor,
                    onChange = { AudioEffectsManager.setVirtualizer(it) }
                )

                Text("Reverb", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.72f))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AudioEffectsManager.reverbOptions.forEach { (preset, label) ->
                        val selected = eqState.reverbPreset == preset
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { AudioEffectsManager.setReverbPreset(preset) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) accentColor.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, if (selected) accentColor else Color.White.copy(alpha = 0.14f))
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 9.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EffectSlider(
    label: String,
    strength: Int,
    enabled: Boolean,
    accentColor: Color,
    onChange: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.72f))
            Text(
                if (enabled) "${strength / 10}%" else "Not on this device",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.6f)
            )
        }
        Slider(
            value = strength.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            valueRange = 0f..1000f,
            enabled = enabled,
            colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
        )
    }
}

@Composable
private fun GlassCircleButton(
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%02d:%02d".format(min, sec)
}
