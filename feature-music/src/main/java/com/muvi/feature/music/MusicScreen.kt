package com.muvi.feature.music

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muvi.core.data.MediaRepository
import com.muvi.core.model.FeatureFlags
import com.muvi.core.model.MusicItem
import com.muvi.core.permissions.hasPermission
import com.muvi.designsystem.components.MuviEmptyState
import com.muvi.designsystem.components.MuviGlassCard
import com.muvi.designsystem.components.MuviGhostButton
import com.muvi.designsystem.components.MuviListRow
import com.muvi.designsystem.components.MuviPrimaryButton
import com.muvi.designsystem.components.MuviSectionHeader
import com.muvi.designsystem.components.MuviSectionTitle
import com.muvi.designsystem.theme.MuviColors
import com.muvi.designsystem.theme.MuviSpacing
import com.muvi.feature.music.lyrics.LyricsParser
import com.muvi.feature.music.lyrics.LyricsRepository
import com.muvi.feature.music.playback.AudioEffectsManager
import com.muvi.feature.music.playback.MusicPlaybackController
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    val eqState by AudioEffectsManager.state.collectAsStateWithLifecycle()
    var showEq by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    val lyrics = remember(state.current?.id, featureFlags.enableLyrics) {
        val current = state.current
        if (featureFlags.enableLyrics && current != null) LyricsRepository.loadForTrack(current) else emptyList()
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (granted) scope.launch { items = repository.scanMusic() }
    }

    LaunchedEffect(hasPermission) { items = if (hasPermission) repository.scanMusic() else repository.music() }
    LaunchedEffect(state.isPlaying) { while (state.isPlaying) { delay(1000); music.refreshProgress() } }

    LazyColumn(modifier = modifier.fillMaxSize().padding(horizontal = MuviSpacing.md), verticalArrangement = Arrangement.spacedBy(MuviSpacing.md)) {
        item { Spacer(Modifier.height(MuviSpacing.sm)) }
        item { MuviSectionTitle("Music", "Local songs with background playback.") }
        item { MuviSectionHeader("Now playing") }
        item {
            MuviGlassCard {
                val current = state.current
                if (current == null) {
                    MuviEmptyState(Icons.Outlined.LibraryMusic, "No music playing", "Tap a song below to start playback.")
                } else {
                    Text(current.title, style = MaterialTheme.typography.titleLarge, color = MuviColors.TextPrimary)
                    Text(current.artist, style = MaterialTheme.typography.bodyMedium, color = MuviColors.TextSecondary)
                    Slider(value = state.positionMs.toFloat(), onValueChange = { music.seekTo(it.toLong()) }, valueRange = 0f..(state.durationMs.coerceAtLeast(1L).toFloat()))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatDuration(state.positionMs), color = MuviColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                        Text(formatDuration(state.durationMs), color = MuviColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { music.previous() }) { Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous", tint = MuviColors.TextPrimary) }
                        IconButton(onClick = { music.togglePlayPause() }) { Icon(if (state.isPlaying) Icons.Outlined.PauseCircle else Icons.Outlined.PlayCircle, contentDescription = if (state.isPlaying) "Pause" else "Play", tint = MuviColors.Accent, modifier = Modifier.height(48.dp)) }
                        IconButton(onClick = { music.next() }) { Icon(Icons.Outlined.SkipNext, contentDescription = "Next", tint = MuviColors.TextPrimary) }
                    }
                    if (featureFlags.enableAudioEqualizer || featureFlags.enableLyrics) {
                        Spacer(Modifier.height(MuviSpacing.xs))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MuviSpacing.sm)) {
                            if (featureFlags.enableAudioEqualizer) {
                                MuviGhostButton(text = "EQ", onClick = { showEq = true }, modifier = Modifier.weight(1f))
                            }
                            if (featureFlags.enableLyrics) {
                                MuviGhostButton(text = "Lyrics", onClick = { showLyrics = true }, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
        item { MuviSectionHeader("Songs") }
        item {
            MuviGlassCard {
                MuviListRow(Icons.Outlined.LibraryMusic, "Library", if (hasPermission) "${items.size} track(s) found" else "Permission needed to scan music")
                if (!hasPermission) {
                    Spacer(Modifier.height(MuviSpacing.sm))
                    MuviPrimaryButton(onClick = { launcher.launch(repository.requiredAudioPermission()) }) { Text("Allow music access") }
                }
            }
        }
        if (items.isEmpty()) {
            item { MuviGlassCard { MuviEmptyState(Icons.Outlined.LibraryMusic, "No music found", if (hasPermission) "No audio tracks were found on this device." else "Grant audio access to scan local music.") } }
        } else {
            itemsIndexed(items, key = { _, item -> item.id }) { index, song ->
                MuviGlassCard(modifier = Modifier.clickable { music.play(items, index) }) {
                    val playingThis = state.current?.id == song.id
                    MuviListRow(Icons.Outlined.LibraryMusic, song.title, (if (playingThis) "Now playing • " else "") + "${song.artist} • ${formatDuration(song.durationMs)}")
                }
            }
        }
        item { Spacer(Modifier.height(120.dp)) }
    }

    if (showEq) {
        AlertDialog(
            onDismissRequest = { showEq = false },
            title = {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Equalizer")
                    Switch(checked = eqState.enabled, onCheckedChange = { AudioEffectsManager.setEnabled(it) }, enabled = eqState.available)
                }
            },
            text = {
                if (!eqState.available) {
                    Text("Start audio playback to attach the device Equalizer.", color = MuviColors.TextSecondary)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(MuviSpacing.xs)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(MuviSpacing.xs)) {
                            TextButton(onClick = { AudioEffectsManager.applyPreset(listOf(0, 0, 0, 0, 0)) }) { Text("Flat") }
                            TextButton(onClick = { AudioEffectsManager.applyPreset(listOf(400, 250, 0, 100, 200)) }) { Text("Bass") }
                            TextButton(onClick = { AudioEffectsManager.applyPreset(listOf(-200, 100, 350, 300, 100)) }) { Text("Vocal") }
                        }
                        eqState.bands.forEach { band ->
                            Text("${band.centerFreqHz} Hz (${band.levelMb / 100} dB)", style = MaterialTheme.typography.bodySmall)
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
            title = { Text(state.current?.title ?: "Lyrics") },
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

private fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val m = total / 60; val s = total % 60
    return "%d:%02d".format(m, s)
}
