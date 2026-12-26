package com.muvi.player.ui

import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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
import com.muvi.core.datastore.MuviPreferences
import com.muvi.designsystem.theme.LocalReducedEffects
import com.muvi.designsystem.backdrop.MuviBackdrop
import com.muvi.designsystem.backdrop.muviGlassSurface
import com.muvi.designsystem.backdrop.muviRecordBackdrop
import com.muvi.designsystem.backdrop.rememberMuviBackdrop
import com.muvi.designsystem.theme.MuviColors
import com.muvi.feature.downloader.engine.MediaEngine
import java.io.File
import com.muvi.feature.downloader.ui.DownloadsScreen
import com.muvi.feature.downloader.ui.EngineSettingsSheet
import com.muvi.feature.library.LibraryScreen
import com.muvi.feature.settings.SettingsScreen
import com.muvi.feature.video.VideoPlayerScreen
import com.muvi.feature.video.VideoScreen
import kotlinx.coroutines.launch

@Composable
fun MuviRoot(
    repository: MediaRepository,
    downloads: MediaEngine,
    preferences: MuviPreferences,
    sharedUrl: String?,
    onConsumeSharedUrl: () -> Unit,
    openVideoUri: String? = null,
    onConsumeOpenVideoUri: () -> Unit = {},
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: MuviDestination.Downloads.route
    val showBottomBar = !currentRoute.startsWith("player/")
    val scope = rememberCoroutineScope()

    val reduced by preferences.reducedEffectsFlow.collectAsStateWithLifecycle(initialValue = false)
    val resumePlayback by preferences.resumePlaybackFlow.collectAsStateWithLifecycle(initialValue = true)
    val backgroundPlay by preferences.backgroundPlayFlow.collectAsStateWithLifecycle(initialValue = false)
    val doubleTapSeek by preferences.doubleTapSeekSecondsFlow.collectAsStateWithLifecycle(initialValue = 10)
    val subtitleSize by preferences.subtitleSizeFlow.collectAsStateWithLifecycle(initialValue = "medium")

    var showEngineSettings by remember { mutableStateOf(false) }
    // LiquidGlassKit topology: NavHost content is the ONLY recorded
    // layer; the dock is a sibling above it. Player route is never
    // recorded (no real refraction over playing video, tint only).
    val backdrop = rememberMuviBackdrop()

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
    LaunchedEffect(openVideoUri) {
        if (openVideoUri != null) {
            navController.navigate("player/${Uri.encode(openVideoUri)}")
            onConsumeOpenVideoUri()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MuviColors.Canvas)
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            // No Scaffold bottomBar: the glass dock overlays the content
            // so posters scroll underneath it (Liquid Glass control layer).
            bottomBar = {}
        ) { inner ->
            val animMs = if (reduced) 0 else 150
            NavHost(
                navController = navController,
                startDestination = MuviDestination.Downloads.route,
                modifier = if (showBottomBar) Modifier.padding(inner).statusBarsPadding()
                               .muviRecordBackdrop(backdrop)
                           else Modifier.padding(inner),
                enterTransition = { fadeIn(animationSpec = tween(animMs)) },
                exitTransition = { fadeOut(animationSpec = tween(animMs)) },
            ) {
                composable(MuviDestination.Downloads.route) {
                    DownloadsScreen(
                        engine = downloads,
                        sharedUrl = sharedUrl,
                        onConsumeSharedUrl = onConsumeSharedUrl,
                        onPlayDownload = { job ->
                            scope.launch {
                                // Prefer the Library entry (same URI handling, resume and
                                // staged playback recovery as Library); fall back to the
                                // downloaded file itself if registration never happened.
                                val libraryId = "dl:${job.id}-0"
                                val target = if (runCatching { repository.video(libraryId) }.getOrNull() != null) {
                                    libraryId
                                } else {
                                    job.file?.let { Uri.fromFile(File(it)).toString() }
                                }
                                if (target != null) {
                                    navController.navigate("player/${Uri.encode(target)}")
                                }
                            }
                        }
                    )
                }
                composable(MuviDestination.Videos.route) {
                    VideoScreen(
                        repository = repository,
                        onPlay = { id -> navController.navigate("player/${Uri.encode(id)}") }
                    )
                }
                composable(MuviDestination.Library.route) {
                    LibraryScreen(
                        repository = repository,
                        onPlayVideo = { id -> navController.navigate("player/${Uri.encode(id)}") }
                    )
                }
                composable(MuviDestination.Settings.route) {
                    SettingsScreen(
                        reducedEffects = reduced,
                        onSetReducedEffects = { enabled ->
                            scope.launch { preferences.setReducedEffects(enabled) }
                        },
                        resumePlayback = resumePlayback,
                        onSetResumePlayback = { enabled ->
                            scope.launch { preferences.setResumePlayback(enabled) }
                        },
                        currentVersion = com.muvi.player.BuildConfig.VERSION_NAME,
                        updateRepo = "arybishal/muvi-plus",
                        preferences = preferences,
                        onOpenDownloadSettings = { showEngineSettings = true },
                        onRescanLibrary = {
                            scope.launch { repository.scanVideos(force = true) }
                        },
                        onClearDownloadHistory = {
                            scope.launch { downloads.clearHistory() }
                        }
                    )
                }
                composable(
                    "player/{videoId}",
                    arguments = listOf(navArgument("videoId") { type = NavType.StringType })
                ) { entry ->
                    val videoId = Uri.decode(entry.arguments?.getString("videoId").orEmpty())
                    VideoPlayerScreen(
                        repository = repository,
                        videoId = videoId,
                        resumePlayback = resumePlayback,
                        backgroundPlay = backgroundPlay,
                        doubleTapSeekSeconds = doubleTapSeek,
                        subtitleSize = subtitleSize,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }

        if (showBottomBar) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                MuviDock(
                    backdrop = backdrop,
                    currentRoute = currentRoute,
                    onSelect = { dest -> navigateTab(dest) }
                )
            }
        }

        if (showEngineSettings) {
            EngineSettingsSheet(
                engine = downloads,
                onDismiss = { showEngineSettings = false }
            )
        }
    }
}

/** Floating pill dock from the approved prototype: selected tab is an orange pill with label. */
@Composable
private fun MuviDock(backdrop: MuviBackdrop, currentRoute: String, onSelect: (MuviDestination) -> Unit) {
    val reduced = LocalReducedEffects.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        // Liquid Glass capsule: translucent, specular border, soft shadow.
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = Color.Transparent,
            modifier = Modifier.fillMaxWidth().muviGlassSurface(
                shape = RoundedCornerShape(32.dp),
                backdrop = backdrop,
                tint = MaterialTheme.colorScheme.surfaceContainerHigh,
                // Readability over bright posters (v1.0.18 screenshot:
                // inactive icons washed out in light mode). Blur stays.
                surfaceAlpha = if (
                    MaterialTheme.colorScheme.background.luminance() < 0.5f
                ) 0.55f else 0.72f,
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MuviDestination.entries.forEach { dest ->
                    val selected = currentRoute == dest.route
                    val tint by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(if (reduced) 0 else 180),
                        label = "navTint"
                    )
                    val weight by animateFloatAsState(
                        targetValue = if (selected) 1.45f else 1f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                        label = "navWeight"
                    )
                    Row(
                        modifier = Modifier
                            .weight(weight)
                            .height(42.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.88f)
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
                        if (selected) {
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
