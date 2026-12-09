@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.muvi.feature.video

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.ContentValues
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.Rational
import android.view.Surface
import android.view.SurfaceView
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout
import com.muvi.core.data.MediaRepository
import com.muvi.core.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

private val PlayerScrim = Brush.verticalGradient(
    listOf(Color(0xD9000000), Color(0x33000000), Color(0x00000000), Color(0xCC000000))
)

private data class PlayerTrack(
    val id: Int,
    val label: String,
    val selected: Boolean
)

private enum class AspectMode(
    val label: String,
    val scale: MediaPlayer.ScaleType,
    val ratio: String?
) {
    FIT("Fit", MediaPlayer.ScaleType.SURFACE_BEST_FIT, null),
    STRETCH("Fill", MediaPlayer.ScaleType.SURFACE_FILL, null),
    CROP("Zoom", MediaPlayer.ScaleType.SURFACE_FIT_SCREEN, null),
    WIDE("16:9", MediaPlayer.ScaleType.SURFACE_BEST_FIT, "16:9"),
    CLASSIC("4:3", MediaPlayer.ScaleType.SURFACE_BEST_FIT, "4:3")
}

private enum class LoopMode { OFF, ONE, ALL }

private enum class FrameRateMode(val label: String, val fps: Float) {
    DEFAULT("Default", 0f),
    FPS30("30 FPS", 30f),
    FPS60("60 FPS", 60f),
    FPS120("120 FPS", 120f)
}

private enum class PlayerSheet {
    NONE, SPEED, ASPECT, FRAME_RATE, AUDIO, SUBTITLES, MORE, MORE_STATS
}

private data class PlayerStats(
    val width: Int = 0,
    val height: Int = 0,
    val videoCodec: String = "-",
    val audioCodec: String = "-",
    val sampleRate: Int = 0,
    val channels: Int = 0,
    val droppedFrames: Int = 0,
    val frameRate: Float = 0f
)

private val SpeedPresets = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f, 4f)
private val SleepPresets = listOf(0, 5, 10, 15, 30, 60)

@Composable
fun VideoPlayerScreen(
    repository: MediaRepository,
    videoId: String,
    resumePlayback: Boolean = true,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current
    val scope = rememberCoroutineScope()
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var activeId by remember { mutableStateOf(videoId) }
    var item by remember { mutableStateOf<VideoItem?>(null) }
    var videoLayout by remember { mutableStateOf<VLCVideoLayout?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var totalDurMs by remember { mutableLongStateOf(0L) }
    var sheet by remember { mutableStateOf(PlayerSheet.NONE) }
    var speed by remember { mutableFloatStateOf(1f) }
    var loopMode by remember { mutableStateOf(LoopMode.OFF) }
    var aspect by remember { mutableStateOf(AspectMode.FIT) }
    var frameRate by remember { mutableStateOf(FrameRateMode.DEFAULT) }
    var sleepMinutes by remember { mutableIntStateOf(0) }
    var sleepRemainingMs by remember { mutableLongStateOf(0L) }
    var subtitleDisabled by remember { mutableStateOf(false) }
    var externalSubtitleName by remember { mutableStateOf<String?>(null) }
    var trackTick by remember { mutableIntStateOf(0) }
    var stats by remember { mutableStateOf(PlayerStats()) }
    var seekPreviewMs by remember { mutableLongStateOf(-1L) }
    var seekStartMs by remember { mutableLongStateOf(-1L) }
    var hudText by remember { mutableStateOf<String?>(null) }
    var abStart by remember { mutableLongStateOf(-1L) }
    var abEnd by remember { mutableLongStateOf(-1L) }
    var gestureLabel by remember { mutableStateOf<String?>(null) }
    var gestureValue by remember { mutableFloatStateOf(0f) }
    var gestureIsBrightness by remember { mutableStateOf(true) }
    var scrubbing by remember { mutableStateOf(false) }
    var seekable by remember { mutableStateOf(true) }
    var speedHold by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var spuDelayMs by remember { mutableLongStateOf(0L) }
    var ambientTop by remember { mutableStateOf(Color(0xFF14141C)) }
    var ambientBottom by remember { mutableStateOf(Color(0xFF14141C)) }
    val pendingTapToggle = remember { arrayOfNulls<Job>(1) }

    LaunchedEffect(activeId) { item = repository.video(activeId) }

    val libVlc = remember {
        LibVLC(
            context,
            arrayListOf(
                "--no-video-title-show",
                "--no-sub-autodetect-file",
                "--audio-time-stretch",
                "--network-caching=1500"
            )
        )
    }
    val player = remember { MediaPlayer(libVlc) }
    var openDescriptor by remember { mutableStateOf<ParcelFileDescriptor?>(null) }

    fun saveProgress() {
        val current = item ?: return
        val pos = player.time.coerceAtLeast(0L)
        val dur = player.length.takeIf { it > 0L } ?: current.durationMs
        scope.launch { repository.saveVideoProgress(current.id, pos, dur) }
    }

    fun showToast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun captureFrame() {
        val video = item ?: return
        val positionUs = player.time.coerceAtLeast(0L) * 1000L
        scope.launch {
            val bitmap = withContext(Dispatchers.IO) { extractFrame(context, video.uri, positionUs) }
            if (bitmap == null) {
                showToast("Could not capture the frame")
                return@launch
            }
            val path = withContext(Dispatchers.IO) { saveFrame(context, bitmap) }
            showToast(if (path != null) "Frame saved to $path" else "Could not save the frame")
        }
    }

    fun enterPip() {
        if (Build.VERSION.SDK_INT < 26) {
            showToast("Picture-in-picture needs Android 8 or newer")
            return
        }
        val w = stats.width.takeIf { it > 0 } ?: 16
        val h = stats.height.takeIf { it > 0 } ?: 9
        runCatching {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(w / gcd(w, h), h / gcd(w, h)))
                .build()
            activity?.enterPictureInPictureMode(params)
        }.onFailure { showToast("Picture-in-picture is not available") }
    }

    fun toggleOrientation() {
        val act = activity ?: return
        act.requestedOrientation =
            if (configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
    }

    fun seekBy(deltaMs: Long) {
        val duration = totalDurMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        player.setTime((player.time + deltaMs).coerceIn(0L, duration))
    }

    fun videoFps(): Float = stats.frameRate.takeIf { it > 0.5f } ?: 30f

    /** Pause and move one frame in the given direction. */
    fun stepFrame(direction: Int) {
        if (player.isPlaying) player.pause()
        val step = (1000f / videoFps()).toLong().coerceAtLeast(16L) * direction
        val limit = totalDurMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = (player.time + step).coerceIn(0L, limit)
        player.setTime(target)
        currentPosMs = target
        hudText = if (direction > 0) "Frame +1" else "Frame -1"
    }

    /** Shift subtitle timing in milliseconds; libVLC takes microseconds. */
    fun applySubtitleDelay(deltaMs: Long) {
        spuDelayMs = (spuDelayMs + deltaMs).coerceIn(-60_000L, 60_000L)
        player.setSpuDelay(spuDelayMs * 1000L)
        hudText = "Subtitle ${if (spuDelayMs >= 0L) "+" else "-"}${trimmed(abs(spuDelayMs) / 1000f)}s"
    }

    fun applyFrameRate(mode: FrameRateMode) {
        frameRate = mode
        if (Build.VERSION.SDK_INT < 30) return
        val surfaceView = videoLayout.videoSurfaceView() ?: return
        runCatching {
            surfaceView.holder.surface.setFrameRate(mode.fps, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE)
        }
    }

    val subtitleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = queryDisplayName(context, uri) ?: uri.lastPathSegment ?: "subtitle"
        val added = player.addSlave(IMedia.Slave.Type.Subtitle, uri, true)
        externalSubtitleName = name
        subtitleDisabled = !added
        trackTick++
        sheet = PlayerSheet.NONE
        showToast(if (added) "Subtitle loaded" else "Could not load the subtitle")
    }

    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        player.setEventListener { event ->
            when (event.type) {
                MediaPlayer.Event.Playing -> main.post { isPlaying = true }
                MediaPlayer.Event.Paused, MediaPlayer.Event.Stopped -> main.post { isPlaying = false }
                MediaPlayer.Event.TimeChanged -> main.post { currentPosMs = player.time.coerceAtLeast(0L) }
                MediaPlayer.Event.LengthChanged -> main.post { totalDurMs = player.length.coerceAtLeast(0L) }
                MediaPlayer.Event.SeekableChanged -> main.post { seekable = player.isSeekable }
                MediaPlayer.Event.Vout -> main.post {
                    stats = readStats(player)
                    if (frameRate != FrameRateMode.DEFAULT) applyFrameRate(frameRate)
                }
                MediaPlayer.Event.ESAdded, MediaPlayer.Event.ESDeleted, MediaPlayer.Event.ESSelected -> main.post {
                    trackTick++
                    stats = readStats(player)
                }
                MediaPlayer.Event.EndReached -> main.post {
                    isPlaying = false
                    if (loopMode == LoopMode.OFF) {
                        saveProgress()
                        // Auto-play the next video of the playlist this one belongs to.
                        scope.launch {
                            val next = repository.nextVideoInPlaylist(activeId)
                            if (next != null) {
                                activeId = next
                            }
                        }
                    } else {
                        player.setTime(0L)
                        player.play()
                    }
                }
                MediaPlayer.Event.EncounteredError -> main.post {
                    isPlaying = false
                    showToast("This file could not be played")
                }
            }
        }
        onDispose {
            saveProgress()
            player.setEventListener(null)
            runCatching { player.stop() }
            runCatching { player.detachViews() }
            player.release()
            libVlc.release()
            openDescriptor?.let { runCatching { it.close() } }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(activity) {
        val window = activity?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    // True fullscreen: hide the status bar and the navigation bar while the player is open and put
    // them back when it closes. An edge swipe still shows them for a moment.
    DisposableEffect(activity) {
        val window = activity?.window ?: return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }

    // Leaving the app destroys the video surface. Pause on stop so nothing runs against a dead
    // surface, then restart playback on return once the new surface exists (else the clock runs
    // but the picture stays frozen). Picture-in-picture keeps playing, it is still visible.
    DisposableEffect(lifecycleOwner) {
        var resumeOnReturn = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (activity?.isInPictureInPictureMode != true) {
                        resumeOnReturn = player.isPlaying
                        if (resumeOnReturn) saveProgress()
                        runCatching { player.pause() }
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (resumeOnReturn) {
                        resumeOnReturn = false
                        val layout = videoLayout
                        if (layout == null) {
                            runCatching { player.play() }
                        } else {
                            // The old surface was destroyed while the app was away. Bind the new one
                            // again, then start the decoder, or the clock runs with a frozen picture.
                            layout.postDelayed({
                                runCatching {
                                    player.detachViews()
                                    player.attachViews(layout, null, true, false)
                                    player.setVideoScale(aspect.scale)
                                    player.aspectRatio = aspect.ratio
                                    player.play()
                                }
                            }, 300L)
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(item?.id, resumePlayback) {
        val video = item ?: return@LaunchedEffect
        val startPos = if (resumePlayback) video.positionMs else 0L
        val uri = Uri.parse(video.uri)
        // libVLC has no content:// resolver, so hand it the file descriptor behind the MediaStore URI.
        openDescriptor?.let { runCatching { it.close() } }
        val descriptor = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
        openDescriptor = descriptor
        val media = if (descriptor != null) {
            Media(libVlc, descriptor.fileDescriptor)
        } else {
            Media(libVlc, uri)
        }
        media.setHWDecoderEnabled(true, false)
        if (startPos > 0L) media.addOption(":start-time=${startPos / 1000.0}")
        player.media = media
        media.release()
        zoom = 1f
        spuDelayMs = 0L
        player.play()
    }

    LaunchedEffect(speed) { player.rate = speed }

    // Ambient glow: sample the top and bottom edge colours of the current frame every few seconds
    // and use them as the backdrop behind the letterboxed video.
    LaunchedEffect(item?.id) {
        val video = item ?: return@LaunchedEffect
        while (true) {
            if (player.isPlaying) {
                val sampled = withContext(Dispatchers.IO) {
                    sampleEdgeColors(context, video.uri, player.time.coerceAtLeast(0L) * 1000L)
                }
                if (sampled != null) {
                    ambientTop = sampled.first
                    ambientBottom = sampled.second
                }
            }
            delay(8_000L)
        }
    }
    LaunchedEffect(subtitleDisabled) { if (subtitleDisabled) player.setSpuTrack(-1) }

    LaunchedEffect(item?.id, isPlaying) {
        while (true) {
            currentPosMs = player.time.coerceAtLeast(0L)
            totalDurMs = player.length.takeIf { it > 0L }
                ?: (item?.durationMs?.takeIf { it > 0L } ?: 0L)
            if (abStart >= 0L && abEnd > abStart && currentPosMs >= abEnd) {
                player.setTime(abStart)
            }
            if (player.isPlaying) saveProgress()
            delay(500)
        }
    }

    LaunchedEffect(stats.width, isPlaying) {
        if (isPlaying) {
            delay(1200)
            stats = readStats(player)
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, sheet, isLocked, scrubbing) {
        if (controlsVisible && isPlaying && sheet == PlayerSheet.NONE && !isLocked && !scrubbing) {
            delay(4000)
            controlsVisible = false
        }
    }

    LaunchedEffect(hudText) {
        if (hudText != null) {
            delay(750)
            hudText = null
        }
    }

    LaunchedEffect(sleepMinutes) {
        sleepRemainingMs = sleepMinutes * 60_000L
        while (sleepMinutes > 0 && sleepRemainingMs > 0L) {
            delay(1000)
            sleepRemainingMs -= 1000
        }
        if (sleepMinutes > 0 && sleepRemainingMs <= 0L) {
            player.pause()
            sleepMinutes = 0
            showToast("Sleep timer finished")
        }
    }

    BackHandler {
        if (sheet != PlayerSheet.NONE) sheet = PlayerSheet.NONE
        else if (isLocked) controlsVisible = true
        else {
            saveProgress()
            onBack()
        }
    }

    val audioTracks = remember(trackTick) { audioTrackChoices(player) }
    val subtitleTracks = remember(trackTick, subtitleDisabled) { subtitleTrackChoices(player) }

    val topGlow by animateColorAsState(ambientTop, tween(800), label = "ambientTop")
    val bottomGlow by animateColorAsState(ambientBottom, tween(800), label = "ambientBottom")

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                VLCVideoLayout(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setOnClickListener { controlsVisible = !controlsVisible }
                    videoLayout = this
                    runCatching { player.attachViews(this, null, true, false) }
                }
            },
            update = { view ->
                if (videoLayout !== view) {
                    runCatching { player.detachViews() }
                    videoLayout = view
                    runCatching { player.attachViews(view, null, true, false) }
                }
                player.setVideoScale(aspect.scale)
                player.aspectRatio = if (zoom > 1.02f) null else aspect.ratio
                player.scale = zoom
            },
            modifier = Modifier.fillMaxSize()
        )

        // Ambient glow drawn over the letterbox bands, clear in the middle so the video shows through.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to topGlow.copy(alpha = 0.85f),
                        0.18f to topGlow.copy(alpha = 0.40f),
                        0.36f to Color.Transparent,
                        0.64f to Color.Transparent,
                        0.82f to bottomGlow.copy(alpha = 0.40f),
                        1f to bottomGlow.copy(alpha = 0.85f)
                    )
                )
        )

        // Gesture layer: tap toggles controls, double tap seeks, drag seeks or changes volume/brightness.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isLocked, controlsVisible, sheet) {
                    detectTapGestures(
                        onPress = {
                            // Hold the finger down for 2x speed, then go back to the chosen speed.
                            val holdJob = scope.launch {
                                delay(420L)
                                if (!isLocked && sheet == PlayerSheet.NONE) {
                                    speedHold = true
                                    player.rate = 2f
                                    hudText = "2x"
                                }
                            }
                            val released = tryAwaitRelease()
                            holdJob.cancel()
                            if (speedHold) {
                                speedHold = false
                                player.rate = speed
                                hudText = null
                            } else if (released && !isLocked && sheet == PlayerSheet.NONE) {
                                // Wait out the double-tap window so a double tap only seeks.
                                pendingTapToggle[0]?.cancel()
                                pendingTapToggle[0] = scope.launch {
                                    delay(viewConfiguration.doubleTapTimeoutMillis + 40L)
                                    controlsVisible = !controlsVisible
                                }
                            }
                        },
                        onDoubleTap = { offset ->
                            pendingTapToggle[0]?.cancel()
                            if (isLocked || controlsVisible || sheet != PlayerSheet.NONE) return@detectTapGestures
                            if (offset.x < size.width / 2f) {
                                seekBy(-10_000L)
                                hudText = "-10s"
                            } else {
                                seekBy(10_000L)
                                hudText = "+10s"
                            }
                        }
                    )
                }
                .pointerInput(isLocked, totalDurMs, sheet) {
                    if (isLocked || totalDurMs <= 0L || sheet != PlayerSheet.NONE) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = {
                            // Scrub from the position that is on screen now, whatever the controls do.
                            seekStartMs = player.time.coerceIn(0L, totalDurMs)
                            seekPreviewMs = seekStartMs
                            scrubbing = true
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            // A full-width swipe covers the whole runtime, so short moves stay precise.
                            val deltaMs = (dragAmount / size.width * totalDurMs.toFloat()).toLong()
                            seekPreviewMs = (seekPreviewMs.coerceAtLeast(0L) + deltaMs).coerceIn(0L, totalDurMs)
                        },
                        onDragEnd = {
                            // Jump to exactly the time shown in the preview.
                            seekPreviewMs.takeIf { it >= 0L }?.let { target ->
                                player.setTime(target)
                                currentPosMs = target
                            }
                            seekPreviewMs = -1L
                            seekStartMs = -1L
                            scrubbing = false
                        },
                        onDragCancel = {
                            seekPreviewMs = -1L
                            seekStartMs = -1L
                            scrubbing = false
                        }
                    )
                }
                .pointerInput(isLocked, sheet) {
                    if (isLocked || sheet != PlayerSheet.NONE) return@pointerInput
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            val leftHalf = offset.x < size.width / 2f
                            gestureIsBrightness = leftHalf
                            if (leftHalf) {
                                val current = activity?.window?.attributes?.screenBrightness ?: 0.5f
                                gestureValue = if (current < 0f) 0.5f else current.coerceIn(0.05f, 1f)
                                gestureLabel = "Brightness"
                            } else {
                                val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                gestureValue = (cur.toFloat() / max.toFloat()).coerceIn(0f, 1f)
                                gestureLabel = "Volume"
                            }
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            val delta = -dragAmount / (size.height * 0.65f)
                            gestureValue = (gestureValue + delta).coerceIn(0.02f, 1f)
                            if (gestureIsBrightness) {
                                activity?.window?.let { win ->
                                    val lp = win.attributes
                                    lp.screenBrightness = gestureValue
                                    win.attributes = lp
                                }
                            } else {
                                val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                val target = (gestureValue * max).toInt().coerceIn(0, max)
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                            }
                        },
                        onDragEnd = { gestureLabel = null },
                        onDragCancel = { gestureLabel = null }
                    )
                }
                .pointerInput(isLocked, sheet) {
                    if (isLocked || sheet != PlayerSheet.NONE) return@pointerInput
                    // Pinch to zoom the picture: 1x is fit, larger values crop into the frame.
                    // Only two-finger moves are taken, so one-finger swipes still scrub and change volume.
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var pressed = true
                        while (pressed) {
                            val event = awaitPointerEvent()
                            if (event.changes.count { it.pressed } >= 2) {
                                val change = event.calculateZoom()
                                if (change != 1f) {
                                    zoom = (zoom * change).coerceIn(1f, 3f)
                                    hudText = if (zoom > 1.02f) "Zoom ${(zoom * 100).toInt()}%" else "Fit"
                                    event.changes.forEach { it.consume() }
                                }
                            }
                            pressed = event.changes.any { it.pressed }
                        }
                    }
                }
        )

        AnimatedVisibility(
            visible = controlsVisible && sheet == PlayerSheet.NONE,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            PlayerControls(
                title = item?.title ?: "Video",
                isPlaying = isPlaying,
                isLocked = isLocked,
                currentPosMs = currentPosMs,
                durationMs = totalDurMs,
                speed = speed,
                aspectLabel = aspect.label,
                onCycleAspect = { aspect = AspectMode.entries[(aspect.ordinal + 1) % AspectMode.entries.size]; zoom = 1f },
                frameRateLabel = frameRate.label,
                sleepMinutes = sleepMinutes,
                sleepRemainingMs = sleepRemainingMs,
                subtitlesOn = !subtitleDisabled && subtitleTracks.isNotEmpty(),
                isLandscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE,
                onToggleLock = { isLocked = !isLocked; controlsVisible = true },
                onBack = { saveProgress(); onBack() },
                onSeek = { fraction ->
                    if (totalDurMs > 0L && !fraction.isNaN()) {
                        val target = (fraction.coerceIn(0f, 1f) * totalDurMs).toLong()
                            .coerceIn(0L, totalDurMs)
                        player.setTime(target)
                        currentPosMs = target
                    }
                },
                onScrubStart = { scrubbing = true },
                onScrubEnd = { scrubbing = false },
                seekable = seekable,
                onTogglePlay = { if (player.isPlaying) player.pause() else player.play() },
                onSeekBy = { seekBy(it) },
                onSheet = { sheet = it },
                onPip = { enterPip() },
                onToggleOrientation = { toggleOrientation() }
            )
        }

        AnimatedVisibility(
            visible = isLocked && controlsVisible,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp)) {
                GlassPill(
                    onClick = { isLocked = false; controlsVisible = true },
                    modifier = Modifier.align(Alignment.BottomStart)
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Unlock controls", style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
            }
        }

        AnimatedVisibility(
            visible = hudText != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            HudCapsule(text = hudText.orEmpty())
        }

        if (seekPreviewMs >= 0L) {
            val deltaMs = if (seekStartMs >= 0L) seekPreviewMs - seekStartMs else 0L
            val fraction = if (totalDurMs > 0L) (seekPreviewMs.toFloat() / totalDurMs.toFloat()).coerceIn(0f, 1f) else 0f
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xE6141620))
                        .padding(horizontal = 24.dp, vertical = 18.dp)
                ) {
                    Text(
                        text = formatDuration(seekPreviewMs),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    Text(
                        text = "of ${formatDuration(totalDurMs)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                    Text(
                        text = (if (deltaMs >= 0L) "+" else "−") + formatDuration(abs(deltaMs)),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (deltaMs >= 0L) Color(0xFF6EE7B7) else Color(0xFFFCA5A5)
                    )
                    Box(
                        modifier = Modifier
                            .width(180.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.25f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .fillMaxHeight()
                                .background(Color(0xFFEC4899))
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = gestureLabel != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(if (gestureIsBrightness) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = 26.dp)
        ) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xCC141620))
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (gestureIsBrightness) Icons.Outlined.Brightness6 else Icons.AutoMirrored.Outlined.VolumeUp,
                    contentDescription = gestureLabel,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
                Box(
                    modifier = Modifier
                        .width(6.dp)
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
                            .background(Color.White)
                    )
                }
                Text(
                    text = "${(gestureValue * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
        }

        if (sheet != PlayerSheet.NONE) {
            PlayerSheetHost(title = sheet.title, onClose = { sheet = PlayerSheet.NONE }) {
                when (sheet) {
                    PlayerSheet.SPEED -> OptionGrid(
                        options = SpeedPresets.map { if (it == 1f) "1x (Normal)" else "${trimmed(it)}x" },
                        selectedIndex = SpeedPresets.indexOfFirst { it == speed }.coerceAtLeast(0),
                        onSelect = { index ->
                            speed = SpeedPresets[index]
                            sheet = PlayerSheet.NONE
                        }
                    )

                    PlayerSheet.FRAME_RATE -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FrameRateMode.entries.forEach { mode ->
                            OptionRow(
                                title = mode.label,
                                subtitle = when (mode) {
                                    FrameRateMode.DEFAULT -> "Follow the display and the source video"
                                    FrameRateMode.FPS30 -> "Match 30 Hz output"
                                    FrameRateMode.FPS60 -> "Match 60 Hz output"
                                    FrameRateMode.FPS120 -> "Match 120 Hz output on high refresh displays"
                                },
                                selected = frameRate == mode,
                                onClick = { applyFrameRate(mode); sheet = PlayerSheet.NONE }
                            )
                        }
                        Text(
                            text = "Frame rate requests 30/60/120 Hz output on displays that support it. The video's own frame rate is unchanged.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.55f)
                        )
                    }

                    PlayerSheet.ASPECT -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AspectMode.entries.forEach { mode ->
                            OptionRow(
                                title = mode.label,
                                subtitle = when (mode) {
                                    AspectMode.FIT -> "Keep the original aspect ratio"
                                    AspectMode.STRETCH -> "Fill the screen, ignoring ratio"
                                    AspectMode.CROP -> "Zoom in and crop the edges"
                                    AspectMode.WIDE -> "Force widescreen 16:9"
                                    AspectMode.CLASSIC -> "Force classic 4:3"
                                },
                                selected = aspect == mode,
                                onClick = { aspect = mode; sheet = PlayerSheet.NONE }
                            )
                        }
                    }

                    PlayerSheet.AUDIO -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (audioTracks.isEmpty()) {
                            SheetEmpty("No alternative audio tracks in this file.")
                        }
                        audioTracks.forEach { track ->
                            OptionRow(
                                title = track.label,
                                subtitle = "Audio track ${track.id}",
                                selected = track.selected,
                                onClick = { player.setAudioTrack(track.id) ; trackTick++ ; sheet = PlayerSheet.NONE }
                            )
                        }
                    }

                    PlayerSheet.SUBTITLES -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OptionRow(
                            title = "Off",
                            subtitle = "Disable all subtitle tracks",
                            selected = subtitleDisabled,
                            onClick = {
                                subtitleDisabled = true
                                sheet = PlayerSheet.NONE
                            }
                        )
                        subtitleTracks.forEach { track ->
                            OptionRow(
                                title = track.label,
                                subtitle = "Subtitle track ${track.id}",
                                selected = !subtitleDisabled && track.selected,
                                onClick = {
                                    subtitleDisabled = false
                                    player.setSpuTrack(track.id)
                                    trackTick++
                                    sheet = PlayerSheet.NONE
                                }
                            )
                        }
                        OptionRow(
                            title = "Delay -0.5 s",
                            subtitle = subtitleDelayLabel(spuDelayMs),
                            selected = false,
                            onClick = { applySubtitleDelay(-500L) }
                        )
                        OptionRow(
                            title = "Delay +0.5 s",
                            subtitle = subtitleDelayLabel(spuDelayMs),
                            selected = false,
                            onClick = { applySubtitleDelay(500L) }
                        )
                        OptionRow(
                            title = "Reset delay",
                            subtitle = "Back to the file's own timing",
                            selected = spuDelayMs == 0L,
                            onClick = { applySubtitleDelay(-spuDelayMs) }
                        )
                        OptionRow(
                            title = "Open subtitle file…",
                            subtitle = externalSubtitleName ?: "SRT, VTT, SSA or TTML from storage",
                            selected = false,
                            onClick = { subtitleLauncher.launch(arrayOf("*/*")) }
                        )
                    }

                    PlayerSheet.MORE -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OptionRow(
                            title = "Picture-in-picture",
                            subtitle = "Keep watching in a floating window",
                            selected = false,
                            onClick = { sheet = PlayerSheet.NONE; enterPip() }
                        )
                        OptionRow(
                            title = "Screenshot",
                            subtitle = "Save the current frame to Pictures/MUVI",
                            selected = false,
                            onClick = { captureFrame() }
                        )
                        OptionRow(
                            title = "Previous frame",
                            subtitle = "Step back one frame and pause",
                            selected = false,
                            onClick = { stepFrame(-1) }
                        )
                        OptionRow(
                            title = "Next frame",
                            subtitle = "Step forward one frame and pause",
                            selected = false,
                            onClick = { stepFrame(1) }
                        )
                        OptionRow(
                            title = "Loop",
                            subtitle = when (loopMode) {
                                LoopMode.ONE -> "Repeat this video"
                                LoopMode.ALL -> "Repeat all"
                                LoopMode.OFF -> "Off"
                            },
                            selected = loopMode != LoopMode.OFF,
                            onClick = {
                                loopMode = when (loopMode) {
                                    LoopMode.OFF -> LoopMode.ONE
                                    LoopMode.ONE -> LoopMode.ALL
                                    LoopMode.ALL -> LoopMode.OFF
                                }
                            }
                        )
                        OptionRow(
                            title = "A-B repeat",
                            subtitle = when {
                                abStart >= 0L && abEnd > abStart -> "${formatDuration(abStart)} → ${formatDuration(abEnd)}"
                                abStart >= 0L -> "A set at ${formatDuration(abStart)} · tap to clear"
                                else -> "Set point A, then point B to loop a section"
                            },
                            selected = abStart >= 0L,
                            onClick = {
                                when {
                                    abStart < 0L -> abStart = player.time.coerceAtLeast(0L)
                                    abEnd < 0L -> {
                                        val end = player.time.coerceAtLeast(0L)
                                        abEnd = if (end > abStart) end else -1L
                                        if (abEnd > abStart) {
                                            player.setTime(abStart)
                                            showToast("A-B repeat enabled")
                                        } else {
                                            showToast("Point B must come after point A")
                                        }
                                    }
                                    else -> {
                                        abStart = -1L
                                        abEnd = -1L
                                        showToast("A-B repeat cleared")
                                    }
                                }
                            }
                        )
                        OptionRow(
                            title = "Rotate screen",
                            subtitle = "Lock landscape or release the rotation lock",
                            selected = false,
                            onClick = {
                                val landscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                                activity?.requestedOrientation = if (landscape) {
                                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                } else {
                                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                }
                            }
                        )
                        OptionRow(
                            title = "Playback information",
                            subtitle = "${stats.width}×${stats.height} · ${stats.videoCodec}",
                            selected = false,
                            onClick = { sheet = PlayerSheet.MORE_STATS }
                        )
                    }

                    PlayerSheet.MORE_STATS -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatRow("Resolution", if (stats.width > 0) "${stats.width} × ${stats.height}" else "Unknown")
                        StatRow("Video codec", stats.videoCodec)
                        StatRow("Audio codec", stats.audioCodec)
                        StatRow("Sample rate", if (stats.sampleRate > 0) "${stats.sampleRate} Hz" else "-")
                        StatRow("Channels", if (stats.channels > 0) "${stats.channels}" else "-")
                        StatRow("Dropped frames", "${stats.droppedFrames}")
                        StatRow("Output frame rate", frameRate.label)
                        StatRow("Playback speed", "${trimmed(speed)}x")
                    }

                    PlayerSheet.NONE -> Unit
                }

                if (sheet == PlayerSheet.MORE) {
                    Spacer(Modifier.height(12.dp))
                    Text("Sleep timer", style = MaterialTheme.typography.titleSmall, color = Color.White)
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(SleepPresets) { minutes ->
                            val selected = sleepMinutes == minutes
                            SheetChip(
                                text = when {
                                    minutes == 0 -> "Off"
                                    selected && sleepRemainingMs > 0 -> "${formatDuration(sleepRemainingMs)} left"
                                    else -> "$minutes min"
                                },
                                selected = selected,
                                onClick = { sleepMinutes = minutes }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerControls(
    title: String,
    isPlaying: Boolean,
    isLocked: Boolean,
    currentPosMs: Long,
    durationMs: Long,
    speed: Float,
    aspectLabel: String,
    onCycleAspect: () -> Unit,
    frameRateLabel: String,
    sleepMinutes: Int,
    sleepRemainingMs: Long,
    subtitlesOn: Boolean,
    isLandscape: Boolean,
    onToggleLock: () -> Unit,
    onBack: () -> Unit,
    onSeek: (Float) -> Unit,
    onScrubStart: () -> Unit,
    onScrubEnd: () -> Unit,
    seekable: Boolean,
    onTogglePlay: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSheet: (PlayerSheet) -> Unit,
    onPip: () -> Unit,
    onToggleOrientation: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PlayerScrim)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassCircle(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(CircleShape)
                    .background(Color(0x5512141C))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee()
                )
            }
            GlassCircle(onClick = onToggleOrientation) {
                Icon(Icons.Outlined.ScreenRotation, contentDescription = if (isLandscape) "Switch to portrait" else "Switch to landscape", tint = Color.White, modifier = Modifier.size(19.dp))
            }
            GlassCircle(onClick = onPip) {
                Icon(Icons.Outlined.PictureInPictureAlt, contentDescription = "Picture in picture", tint = Color.White, modifier = Modifier.size(19.dp))
            }
            GlassCircle(onClick = { onSheet(PlayerSheet.MORE) }) {
                Icon(Icons.Filled.MoreVert, contentDescription = "More options", tint = Color.White, modifier = Modifier.size(19.dp))
            }
        }

        if (!isLocked) {
            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(34.dp)
            ) {
                GlassCircle(onClick = { onSeekBy(-10_000L) }, size = 52.dp) {
                    Icon(Icons.Filled.Replay10, contentDescription = "Rewind 10 seconds", tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onTogglePlay),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color(0xFF14131C),
                        modifier = Modifier.size(38.dp)
                    )
                }
                GlassCircle(onClick = { onSeekBy(10_000L) }, size = 52.dp) {
                    Icon(Icons.Filled.Forward10, contentDescription = "Forward 10 seconds", tint = Color.White, modifier = Modifier.size(26.dp))
                }
            }
        }

        Column(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                var scrubFraction by remember { mutableStateOf<Float?>(null) }
                val progress = if (durationMs > 0L) (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                val shown = scrubFraction ?: progress
                val shownPositionMs = scrubFraction?.let { (it * durationMs).toLong() } ?: currentPosMs
                Text(
                    text = formatDuration(shownPositionMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )
                Slider(
                    value = shown,
                    onValueChange = {
                        scrubFraction = it
                        onScrubStart()
                    },
                    onValueChangeFinished = {
                        val fraction = scrubFraction
                        scrubFraction = null
                        if (fraction != null) onSeek(fraction)
                        onScrubEnd()
                    },
                    modifier = Modifier.weight(1f),
                    enabled = durationMs > 0L && seekable,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color(0xFFEC4899),
                        inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                    )
                )
                Text(formatDuration(durationMs), style = MaterialTheme.typography.labelMedium, color = Color.White)
            }

            if (durationMs > 0L && !seekable) {
                Text(
                    text = "This file has no seek index, so the bar can't jump through it.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.6f)
                )
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                item {
                    GlassCircle(onClick = onToggleLock, size = 40.dp) {
                        Icon(Icons.Filled.LockOpen, contentDescription = "Lock controls", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
                item {
                    GlassPill(onClick = { onSheet(PlayerSheet.SPEED) }) {
                        Icon(Icons.Outlined.Speed, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("${trimmed(speed)}x", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                }
                item {
                    GlassPill(onClick = { onSheet(PlayerSheet.FRAME_RATE) }) {
                        Text(frameRateLabel, style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                }
                item {
                    GlassPill(onClick = onCycleAspect) {
                        Icon(Icons.Outlined.AspectRatio, contentDescription = "Change screen zoom", tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(aspectLabel, style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                }
                item {
                    GlassCircle(onClick = { onSheet(PlayerSheet.AUDIO) }, size = 40.dp) {
                        Icon(Icons.Outlined.Audiotrack, contentDescription = "Audio tracks", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
                item {
                    GlassCircle(onClick = { onSheet(PlayerSheet.SUBTITLES) }, size = 40.dp, highlighted = subtitlesOn) {
                        Icon(
                            imageVector = if (subtitlesOn) Icons.Outlined.Subtitles else Icons.Outlined.ClosedCaption,
                            contentDescription = "Subtitles",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                item {
                    GlassPill(onClick = { onSheet(PlayerSheet.MORE) }) {
                        Icon(
                            imageVector = if (sleepMinutes > 0) Icons.Outlined.Timer else Icons.Outlined.Info,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (sleepMinutes > 0) formatDuration(sleepRemainingMs) else "More",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerSheetHost(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClick = onClose)
            .navigationBarsPadding(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            color = Color(0xF2141620),
            modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    GlassCircle(onClick = onClose, size = 32.dp) {
                        Text("✕", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(300.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item { content() }
                }
            }
        }
    }
}

@Composable
private fun OptionRow(title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) Color(0x337C5CFF) else Color(0x1AFFFFFF),
        border = BorderStroke(1.dp, if (selected) Color(0x887C5CFF) else Color(0x22FFFFFF)),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.6f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (selected) {
                Text("●", color = Color(0xFFEC4899), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun OptionGrid(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    val rows = options.chunked(4)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEachIndexed { rowIndex, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEachIndexed { colIndex, label ->
                    val index = rowIndex * 4 + colIndex
                    val selected = index == selectedIndex
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) Color(0x337C5CFF) else Color(0x1AFFFFFF),
                        border = BorderStroke(1.dp, if (selected) Color(0x887C5CFF) else Color(0x22FFFFFF)),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(index) }
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                        )
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SheetChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) Color(0x337C5CFF) else Color(0x1AFFFFFF),
        border = BorderStroke(1.dp, if (selected) Color(0x887C5CFF) else Color(0x22FFFFFF)),
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        )
    }
}

@Composable
private fun SheetEmpty(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.6f))
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.65f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = Color.White)
    }
}

@Composable
private fun HudCapsule(text: String) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color(0xAA141620))
            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = Color.White)
    }
}

@Composable
private fun GlassCircle(
    onClick: () -> Unit,
    size: androidx.compose.ui.unit.Dp = 40.dp,
    highlighted: Boolean = false,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (highlighted) Color(0x557C5CFF) else Color(0x5512141C))
            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
private fun GlassPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(CircleShape)
            .background(Color(0x5512141C))
            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

private val PlayerSheet.title: String
    get() = when (this) {
        PlayerSheet.SPEED -> "Playback speed"
        PlayerSheet.ASPECT -> "Aspect ratio"
        PlayerSheet.FRAME_RATE -> "Playback frame rate"
        PlayerSheet.AUDIO -> "Audio tracks"
        PlayerSheet.SUBTITLES -> "Subtitles"
        PlayerSheet.MORE -> "More"
        PlayerSheet.MORE_STATS -> "Playback information"
        PlayerSheet.NONE -> ""
    }

private fun audioTrackChoices(player: MediaPlayer): List<PlayerTrack> {
    val current = player.audioTrack
    return player.audioTracks.orEmpty().map { track ->
        PlayerTrack(
            id = track.id,
            label = track.name?.takeIf { it.isNotBlank() } ?: "Audio track ${track.id}",
            selected = track.id == current
        )
    }
}

private fun subtitleTrackChoices(player: MediaPlayer): List<PlayerTrack> {
    val current = player.spuTrack
    return player.spuTracks.orEmpty().map { track ->
        PlayerTrack(
            id = track.id,
            label = track.name?.takeIf { it.isNotBlank() } ?: "Subtitle ${track.id}",
            selected = track.id == current
        )
    }
}

private fun readStats(player: MediaPlayer): PlayerStats {
    val media = player.media
    val video = player.currentVideoTrack
    var audio: IMedia.AudioTrack? = null
    if (media != null) {
        for (index in 0 until media.trackCount) {
            val track = media.getTrack(index)
            if (track is IMedia.AudioTrack) {
                audio = track
                break
            }
        }
    }
    return PlayerStats(
        width = video?.width ?: 0,
        height = video?.height ?: 0,
        videoCodec = video?.codec?.takeIf { it.isNotBlank() } ?: "-",
        audioCodec = audio?.codec?.takeIf { it.isNotBlank() } ?: "-",
        sampleRate = audio?.rate ?: 0,
        channels = audio?.channels ?: 0,
        frameRate = if (video != null && video.frameRateDen > 0) video.frameRateNum.toFloat() / video.frameRateDen else 0f,
        // libVLC 3.x exposes no dropped-picture counter through the Android binding.
        droppedFrames = 0
    )
}

private fun VLCVideoLayout?.videoSurfaceView(): SurfaceView? {
    val layout = this ?: return null
    for (index in 0 until layout.childCount) {
        val child = layout.getChildAt(index)
        if (child is SurfaceView) return child
    }
    return null
}

private fun trimmed(value: Float): String =
    if (value == value.toInt().toFloat()) value.toInt().toString()
    else String.format("%.2f", value).trimEnd('0').trimEnd('.')

private fun subtitleDelayLabel(delayMs: Long): String =
    if (delayMs == 0L) "No delay" else "${if (delayMs > 0L) "+" else "-"}${trimmed(abs(delayMs) / 1000f)}s right now"

/** Average colour of the top and bottom edge of the frame at this position. */
private fun sampleEdgeColors(context: Context, uri: String, positionUs: Long): Pair<Color, Color>? = runCatching {
    val retriever = MediaMetadataRetriever()
    try {
        val parsed = Uri.parse(uri)
        if (parsed.scheme == "file" && !parsed.path.isNullOrBlank()) {
            retriever.setDataSource(parsed.path)
        } else {
            retriever.setDataSource(context, parsed)
        }
        val frame = if (Build.VERSION.SDK_INT >= 27) {
            retriever.getScaledFrameAtTime(positionUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 32, 18)
        } else {
            retriever.getFrameAtTime(positionUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?.let { Bitmap.createScaledBitmap(it, 32, 18, true) }
        } ?: return@runCatching null
        fun edgeColor(y: Int): Color {
            var red = 0L
            var green = 0L
            var blue = 0L
            for (x in 0 until frame.width) {
                val pixel = frame.getPixel(x, y)
                red += android.graphics.Color.red(pixel)
                green += android.graphics.Color.green(pixel)
                blue += android.graphics.Color.blue(pixel)
            }
            val count = frame.width.coerceAtLeast(1)
            return Color(android.graphics.Color.rgb((red / count).toInt(), (green / count).toInt(), (blue / count).toInt()))
        }
        edgeColor(0) to edgeColor(frame.height - 1)
    } finally {
        runCatching { retriever.release() }
    }
}.getOrNull()

private fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)

private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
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
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return@runCatching null
        context.contentResolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        "Pictures/MUVI/$name"
    } else {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "MUVI").apply { mkdirs() }
        val file = File(dir, name)
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        file.absolutePath
    }
}.getOrNull()
