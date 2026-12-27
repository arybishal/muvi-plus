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
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.muvi.designsystem.backdrop.GlassConfig
import com.muvi.designsystem.backdrop.LocalGlassConfig
import com.muvi.designsystem.backdrop.glassSurface
import com.muvi.designsystem.backdrop.rememberMuviBackdrop
import com.muvi.designsystem.backdrop.tabIndexForFraction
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

    CompositionLocalProvider(
        LocalGlassConfig provides GlassConfig(enabled = !reduced)
    ) {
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
                exitTransition = { fadeOut(animationSpec = tween(0)) }, // R8 no ghost overlap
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
}

/** Exact LiquidGlassKit v3 tab pill (FileSpace v0.3.0 verbatim values). */
@Composable
private fun MuviDock(backdrop: MuviBackdrop, currentRoute: String, onSelect: (MuviDestination) -> Unit) {
    val reduced = LocalReducedEffects.current
    val haptics = LocalHapticFeedback.current
    val entries = MuviDestination.entries
    val selectedIndex = entries.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val targetFraction = dragFraction
        ?: ((selectedIndex + 0.5f) / entries.size)
    val indicatorFraction by androidx.compose.animation.core.animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (reduced) tween(0)
        else spring(dampingRatio = 0.8f, stiffness = 500f),
        label = "dockIndicator",
    )
    val previewIndex = tabIndexForFraction(targetFraction, entries.size)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 34.dp, vertical = 10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .glassSurface(backdrop, RoundedCornerShape(999.dp))
                .clip(RoundedCornerShape(999.dp))
                .pointerInput(entries.size) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            dragFraction = (offset.x / size.width).coerceIn(0f, 1f)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val f = (change.position.x / size.width).coerceIn(0f, 1f)
                            val before = tabIndexForFraction(
                                dragFraction ?: f, entries.size)
                            dragFraction = f
                            if (tabIndexForFraction(f, entries.size) != before) {
                                haptics.performHapticFeedback(
                                    HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDragEnd = {
                            dragFraction?.let {
                                onSelect(entries[tabIndexForFraction(it, entries.size)])
                            }
                            dragFraction = null
                        },
                        onDragCancel = { dragFraction = null },
                    )
                }
                .padding(horizontal = 6.dp, vertical = 5.dp)
        ) {
            // Sliding indicator: surface @0.92, height 46dp (exact kit).
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val itemWidth = maxWidth / entries.size
                Box(
                    Modifier
                        .offset(x = itemWidth * (indicatorFraction * entries.size - 0.5f)
                            .coerceIn(0f, (entries.size - 1).toFloat()))
                        .width(itemWidth)
                        .height(46.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            RoundedCornerShape(999.dp),
                        )
                )
                Row(Modifier.fillMaxWidth()) {
                    entries.forEachIndexed { index, dest ->
                        val selected = index == previewIndex
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onSelect(dest) }
                                .semantics {
                                    role = Role.Tab
                                    contentDescription = dest.label
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = if (selected) dest.selectedIcon
                                else dest.unselectedIcon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface
                                    .copy(alpha = if (selected) 1f else 0.88f),
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = dest.label,
                                fontSize = 11.sp,
                                fontWeight = if (selected)
                                    androidx.compose.ui.text.font.FontWeight.SemiBold
                                else androidx.compose.ui.text.font.FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurface
                                    .copy(alpha = if (selected) 1f else 0.88f),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
    }
}
