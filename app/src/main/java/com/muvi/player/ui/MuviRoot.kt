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
import androidx.compose.foundation.border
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
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.graphicsLayer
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
import com.muvi.designsystem.backdrop.GlassPerf
import com.muvi.designsystem.backdrop.GlassTokens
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
import com.muvi.feature.settings.MuviUpdateHost
import com.muvi.feature.settings.UpdateController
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
    val currentRoute = backStack?.destination?.route ?: MuviDestination.Home.route
    val showBottomBar = !currentRoute.startsWith("player/")
    val scope = rememberCoroutineScope()

    val reduced by preferences.reducedEffectsFlow.collectAsStateWithLifecycle(initialValue = false)
    val resumePlayback by preferences.resumePlaybackFlow.collectAsStateWithLifecycle(initialValue = true)
    val backgroundPlay by preferences.backgroundPlayFlow.collectAsStateWithLifecycle(initialValue = false)
    val doubleTapSeek by preferences.doubleTapSeekSecondsFlow.collectAsStateWithLifecycle(initialValue = 10)
    val subtitleSize by preferences.subtitleSizeFlow.collectAsStateWithLifecycle(initialValue = "medium")

    var showEngineSettings by remember { mutableStateOf(false) }
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    // One shared controller: silent background check + popup on open,
    // same state in Settings (no second copy).
    val updateController = remember {
        UpdateController(appContext, preferences, com.muvi.player.BuildConfig.VERSION_NAME)
    }
    // LiquidGlassKit topology: NavHost content is the ONLY recorded
    // layer; the dock is a sibling above it. Player route is never
    // recorded (no real refraction over playing video, tint only).
    val backdrop = rememberMuviBackdrop()
    // TechKura frame watchdog: slow glass frames degrade to tint.
    // Starts after startup/thumbnail settle so first-load jank does
    // not permanently kill the glass effect (v1.0.30 user report).
    LaunchedEffect(reduced) {
        if (reduced) return@LaunchedEffect
        kotlinx.coroutines.delay(3000)
        var slow = 0; var last = 0L; var frames = 0
        while (!GlassPerf.degraded && frames < 600) {
            val now = androidx.compose.runtime.withFrameNanos { it }
            if (last != 0L && now - last > 50_000_000L) slow++
            last = now; frames++
            if (frames > 240 && slow > 80) GlassPerf.degraded = true
        }
    }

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
                startDestination = MuviDestination.Home.route,
                // TechKura topology: each screen records ONLY its scroll
                // content; masthead + dock are glass siblings above it.
                modifier = if (showBottomBar) Modifier.padding(inner).statusBarsPadding()
                           else Modifier.padding(inner),
                enterTransition = { fadeIn(animationSpec = tween(animMs)) },
                exitTransition = { fadeOut(animationSpec = tween(0)) }, // R8 no ghost overlap
            ) {
                composable(MuviDestination.Downloads.route) {
                    DownloadsScreen(
                        backdrop = backdrop,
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
                composable(MuviDestination.Home.route) {
                    VideoScreen(
                        backdrop = backdrop,
                        repository = repository,
                        onPlay = { id -> navController.navigate("player/${Uri.encode(id)}") }
                    )
                }
                composable(MuviDestination.Folders.route) {
                    LibraryScreen(
                        backdrop = backdrop,
                        repository = repository,
                        onPlayVideo = { id -> navController.navigate("player/${Uri.encode(id)}") }
                    )
                }
                composable(MuviDestination.Settings.route) {
                    SettingsScreen(
                        backdrop = backdrop,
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
                        updateController = updateController,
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

        // Background update check on open + popup card (scrollable notes,
        // Update / Later / Skip, in-app download % + install).
        if (showBottomBar) MuviUpdateHost(updateController)

        if (showEngineSettings) {
            EngineSettingsSheet(
                engine = downloads,
                onDismiss = { showEngineSettings = false }
            )
        }
    }
    }
}

/** TechKura BottomNav physics exact: fixed equal slots, pill is the
 *  finger 1:1 while dragging (no spring trailing, no weight/layout
 *  animation, so no jitter or label overlap), flick velocity commits,
 *  rubber-band past ends, spring settle only on tap/release. */
@Composable
private fun MuviDock(backdrop: MuviBackdrop, currentRoute: String, onSelect: (MuviDestination) -> Unit) {
    val reduced = LocalReducedEffects.current
    val haptics = LocalHapticFeedback.current
    val entries = MuviDestination.entries
    val selIndex = entries.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var dockWidthPx by remember { mutableStateOf(1f) }
    val animated by animateFloatAsState(
        targetValue = selIndex.toFloat(),
        animationSpec = if (reduced) tween(0) else spring(dampingRatio = 0.75f, stiffness = 420f),
        label = "dockIndicator",
    )
    val indicator = dragFraction ?: animated
    fun fractionAt(xPx: Float): Float {
        val itemW = dockWidthPx / entries.size
        val raw = xPx / itemW - 0.5f
        val max = (entries.size - 1).toFloat()
        return when {
            raw < 0f -> raw * 0.35f
            raw > max -> max + (raw - max) * 0.35f
            else -> raw
        }
    }
    Box(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)
                .glassSurface(backdrop, RoundedCornerShape(999.dp))
                .onSizeChanged { dockWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(entries.size) {
                    val tracker = VelocityTracker()
                    detectHorizontalDragGestures(
                        onDragStart = {
                            tracker.resetTracking()
                            tracker.addPosition(System.nanoTime() / 1_000_000, it)
                            dragFraction = fractionAt(it.x)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            val f = fractionAt(change.position.x)
                            val before = dragFraction?.let { kotlin.math.round(it).toInt() }
                            dragFraction = f
                            if (before != null && kotlin.math.round(f).toInt() != before) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDragEnd = {
                            val velocity = runCatching { tracker.calculateVelocity().x }.getOrDefault(0f)
                            val current = dragFraction ?: selIndex.toFloat()
                            val target = when {
                                velocity > 900f -> kotlin.math.floor(current).toInt() + 1
                                velocity < -900f -> kotlin.math.ceil(current).toInt() - 1
                                else -> kotlin.math.round(current).toInt()
                            }.coerceIn(0, entries.size - 1)
                            dragFraction = null
                            if (target != selIndex) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(entries[target])
                            }
                        },
                        onDragCancel = { dragFraction = null },
                    )
                }
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            val itemW = maxWidth / entries.size
            val density = androidx.compose.ui.platform.LocalDensity.current
            Box(
                Modifier.graphicsLayer {
                        translationX = with(density) { (itemW * indicator + 5.dp).toPx() }
                    }
                    .width(itemW - 10.dp).height(46.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = GlassTokens.SelectedAlpha), RoundedCornerShape(999.dp))
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                entries.forEachIndexed { index, dest ->
                    val selected = (dragFraction?.let { kotlin.math.round(it).toInt() } ?: selIndex) == index
                    Column(
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onSelect(dest) }
                            .semantics { role = Role.Tab; contentDescription = dest.label }
                            .padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = dest.label, fontSize = 11.sp, maxLines = 1, softWrap = false,
                            fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.SemiBold
                                else androidx.compose.ui.text.font.FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                        )
                    }
                }
            }
        }
    }
}
