package com.muvi.player.ui

import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.muvi.core.data.MediaRepository
import com.muvi.core.model.FeatureFlags
import com.muvi.core.model.MusicItem
import com.muvi.designsystem.backdrop.MuviBackdropHost
import com.muvi.designsystem.components.MuviMediaThumbnail
import com.muvi.designsystem.theme.LocalReducedEffects
import com.muvi.designsystem.theme.MuviColors
import com.muvi.designsystem.theme.MuviRadius
import com.muvi.designsystem.theme.MuviSpacing
import com.muvi.feature.downloader.engine.MediaEngine
import com.muvi.feature.downloader.ui.DownloadsScreen
import com.muvi.feature.library.LibraryScreen
import com.muvi.feature.music.MusicScreen
import com.muvi.feature.music.playback.MusicPlaybackController
import com.muvi.feature.settings.SettingsScreen
import com.muvi.feature.video.VideoPlayerScreen
import com.muvi.feature.video.VideoScreen

@Composable
fun MuviRoot(
    repository: MediaRepository,
    music: MusicPlaybackController,
    downloads: MediaEngine,
    reducedEffects: Boolean,
    onSetReducedEffects: (Boolean) -> Unit,
    resumePlayback: Boolean,
    onSetResumePlayback: (Boolean) -> Unit,
    wifiOnlyDownloads: Boolean,
    onSetWifiOnlyDownloads: (Boolean) -> Unit,
    featureFlags: FeatureFlags,
    onSetFeatureFlags: (FeatureFlags) -> Unit,
    sharedUrl: String?,
    onConsumeSharedUrl: () -> Unit,
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: MuviDestination.Downloads.route
    val musicState by music.state.collectAsStateWithLifecycle()
    val showMiniPlayer = musicState.current != null && currentRoute != MuviDestination.Music.route && !currentRoute.startsWith("player/")
    val showBottomBar = !currentRoute.startsWith("player/")

    fun navigateTab(dest: MuviDestination) {
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(sharedUrl) {
        if (sharedUrl != null) navigateTab(MuviDestination.Downloads)
    }

    MuviBackdropHost(modifier = Modifier.fillMaxSize()) { _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MuviColors.Canvas)
        ) {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (showBottomBar) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (showMiniPlayer) {
                                val current = musicState.current
                                val progress = if (musicState.durationMs > 0) {
                                    (musicState.positionMs.toFloat() / musicState.durationMs.toFloat()).coerceIn(0f, 1f)
                                } else 0f
                                MiniPlayer(
                                    title = current?.title.orEmpty(),
                                    subtitle = current?.artist.orEmpty(),
                                    uri = current?.uri.orEmpty(),
                                    progress = progress,
                                    playing = musicState.isPlaying,
                                    onToggle = { music.togglePlayPause() },
                                    onNext = { music.next() },
                                    onOpenMusic = { navigateTab(MuviDestination.Music) },
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                            MuviBottomBar(
                                currentRoute = currentRoute,
                                onSelect = { dest -> navigateTab(dest) }
                            )
                        }
                    }
                }
            ) { inner ->
                val navModifier = if (showBottomBar) {
                    Modifier.padding(inner).statusBarsPadding()
                } else {
                    Modifier.padding(inner)
                }
                val animMs = if (reducedEffects) 0 else 150
                NavHost(
                    navController = navController,
                    startDestination = MuviDestination.Downloads.route,
                    modifier = navModifier,
                    enterTransition = { fadeIn(animationSpec = tween(animMs)) },
                    exitTransition = { fadeOut(animationSpec = tween(animMs)) },
                ) {
                    composable(MuviDestination.Downloads.route) {
                        DownloadsScreen(
                            engine = downloads,
                            sharedUrl = sharedUrl,
                            onConsumeSharedUrl = onConsumeSharedUrl
                        )
                    }
                    composable(MuviDestination.Video.route) {
                        VideoScreen(
                            repository = repository,
                            onPlay = { id -> navController.navigate("player/${Uri.encode(id)}") }
                        )
                    }
                    composable(MuviDestination.Music.route) {
                        MusicScreen(
                            repository = repository,
                            music = music,
                            featureFlags = featureFlags
                        )
                    }
                    composable(MuviDestination.Library.route) {
                        LibraryScreen(
                            repository = repository,
                            onPlayVideo = { id -> navController.navigate("player/${Uri.encode(id)}") },
                            onPlayAudioUri = { uri, title ->
                                music.play(listOf(MusicItem(id = uri, title = title, artist = "Library", album = "MUVI", uri = uri)), 0)
                                navigateTab(MuviDestination.Music)
                            }
                        )
                    }
                    composable(MuviDestination.Settings.route) {
                        SettingsScreen(
                            reducedEffects = reducedEffects,
                            onSetReducedEffects = onSetReducedEffects,
                            resumePlayback = resumePlayback,
                            onSetResumePlayback = onSetResumePlayback,
                            wifiOnlyDownloads = wifiOnlyDownloads,
                            onSetWifiOnlyDownloads = onSetWifiOnlyDownloads,
                            featureFlags = featureFlags,
                            onSetFeatureFlags = onSetFeatureFlags,
                            currentVersion = com.muvi.player.BuildConfig.VERSION_NAME,
                            updateRepo = "arybishal/muvi-plus"
                        )
                    }
                    composable("player/{videoId}", arguments = listOf(navArgument("videoId") { type = NavType.StringType })) { entry ->
                        val videoId = Uri.decode(entry.arguments?.getString("videoId").orEmpty())
                        VideoPlayerScreen(
                            repository = repository,
                            videoId = videoId,
                            resumePlayback = resumePlayback,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPlayer(
    title: String,
    subtitle: String,
    uri: String,
    progress: Float,
    playing: Boolean,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onOpenMusic: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduced = LocalReducedEffects.current
    val shape = RoundedCornerShape(MuviRadius.md)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (reduced) Modifier else Modifier.shadow(6.dp, shape))
            .clip(shape)
            .background(MuviColors.Surface)
            .border(1.dp, MuviColors.Border, shape)
            .clickable(onClick = onOpenMusic)
            .semantics { contentDescription = "Mini player: $title by $subtitle. Tap to open Music." }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MuviMediaThumbnail(
                uri = uri,
                isVideo = false,
                fallbackIcon = Icons.Filled.MusicNote,
                fallbackBrush = MuviColors.AudioGradient,
                modifier = Modifier.size(40.dp),
                cornerRadius = MuviRadius.xs
            )
            Spacer(Modifier.width(MuviSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MuviColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MuviColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onToggle,
                modifier = Modifier.size(40.dp).semantics { role = Role.Button; contentDescription = if (playing) "Pause" else "Play" }
            ) {
                Icon(
                    imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = MuviColors.Accent
                )
            }
            IconButton(
                onClick = onNext,
                modifier = Modifier.size(40.dp).semantics { role = Role.Button; contentDescription = "Next track" }
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = null,
                    tint = MuviColors.TextSecondary
                )
            }
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(2.5.dp),
            color = MuviColors.AccentPink,
            trackColor = MuviColors.SurfaceElevated,
        )
    }
}

@Composable
private fun MuviBottomBar(currentRoute: String, onSelect: (MuviDestination) -> Unit) {
    val reduced = LocalReducedEffects.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MuviColors.Surface)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(color = MuviColors.BorderSubtle, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MuviDestination.entries.forEach { dest ->
                val selected = currentRoute == dest.route
                val tint by animateColorAsState(
                    targetValue = if (selected) MuviColors.Accent else MuviColors.TextMuted,
                    animationSpec = tween(if (reduced) 0 else 150),
                    label = "navTint"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .clip(RoundedCornerShape(MuviRadius.sm))
                        .clickable { onSelect(dest) }
                        .semantics { role = Role.Tab; contentDescription = dest.label },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = dest.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = tint,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
