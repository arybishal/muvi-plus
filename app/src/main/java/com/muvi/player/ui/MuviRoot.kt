package com.muvi.player.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.lastwave.app.LastWaveMusicHost
import com.muvi.core.data.MediaRepository
import com.muvi.core.model.FeatureFlags
import com.muvi.designsystem.backdrop.MuviBackdropHost
import com.muvi.designsystem.theme.LocalReducedEffects
import com.muvi.designsystem.theme.MuviColors
import com.muvi.designsystem.theme.MuviRadius
import com.muvi.feature.downloader.engine.MediaEngine
import com.muvi.feature.downloader.ui.DownloadsScreen
import com.muvi.feature.library.LibraryScreen
import com.muvi.feature.settings.SettingsScreen
import com.muvi.feature.video.VideoPlayerScreen
import com.muvi.feature.video.VideoScreen

@Composable
fun MuviRoot(
    repository: MediaRepository,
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
    // The Music tab is the LastWave app itself: it draws its own dock and mini
    // player edge to edge, so MUVI shows no chrome there.
    val isMusicSection = currentRoute == MuviDestination.Music.route
    val showBottomBar = !currentRoute.startsWith("player/") && !isMusicSection

    fun navigateTab(dest: MuviDestination) {
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // LastWave owns back inside its own screens; at its root it cannot pop, so
    // this returns the user to MUVI instead of leaving the app.
    BackHandler(enabled = isMusicSection) { navigateTab(MuviDestination.Downloads) }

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
                        MuviDock(
                            currentRoute = currentRoute,
                            onSelect = { dest -> navigateTab(dest) }
                        )
                    }
                }
            ) { inner ->
                val navModifier = when {
                    isMusicSection -> Modifier
                    showBottomBar -> Modifier.padding(inner).statusBarsPadding()
                    else -> Modifier.padding(inner)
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
                        LastWaveMusicHost(
                            onExit = { navigateTab(MuviDestination.Downloads) }
                        )
                    }
                    composable(MuviDestination.Library.route) {
                        LibraryScreen(
                            repository = repository,
                            onPlayVideo = { id -> navController.navigate("player/${Uri.encode(id)}") },
                            onPlayAudioUri = { _, _ -> navigateTab(MuviDestination.Music) }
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

/**
 * LastWave's floating dock: one rounded surface over the content, the current
 * tab as a filled pill that carries its label, the rest as quiet icons.
 */
@Composable
private fun MuviDock(currentRoute: String, onSelect: (MuviDestination) -> Unit) {
    val reduced = LocalReducedEffects.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (reduced) 1f else 0.94f),
            shadowElevation = if (reduced) 0.dp else 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MuviDestination.entries.forEach { dest ->
                    val selected = currentRoute == dest.route
                    // The Downloads tab shows its icon only, with no text label.
                    val iconOnly = dest == MuviDestination.Downloads
                    val tint by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(if (reduced) 0 else 180),
                        label = "navTint"
                    )
                    Row(
                        modifier = Modifier
                            .weight(if (selected && !iconOnly) 1.7f else 1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primaryContainer
                                else Color.Transparent
                            )
                            .clickable { onSelect(dest) }
                            .semantics { role = Role.Tab; contentDescription = dest.label },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(22.dp)
                        )
                        if (selected && !iconOnly) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = dest.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = tint,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
