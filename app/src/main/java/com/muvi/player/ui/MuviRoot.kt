package com.muvi.player.ui

import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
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
import com.muvi.designsystem.backdrop.LocalMuviBackdrop
import com.muvi.designsystem.backdrop.MuviBackdropHost
import com.muvi.designsystem.backdrop.muviGlassSurface
import com.muvi.designsystem.theme.MuviColors
import com.muvi.designsystem.theme.MuviRadius
import com.muvi.designsystem.theme.MuviSpacing
import com.muvi.feature.downloader.DownloadManager
import com.muvi.feature.home.HomeScreen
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
    downloads: DownloadManager,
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
    val currentRoute = backStack?.destination?.route ?: MuviDestination.Home.route
    val musicState by music.state.collectAsStateWithLifecycle()
    val showMiniPlayer = musicState.current != null && currentRoute != MuviDestination.Music.route && !currentRoute.startsWith("player/")
    val showBottomBar = !currentRoute.startsWith("player/")

    LaunchedEffect(sharedUrl) {
        if (sharedUrl != null) navController.navigate(MuviDestination.Home.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    MuviBackdropHost(modifier = Modifier.fillMaxSize()) { _ ->
        Box(
            modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF101826), Color(0xFF0A0D12), Color(0xFF080B10))))
        ) {
            Box(Modifier.padding(top = 80.dp, start = 24.dp).size(220.dp).clip(CircleShape).background(MuviColors.Accent.copy(alpha = 0.10f)))
            Box(Modifier.align(Alignment.TopEnd).padding(top = 180.dp, end = 20.dp).size(180.dp).clip(CircleShape).background(MuviColors.AccentAlt.copy(alpha = 0.10f)))

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (showBottomBar) {
                        Column(modifier = Modifier.navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp)) {
                            if (showMiniPlayer) {
                                MiniPlayer(
                                    title = musicState.current?.title ?: "",
                                    subtitle = musicState.current?.artist ?: "",
                                    playing = musicState.isPlaying,
                                    onToggle = { music.togglePlayPause() },
                                    onOpenMusic = {
                                        navController.navigate(MuviDestination.Music.route) {
                                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                )
                                Spacer(Modifier.height(10.dp))
                            }
                            MuviBottomBar(currentRoute = currentRoute, onSelect = { dest ->
                                navController.navigate(dest.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            })
                        }
                    }
                }
            ) { inner ->
                NavHost(navController = navController, startDestination = MuviDestination.Home.route, modifier = Modifier.padding(inner)) {
                    composable(MuviDestination.Home.route) {
                        HomeScreen(
                            sharedUrl = sharedUrl,
                            onConsumeSharedUrl = onConsumeSharedUrl,
                            downloads = downloads,
                            wifiOnlyDownloads = wifiOnlyDownloads,
                            featureFlags = featureFlags
                        )
                    }
                    composable(MuviDestination.Video.route) {
                        VideoScreen(repository = repository, onPlay = { id -> navController.navigate("player/${Uri.encode(id)}") })
                    }
                    composable(MuviDestination.Music.route) { MusicScreen(repository = repository, music = music, featureFlags = featureFlags) }
                    composable(MuviDestination.Library.route) {
                        LibraryScreen(
                            repository = repository,
                            onPlayVideo = { id -> navController.navigate("player/${Uri.encode(id)}") },
                            onPlayAudioUri = { uri, title ->
                                music.play(listOf(MusicItem(id = uri, title = title, artist = "Library", album = "MUVI", uri = uri)), 0)
                                navController.navigate(MuviDestination.Music.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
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
                            onSetFeatureFlags = onSetFeatureFlags
                        )
                    }
                    composable("player/{videoId}", arguments = listOf(navArgument("videoId") { type = NavType.StringType })) { entry ->
                        val videoId = Uri.decode(entry.arguments?.getString("videoId").orEmpty())
                        VideoPlayerScreen(repository = repository, videoId = videoId, resumePlayback = resumePlayback, onBack = { navController.popBackStack() })
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPlayer(title: String, subtitle: String, playing: Boolean, onToggle: () -> Unit, onOpenMusic: () -> Unit) {
    val backdrop = LocalMuviBackdrop.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .muviGlassSurface(RoundedCornerShape(MuviRadius.lg), backdrop = backdrop, tint = MuviColors.GlassStrong)
            .clickable(onClick = onOpenMusic)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics { contentDescription = "Mini player. Open music." },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(shape = RoundedCornerShape(14.dp), color = MuviColors.Accent.copy(alpha = 0.18f), modifier = Modifier.size(44.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.MusicNote, contentDescription = null, tint = MuviColors.Accent) }
        }
        Spacer(Modifier.size(MuviSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MuviColors.TextPrimary, maxLines = 1)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MuviColors.TextSecondary, maxLines = 1)
        }
        Surface(shape = CircleShape, color = MuviColors.GlassStrong, modifier = Modifier.size(44.dp).clickable(onClick = onToggle).semantics { role = Role.Button; contentDescription = if (playing) "Pause" else "Play" }) {
            Box(contentAlignment = Alignment.Center) { Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = null, tint = MuviColors.TextPrimary) }
        }
    }
}

@Composable
private fun MuviBottomBar(currentRoute: String, onSelect: (MuviDestination) -> Unit) {
    val backdrop = LocalMuviBackdrop.current
    Row(
        modifier = Modifier.fillMaxWidth().muviGlassSurface(RoundedCornerShape(34.dp), backdrop = backdrop, tint = MuviColors.GlassStrong, blurRadius = 28.dp, lensHeight = 14.dp).padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        MuviDestination.entries.forEach { dest ->
            val selected = currentRoute == dest.route
            Column(
                modifier = Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(24.dp)).background(if (selected) MuviColors.Accent.copy(alpha = 0.16f) else Color.Transparent).clickable { onSelect(dest) }.semantics { role = Role.Tab; contentDescription = dest.label }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(if (selected) dest.selectedIcon else dest.unselectedIcon, contentDescription = null, tint = if (selected) MuviColors.Accent else MuviColors.TextSecondary)
                Spacer(Modifier.height(4.dp))
                Text(dest.label, style = MaterialTheme.typography.labelMedium, color = if (selected) MuviColors.TextPrimary else MuviColors.TextSecondary)
            }
        }
    }
}
