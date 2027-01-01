@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.muvi.feature.video

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Rational
import android.view.Surface
import android.view.TextureView
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.muvi.designsystem.components.MuviGlassSwitch
import com.muvi.core.data.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import com.muvi.designsystem.theme.MuviColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

private val MuviOrange = Color(0xFFFF7A1A)
// Player sheets follow the app theme (light sheet in light theme, dark/AMOLED in dark):
// all sheet colors come from MuviColors/MaterialTheme, never hardcoded dark. Only the
// controls drawn over the video itself stay white-on-dark.

private enum class FrameRateMode(val label: String, val fps: Float) {
    DEFAULT("Default", 0f),
    FPS30("30 FPS", 30f),
    FPS60("60 FPS", 60f),
    FPS120("120 FPS", 120f)
}

private enum class PlayerSheet {
    NONE, OVERFLOW, SPEED, AUDIO, SUBTITLES, SUBTITLE_STYLE, AUDIO_DELAY,
    EQUALIZER, ASPECT, SLEEP, QUEUE, CHAPTERS, STATS, FRAME_RATE, CAST, PARTY
}

private val SpeedPresets = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f, 4f)
private val SleepPresets = listOf(0, 15, 30, 45, 60)

/**
 * Full-screen video player. [videoId] is normally a library id; it may also
 * be a content://, file:// or http(s):// URI opened from another app, in
 * which case there is no database row and resume is skipped.
 *
 * Playback itself lives in [PlayerController] (a ViewModel), so it survives
 * recomposition and rotation; this composable is only overlay + gestures.
 */
@Composable
fun VideoPlayerScreen(
    repository: MediaRepository,
    videoId: String,
    resumePlayback: Boolean = true,
    backgroundPlay: Boolean = false,
    doubleTapSeekSeconds: Int = 10,
    subtitleSize: String = "medium",
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current
    val scope = rememberCoroutineScope()
    val audioManager = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val controller: PlayerController = viewModel(
        key = videoId,
        factory = PlayerController.factory(
            context, repository, videoId, resumePlayback, backgroundPlay, subtitleSize
        )
    )

    var videoLayout by remember { mutableStateOf<VLCVideoLayout?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }
    var controlsTick by remember { mutableIntStateOf(0) }
    var sheet by remember { mutableStateOf(PlayerSheet.NONE) }
    var isLocked by remember { mutableStateOf(false) }
    var subtitlePlacement by remember { mutableStateOf(false) }
    var aspectOverlayVisible by remember { mutableStateOf(false) }
    var unlockPillVisible by remember { mutableStateOf(false) }
    var inPip by remember { mutableStateOf(false) }
    var frameRateMode by remember { mutableStateOf(FrameRateMode.DEFAULT) }
    var hudText by remember { mutableStateOf<String?>(null) }
    var hudSide by remember { mutableIntStateOf(0) }
    var seekPreviewMs by remember { mutableLongStateOf(-1L) }
    var seekStartMs by remember { mutableLongStateOf(-1L) }
    var gestureLabel by remember { mutableStateOf<String?>(null) }
    var gestureValue by remember { mutableFloatStateOf(0f) }
    var gestureIsBrightness by remember { mutableStateOf(true) }
    var barScrubbing by remember { mutableStateOf(false) }
    var dragGestureActive by remember { mutableStateOf(false) }
    var speedHold by remember { mutableStateOf(false) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    val pendingTapToggle = remember { arrayOfNulls<Job>(1) }
    val seekStepMs = doubleTapSeekSeconds.coerceIn(1, 120) * 1000L
    val seekAccumulator = remember(seekStepMs) { SeekAccumulator(seekStepMs) }

    fun bumpControls() {
        controlsTick++
    }

    fun showHud(text: String, side: Int = 0) {
        hudText = text
        hudSide = side
    }

    // Settings values can change while the player exists; follow them.
    // Media controls need notification permission on Android 13+;
    // ask in context (first playback), never at app launch.
    val notificationPermission = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            runCatching {
                notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    LaunchedEffect(backgroundPlay) { controller.syncBackgroundPlayFromSettings(backgroundPlay) }
    LaunchedEffect(subtitleSize) { controller.syncSubtitleSizeFromSettings(subtitleSize) }

    LaunchedEffect(controller.toastCounter) {
        controller.toastMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(controller.item?.id) {
        // Screen lock never carries into a new video.
        isLocked = false
        unlockPillVisible = false
        panX = 0f
        panY = 0f
        seekAccumulator.reset()
        if (controller.item != null) controlsVisible = true
    }

    // Auto-hide the overlay after 4s while playing; it stays while paused,
    // scrubbing, or with a sheet open.
    LaunchedEffect(
        controlsVisible, controller.isPlaying, sheet, isLocked,
        barScrubbing, seekPreviewMs, inPip, controlsTick, aspectOverlayVisible
    ) {
        if (controlsVisible && controller.isPlaying && sheet == PlayerSheet.NONE &&
            !isLocked && !barScrubbing && seekPreviewMs < 0L && !inPip &&
            !aspectOverlayVisible
        ) {
            delay(4000L)
            controlsVisible = false
        }
    }

    LaunchedEffect(hudText) {
        if (hudText != null) {
            delay(800L)
            hudText = null
        }
    }

    LaunchedEffect(unlockPillVisible, isLocked) {
        if (unlockPillVisible && isLocked) {
            delay(3000L)
            unlockPillVisible = false
        }
    }

    LaunchedEffect(sheet) {
        if (sheet == PlayerSheet.STATS) controller.refreshStats()
        if (sheet == PlayerSheet.CHAPTERS) controller.refreshChapters()
    }

    // Picture-in-picture state has no Compose callback; poll it cheaply.
    LaunchedEffect(activity) {
        while (true) {
            val pip = activity?.isInPictureInPictureMode == true
            if (pip != inPip) {
                inPip = pip
                if (pip) {
                    controlsVisible = false
                    aspectOverlayVisible = false
                    sheet = PlayerSheet.NONE
                } else {
                    controlsVisible = true
                }
            }
            delay(400L)
        }
    }

    fun buildPipParams(): PictureInPictureParams? {
        if (Build.VERSION.SDK_INT < 26) return null
        val width = controller.stats.width.takeIf { it > 0 } ?: 16
        val height = controller.stats.height.takeIf { it > 0 } ?: 9
        val ratio = (width.toFloat() / height.toFloat()).coerceIn(0.42f, 2.38f)
        val toggleAction = RemoteAction(
            Icon.createWithResource(
                context,
                if (controller.isPlaying) {
                    android.R.drawable.ic_media_pause
                } else {
                    android.R.drawable.ic_media_play
                }
            ),
            if (controller.isPlaying) "Pause" else "Play",
            if (controller.isPlaying) "Pause" else "Play",
            PendingIntent.getBroadcast(
                context, 11,
                Intent(PlayerController.ACTION_TOGGLE).setPackage(context.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        val actions = mutableListOf(toggleAction)
        if (controller.queue.size > 1) {
            actions += RemoteAction(
                Icon.createWithResource(context, android.R.drawable.ic_media_next),
                "Next", "Next video",
                PendingIntent.getBroadcast(
                    context, 12,
                    Intent(PlayerController.ACTION_NEXT).setPackage(context.packageName),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
        }
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational((ratio * 100).toInt().coerceAtLeast(1), 100))
            .setActions(actions)
        if (Build.VERSION.SDK_INT >= 31) {
            // Auto-enter PiP on Home ONLY while a video is actually playing
            // in this player. (Previously auto-enter stayed armed after
            // leaving the player, so Home from the folder list shrank the
            // whole app UI into a PiP window with no video.)
            builder.setAutoEnterEnabled(
                controller.isPlaying && controller.item != null && !controller.backgroundPlay
            )
        }
        return builder.build()
    }

    // Keep PiP actions / auto-enter in sync with playback state.
    LaunchedEffect(controller.isPlaying, controller.backgroundPlay, controller.queue.size, controller.item?.id) {
        if (Build.VERSION.SDK_INT >= 26) {
            buildPipParams()?.let { params ->
                runCatching { activity?.setPictureInPictureParams(params) }
            }
        }
    }

    // Leaving the player must disarm auto-enter PiP completely, so Home
    // from Downloads/Videos/Folders/Library never enters PiP.
    DisposableEffect(activity) {
        onDispose {
            if (Build.VERSION.SDK_INT >= 31) {
                runCatching {
                    activity?.setPictureInPictureParams(
                        PictureInPictureParams.Builder().setAutoEnterEnabled(false).build()
                    )
                }
            }
        }
    }

    fun enterPip() {
        // Manual PiP only while a video is actually playing.
        if (!controller.isPlaying || controller.item == null) return
        if (Build.VERSION.SDK_INT < 26) {
            Toast.makeText(context, "Picture-in-picture needs Android 8 or newer", Toast.LENGTH_SHORT).show()
            return
        }
        val params = buildPipParams() ?: return
        runCatching { activity?.enterPictureInPictureMode(params) }
            .onFailure {
                Toast.makeText(context, "Picture-in-picture is not available", Toast.LENGTH_SHORT).show()
            }
    }

    fun toggleOrientation() {
        val act = activity ?: return
        act.requestedOrientation =
            if (configuration.orientation ==
                android.content.res.Configuration.ORIENTATION_LANDSCAPE
            ) {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
    }

    fun applyFrameRate(mode: FrameRateMode) {
        frameRateMode = mode
        if (Build.VERSION.SDK_INT < 30) return
        val textureView = findTextureView(videoLayout) ?: return
        val surfaceTexture = textureView.surfaceTexture ?: return
        runCatching {
            val surface = Surface(surfaceTexture)
            surface.setFrameRate(mode.fps, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE)
            surface.release()
        }
    }

    LaunchedEffect(controller.surfacesAlive, frameRateMode) {
        if (controller.surfacesAlive && frameRateMode != FrameRateMode.DEFAULT) {
            applyFrameRate(frameRateMode)
        }
    }

    fun captureFrame() {
        val video = controller.item ?: return
        val positionUs = controller.positionMs * 1000L
        // TextureView gives the actual rendered frame (subtitles included);
        // fall back to extracting from the file when it is not available.
        val textureBitmap = runCatching { findTextureView(videoLayout)?.bitmap }.getOrNull()
        scope.launch {
            val bitmap = textureBitmap?.takeIf { it.width > 0 && it.height > 0 }
                ?: withContext(Dispatchers.IO) { extractFrame(context, video.uri, positionUs) }
            if (bitmap == null) {
                Toast.makeText(context, "Could not capture the frame", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val path = withContext(Dispatchers.IO) { saveFrame(context, bitmap) }
            Toast.makeText(
                context,
                if (path != null) "Frame saved to $path" else "Could not save the frame",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val subtitleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = queryDisplayName(context, uri) ?: uri.lastPathSegment ?: "subtitle"
        val added = controller.addExternalSubtitle(uri, name)
        sheet = PlayerSheet.NONE
        Toast.makeText(
            context,
            if (added) "Subtitle loaded" else "Could not load the subtitle",
            Toast.LENGTH_SHORT
        ).show()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Background play works either way; the notification is a bonus. */ }

    fun setBackgroundPlay(enabled: Boolean) {
        controller.setBackgroundPlay(enabled)
        if (enabled && Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(
                android.Manifest.permission.POST_NOTIFICATIONS
            )
        }
    }

    // Keep the screen on and go truly fullscreen while the player is open.
    DisposableEffect(activity) {
        val window = activity?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val controllerInsets = window?.let {
            WindowCompat.getInsetsController(it, it.decorView)
        }
        controllerInsets?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controllerInsets?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            controllerInsets?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            // Hand brightness back to the system.
            window?.let { win ->
                val params = win.attributes
                params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                win.attributes = params
            }
        }
    }

    DisposableEffect(lifecycleOwner, activity) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP ->
                    controller.onAppStop(activity?.isInPictureInPictureMode == true)
                Lifecycle.Event.ON_START -> controller.onAppStart()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler {
        when {
            aspectOverlayVisible -> aspectOverlayVisible = false
            subtitlePlacement -> {
                subtitlePlacement = false
                controller.commitSubtitlePosition()
            }
            sheet != PlayerSheet.NONE -> sheet = PlayerSheet.NONE
            isLocked -> unlockPillVisible = true
            else -> {
                controller.saveProgress()
                onBack()
            }
        }
    }

    val secondaryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = queryDisplayName(context, uri) ?: "subtitle"
        val added = controller.addSecondarySubtitle(uri, name)
        Toast.makeText(context, if (added) "Secondary subtitle loaded" else "Could not parse that subtitle (SRT/VTT only)", Toast.LENGTH_SHORT).show()
    }
    val party = remember { WatchParty() }
    var partyStatus by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { onDispose { party.stop() } }
    val audioTracks = remember(controller.trackTick) { controller.audioTracks() }
    val subtitleTracks = remember(controller.trackTick, controller.subtitleDisabled) {
        controller.subtitleTracks()
    }
    val subtitlesOn = !controller.subtitleDisabled &&
        subtitleTracks.any { it.selected }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clipToBounds()
    ) {
        // Fill screen / Zoom cover: scale the best-fit surface up until
        // it covers the whole screen (overflow cropped by clipToBounds
        // on the parent). Pinch zoom multiplies on top of the cover
        // factor. Recomputes on rotation/resize and when the video
        // size becomes known (controller.stats).
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val (videoW, videoH) = displayVideoSize(
                controller.stats.width, controller.stats.height,
                controller.stats.sarNum, controller.stats.sarDen,
                controller.stats.orientation
            )
            val coverFactor = coverScaleFactor(
                videoW, videoH, constraints.maxWidth, constraints.maxHeight
            )
            val baseScale = when (controller.aspect) {
                AspectMode.COVER -> coverFactor
                AspectMode.CROP -> coverFactor * 1.3f
                else -> 1f
            }
            val pinchScale = if (controller.zoom > 1.02f) controller.zoom else 1f
        AndroidView(
            factory = { ctx ->
                VLCVideoLayout(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    videoLayout = this
                    controller.attachLayout(this)
                }
            },
            update = { view ->
                // No-op unless the view changed. Re-applying video scale or
                // aspect here, on every position-poll recomposition, was the
                // black-after-pause bug; the controller applies them only
                // when they actually change.
                controller.onLayoutUpdated(view)
            },
            onRelease = { view ->
                controller.detachLayout(view)
                if (videoLayout === view) videoLayout = null
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = baseScale * pinchScale
                    scaleY = baseScale * pinchScale
                    translationX = if (controller.zoom > 1.02f) panX else 0f
                    translationY = if (controller.zoom > 1.02f) panY else 0f
                }
        )
        }

        // ---- gesture layer ------------------------------------------------
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isLocked, sheet, inPip) {
                    if (isLocked || sheet != PlayerSheet.NONE || inPip) return@pointerInput
                    // Pinch to zoom (1x..3x) and pan while zoomed.
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var pressed = true
                        var lastPointers = 1
                        var pinching = false
                        while (pressed) {
                            val event = awaitPointerEvent()
                            val pointers = event.changes.count { it.pressed }
                            if (pointers >= 2) {
                                pinching = true
                                if (pointers == lastPointers) {
                                    val zoomChange = event.calculateZoom()
                                    if (zoomChange != 1f && zoomChange > 0f) {
                                        controller.setZoom(controller.zoom * zoomChange)
                                        if (controller.zoom <= 1.02f) {
                                            panX = 0f
                                            panY = 0f
                                        }
                                        showHud(
                                            if (controller.zoom > 1.02f) {
                                                "Zoom ${(controller.zoom * 100).toInt()}%"
                                            } else {
                                                "Fit"
                                            }
                                        )
                                    }
                                    if (controller.zoom > 1.02f) {
                                        val pan = event.calculatePan()
                                        val maxPanX = size.width * (controller.zoom - 1f) / 2f
                                        val maxPanY = size.height * (controller.zoom - 1f) / 2f
                                        panX = (panX + pan.x).coerceIn(-maxPanX, maxPanX)
                                        panY = (panY + pan.y).coerceIn(-maxPanY, maxPanY)
                                    }
                                }
                            }
                            if (pinching) event.changes.forEach { it.consume() }
                            lastPointers = pointers
                            pressed = pointers > 0
                        }
                    }
                }
                .pointerInput(isLocked, sheet, inPip, controller.durationMs) {
                    if (isLocked || sheet != PlayerSheet.NONE || inPip) return@pointerInput
                    // One drag detector that picks its axis from the first
                    // movement: horizontal = seek with preview, vertical =
                    // brightness (left half) / volume (right half).
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val touchSlop = viewConfiguration.touchSlop
                        var mode = 0 // 0 undecided, 1 horizontal, 2 vertical, 3 cancelled
                        var totalX = 0f
                        var totalY = 0f
                        var lastPosition = down.position
                        var startValue = 0f
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: break
                            if (!change.pressed) break
                            if (event.changes.count { it.pressed } >= 2) {
                                mode = 3
                                break
                            }
                            val delta = change.position - lastPosition
                            lastPosition = change.position
                            totalX += delta.x
                            totalY += delta.y
                            if (mode == 0 &&
                                (abs(totalX) > touchSlop || abs(totalY) > touchSlop)
                            ) {
                                dragGestureActive = true
                                pendingTapToggle[0]?.cancel()
                                if (abs(totalX) >= abs(totalY)) {
                                    if (controller.durationMs > 0L && controller.seekable) {
                                        mode = 1
                                        seekStartMs = controller.positionMs
                                        seekPreviewMs = seekStartMs
                                    } else {
                                        mode = 3
                                    }
                                } else {
                                    mode = 2
                                    gestureIsBrightness = down.position.x < size.width / 2f
                                    if (gestureIsBrightness) {
                                        val current = activity?.window?.attributes
                                            ?.screenBrightness ?: 0.5f
                                        startValue = if (current < 0f) {
                                            0.5f
                                        } else {
                                            current.coerceIn(0.05f, 1f)
                                        }
                                        gestureLabel = "Brightness"
                                    } else {
                                        val max = audioManager.getStreamMaxVolume(
                                            AudioManager.STREAM_MUSIC
                                        ).coerceAtLeast(1)
                                        val current = audioManager.getStreamVolume(
                                            AudioManager.STREAM_MUSIC
                                        )
                                        startValue = (current.toFloat() / max.toFloat())
                                            .coerceIn(0f, 1f)
                                        gestureLabel = "Volume"
                                    }
                                    gestureValue = startValue
                                }
                            }
                            when (mode) {
                                1 -> {
                                    change.consume()
                                    // Controlled mapping: full-width swipe is
                                    // ~90s max, not the whole movie.
                                    val deltaMs = swipeSeekDeltaMs(
                                        totalX, size.width, controller.durationMs
                                    )
                                    seekPreviewMs = clampSeekTarget(
                                        seekStartMs + deltaMs, controller.durationMs
                                    )
                                }
                                2 -> {
                                    change.consume()
                                    gestureValue = (startValue -
                                        totalY / (size.height * 0.65f)).coerceIn(0.02f, 1f)
                                    if (gestureIsBrightness) {
                                        activity?.window?.let { win ->
                                            val params = win.attributes
                                            params.screenBrightness = gestureValue
                                            win.attributes = params
                                        }
                                    } else {
                                        val max = audioManager.getStreamMaxVolume(
                                            AudioManager.STREAM_MUSIC
                                        ).coerceAtLeast(1)
                                        val target = (gestureValue * max).toInt()
                                            .coerceIn(0, max)
                                        audioManager.setStreamVolume(
                                            AudioManager.STREAM_MUSIC, target, 0
                                        )
                                    }
                                }
                            }
                        }
                        if (mode == 1 && seekPreviewMs >= 0L) {
                            controller.seekTo(seekPreviewMs)
                        }
                        seekPreviewMs = -1L
                        seekStartMs = -1L
                        gestureLabel = null
                        dragGestureActive = false
                    }
                }
                .pointerInput(isLocked, sheet, inPip, seekStepMs, aspectOverlayVisible) {
                    if (sheet != PlayerSheet.NONE || inPip) return@pointerInput
                    detectTapGestures(
                        onPress = {
                            // Hold for 2x speed, restore on release.
                            val holdJob = scope.launch {
                                delay(420L)
                                if (!isLocked && sheet == PlayerSheet.NONE &&
                                    !dragGestureActive
                                ) {
                                    speedHold = true
                                    controller.setHoldRate(true)
                                    showHud("2×")
                                }
                            }
                            val released = tryAwaitRelease()
                            holdJob.cancel()
                            when {
                                speedHold -> {
                                    speedHold = false
                                    controller.setHoldRate(false)
                                    hudText = null
                                }
                                released && !dragGestureActive && isLocked ->
                                    unlockPillVisible = !unlockPillVisible
                                released && !dragGestureActive &&
                                    sheet == PlayerSheet.NONE -> {
                                    // Wait out the double-tap window so a
                                    // double tap only seeks.
                                    pendingTapToggle[0]?.cancel()
                                    pendingTapToggle[0] = scope.launch {
                                        delay(
                                            viewConfiguration.doubleTapTimeoutMillis + 40L
                                        )
                                        if (aspectOverlayVisible) {
                                            aspectOverlayVisible = false
                                        } else {
                                            controlsVisible = !controlsVisible
                                        }
                                    }
                                }
                            }
                        },
                        onDoubleTap = { offset ->
                            pendingTapToggle[0]?.cancel()
                            // Works even while the controls are visible.
                            if (!isLocked && sheet == PlayerSheet.NONE && !inPip) {
                                val forward = offset.x >= size.width / 2f
                                val total = seekAccumulator.onDoubleTap(
                                    forward, System.currentTimeMillis()
                                )
                                controller.seekBy(if (forward) seekStepMs else -seekStepMs)
                                val seconds = total / 1000L
                                showHud(
                                    text = if (seconds > 0) "+${seconds}s" else "${seconds}s",
                                    side = if (forward) 1 else -1
                                )
                            }
                        }
                    )
                }
        )

        // ---- loading / buffering / error -----------------------------------
        if (controller.isLoading) {
            CircularProgressIndicator(
                color = MuviOrange,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        if (controller.loadFailed) {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    "This video could not be found",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center
                )
                Surface(
                    shape = CircleShape,
                    color = MuviOrange,
                    modifier = Modifier.clip(CircleShape).clickable { onBack() }
                ) {
                    Text(
                        "Go back",
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                    )
                }
            }
        }
        if (controller.isPlaying && controller.bufferingPercent in 1f..99f &&
            controller.durationMs > 0L && sheet == PlayerSheet.NONE
        ) {
            CircularProgressIndicator(
                color = MuviOrange,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // ---- overlay ---------------------------------------------------------
        AnimatedVisibility(
            visible = controlsVisible && !isLocked && !inPip &&
                sheet == PlayerSheet.NONE && !controller.loadFailed,
            enter = fadeIn(animationSpec = tween(200)),
            exit = fadeOut(animationSpec = tween(150))
        ) {
            PlayerOverlay(
                controller = controller,
                subtitlesOn = subtitlesOn,
                onBack = {
                    controller.saveProgress()
                    onBack()
                },
                onSubtitles = { sheet = PlayerSheet.SUBTITLES },
                aspectOverlayVisible = aspectOverlayVisible,
                onAspect = {
                    // Tap cycles straight to the next mode + HUD label;
                    // no options popup. Long-press opens the chip picker.
                    val mode = controller.cycleAspect()
                    panX = 0f
                    panY = 0f
                    aspectOverlayVisible = false
                    showHud(mode.label)
                    bumpControls()
                },
                onAspectLongPress = {
                    aspectOverlayVisible = !aspectOverlayVisible
                    bumpControls()
                },
                onSelectAspect = { mode ->
                    controller.setAspect(mode)
                    panX = 0f
                    panY = 0f
                    aspectOverlayVisible = false
                    showHud(mode.label)
                    bumpControls()
                },
                onTogglePlay = {
                    controller.togglePlay()
                    bumpControls()
                },
                onPrevious = {
                    controller.playPrevious()
                    bumpControls()
                },
                onNext = {
                    controller.playNext()
                    bumpControls()
                },
                onRotate = {
                    toggleOrientation()
                    bumpControls()
                },
                onPip = { enterPip() },
                onLock = {
                    isLocked = true
                    controlsVisible = false
                    unlockPillVisible = true
                },
                onSpeed = {
                    val speed = nextSpeed(controller.speed)
                    controller.setSpeed(speed)
                    showHud("${trimmed(speed)}×")
                    bumpControls()
                },
                onSpeedLongPress = { sheet = PlayerSheet.SPEED },
                onAudio = { sheet = PlayerSheet.AUDIO },
                onSleep = { sheet = PlayerSheet.SLEEP },
                onCast = { sheet = PlayerSheet.CAST },
                onOverflow = { sheet = PlayerSheet.OVERFLOW },
                onSeek = { target ->
                    controller.seekTo(target)
                    bumpControls()
                },
                onScrubbingChange = { barScrubbing = it }
            )
        }

        // Lock mode: nothing but the unlock pill.
        AnimatedVisibility(
            visible = isLocked && unlockPillVisible && !inPip,
            enter = fadeIn(animationSpec = tween(200)),
            exit = fadeOut(animationSpec = tween(150)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Row(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 28.dp)
                    .clip(CircleShape)
                    .background(Color(0xCC16161D))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                    .clickable {
                        isLocked = false
                        unlockPillVisible = false
                        controlsVisible = true
                    }
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.Lock,
                    contentDescription = null,
                    tint = MuviOrange,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("Unlock", color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }

        // HUD capsule (double-tap seek, zoom, aspect, 2x hold).
        AnimatedVisibility(
            visible = hudText != null && !inPip,
            enter = fadeIn(animationSpec = tween(200)),
            exit = fadeOut(animationSpec = tween(150)),
            modifier = Modifier
                .align(Alignment.Center)
                .offset(x = (hudSide * 96).dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xB316161D))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (hudSide != 0) {
                    Icon(
                        if (hudSide > 0) Icons.Filled.FastForward else Icons.Filled.FastRewind,
                        contentDescription = null,
                        tint = MuviOrange,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    hudText.orEmpty(),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }

        // Horizontal-swipe seek preview.
        if (seekPreviewMs >= 0L && !inPip) {
            val deltaMs = if (seekStartMs >= 0L) seekPreviewMs - seekStartMs else 0L
            val fraction = if (controller.durationMs > 0L) {
                (seekPreviewMs.toFloat() / controller.durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xE616161D))
                        .padding(horizontal = 24.dp, vertical = 18.dp)
                ) {
                    Text(
                        formatPlayerTime(seekPreviewMs),
                        color = Color.White,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        )
                    )
                    Text(
                        "of ${formatPlayerTime(controller.durationMs)}",
                        color = Color.White.copy(alpha = 0.65f),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        (if (deltaMs >= 0L) "+" else "-") + formatPlayerTime(abs(deltaMs)),
                        color = MuviOrange,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Box(
                        modifier = Modifier
                            .width(180.dp)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.25f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .fillMaxHeight()
                                .background(MuviOrange)
                        )
                    }
                }
            }
        }

        // Brightness / volume side HUD.
        AnimatedVisibility(
            visible = gestureLabel != null && !inPip,
            enter = fadeIn(animationSpec = tween(200)),
            exit = fadeOut(animationSpec = tween(150)),
            modifier = Modifier
                .align(
                    if (gestureIsBrightness) Alignment.CenterStart else Alignment.CenterEnd
                )
                .padding(horizontal = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xCC16161D))
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    if (gestureIsBrightness) {
                        Icons.Outlined.Brightness6
                    } else {
                        Icons.AutoMirrored.Outlined.VolumeUp
                    },
                    contentDescription = gestureLabel,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .height(110.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f))
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .fillMaxHeight(gestureValue.coerceIn(0f, 1f))
                            .clip(CircleShape)
                            .background(MuviOrange)
                    )
                }
                Text(
                    "${(gestureValue * 100).toInt()}%",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        // ---- draggable subtitle overlay ------------------------------------
        // SRT/VTT cues parsed by the controller render here so they can be
        // dragged and restyled live. In placement mode a sample line is
        // shown so embedded-track users can also drag the position.
        if (!inPip && (controller.overlayCues.isNotEmpty() || subtitlePlacement) &&
            !controller.subtitleDisabled
        ) {
            val cueText = if (subtitlePlacement) {
                SubtitleCues.cueAt(
                    controller.overlayCues,
                    controller.positionMs + controller.spuDelayMs
                )?.text ?: "Drag me to move subtitles"
            } else {
                SubtitleCues.cueAt(
                    controller.overlayCues,
                    controller.positionMs + controller.spuDelayMs
                )?.text
            }
            if (cueText != null) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val maxW = constraints.maxWidth.toFloat()
                    val maxH = constraints.maxHeight.toFloat()
                    val fontSize = when (controller.subtitleSize.lowercase()) {
                        "small" -> 15.sp
                        "large" -> 24.sp
                        "xlarge" -> 30.sp
                        else -> 19.sp
                    }
                    Box(
                        modifier = Modifier
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints)
                                layout(placeable.width, placeable.height) {
                                    // Safe area: never below/above screen,
                                    // even fullscreen or after rotation.
                                    val safeX = 24
                                    val safeTop = 48
                                    val safeBottom = 72
                                    placeable.placeRelative(
                                        (controller.subtitlePosX * maxW -
                                            placeable.width / 2f).toInt()
                                            .coerceIn(safeX, (maxW - placeable.width - safeX).toInt().coerceAtLeast(safeX)),
                                        (controller.subtitlePosY * maxH -
                                            placeable.height / 2f).toInt()
                                            .coerceIn(safeTop, (maxH - placeable.height - safeBottom).toInt().coerceAtLeast(safeTop))
                                    )
                                }
                            }
                            .widthIn(max = 560.dp)
                            .pointerInput(maxW, maxH) {
                                detectDragGestures(
                                    onDragStart = { controller.beginSubtitlePlacement() },
                                    onDragEnd = { controller.commitSubtitlePosition() },
                                    onDragCancel = { controller.commitSubtitlePosition() }
                                ) { change, drag ->
                                    change.consume()
                                    controller.moveSubtitle(
                                        controller.subtitlePosX + drag.x / maxW,
                                        controller.subtitlePosY + drag.y / maxH
                                    )
                                }
                            }
                            .then(
                                if (subtitlePlacement) {
                                    Modifier.border(1.dp, MuviOrange, RoundedCornerShape(8.dp))
                                } else {
                                    Modifier
                                }
                            )
                            .background(
                                Color.Black.copy(
                                    alpha = controller.subtitleBgOpacity / 255f
                                ),
                                RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = cueText,
                            color = Color(0xFF000000 or controller.subtitleColor.toLong()),
                            fontSize = fontSize,
                            lineHeight = fontSize * 1.25f,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            style = TextStyle(
                                shadow = if (controller.subtitleOutline > 0) {
                                    Shadow(
                                        color = Color.Black,
                                        blurRadius = controller.subtitleOutline * 2f
                                    )
                                } else {
                                    null
                                }
                            )
                        )
                    }
                }
            }
            if (subtitlePlacement) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 12.dp)
                        .clip(CircleShape)
                        .background(Color(0xCC16161D))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Drag the subtitle anywhere",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        "Reset",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clickable {
                            controller.resetSubtitleCustomization()
                        }
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        "Done",
                        color = MuviOrange,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.clickable {
                            subtitlePlacement = false
                            controller.commitSubtitlePosition()
                        }
                    )
                }
            }
        }

        // Night mode dim + stats overlay + skip intro + auto-next card.
        if (controller.nightMode && !inPip) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = controller.nightIntensity)))
        }
        if (controller.statsOverlay && !inPip) {
            StatsOverlayBox(controller, Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = 12.dp, top = 56.dp))
        }
        val intro = if (!inPip && !isLocked) introChapter(controller.chapters, controller.positionMs) else null
        if (intro != null) {
            ExtrasPill(
                "Skip intro ⏭",
                Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 16.dp, bottom = 150.dp)
            ) { controller.seekTo(introEndMs(controller.chapters, intro)) }
        }
        val remainingMs = controller.durationMs - controller.positionMs
        if (!inPip && controller.hasNext && controller.durationMs > 0L &&
            remainingMs in 1..10_000L && controller.autoNextCancelledFor != controller.item?.id
        ) {
            Column(
                Modifier.align(Alignment.BottomEnd).navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 150.dp)
                    .clip(RoundedCornerShape(14.dp)).background(Color(0xE616161D)).padding(14.dp)
            ) {
                Text("Next in ${remainingMs / 1000 + 1}s", color = MuviOrange, fontWeight = FontWeight.Bold)
                Text(controller.nextTitle ?: "Next video", color = Color.White, maxLines = 1)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Play now", color = MuviOrange, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { controller.playNext() }.padding(6.dp))
                    Text("Cancel", color = Color.White,
                        modifier = Modifier.clickable {
                            controller.autoNextCancelledFor = controller.item?.id
                        }.padding(6.dp))
                }
            }
        }
        // Dual subtitle: secondary cue under the primary position.
        if (!inPip && controller.secondaryCues.isNotEmpty() && !controller.subtitleDisabled) {
            val sec = SubtitleCues.cueAt(controller.secondaryCues, controller.positionMs)?.text
            if (sec != null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    Text(
                        sec, color = Color(0xFFFFE082), fontSize = 15.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.navigationBarsPadding().padding(bottom = 64.dp, start = 24.dp, end = 24.dp)
                            .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
        }

        // Front subtitle-position pill (controls visible + subtitles on):
        // one tap, then drag the subtitle up/down. No menu digging.
        if (controlsVisible && subtitlesOn && !subtitlePlacement && !isLocked &&
            !inPip && sheet == PlayerSheet.NONE
        ) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 118.dp)
                    .clip(CircleShape)
                    .background(Color(0xCC16161D))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                    .clickable { controller.beginSubtitlePlacement(); subtitlePlacement = true }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "⇕ Subtitle",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        // ---- sheets ------------------------------------------------------------
        if (sheet != PlayerSheet.NONE && !inPip) {
            PlayerSheets(
                sheet = sheet,
                controller = controller,
                audioTracks = audioTracks,
                subtitleTracks = subtitleTracks,
                frameRateMode = frameRateMode,
                onSheet = { sheet = it },
                onClose = { sheet = PlayerSheet.NONE },
                onOpenSubtitleFile = { subtitleLauncher.launch(arrayOf("*/*")) },
                onBackgroundPlay = { setBackgroundPlay(it) },
                onLock = {
                    sheet = PlayerSheet.NONE
                    isLocked = true
                    controlsVisible = false
                    unlockPillVisible = true
                },
                onRotate = {
                    sheet = PlayerSheet.NONE
                    toggleOrientation()
                },
                onScreenshot = {
                    sheet = PlayerSheet.NONE
                    captureFrame()
                },
                onFrameRate = { mode ->
                    applyFrameRate(mode)
                    sheet = PlayerSheet.NONE
                },
                onHud = { showHud(it) },
                onMoveSubtitles = {
                    sheet = PlayerSheet.NONE
                    controller.beginSubtitlePlacement()
                    subtitlePlacement = true
                },
                onSecondarySubtitle = { secondaryLauncher.launch(arrayOf("*/*")) },
                party = party,
                partyStatus = partyStatus,
                onPartyStatus = { partyStatus = it }
            )
        }
    }
}

/**
 * The approved minimal overlay: plain centred title under a subtle top
 * scrim, and a bottom block with elapsed time, a thin orange seek bar,
 * remaining time, then subtitle / aspect / play-pause / PiP / overflow.
 * No centre buttons, no chip row, no title pill.
 */
@Composable
private fun PlayerOverlay(
    controller: PlayerController,
    subtitlesOn: Boolean,
    onBack: () -> Unit,
    onSubtitles: () -> Unit,
    aspectOverlayVisible: Boolean,
    onAspect: () -> Unit,
    onAspectLongPress: () -> Unit,
    onSelectAspect: (AspectMode) -> Unit,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onRotate: () -> Unit,
    onPip: () -> Unit,
    onLock: () -> Unit,
    onSpeed: () -> Unit,
    onSpeedLongPress: () -> Unit,
    onAudio: () -> Unit,
    onSleep: () -> Unit = {},
    onCast: () -> Unit = {},
    onOverflow: () -> Unit,
    onSeek: (Long) -> Unit,
    onScrubbingChange: (Boolean) -> Unit
) {
    // No wide top/bottom gradient bands (Bishal asked to remove the light
    // wash above/below the video). Controls are full-opacity white with a
    // strong dark shadow, readable over any frame without a scrim.
    val overlayFg = Color.White
    val scrimColor = Color.Black
    val titleStyle = TextStyle(
        color = overlayFg,
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        shadow = Shadow(color = scrimColor.copy(alpha = 0.9f), blurRadius = 8f)
    )
    val timeStyle = TextStyle(
        color = overlayFg,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
        shadow = Shadow(color = scrimColor.copy(alpha = 0.9f), blurRadius = 6f)
    )
    Box(modifier = Modifier.fillMaxSize()) {
        // Centred title + small back chevron (no scrim band).
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.KeyboardArrowLeft,
                    contentDescription = "Back",
                    tint = overlayFg,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                text = remember(controller.item?.title) {
                    parseCleanTitle(controller.item?.title ?: "Video").title
                },
                style = titleStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(start = 56.dp, end = 230.dp)
            )
            // Front icons (one tap, no menu): audio track, rotate, PiP.
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                qualityBadge(controller.item?.title ?: "", controller.stats.width, controller.stats.height)?.let { badge ->
                    Text(
                        badge, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(CircleShape).background(Color(0xAA16161D))
                            .border(1.dp, MuviOrange.copy(alpha = 0.7f), CircleShape)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                }
                OverlayIconButton(
                    icon = Icons.Outlined.Bedtime,
                    description = "Sleep timer",
                    tint = if (controller.sleepMinutes > 0) MuviOrange else overlayFg,
                    iconSize = 22.dp,
                    modifier = Modifier.width(42.dp),
                    onClick = onSleep
                )
                OverlayIconButton(
                    icon = Icons.Outlined.Cast,
                    description = "Cast to TV",
                    tint = overlayFg,
                    iconSize = 22.dp,
                    modifier = Modifier.width(42.dp),
                    onClick = onCast
                )
                if (controller.sleepMinutes > 0) {
                    Icon(
                        Icons.Outlined.Timer,
                        contentDescription = "Sleep timer",
                        tint = MuviOrange,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        formatPlayerTime(controller.sleepRemainingMs),
                        style = timeStyle.copy(fontSize = 12.sp)
                    )
                    Spacer(Modifier.width(4.dp))
                }
                if (controller.audioTracks().size > 1) {
                    OverlayIconButton(
                        icon = Icons.Outlined.Audiotrack,
                        description = "Audio track",
                        tint = overlayFg,
                        iconSize = 22.dp,
                        modifier = Modifier.width(42.dp),
                        onClick = onAudio
                    )
                }
                OverlayIconButton(
                    icon = Icons.Outlined.ScreenRotation,
                    description = "Rotate screen (landscape / portrait)",
                    tint = overlayFg,
                    iconSize = 22.dp,
                    modifier = Modifier.width(42.dp),
                    onClick = onRotate
                )
                OverlayIconButton(
                    icon = Icons.Outlined.PictureInPictureAlt,
                    description = "Picture in picture",
                    tint = overlayFg,
                    iconSize = 22.dp,
                    modifier = Modifier.width(42.dp),
                    onClick = onPip
                )
            }
        }

        // Seek row + icon row (no scrim band).
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            // On-screen aspect-ratio picker, directly above the controls
            // while the video plays (not buried in the More sheet).
            AnimatedVisibility(
                visible = aspectOverlayVisible,
                enter = fadeIn(animationSpec = tween(200)),
                exit = fadeOut(animationSpec = tween(150))
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .wrapContentWidth()
                            .horizontalScroll(rememberScrollState())
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xCC16161D))
                            .border(
                                1.dp, Color.White.copy(alpha = 0.22f),
                                RoundedCornerShape(24.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AspectMode.entries.forEach { mode ->
                            val selected = controller.aspect == mode
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) MuviOrange
                                        else Color.White.copy(alpha = 0.10f)
                                    )
                                    .clickable { onSelectAspect(mode) }
                                    .padding(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                Text(
                                    text = mode.label,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Medium
                                        }
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(formatPlayerTime(controller.positionMs), style = timeStyle)
                Spacer(Modifier.width(12.dp))
                PlayerSeekBar(
                    positionMs = controller.positionMs,
                    durationMs = controller.durationMs,
                    bufferedFraction = bufferedEndFraction(
                        controller.positionMs,
                        controller.durationMs,
                        controller.bufferingPercent
                    ),
                    seekable = controller.seekable && controller.durationMs > 0L,
                    chapterFractions = if (controller.durationMs > 0L) {
                        controller.chapters.map { it.timeOffsetMs.toFloat() / controller.durationMs }
                    } else emptyList(),
                    previewUri = controller.item?.uri,
                    onSeek = onSeek,
                    onScrubbingChange = onScrubbingChange,
                    trackColor = overlayFg,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    formatRemainingTime(controller.positionMs, controller.durationMs),
                    style = timeStyle
                )
            }
            if (controller.durationMs > 0L && !controller.seekable) {
                Text(
                    "This file has no seek index, so the bar can't jump through it.",
                    color = overlayFg,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            // Responsive controls row: every icon button gets an equal
            // weight slot, so the row always fits the screen width
            // (fixed 48dp buttons overflowed portrait and clipped the
            // overflow/more button off-screen). Width is capped and
            // centred in landscape so buttons don't spread too far.
            BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                val compact = maxWidth < 400.dp
                val iconSize = if (compact) 22.dp else 24.dp
                val pauseSize = if (compact) 52.dp else 58.dp
                Row(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Equal-weight side groups keep play/pause centred.
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    // Lock at the far bottom-left (user placement): one tap,
                    // no menu, so mistouches while watching are blocked.
                    // Prev / play-pause / next stay in the centre cluster.
                    OverlayIconButton(
                        icon = Icons.Filled.Lock,
                        description = "Lock screen",
                        tint = overlayFg,
                        iconSize = iconSize,
                        modifier = Modifier.weight(1f),
                        onClick = onLock
                    )
                    OverlayIconButton(
                        icon = if (subtitlesOn) {
                            Icons.Outlined.Subtitles
                        } else {
                            Icons.Outlined.ClosedCaption
                        },
                        description = "Subtitles",
                        tint = if (subtitlesOn) MuviOrange else overlayFg,
                        iconSize = iconSize,
                        modifier = Modifier.weight(1f),
                        onClick = onSubtitles
                    )
                    OverlayIconButton(
                        icon = Icons.Outlined.AspectRatio,
                        description = "Aspect ratio: ${controller.aspect.label}",
                        tint = if (aspectOverlayVisible ||
                            controller.aspect != AspectMode.FIT
                        ) {
                            MuviOrange
                        } else {
                            overlayFg
                        },
                        iconSize = iconSize,
                        modifier = Modifier.weight(1f),
                        onClick = onAspect,
                        onLongClick = onAspectLongPress
                    )
                    if (controller.queue.size > 1) {
                        OverlayIconButton(
                            icon = Icons.Filled.SkipPrevious,
                            description = "Previous video",
                            tint = overlayFg,
                            iconSize = iconSize,
                            modifier = Modifier.weight(1f),
                            onClick = onPrevious
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    }
                    // Centred circular outline play/pause.
                    Box(
                        modifier = Modifier
                            .size(pauseSize)
                            .clip(CircleShape)
                            .background(scrimColor.copy(alpha = 0.25f))
                            .border(2.dp, overlayFg, CircleShape)
                            .clickable(onClick = onTogglePlay),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (controller.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (controller.isPlaying) "Pause" else "Play",
                            tint = overlayFg,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    if (controller.queue.size > 1) {
                        OverlayIconButton(
                            icon = Icons.Filled.SkipNext,
                            description = "Next video",
                            tint = overlayFg,
                            iconSize = iconSize,
                            modifier = Modifier.weight(1f),
                            onClick = onNext
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    // Balance slot (lock moved to far left): keeps
                    // prev / play-pause / next exactly centred and the
                    // overflow button at the far right.
                    Spacer(Modifier.weight(1f))
                    // Speed front icon: tap cycles common speeds with HUD,
                    // long-press opens the full speed list.
                    OverlayIconButton(
                        icon = Icons.Outlined.Speed,
                        description = "Playback speed ${trimmed(controller.speed)}×",
                        tint = if (controller.speed != 1f) MuviOrange else overlayFg,
                        iconSize = iconSize,
                        modifier = Modifier.weight(1f),
                        onClick = onSpeed,
                        onLongClick = onSpeedLongPress
                    )
                    OverlayIconButton(
                        icon = Icons.Filled.MoreVert,
                        description = "More options",
                        tint = overlayFg,
                        iconSize = iconSize,
                        modifier = Modifier.weight(1f),
                        onClick = onOverflow
                    )
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayIconButton(
    icon: ImageVector,
    description: String,
    tint: Color = Color.White,
    iconSize: androidx.compose.ui.unit.Dp = 24.dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(CircleShape)
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
                } else {
                    Modifier.clickable(onClick = onClick)
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/**
 * Thin seek bar: 3dp track, lighter buffered segment, orange played segment
 * and a round orange thumb. Tap or drag to seek; a time bubble follows the
 * thumb while scrubbing.
 */
@Composable
private fun PlayerSeekBar(
    positionMs: Long,
    durationMs: Long,
    bufferedFraction: Float,
    seekable: Boolean,
    chapterFractions: List<Float> = emptyList(),
    previewUri: String? = null,
    onSeek: (Long) -> Unit,
    onScrubbingChange: (Boolean) -> Unit,
    trackColor: Color = Color.White,
    modifier: Modifier = Modifier
) {
    var scrubFraction by remember { mutableStateOf<Float?>(null) }
    val playedFraction = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val shownFraction = scrubFraction ?: playedFraction
    BoxWithConstraints(
        modifier = modifier
            .height(34.dp)
            .pointerInput(durationMs, seekable) {
                if (!seekable) return@pointerInput
                detectTapGestures { offset ->
                    val fraction = (offset.x / size.width).coerceIn(0f, 1f)
                    onSeek((fraction * durationMs).toLong())
                }
            }
            .pointerInput(durationMs, seekable) {
                if (!seekable) return@pointerInput
                detectDragGestures(
                    onDragStart = { offset ->
                        scrubFraction = (offset.x / size.width).coerceIn(0f, 1f)
                        onScrubbingChange(true)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        scrubFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        scrubFraction?.let { fraction ->
                            onSeek((fraction * durationMs).toLong())
                        }
                        scrubFraction = null
                        onScrubbingChange(false)
                    },
                    onDragCancel = {
                        scrubFraction = null
                        onScrubbingChange(false)
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val trackWidth = maxWidth
        // Track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(CircleShape)
                .background(trackColor.copy(alpha = 0.45f))
        )
        // Buffered segment (lighter)
        Box(
            modifier = Modifier
                .fillMaxWidth(bufferedFraction.coerceIn(0f, 1f))
                .height(3.dp)
                .clip(CircleShape)
                .background(trackColor.copy(alpha = 0.75f))
        )
        // Played segment
        Box(
            modifier = Modifier
                .fillMaxWidth(shownFraction)
                .height(3.dp)
                .clip(CircleShape)
                .background(MuviOrange)
        )
        // Chapter markers
        chapterFractions.forEach { f ->
            if (f in 0.001f..0.999f) {
                Box(
                    modifier = Modifier.offset(x = trackWidth * f - 2.dp).size(4.dp)
                        .clip(CircleShape).background(Color.White)
                )
            }
        }
        // Thumb
        Box(
            modifier = Modifier
                .offset(x = trackWidth * shownFraction - 7.dp)
                .size(14.dp)
                .clip(CircleShape)
                .background(MuviOrange)
                .border(2.dp, trackColor, CircleShape)
        )
        // Scrub time bubble
        scrubFraction?.let { fraction ->
            val bubbleX = (trackWidth * fraction - 34.dp)
                .coerceIn(0.dp, (trackWidth - 68.dp).coerceAtLeast(0.dp))
            val previewContext = LocalContext.current
            SeekPreviewThumb(
                previewContext, previewUri, (fraction * durationMs).toLong(),
                Modifier.offset(x = (trackWidth * fraction - 64.dp).coerceIn(0.dp, (trackWidth - 128.dp).coerceAtLeast(0.dp)), y = (-112).dp)
            )
            Box(
                modifier = Modifier
                    .offset(x = bubbleX, y = (-30).dp)
                    .width(68.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xE616161D))
                    .padding(vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    formatPlayerTime((fraction * durationMs).toLong()),
                    color = Color.White,
                    style = TextStyle(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }
    }
}

// ---- sheets -----------------------------------------------------------------

@Composable
private fun PlayerSheets(
    sheet: PlayerSheet,
    controller: PlayerController,
    audioTracks: List<PlayerTrack>,
    subtitleTracks: List<PlayerTrack>,
    frameRateMode: FrameRateMode,
    onSheet: (PlayerSheet) -> Unit,
    onClose: () -> Unit,
    onOpenSubtitleFile: () -> Unit,
    onBackgroundPlay: (Boolean) -> Unit,
    onLock: () -> Unit,
    onRotate: () -> Unit,
    onScreenshot: () -> Unit,
    onFrameRate: (FrameRateMode) -> Unit,
    onHud: (String) -> Unit,
    onMoveSubtitles: () -> Unit,
    onSecondarySubtitle: () -> Unit = {},
    party: WatchParty? = null,
    partyStatus: String? = null,
    onPartyStatus: (String?) -> Unit = {}
) {
    val title = when (sheet) {
        PlayerSheet.OVERFLOW -> "More options"
        PlayerSheet.SPEED -> "Playback speed"
        PlayerSheet.AUDIO -> "Audio track"
        PlayerSheet.SUBTITLES -> "Subtitles"
        PlayerSheet.SUBTITLE_STYLE -> "Subtitle size, style & position"
        PlayerSheet.AUDIO_DELAY -> "Audio delay"
        PlayerSheet.EQUALIZER -> "Equalizer"
        PlayerSheet.ASPECT -> "Aspect ratio"
        PlayerSheet.SLEEP -> "Sleep timer"
        PlayerSheet.QUEUE -> "Queue"
        PlayerSheet.CHAPTERS -> "Chapters"
        PlayerSheet.STATS -> "Playback information"
        PlayerSheet.FRAME_RATE -> "Output frame rate"
        PlayerSheet.CAST -> "Cast to TV"
        PlayerSheet.PARTY -> "Watch party (LAN)"
        PlayerSheet.NONE -> ""
    }
    SheetHost(title = title, onClose = onClose) {
        when (sheet) {
            PlayerSheet.OVERFLOW -> OverflowSheet(
                controller = controller,
                frameRateMode = frameRateMode,
                onSheet = onSheet,
                onClose = onClose,
                onBackgroundPlay = onBackgroundPlay,
                onLock = onLock,
                onRotate = onRotate,
                onScreenshot = onScreenshot,
                onHud = onHud
            )
            PlayerSheet.SPEED -> OptionGrid(
                options = SpeedPresets.map {
                    if (it == 1f) "1× (Normal)" else "${trimmed(it)}×"
                },
                selectedIndex = SpeedPresets.indexOfFirst { it == controller.speed }
                    .coerceAtLeast(0),
                onSelect = { index ->
                    controller.setSpeed(SpeedPresets[index])
                    onClose()
                }
            )
            PlayerSheet.AUDIO -> {
                if (audioTracks.isEmpty()) SheetEmpty("No alternative audio tracks in this file.")
                audioTracks.forEach { track ->
                    SheetRow(
                        title = track.label,
                        value = if (track.selected) "Playing" else null,
                        selected = track.selected,
                        onClick = {
                            controller.selectAudioTrack(track.id)
                            onClose()
                        }
                    )
                }
            }
            PlayerSheet.SUBTITLES -> {
                SheetRow(
                    title = "Off",
                    value = null,
                    selected = controller.subtitleDisabled,
                    onClick = {
                        controller.selectSubtitleTrack(-1)
                        onClose()
                    }
                )
                subtitleTracks.forEach { track ->
                    SheetRow(
                        title = track.label,
                        value = if (!controller.subtitleDisabled && track.selected) {
                            "Showing"
                        } else {
                            null
                        },
                        selected = !controller.subtitleDisabled && track.selected,
                        onClick = {
                            controller.selectSubtitleTrack(track.id)
                            onClose()
                        }
                    )
                }
                SheetRow(
                    title = "Open subtitle file…",
                    value = controller.externalSubtitleName ?: "SRT, VTT, SSA or TTML",
                    selected = false,
                    onClick = onOpenSubtitleFile
                )
                SheetRow(
                    title = "Dual subtitle (secondary)…",
                    value = controller.secondaryName ?: "Second SRT/VTT shown below the first",
                    selected = controller.secondaryCues.isNotEmpty(),
                    onClick = onSecondarySubtitle
                )
                if (controller.secondaryCues.isNotEmpty()) {
                    SheetRow(title = "Turn off secondary subtitle", value = null,
                        onClick = { controller.clearSecondary() })
                }
                SheetSectionLabel("Subtitle delay · ${delayLabel(controller.spuDelayMs)}")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SheetChip("-0.5s", false) { controller.adjustSubtitleDelay(-500L) }
                    SheetChip("+0.5s", false) { controller.adjustSubtitleDelay(500L) }
                    SheetChip("Reset", controller.spuDelayMs == 0L) {
                        controller.resetSubtitleDelay()
                    }
                }
                SheetRow(
                    title = "Subtitle size & style",
                    value = "${subtitleSizeLabel(controller.subtitleSize)} · " +
                        controller.subtitleStyle.label,
                    selected = false,
                    showChevron = true,
                    onClick = { onSheet(PlayerSheet.SUBTITLE_STYLE) }
                )
            }
            PlayerSheet.SUBTITLE_STYLE -> {
                SheetSectionLabel("Size")
                listOf(
                    "small" to "Small",
                    "medium" to "Medium",
                    "large" to "Large",
                    "xlarge" to "Extra large"
                ).forEach { (value, label) ->
                    SheetRow(
                        title = label,
                        value = null,
                        selected = controller.subtitleSize.lowercase() == value,
                        onClick = { controller.setSubtitleSize(value) }
                    )
                }
                SheetSectionLabel("Style")
                SubtitleStyle.entries.forEach { style ->
                    SheetRow(
                        title = style.label,
                        value = null,
                        selected = controller.subtitleStyle == style,
                        onClick = { controller.setSubtitleStyle(style) }
                    )
                }
                SheetSectionLabel("Text color")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        0xFFFFFF to "White",
                        0xFFFF00 to "Yellow",
                        0x00E5FF to "Cyan",
                        0x69F0AE to "Green",
                        0xFF9100 to "Orange"
                    ).forEach { (color, label) ->
                        SheetChip(label, controller.subtitleColor == color) {
                            controller.setSubtitleColor(color)
                        }
                    }
                }
                SheetSectionLabel("Background box")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Off", 90 to "Soft", 170 to "Strong").forEach { (opacity, label) ->
                        SheetChip(label, controller.subtitleBgOpacity == opacity) {
                            controller.setSubtitleBgOpacity(opacity)
                        }
                    }
                }
                SheetSectionLabel("Outline / shadow")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Off", 2 to "Thin", 4 to "Thick").forEach { (thickness, label) ->
                        SheetChip(label, controller.subtitleOutline == thickness) {
                            controller.setSubtitleOutline(thickness)
                        }
                    }
                }
                SheetSectionLabel("Position")
                SheetRow(
                    title = "Move subtitles (drag)",
                    value = "Drag the subtitle up, down or sideways",
                    selected = false,
                    showChevron = true,
                    onClick = onMoveSubtitles
                )
                SheetRow(
                    title = "Reset subtitle look & position",
                    value = null,
                    selected = false,
                    onClick = { controller.resetSubtitleCustomization() }
                )
                Text(
                    "Changes apply immediately and are remembered for every " +
                        "video. You can also drag the subtitle text itself " +
                        "while it is on screen.",
                    color = MuviColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            PlayerSheet.AUDIO_DELAY -> {
                Text(
                    "Current delay: ${delayLabel(controller.audioDelayMs)}",
                    color = MuviColors.TextPrimary,
                    style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SheetChip("-500ms", false) { controller.adjustAudioDelay(-500L) }
                    SheetChip("-50ms", false) { controller.adjustAudioDelay(-50L) }
                    SheetChip("+50ms", false) { controller.adjustAudioDelay(50L) }
                    SheetChip("+500ms", false) { controller.adjustAudioDelay(500L) }
                }
                SheetRow(
                    title = "Reset delay",
                    value = "Back to the file's own timing",
                    selected = controller.audioDelayMs == 0L,
                    onClick = { controller.resetAudioDelay() }
                )
            }
            PlayerSheet.EQUALIZER -> EqualizerSheet(controller)
            PlayerSheet.ASPECT -> {
                AspectMode.entries.forEach { mode ->
                    SheetRow(
                        title = mode.label,
                        value = when (mode) {
                            AspectMode.FIT -> "Original ratio, black bars if needed"
                            AspectMode.COVER -> "Cover the whole screen, crop overflow, no black bars"
                            AspectMode.STRETCH -> "Stretch to fill, ignoring ratio"
                            AspectMode.CROP -> "Zoom and crop edges"
                            AspectMode.WIDE -> "Force 16:9"
                            AspectMode.CLASSIC -> "Force 4:3"
                        },
                        selected = controller.aspect == mode,
                        onClick = {
                            controller.setAspect(mode)
                            onClose()
                        }
                    )
                }
            }
            PlayerSheet.SLEEP -> {
                SleepPresets.forEach { minutes ->
                    SheetRow(
                        title = if (minutes == 0) "Off" else "$minutes minutes",
                        value = if (minutes > 0 && controller.sleepMinutes == minutes &&
                            controller.sleepRemainingMs > 0L
                        ) {
                            "${formatPlayerTime(controller.sleepRemainingMs)} left"
                        } else {
                            null
                        },
                        selected = controller.sleepMinutes == minutes,
                        onClick = {
                            controller.setSleepMinutes(minutes)
                            onClose()
                        }
                    )
                }
            }
            PlayerSheet.QUEUE -> {
                controller.queue.forEachIndexed { index, video ->
                    SheetRow(
                        title = video.title,
                        value = when {
                            index == controller.queueIndex -> "Playing"
                            video.durationMs > 0L -> formatPlayerTime(video.durationMs)
                            else -> null
                        },
                        selected = index == controller.queueIndex,
                        onClick = {
                            controller.playQueueItem(index)
                            onClose()
                        }
                    )
                }
            }
            PlayerSheet.CHAPTERS -> {
                if (controller.chapters.isEmpty()) {
                    SheetEmpty("This file has no chapters.")
                }
                controller.chapters.forEach { chapter ->
                    SheetRow(
                        title = chapter.name,
                        value = formatPlayerTime(chapter.timeOffsetMs),
                        selected = false,
                        onClick = {
                            controller.selectChapter(chapter)
                            onClose()
                        }
                    )
                }
            }
            PlayerSheet.STATS -> {
                val stats = controller.stats
                StatRow(
                    "Resolution",
                    if (stats.width > 0) "${stats.width} × ${stats.height}" else "Unknown"
                )
                StatRow("Video codec", stats.videoCodec)
                StatRow("Audio codec", stats.audioCodec)
                StatRow(
                    "Frame rate",
                    if (stats.frameRate > 0f) "${trimmed(stats.frameRate)} fps" else "-"
                )
                StatRow(
                    "Sample rate",
                    if (stats.sampleRate > 0) "${stats.sampleRate} Hz" else "-"
                )
                StatRow("Channels", if (stats.channels > 0) "${stats.channels}" else "-")
                StatRow(
                    "Dropped frames",
                    if (stats.droppedFrames >= 0) "${stats.droppedFrames}" else "-"
                )
                StatRow(
                    "Displayed frames",
                    if (stats.displayedFrames >= 0) "${stats.displayedFrames}" else "-"
                )
                StatRow(
                    "Input bitrate",
                    if (stats.inputBitrateKbps > 0) "${stats.inputBitrateKbps} kbps" else "-"
                )
                StatRow("Playback speed", "${trimmed(controller.speed)}×")
                StatRow("Output frame rate", frameRateMode.label)
            }
            PlayerSheet.FRAME_RATE -> {
                FrameRateMode.entries.forEach { mode ->
                    SheetRow(
                        title = mode.label,
                        value = when (mode) {
                            FrameRateMode.DEFAULT -> "Follow display and source"
                            FrameRateMode.FPS30 -> "Match 30 Hz output"
                            FrameRateMode.FPS60 -> "Match 60 Hz output"
                            FrameRateMode.FPS120 -> "Match 120 Hz output"
                        },
                        selected = frameRateMode == mode,
                        onClick = { onFrameRate(mode) }
                    )
                }
                Text(
                    "Requests a display refresh rate on screens that support " +
                        "it. The video's own frame rate is unchanged.",
                    color = MuviColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            PlayerSheet.CAST -> CastSheet(controller)
            PlayerSheet.PARTY -> PartySheet(controller, party, partyStatus, onPartyStatus)
            PlayerSheet.NONE -> Unit
        }
    }
}

@Composable
private fun CastSheet(controller: PlayerController) {
    var devices by remember { mutableStateOf<List<String>?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { devices = discoverDlna() }
    Text(
        "TVs and DLNA renderers on this Wi-Fi. Chromecast needs Google Cast " +
            "support, which this build does not bundle — DLNA devices found " +
            "are listed honestly; sending a local file to them is not " +
            "supported yet.",
        color = MuviColors.TextSecondary, style = MaterialTheme.typography.bodySmall
    )
    when {
        devices == null -> SheetEmpty("Searching this Wi-Fi…")
        devices!!.isEmpty() -> SheetEmpty("No DLNA TV found on this Wi-Fi.")
        else -> devices!!.forEach { d ->
            SheetRow(title = d, value = "DLNA renderer", onClick = {
                note = "Found $d — streaming local files to DLNA is not supported yet."
            })
        }
    }
    note?.let { Text(it, color = MuviColors.TextSecondary, style = MaterialTheme.typography.bodySmall) }
}

@Composable
private fun PartySheet(
    controller: PlayerController,
    party: WatchParty?,
    status: String?,
    onStatus: (String?) -> Unit
) {
    var code by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    Text(
        "Same Wi-Fi only, no server. Host shares a code (its Wi-Fi address); " +
            "guests open the same video and follow play, pause and seek.",
        color = MuviColors.TextSecondary, style = MaterialTheme.typography.bodySmall
    )
    SheetRow(
        title = "Host this video",
        value = lanIp()?.let { "Your code: $it" } ?: "No Wi-Fi address found",
        selected = party?.hosting == true,
        onClick = {
            val ip = lanIp()
            if (ip == null || party == null) {
                onStatus("No Wi-Fi address — join a Wi-Fi network first.")
            } else {
                party.host {
                    "MUVI1|${if (controller.isPlaying) 1 else 0}|${controller.positionMs}|${controller.item?.title ?: ""}"
                }
                onStatus("Hosting — guests join with code $ip")
            }
        }
    )
    androidx.compose.material3.OutlinedTextField(
        value = code, onValueChange = { code = it.trim() },
        label = { Text("Host code (e.g. 192.168.1.5)") },
        singleLine = true, modifier = Modifier.fillMaxWidth()
    )
    SheetRow(
        title = "Join party",
        value = "Follow the host's play / pause / seek",
        selected = party?.joinedHost != null,
        onClick = {
            if (code.isBlank() || party == null) {
                onStatus("Enter the host code first.")
            } else {
                party.join(code) { playing, pos ->
                    scope.launch {
                        if (pos >= 0 && kotlin.math.abs(pos - controller.positionMs) > 2500) {
                            controller.seekTo(pos)
                        }
                        if (playing && !controller.isPlaying) controller.play()
                        if (!playing && controller.isPlaying) controller.pause()
                    }
                }
                onStatus("Joined $code — following host.")
            }
        }
    )
    SheetRow(title = "Stop party", value = null, onClick = {
        party?.stop(); onStatus("Watch party stopped.")
    })
    status?.let { Text(it, color = MuviColors.TextSecondary, style = MaterialTheme.typography.bodySmall) }
}

@Composable
private fun OverflowSheet(
    controller: PlayerController,
    frameRateMode: FrameRateMode,
    onSheet: (PlayerSheet) -> Unit,
    onClose: () -> Unit,
    onBackgroundPlay: (Boolean) -> Unit,
    onLock: () -> Unit,
    onRotate: () -> Unit,
    onScreenshot: () -> Unit,
    onHud: (String) -> Unit
) {    SheetSectionLabel("Playback")
    if (controller.chapters.isNotEmpty()) {
        SheetRow(
            icon = Icons.AutoMirrored.Filled.List,
            title = "Chapters",
            value = "${controller.chapters.size}",
            showChevron = true,
            onClick = { onSheet(PlayerSheet.CHAPTERS) }
        )
    }
    if (controller.queue.size > 1) {
        SheetRow(
            icon = Icons.Outlined.QueueMusic,
            title = "Queue",
            value = "${controller.queueIndex + 1} of ${controller.queue.size}",
            showChevron = true,
            onClick = { onSheet(PlayerSheet.QUEUE) }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            SheetChip("Previous", false, Modifier.weight(1f)) {
                controller.playPrevious()
                onClose()
            }
            SheetChip("Next", false, Modifier.weight(1f)) {
                controller.playNext()
                onClose()
            }
        }
    }
    SheetRow(
        icon = Icons.Outlined.Timer,
        title = "Sleep timer",
        value = if (controller.sleepMinutes > 0) {
            "${formatPlayerTime(controller.sleepRemainingMs)} left"
        } else {
            "Off"
        },
        showChevron = true,
        onClick = { onSheet(PlayerSheet.SLEEP) }
    )
    SheetRow(
        icon = Icons.Outlined.Repeat,
        title = "A-B repeat",
        value = when {
            controller.abStartMs >= 0L && controller.abEndMs > controller.abStartMs ->
                "${formatPlayerTime(controller.abStartMs)} → " +
                    formatPlayerTime(controller.abEndMs)
            controller.abStartMs >= 0L ->
                "A at ${formatPlayerTime(controller.abStartMs)} · tap to set B"
            else -> "Off"
        },
        selected = controller.abStartMs >= 0L,
        onClick = { onHud(controller.toggleAbRepeat()) }
    )
    SheetRow(
        icon = if (controller.loopMode == QueueLoop.ONE) {
            Icons.Outlined.RepeatOne
        } else {
            Icons.Outlined.Repeat
        },
        title = "Loop",
        value = when (controller.loopMode) {
            QueueLoop.OFF -> "Off"
            QueueLoop.ONE -> "This video"
            QueueLoop.ALL -> "All in queue"
        },
        selected = controller.loopMode != QueueLoop.OFF,
        onClick = { controller.cycleLoopMode() }
    )
    SheetToggleRow(
        title = "Audio boost 200%",
        subtitle = "Louder than maximum volume",
        checked = controller.audioBoost,
        onCheckedChange = { controller.setAudioBoost(it) }
    )
    SheetToggleRow(
        title = "Dialogue clear",
        subtitle = "Boost voices, cut rumble",
        checked = controller.dialogueClear,
        onCheckedChange = { controller.setDialogueClear(it) }
    )
    SheetToggleRow(
        title = "Night mode",
        subtitle = "Dim the picture for dark rooms",
        checked = controller.nightMode,
        onCheckedChange = { controller.setNightMode(it) }
    )
    if (controller.nightMode) {
        SheetSectionLabel("Night intensity")
        Slider(
            value = controller.nightIntensity,
            onValueChange = { controller.setNightIntensity(it) },
            valueRange = 0.1f..0.85f
        )
    }
    SheetToggleRow(
        title = "Stats overlay",
        subtitle = "Bitrate, fps and codec on screen",
        checked = controller.statsOverlay,
        onCheckedChange = { controller.setStatsOverlay(it) }
    )
    SheetRow(
        icon = Icons.Outlined.Cast,
        title = "Cast to TV",
        value = "Find DLNA TVs on this Wi-Fi",
        showChevron = true,
        onClick = { onSheet(PlayerSheet.CAST) }
    )
    SheetRow(
        title = "Watch party",
        value = "Sync play/pause/seek on same Wi-Fi",
        showChevron = true,
        onClick = { onSheet(PlayerSheet.PARTY) }
    )
    SheetToggleRow(
        title = "Background play",
        subtitle = "Keep playing audio when you leave the app",
        checked = controller.backgroundPlay,
        onCheckedChange = onBackgroundPlay
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        SheetChip("Frame -1", false, Modifier.weight(1f)) {
            controller.stepFrame(-1)
            onHud("Frame -1")
        }
        SheetChip("Frame +1", false, Modifier.weight(1f)) {
            controller.stepFrame(1)
            onHud("Frame +1")
        }
    }
    SheetSectionLabel("Audio")
    SheetRow(
        icon = Icons.Outlined.Audiotrack,
        title = "Audio track",
        value = controller.audioTracks().firstOrNull { it.selected }?.label,
        showChevron = true,
        onClick = { onSheet(PlayerSheet.AUDIO) }
    )
    SheetRow(
        icon = Icons.Outlined.Audiotrack,
        title = "Audio delay",
        value = delayLabel(controller.audioDelayMs),
        showChevron = true,
        onClick = { onSheet(PlayerSheet.AUDIO_DELAY) }
    )
    SheetRow(
        icon = Icons.Filled.GraphicEq,
        title = "Equalizer",
        value = when {
            !controller.eqEnabled -> "Off"
            controller.eqPresetIndex >= 0 ->
                controller.eqPresetNames.getOrNull(controller.eqPresetIndex) ?: "On"
            else -> "Custom"
        },
        showChevron = true,
        onClick = { onSheet(PlayerSheet.EQUALIZER) }
    )
    SheetSectionLabel("Subtitles")
    SheetRow(
        icon = Icons.Outlined.Subtitles,
        title = "Subtitle size & style",
        value = "${subtitleSizeLabel(controller.subtitleSize)} · " +
            controller.subtitleStyle.label,
        showChevron = true,
        onClick = { onSheet(PlayerSheet.SUBTITLE_STYLE) }
    )
    SheetRow(
        title = "Search subtitles online",
        value = "OpenSubtitles search for this title",
        onClick = {
            // Honest route: OpenSubtitles API needs a personal API key,
            // so open its web search; downloaded .srt loads via Subtitles.
            val q = android.net.Uri.encode(controller.item?.title ?: "")
            runCatching {
                val ctx = controller.appContextForIntent()
                ctx.startActivity(
                    android.content.Intent(
                        android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://www.opensubtitles.com/en/search-all/q-$q")
                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            onClose()
        }
    )
    SheetSectionLabel("More")
    SheetRow(
        icon = Icons.Outlined.Speed,
        title = "Output frame rate",
        value = frameRateMode.label,
        showChevron = true,
        onClick = { onSheet(PlayerSheet.FRAME_RATE) }
    )
    SheetRow(
        icon = Icons.Outlined.Screenshot,
        title = "Screenshot",
        value = "Save frame to Pictures/MUVI",
        onClick = onScreenshot
    )
    SheetRow(
        icon = Icons.Outlined.Info,
        title = "Playback information",
        value = if (controller.stats.width > 0) {
            "${controller.stats.width}×${controller.stats.height} · " +
                controller.stats.videoCodec
        } else {
            null
        },
        showChevron = true,
        onClick = { onSheet(PlayerSheet.STATS) }
    )
}

@Composable
private fun EqualizerSheet(controller: PlayerController) {
    SheetSectionLabel("Presets")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        listOf("Movie", "Music", "Dialogue", "Flat").forEach { name ->
            SheetChip(name, false, Modifier.weight(1f)) { controller.applyNamedEqPreset(name) }
        }
    }
    SheetToggleRow(
        title = "Equalizer",
        subtitle = if (controller.eqEnabled) "On" else "Off",
        checked = controller.eqEnabled,
        onCheckedChange = { controller.setEqEnabled(it) }
    )
    if (controller.eqPresetNames.isNotEmpty()) {
        SheetSectionLabel("Presets")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(controller.eqPresetNames.indices.toList()) { index ->
                SheetChip(
                    text = controller.eqPresetNames[index],
                    selected = controller.eqEnabled &&
                        controller.eqPresetIndex == index,
                    onClick = { controller.selectEqPreset(index) }
                )
            }
        }
    }
    SheetSectionLabel("Preamp · ${trimmed(controller.eqPreAmp)} dB")
    Slider(
        value = controller.eqPreAmp,
        onValueChange = { controller.setEqPreAmp(it, persist = false) },
        onValueChangeFinished = { controller.setEqPreAmp(controller.eqPreAmp, persist = true) },
        valueRange = -20f..20f,
        colors = eqSliderColors()
    )
    controller.eqBands.forEachIndexed { index, value ->
        val frequency = controller.eqBandFrequencies.getOrNull(index)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                frequency?.let { formatBandFrequency(it) } ?: "Band ${index + 1}",
                color = MuviColors.TextSecondary,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.width(64.dp)
            )
            Slider(
                value = value,
                onValueChange = { controller.setEqBand(index, it, persist = false) },
                onValueChangeFinished = {
                    controller.setEqBand(
                        index,
                        controller.eqBands.getOrElse(index) { 0f },
                        persist = true
                    )
                },
                valueRange = -20f..20f,
                colors = eqSliderColors(),
                modifier = Modifier.weight(1f)
            )
            Text(
                "${trimmed(value)} dB",
                color = MuviColors.TextSecondary,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.width(56.dp),
                textAlign = TextAlign.End
            )
        }
    }
}

@Composable
private fun eqSliderColors() = SliderDefaults.colors(
    thumbColor = MuviOrange,
    activeTrackColor = MuviOrange,
    inactiveTrackColor = MuviColors.Border
)

private fun formatBandFrequency(hertz: Float): String =
    if (hertz >= 1000f) "${trimmed(hertz / 1000f)} kHz" else "${hertz.toInt()} Hz"

@Composable
private fun SheetHost(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClick = onClose),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = MuviColors.Surface,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(40.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MuviColors.Border)
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        title,
                        color = MuviColors.TextPrimary,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MuviColors.SurfaceElevated)
                            .clickable(onClick = onClose),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Close",
                            tint = MuviColors.TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 540.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    content()
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun SheetRow(
    title: String,
    value: String?,
    selected: Boolean = false,
    icon: ImageVector? = null,
    showChevron: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MuviColors.AccentDim else MuviColors.SurfaceElevated,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) MuviOrange.copy(alpha = 0.6f) else MuviColors.BorderSubtle
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (selected) MuviOrange else MuviColors.Accent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(12.dp))
            }
            Text(
                title,
                color = MuviColors.TextPrimary,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (value != null) {
                Text(
                    value,
                    color = MuviColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (selected && !showChevron) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.Filled.Check,
                    contentDescription = "Selected",
                    tint = MuviOrange,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (showChevron) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = MuviColors.TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun SheetToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MuviColors.SurfaceElevated,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = MuviColors.TextPrimary, style = MaterialTheme.typography.titleSmall)
                Text(
                    subtitle,
                    color = MuviColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            MuviGlassSwitch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun SheetSectionLabel(text: String) {
    Text(
        text.uppercase(),
        color = MuviColors.Accent,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        modifier = Modifier.padding(top = 14.dp, bottom = 2.dp, start = 4.dp)
    )
}

@Composable
private fun SheetChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MuviColors.AccentDim else MuviColors.SurfaceElevated,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) MuviOrange.copy(alpha = 0.6f) else MuviColors.BorderSubtle
        ),
        modifier = modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)
    ) {
        Text(
            text,
            color = if (selected) MuviColors.Accent else MuviColors.TextPrimary,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp)
        )
    }
}

@Composable
private fun OptionGrid(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    options.chunked(4).forEachIndexed { rowIndex, row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            row.forEachIndexed { columnIndex, label ->
                val index = rowIndex * 4 + columnIndex
                val selected = index == selectedIndex
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) MuviColors.AccentDim else MuviColors.SurfaceElevated,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (selected) {
                            MuviOrange.copy(alpha = 0.6f)
                        } else {
                            MuviColors.BorderSubtle
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(index) }
                ) {
                    Text(
                        label,
                        color = if (selected) MuviColors.Accent else MuviColors.TextPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                    )
                }
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun SheetEmpty(text: String) {
    Text(text, color = MuviColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            color = MuviColors.TextSecondary,
            style = MaterialTheme.typography.bodyMedium
        )
        Text(value, color = MuviColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
    }
}

// ---- helpers ------------------------------------------------------------------

private fun findTextureView(layout: VLCVideoLayout?): TextureView? {
    val parent = layout ?: return null
    for (index in 0 until parent.childCount) {
        val child = parent.getChildAt(index)
        if (child is TextureView) return child
    }
    return null
}

private fun trimmed(value: Float): String =
    if (value == value.toInt().toFloat()) {
        value.toInt().toString()
    } else {
        String.format("%.2f", value).trimEnd('0').trimEnd('.')
    }

private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
    }
}.getOrNull()

private fun extractFrame(context: Context, uri: String, positionUs: Long): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return runCatching {
        val parsed = Uri.parse(uri)
        if (parsed.scheme == "file" && !parsed.path.isNullOrBlank()) {
            retriever.setDataSource(parsed.path)
        } else {
            retriever.setDataSource(context, parsed)
        }
        retriever.getFrameAtTime(positionUs, MediaMetadataRetriever.OPTION_CLOSEST)
    }.getOrNull().also { runCatching { retriever.release() } }
}

private fun saveFrame(context: Context, bitmap: Bitmap): String? = runCatching {
    val name = "MUVI_${System.currentTimeMillis()}.jpg"
    if (Build.VERSION.SDK_INT >= 29) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/MUVI")
        }
        val uri = context.contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
        ) ?: return@runCatching null
        context.contentResolver.openOutputStream(uri)?.use { output ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, output)
        }
        "Pictures/MUVI/$name"
    } else {
        val dir = File(
            context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "MUVI"
        ).apply { mkdirs() }
        val file = File(dir, name)
        FileOutputStream(file).use { output ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, output)
        }
        file.absolutePath
    }
}.getOrNull()
