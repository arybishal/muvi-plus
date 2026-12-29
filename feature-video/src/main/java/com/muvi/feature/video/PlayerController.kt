package com.muvi.feature.video

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.muvi.core.data.MediaRepository
import com.muvi.core.model.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.videolan.libvlc.interfaces.IVLCVout
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File

internal enum class AspectMode(
    val label: String,
    val scale: MediaPlayer.ScaleType,
    val ratio: String?
) {
    FIT("Fit", MediaPlayer.ScaleType.SURFACE_BEST_FIT, null),
    // Exact cover: best-fit rendering scaled up by coverScaleFactor() in
    // the UI layer until it covers the whole screen, overflow cropped,
    // no black bars and no distortion. (libVLC SURFACE_FIT_SCREEN left
    // black bars here because the native scale reset below clobbered
    // the cover scale libVLC computed.)
    COVER("Fill screen", MediaPlayer.ScaleType.SURFACE_BEST_FIT, null),
    STRETCH("Stretch", MediaPlayer.ScaleType.SURFACE_FILL, null),
    // Cover plus extra zoom, also applied in the UI layer.
    CROP("Zoom", MediaPlayer.ScaleType.SURFACE_BEST_FIT, null),
    WIDE("16:9", MediaPlayer.ScaleType.SURFACE_BEST_FIT, "16:9"),
    CLASSIC("4:3", MediaPlayer.ScaleType.SURFACE_BEST_FIT, "4:3")
}

internal enum class SubtitleStyle(val label: String) {
    WHITE("White"),
    YELLOW("Yellow"),
    BOXED("White on dark background")
}

internal data class PlayerTrack(val id: Int, val label: String, val selected: Boolean)

internal data class ChapterInfo(val index: Int, val name: String, val timeOffsetMs: Long)

internal data class PlayerStats(
    val width: Int = 0,
    val height: Int = 0,
    val videoCodec: String = "-",
    val audioCodec: String = "-",
    val sampleRate: Int = 0,
    val channels: Int = 0,
    /** -1 when the engine has not reported statistics yet. */
    val droppedFrames: Int = -1,
    val displayedFrames: Int = -1,
    val frameRate: Float = 0f,
    val inputBitrateKbps: Int = 0,
    val sarNum: Int = 1,
    val sarDen: Int = 1,
    val orientation: Int = 0
)

/**
 * Owns the libVLC instance, the media player and the video surface for one
 * player screen. It is a ViewModel, so playback survives recomposition and
 * rotation instead of dying with the composition.
 *
 * Black-after-pause fix (analysis report section 5.3):
 *  a) Video scale / aspect ratio / zoom are applied ONLY when they actually
 *     change ([applyVideoLayout] caches the last applied key). The old code
 *     re-applied them in AndroidView.update on every recomposition, and the
 *     500 ms position poll recomposed constantly, reconfiguring the video
 *     output while paused with no frame to repaint.
 *  b) The surface lifecycle is owned here through IVLCVout callbacks. If the
 *     surfaces were destroyed (backgrounding, PiP, stale hardware surface),
 *     play/resume detaches and re-attaches the layout before playing.
 *  c) The layout uses a TextureView (useTextureView = true), which composes
 *     and survives pause/overlay fades far better than a SurfaceView.
 *     Trade-off: a small extra copy in the render path, so very high
 *     bitrate 4K/HDR can cost a little more GPU than a direct SurfaceView.
 *  d) Play/pause toggles from player.isPlaying (engine truth), and a
 *     watchdog re-attaches the surface if playback runs with no video out
 *     for more than about a second after a resume.
 */
internal class PlayerController(
    private val appContext: Context,
    private val repository: MediaRepository,
    private val initialVideoId: String,
    private val resumePlayback: Boolean,
    backgroundPlaySetting: Boolean,
    subtitleSizeSetting: String
) : ViewModel() {

    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    // Survives onCleared so the final progress save still lands.
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    // ---- observable state -------------------------------------------------
    var item by mutableStateOf<VideoItem?>(null); private set
    var isExternalItem by mutableStateOf(false); private set
    var isLoading by mutableStateOf(true); private set
    var loadFailed by mutableStateOf(false); private set
    var queue by mutableStateOf<List<VideoItem>>(emptyList()); private set
    var queueIndex by mutableIntStateOf(0); private set
    var isPlaying by mutableStateOf(false); private set
    var positionMs by mutableLongStateOf(0L); private set
    var durationMs by mutableLongStateOf(0L); private set
    var bufferingPercent by mutableFloatStateOf(100f); private set
    var seekable by mutableStateOf(true); private set
    var speed by mutableFloatStateOf(1f); private set
    var aspect by mutableStateOf(
        runCatching { AspectMode.valueOf(prefs.getString(KEY_ASPECT, null) ?: "") }
            .getOrDefault(AspectMode.FIT)
    ); private set
    var zoom by mutableFloatStateOf(1f); private set
    var loopMode by mutableStateOf(QueueLoop.OFF); private set
    var sleepMinutes by mutableIntStateOf(0); private set
    var sleepRemainingMs by mutableLongStateOf(0L); private set
    var abStartMs by mutableLongStateOf(-1L); private set
    var abEndMs by mutableLongStateOf(-1L); private set
    var spuDelayMs by mutableLongStateOf(0L); private set
    var audioDelayMs by mutableLongStateOf(0L); private set
    var subtitleDisabled by mutableStateOf(false); private set
    var externalSubtitleName by mutableStateOf<String?>(null); private set
    var trackTick by mutableIntStateOf(0); private set
    var chapters by mutableStateOf<List<ChapterInfo>>(emptyList()); private set
    var stats by mutableStateOf(PlayerStats()); private set
    var surfacesAlive by mutableStateOf(false); private set
    var backgroundPlay by mutableStateOf(backgroundPlaySetting); private set
    var subtitleSize by mutableStateOf(subtitleSizeSetting); private set
    var subtitleStyle by mutableStateOf(
        runCatching { SubtitleStyle.valueOf(prefs.getString(KEY_SUB_STYLE, null) ?: "") }
            .getOrDefault(SubtitleStyle.WHITE)
    ); private set
    // Subtitle customization (persisted). Color is an 0xRRGGBB value; the
    // overlay renderer and the libVLC freetype renderer share these.
    var subtitleColor by mutableIntStateOf(prefs.getInt(KEY_SUB_COLOR, 0xFFFFFF)); private set
    var subtitleBgOpacity by mutableIntStateOf(prefs.getInt(KEY_SUB_BG, 0)); private set
    var subtitleOutline by mutableIntStateOf(prefs.getInt(KEY_SUB_OUTLINE, 4)); private set
    // Draggable subtitle position as a fraction of the screen (0..1), so it
    // stays sensible across rotation and aspect-ratio changes.
    var subtitlePosX by mutableFloatStateOf(prefs.getFloat(KEY_SUB_POS_X, 0.5f)); private set
    var subtitlePosY by mutableFloatStateOf(prefs.getFloat(KEY_SUB_POS_Y, 0.88f)); private set
    var subtitlePositionCustom by mutableStateOf(prefs.getBoolean(KEY_SUB_POS_CUSTOM, false)); private set
    /** Parsed SRT/VTT cues shown in the draggable overlay; empty = libVLC renders. */
    var overlayCues by mutableStateOf<List<SubtitleCue>>(emptyList()); private set
    var toastMessage by mutableStateOf<String?>(null); private set
    var toastCounter by mutableIntStateOf(0); private set

    // Equalizer state (persisted; applied through the engine equalizer API).
    var eqEnabled by mutableStateOf(prefs.getBoolean(KEY_EQ_ENABLED, false)); private set
    var eqPresetIndex by mutableIntStateOf(prefs.getInt(KEY_EQ_PRESET, -1)); private set
    var eqPreAmp by mutableFloatStateOf(prefs.getFloat(KEY_EQ_PREAMP, 0f)); private set
    var eqBands by mutableStateOf(loadEqBands()); private set
    // v1.0.24 extras (persisted)
    var audioBoost by mutableStateOf(prefs.getBoolean(KEY_BOOST, false)); private set
    var dialogueClear by mutableStateOf(prefs.getBoolean(KEY_DIALOGUE, false)); private set
    var nightMode by mutableStateOf(prefs.getBoolean(KEY_NIGHT, false)); private set
    var nightIntensity by mutableFloatStateOf(prefs.getFloat(KEY_NIGHT_INT, 0.45f)); private set
    var statsOverlay by mutableStateOf(prefs.getBoolean(KEY_STATS_OVERLAY, false)); private set
    var secondaryCues by mutableStateOf<List<SubtitleCue>>(emptyList()); private set
    var secondaryName by mutableStateOf<String?>(null); private set
    var autoNextCancelledFor by mutableStateOf<String?>(null)
    val hasNext: Boolean get() = nextQueueIndex(queueIndex, queue.size, loopMode) != null
    val nextTitle: String? get() = nextQueueIndex(queueIndex, queue.size, loopMode)?.let { queue.getOrNull(it)?.title }
    fun appContextForIntent(): Context = appContext
    @JvmName("setAudioBoostAction")
    fun setAudioBoost(on: Boolean) { audioBoost = on; prefs.edit().putBoolean(KEY_BOOST, on).apply(); applyBoost() }
    fun applyBoost() { runCatching { player.volume = if (audioBoost) 200 else 100 } }
    @JvmName("setDialogueClearAction")
    fun setDialogueClear(on: Boolean) {
        dialogueClear = on; prefs.edit().putBoolean(KEY_DIALOGUE, on).apply()
        if (on) applyNamedEqPreset("Dialogue") else if (eqEnabled) applyEqualizer()
    }
    @JvmName("setNightModeAction")
    fun setNightMode(on: Boolean) { nightMode = on; prefs.edit().putBoolean(KEY_NIGHT, on).apply() }
    @JvmName("setNightIntensityAction")
    fun setNightIntensity(v: Float) { nightIntensity = v.coerceIn(0.1f, 0.85f); prefs.edit().putFloat(KEY_NIGHT_INT, nightIntensity).apply() }
    @JvmName("setStatsOverlayAction")
    fun setStatsOverlay(on: Boolean) { statsOverlay = on; prefs.edit().putBoolean(KEY_STATS_OVERLAY, on).apply(); if (on) refreshStats() }
    fun setSecondaryCues(cues: List<SubtitleCue>, name: String?) { secondaryCues = cues; secondaryName = name }
    fun clearSecondary() { secondaryCues = emptyList(); secondaryName = null }
    /** Named EQ presets mapped onto however many bands the engine has. */
    fun applyNamedEqPreset(name: String) {
        val n = eqBands.size.coerceAtLeast(1)
        fun curve(vararg pts: Float): List<Float> = List(n) { i ->
            val f = if (n == 1) 0f else i.toFloat() / (n - 1) * (pts.size - 1)
            val lo = f.toInt().coerceIn(0, pts.size - 1); val hi = (lo + 1).coerceAtMost(pts.size - 1)
            pts[lo] + (pts[hi] - pts[lo]) * (f - lo)
        }
        eqBands = when (name) {
            "Movie" -> curve(6f, 4f, 0f, 2f, 5f)
            "Music" -> curve(5f, 2f, -1f, 2f, 6f)
            "Dialogue" -> curve(-4f, 0f, 6f, 5f, 0f)
            else -> curve(0f, 0f, 0f, 0f, 0f)
        }
        eqPreAmp = if (name == "Flat") 0f else 2f
        eqEnabled = true; eqPresetIndex = -1; persistEq(); applyEqualizer()
    }

    val eqPresetNames: List<String> by lazy {
        runCatching {
            (0 until MediaPlayer.Equalizer.getPresetCount()).map { index ->
                MediaPlayer.Equalizer.getPresetName(index) ?: "Preset ${index + 1}"
            }
        }.getOrDefault(emptyList())
    }
    val eqBandFrequencies: List<Float> by lazy {
        runCatching {
            (0 until MediaPlayer.Equalizer.getBandCount()).map { index ->
                MediaPlayer.Equalizer.getBandFrequency(index)
            }
        }.getOrDefault(emptyList())
    }

    // ---- engine -----------------------------------------------------------
    private val libVlc = LibVLC(
        appContext,
        arrayListOf(
            "--no-video-title-show",
            // Sidecar subtitle auto-detection ON (the old build disabled it).
            "--sub-autodetect-file",
            "--audio-time-stretch",
            "--network-caching=3000",
            "--file-caching=1000",
            "--freetype-rel-fontsize=${subtitleSizeToRelFontSize(subtitleSizeSetting)}"
        ).apply { addAll(subtitleStyleOptions()) }
    )
    private val player = MediaPlayer(libVlc)
    private var openDescriptor: ParcelFileDescriptor? = null
    private var equalizer: MediaPlayer.Equalizer? = null

    private var layoutRef: VLCVideoLayout? = null
    private var viewsAttached = false
    private var voutLost = false
    private var appliedLayoutKey: String? = null
    private var watchdogJob: Job? = null
    private var sleepJob: Job? = null
    private var resumeOnReturn = false
    private var inBackground = false
    private var lastProgressSaveAt = 0L
    private var pendingSidecar: File? = null
    /** Recovery stage for the current item: 0 normal, 1 software, 2 cache-copy file. */
    private var playbackAttempt = 0
    private var attemptItemId: String? = null
    private var currentSoftwareDecode = false
    private var cacheCopyJob: Job? = null
    private var pendingTrackRestore: Pair<Int, Int>? = null
    private var released = false

    private val mediaSession = MediaSession(appContext, "MuviPlayer")
    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val actionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_TOGGLE -> togglePlay()
                ACTION_NEXT -> playNext()
                ACTION_PREVIOUS -> playPrevious()
                ACTION_STOP -> {
                    pause()
                    cancelNotification()
                }
            }
        }
    }

    private val voutCallback = object : IVLCVout.Callback {
        override fun onSurfacesCreated(vout: IVLCVout) {
            mainHandler.post {
                surfacesAlive = true
                voutLost = false
                // Re-applying scale/aspect reconfigures the video output
                // and freezes the picture for a moment on resume. Only
                // non-default aspects need it after surface recreation;
                // Fit (default) is already correct.
                if (aspect != AspectMode.FIT) {
                    appliedLayoutKey = null
                    applyVideoLayout()
                }
                refreshStats()
                refreshChapters()
            }
        }

        override fun onSurfacesDestroyed(vout: IVLCVout) {
            mainHandler.post {
                surfacesAlive = false
                if (viewsAttached) voutLost = true
            }
        }
    }

    init {
        createNotificationChannel()
        mediaSession.setCallback(object : MediaSession.Callback() {
            override fun onPlay() = play()
            override fun onPause() = pause()
            override fun onSeekTo(pos: Long) = seekTo(pos)
            override fun onSkipToNext() = playNext()
            override fun onSkipToPrevious() = playPrevious()
            override fun onStop() {
                pause()
                cancelNotification()
            }
        })
        mediaSession.isActive = true
        registerActionReceiver()
        player.getVLCVout().addCallback(voutCallback)
        player.setEventListener { event -> onPlayerEvent(event) }
        if (eqEnabled) applyEqualizer()
        applyBoost()
        startPositionPoll()
        viewModelScope.launch { loadInitial() }
    }

    // ---- loading / queue ----------------------------------------------------

    private suspend fun loadInitial() {
        val fromDb = runCatching { repository.video(initialVideoId) }.getOrNull()
        val first = when {
            fromDb != null -> fromDb
            isExternalVideoUri(initialVideoId) -> externalItem(initialVideoId)
            else -> null
        }
        if (first == null) {
            isLoading = false
            loadFailed = true
            toast("This video could not be found")
            return
        }
        isExternalItem = fromDb == null
        item = first
        queue = listOf(first)
        queueIndex = 0
        isLoading = false
        // Resume only for library items; an external URI has no saved position.
        val startPos = if (resumePlayback && !isExternalItem) resumePositionOf(first) else 0L
        openMedia(first, startPos, autoplay = true)
        if (!isExternalItem) buildQueue(first)
    }

    private fun externalItem(uriString: String): VideoItem {
        val uri = Uri.parse(uriString)
        val displayName = if (uri.scheme == "content") queryDisplayName(uri) else null
        val title = displayName?.substringBeforeLast('.', displayName)?.takeIf { it.isNotBlank() }
            ?: externalVideoTitle(uriString)
        return VideoItem(id = uriString, title = title, uri = uriString)
    }

    private fun resumePositionOf(video: VideoItem): Long {
        val pos = video.positionMs
        if (pos < 5_000L) return 0L
        // Finished (or nearly) last time: start again from the beginning.
        if (video.durationMs > 0L && pos > video.durationMs - 10_000L) return 0L
        return pos
    }

    /**
     * Queue = the video playlist this item belongs to, else other videos in
     * the same folder (the usual "next episode" case), else just this item.
     */
    private suspend fun buildQueue(first: VideoItem) {
        val found = runCatching {
            var result: List<VideoItem>? = null
            for (playlist in repository.videoPlaylists()) {
                val items = repository.videoPlaylistItems(playlist.id)
                if (items.any { it.id == first.id }) {
                    result = items
                    break
                }
            }
            if (result == null && first.folder.isNotBlank()) {
                val siblings = repository.videos()
                    .filter { it.folder == first.folder }
                    .sortedBy { it.title.lowercase() }
                if (siblings.size > 1) result = siblings
            }
            result
        }.getOrNull()
        // Only adopt the queue if the user has not already moved on.
        if (found != null && found.size > 1 && item?.id == first.id) {
            queue = found
            queueIndex = found.indexOfFirst { it.id == first.id }.coerceAtLeast(0)
        }
    }

    private fun openMedia(
        video: VideoItem,
        startPosMs: Long,
        autoplay: Boolean,
        softwareDecode: Boolean = false,
        localFile: File? = null,
    ) {
        currentSoftwareDecode = softwareDecode
        if (attemptItemId != video.id) { attemptItemId = video.id; playbackAttempt = 0 }
        val uri = Uri.parse(video.uri)
        if (uri.scheme == "content") {
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        // Prefer a real, seekable file path. Downloaded/merged MP4s keep their
        // moov index at the end; through a MediaStore descriptor (FUSE/pipe,
        // not reliably seekable) the engine cannot reach it and errors out,
        // while camera/progressive files (index first) play fine that way.
        val realFile = localFile?.takeIf { it.isFile && it.length() > 0L }
            ?: if (uri.scheme == "content") {
                queryDataPath(uri)?.let(::File)?.takeIf { it.isFile && it.canRead() && it.length() > 0L }
            } else if (uri.scheme == "file") {
                uri.path?.let(::File)?.takeIf { it.isFile && it.length() > 0L }
            } else {
                null
            }
        val descriptor = if (realFile == null && uri.scheme == "content") {
            runCatching { appContext.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
        } else {
            null
        }
        android.util.Log.i(
            "MuviPlayer",
            "open attempt=$playbackAttempt sw=$softwareDecode uri=${video.uri} " +
                "realFile=${realFile?.absolutePath} size=${realFile?.length()} " +
                "fd=${descriptor != null} fdSize=${runCatching { descriptor?.statSize }.getOrNull()}",
        )
        // Draggable-overlay subtitles: parse a sidecar .srt/.vtt next to the
        // video ourselves. Keep existing cues on reloads of the same item
        // (style changes reopen the media and must not lose the overlay).
        if (overlayCues.isEmpty()) {
            val sidecar = findSidecarSubtitle(uri)
                ?.takeIf { it.extension.lowercase() in listOf("srt", "vtt") }
            val parsed = sidecar?.let { file ->
                runCatching { SubtitleCues.parse(file.readText()) }.getOrDefault(emptyList())
            }.orEmpty()
            if (parsed.isNotEmpty()) {
                overlayCues = parsed
                externalSubtitleName = sidecar?.name
            }
        }
        val media = when {
            realFile != null -> Media(libVlc, Uri.fromFile(realFile))
            descriptor != null -> Media(libVlc, descriptor.fileDescriptor)
            else -> Media(libVlc, uri)
        }
        // Hardware first; software retry (see EncounteredError) for codecs the phone's HW
        // decoder rejects (AV1/VP9-in-MP4 downloads black-screened instead of playing).
        media.setHWDecoderEnabled(!softwareDecode, false)
        if (softwareDecode) media.addOption(":codec=avcodec")
        if (startPosMs > 0L) media.addOption(":start-time=${startPosMs / 1000.0}")
        if (!autoplay) media.addOption(":start-paused")
        // When we parsed a sidecar SRT/VTT ourselves, the overlay shows it;
        // stop libVLC auto-detecting the same file and drawing it twice.
        media.addOption(if (overlayCues.isNotEmpty()) ":sub-autodetect-file=0" else ":sub-autodetect-file=1")
        media.addOption(":freetype-rel-fontsize=${subtitleSizeToRelFontSize(subtitleSize)}")
        subtitleStyleOptions().forEach { option ->
            media.addOption(":" + option.removePrefix("--"))
        }
        // Sidecar subtitles: file:// media is covered by auto-detection, but
        // descriptor-backed content:// media has no path to scan, so look for
        // a sibling .srt/.ass/.vtt ourselves and add it as a slave.
        pendingSidecar = if (realFile == null && descriptor != null) findSidecarSubtitle(uri) else null

        runCatching { openDescriptor?.close() }
        openDescriptor = descriptor
        player.media = media
        media.release()

        positionMs = startPosMs
        durationMs = video.durationMs.coerceAtLeast(0L)
        bufferingPercent = 0f
        chapters = emptyList()
        stats = PlayerStats()
        trackTick++
        player.rate = speed
        player.play()
        isPlaying = autoplay
        if (autoplay) startWatchdog()
        updateMediaSession()
        if (inBackground && backgroundPlay) showNotification()
    }

    /**
     * Last-resort recovery: stream the content into app cache and play that
     * real seekable file. Removes descriptor seekability, MediaStore path
     * and special-character filename variables in one step.
     */
    private fun copyToCacheAndPlay(video: VideoItem) {
        cacheCopyJob?.cancel()
        toast("Preparing this file for playback...")
        cacheCopyJob = viewModelScope.launch(Dispatchers.IO) {
            val uri = Uri.parse(video.uri)
            val ext = (queryDisplayName(uri) ?: video.title)
                .substringAfterLast('.', "mp4").lowercase()
                .filter { it.isLetterOrDigit() }.take(5).ifBlank { "mp4" }
            val dir = File(appContext.cacheDir, "playback").apply { mkdirs() }
            val target = File(dir, "muvi-${video.id.hashCode().toUInt()}.$ext")
            val expected = querySize(uri)
            val copied = runCatching {
                if (target.isFile && target.length() > 0L &&
                    (expected <= 0L || target.length() == expected)
                ) {
                    true
                } else {
                    val tmp = File(dir, target.name + ".part")
                    appContext.contentResolver.openInputStream(uri)?.use { input ->
                        tmp.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("no input stream")
                    if (tmp.length() <= 0L) error("empty copy")
                    tmp.renameTo(target) || run { tmp.copyTo(target, overwrite = true); tmp.delete(); true }
                }
            }.getOrDefault(false)
            android.util.Log.i("MuviPlayer", "cache copy ok=$copied size=${target.length()} expected=$expected")
            mainHandler.post {
                if (released || item?.id != video.id) return@post
                if (copied) {
                    openMedia(video, positionMs, autoplay = true, softwareDecode = true, localFile = target)
                } else {
                    isPlaying = false
                    toast("This file could not be played (could not read the file)")
                    updateMediaSession()
                }
            }
        }
    }

    private fun querySize(uri: Uri): Long = runCatching {
        appContext.contentResolver.query(
            uri, arrayOf(OpenableColumns.SIZE), null, null, null
        )?.use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else -1L } ?: -1L
    }.getOrDefault(-1L)

    private fun findSidecarSubtitle(uri: Uri): File? {
        val path = queryDataPath(uri) ?: return null
        val videoFile = File(path)
        val directory = videoFile.parentFile ?: return null
        val baseName = videoFile.name.substringBeforeLast('.', videoFile.name)
        val extensions = listOf("srt", "ass", "ssa", "vtt", "sub")
        val candidates = runCatching { directory.listFiles() }.getOrNull().orEmpty()
            .filter { file ->
                file.isFile &&
                    file.name.substringAfterLast('.', "").lowercase() in extensions &&
                    file.name.lowercase().startsWith(baseName.lowercase())
            }
            .sortedBy { it.name.length }
        return candidates.firstOrNull()
    }

    private fun queryDataPath(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(
            uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    }.getOrNull()

    private fun openQueueIndex(index: Int) {
        val target = queue.getOrNull(index) ?: return
        saveProgress()
        queueIndex = index
        item = target
        isExternalItem = false
        resetPerItem()
        val startPos = if (resumePlayback) resumePositionOf(target) else 0L
        openMedia(target, startPos, autoplay = true)
    }

    private fun resetPerItem() {
        zoom = 1f
        applyVideoLayout()
        spuDelayMs = 0L
        audioDelayMs = 0L
        player.setSpuDelay(0L)
        player.setAudioDelay(0L)
        subtitleDisabled = false
        externalSubtitleName = null
        overlayCues = emptyList()
        abStartMs = -1L
        abEndMs = -1L
        pendingTrackRestore = null
    }

    fun playNext() {
        val next = nextQueueIndex(queueIndex, queue.size, loopMode)
        if (next != null) openQueueIndex(next) else toast("No next video")
    }

    fun playPrevious() {
        // Like other players: Previous first restarts the current video.
        if (positionMs > 3_000L) {
            seekTo(0L)
            return
        }
        val previous = previousQueueIndex(queueIndex, queue.size, loopMode)
        if (previous != null) openQueueIndex(previous) else seekTo(0L)
    }

    fun playQueueItem(index: Int) {
        if (index != queueIndex) openQueueIndex(index)
    }

    private fun handleEndReached() {
        isPlaying = false
        saveProgress()
        when {
            loopMode == QueueLoop.ONE -> {
                seekTo(0L)
                play()
            }
            else -> {
                val next = nextQueueIndex(queueIndex, queue.size, loopMode)
                if (next != null) {
                    openQueueIndex(next)
                } else {
                    positionMs = durationMs
                    if (inBackground) cancelNotification()
                    updateMediaSession()
                }
            }
        }
    }

    // ---- surface lifecycle (bug fix) ----------------------------------------

    /** Called from AndroidView factory when the layout view is created. */
    fun attachLayout(layout: VLCVideoLayout) {
        if (layoutRef === layout && viewsAttached && surfacesAlive) return
        layoutRef = layout
        forceAttach()
    }

    /**
     * Called from AndroidView.update on EVERY recomposition (the position
     * poll recomposes several times a second). This must be a no-op unless
     * the layout view itself changed: re-applying scale/aspect here was the
     * root cause of the black-after-pause bug.
     */
    private var lastLayoutSize: Pair<Int, Int>? = null

    fun onLayoutUpdated(layout: VLCVideoLayout) {
        if (layoutRef !== layout) {
            attachLayout(layout)
            return
        }
        // Rotation/resize: the surface size changed, so scale/aspect (Fit,
        // Fill screen cover, Zoom) must be recomputed for the new size.
        val size = layout.width to layout.height
        if (size.first > 0 && size.second > 0 && size != lastLayoutSize) {
            lastLayoutSize = size
            appliedLayoutKey = null
            applyVideoLayout()
        }
    }

    /** Called from AndroidView onRelease when the layout leaves composition. */
    fun detachLayout(layout: VLCVideoLayout) {
        if (layoutRef !== layout) return
        layoutRef = null
        detachViews()
    }

    private fun forceAttach() {
        val layout = layoutRef ?: return
        runCatching {
            if (viewsAttached) player.detachViews()
            // TextureView: composes correctly and survives pause/overlay
            // fades; see the class doc for the small GPU trade-off.
            player.attachViews(layout, null, true, true)
            viewsAttached = true
            voutLost = false
            appliedLayoutKey = null
            applyVideoLayout()
        }
    }

    private fun detachViews() {
        if (!viewsAttached) return
        runCatching { player.detachViews() }
        viewsAttached = false
        surfacesAlive = false
    }

    /**
     * Apply scale/aspect/zoom to the engine ONLY when the combination
     * actually changed since the last application.
     */
    private fun applyVideoLayout() {
        // Pinch zoom and Fill/Zoom cover are graphics-layer scales in the
        // UI, so the engine layout only depends on the aspect mode (and,
        // for Stretch, the surface size).
        val layoutW = layoutRef?.width?.takeIf { it > 0 }
            ?: appContext.resources.displayMetrics.widthPixels
        val layoutH = layoutRef?.height?.takeIf { it > 0 }
            ?: appContext.resources.displayMetrics.heightPixels
        val key = if (aspect == AspectMode.STRETCH) {
            "${aspect.name}|${layoutW}x$layoutH"
        } else {
            aspect.name
        }
        if (key == appliedLayoutKey) return
        appliedLayoutKey = key
        runCatching {
            player.setVideoScale(aspect.scale)
            player.aspectRatio = when (aspect) {
                // Stretch: force display aspect to the screen ratio.
                // (Previously aspect.ratio was null here, which undid the
                // stretch libVLC had just applied.)
                AspectMode.STRETCH -> "$layoutW:$layoutH"
                else -> aspect.ratio
            }
            // 0 = fit to window. Fill/Zoom cover is NOT done here: the
            // old code relied on SURFACE_FIT_SCREEN and then reset this
            // scale to 0, clobbering libVLC's cover scale and leaving
            // black bars. Cover is now a UI graphics-layer scale.
            player.scale = 0f
        }
    }


    @JvmName("setAspectAction")
    fun setAspect(mode: AspectMode) {
        aspect = mode
        zoom = 1f
        runCatching { prefs.edit().putString(KEY_ASPECT, mode.name).apply() }
        applyVideoLayout()
    }

    /** Tap cycles directly: Fit -> Fill screen -> Zoom -> Stretch -> 16:9 -> 4:3. */
    fun cycleAspect(): AspectMode {
        val order = listOf(
            AspectMode.FIT, AspectMode.COVER, AspectMode.CROP,
            AspectMode.STRETCH, AspectMode.WIDE, AspectMode.CLASSIC,
        )
        val next = order[(order.indexOf(aspect) + 1) % order.size]
        setAspect(next)
        return next
    }


    @JvmName("setZoomAction")
    fun setZoom(value: Float) {
        // Applied as a graphics-layer scale in the UI (multiplied with
        // the Fill/Zoom cover factor), not as a native libVLC scale:
        // native scale is absolute pixels, so pinch zoom jumped instead
        // of zooming relative to the fitted size.
        zoom = value.coerceIn(1f, 3f)
    }

    /** Re-attach if playback is running but the video output is gone. */
    private fun startWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = viewModelScope.launch {
            repeat(3) {
                delay(1_100L)
                if (released || !player.isPlaying) return@launch
                val layout = layoutRef ?: return@launch
                // Engine truth only: detach/re-attach while playing
                // freezes video (audio continues) until the new surface
                // gets frames. The surfacesAlive flag can lag/stale, so
                // it must never trigger a re-attach by itself.
                val attached = runCatching { player.getVLCVout().areViewsAttached() }
                    .getOrDefault(true)
                if (!attached) {
                    layoutRef = layout
                    forceAttach()
                } else {
                    return@launch
                }
            }
        }
    }

    /** True only when the engine really has no views attached. */
    private fun viewsDetachedFromEngine(): Boolean =
        !viewsAttached ||
            !runCatching { player.getVLCVout().areViewsAttached() }.getOrDefault(true)

    // ---- transport ------------------------------------------------------------

    /** Toggle from engine truth, not from possibly stale UI state. */
    fun togglePlay() {
        if (player.isPlaying) pause() else play()
    }

    fun play() {
        if (layoutRef != null && viewsDetachedFromEngine()) {
            // Views really are detached (backgrounded): rebind before
            // playing. A normal pause keeps decoder + surface alive, so
            // resume is instant with no freeze/black frame.
            forceAttach()
        }
        player.play()
        isPlaying = true
        startWatchdog()
        updateMediaSession()
        if (inBackground && backgroundPlay) showNotification()
    }

    fun pause() {
        player.pause()
        isPlaying = false
        saveProgress()
        updateMediaSession()
        if (inBackground && backgroundPlay) showNotification()
    }

    fun seekTo(targetMs: Long) {
        val target = clampSeekTarget(targetMs, durationMs)
        player.setTime(target)
        positionMs = target
        if (!player.isPlaying && layoutRef != null && viewsDetachedFromEngine()) {
            // Seeking while paused must show the seeked frame.
            forceAttach()
        }
        updateMediaSession()
    }

    fun seekBy(deltaMs: Long) {
        // Base on the optimistic UI position so rapid double-taps add up
        // even before the engine reports the new time.
        seekTo(positionMs + deltaMs)
    }

    fun stepFrame(direction: Int) {
        if (player.isPlaying) pause()
        val fps = stats.frameRate.takeIf { it > 0.5f } ?: 30f
        val step = (1000f / fps).toLong().coerceAtLeast(16L) * direction
        seekTo(positionMs + step)
    }


    @JvmName("setSpeedAction")
    fun setSpeed(value: Float) {
        speed = value
        player.rate = value
        updateMediaSession()
    }

    /** Long-press temporary rate; restores the chosen speed on release. */
    fun setHoldRate(active: Boolean) {
        player.rate = if (active) 2f else speed
    }

    fun cycleLoopMode(): QueueLoop {
        loopMode = when (loopMode) {
            QueueLoop.OFF -> QueueLoop.ONE
            QueueLoop.ONE -> QueueLoop.ALL
            QueueLoop.ALL -> QueueLoop.OFF
        }
        return loopMode
    }

    /** A-B repeat button: set A, then B, then clear. Returns a HUD message. */
    fun toggleAbRepeat(): String = when {
        abStartMs < 0L -> {
            abStartMs = positionMs
            "A set at ${formatPlayerTime(abStartMs)}"
        }
        abEndMs < 0L -> {
            if (positionMs > abStartMs) {
                abEndMs = positionMs
                seekTo(abStartMs)
                "A-B repeat on"
            } else {
                "Point B must come after point A"
            }
        }
        else -> {
            abStartMs = -1L
            abEndMs = -1L
            "A-B repeat off"
        }
    }


    @JvmName("setSleepMinutesAction")
    fun setSleepMinutes(minutes: Int) {
        sleepMinutes = minutes
        sleepJob?.cancel()
        sleepRemainingMs = minutes * 60_000L
        if (minutes <= 0) return
        sleepJob = viewModelScope.launch {
            while (sleepRemainingMs > 0L) {
                delay(1_000L)
                sleepRemainingMs -= 1_000L
            }
            sleepMinutes = 0
            pause()
            toast("Sleep timer finished")
        }
    }

    // ---- tracks, delays, subtitles ---------------------------------------------

    fun audioTracks(): List<PlayerTrack> {
        val current = player.audioTrack
        return player.audioTracks.orEmpty().map { track ->
            PlayerTrack(
                id = track.id,
                label = track.name?.takeIf { it.isNotBlank() } ?: "Audio track ${track.id}",
                selected = track.id == current
            )
        }
    }

    fun subtitleTracks(): List<PlayerTrack> {
        val current = player.spuTrack
        return player.spuTracks.orEmpty().map { track ->
            PlayerTrack(
                id = track.id,
                label = track.name?.takeIf { it.isNotBlank() } ?: "Subtitle ${track.id}",
                selected = track.id == current
            )
        }
    }

    fun selectAudioTrack(id: Int) {
        player.setAudioTrack(id)
        trackTick++
    }

    fun selectSubtitleTrack(id: Int) {
        // Choosing an embedded track (or Off) replaces the overlay cues.
        overlayCues = emptyList()
        if (id < 0) {
            subtitleDisabled = true
            player.setSpuTrack(-1)
        } else {
            subtitleDisabled = false
            player.setSpuTrack(id)
        }
        trackTick++
    }

    fun addExternalSubtitle(uri: Uri, displayName: String): Boolean {
        // SRT/VTT: parse into the draggable overlay and silence libVLC's own
        // subtitle rendering so the text is not drawn twice.
        val parsed = runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                SubtitleCues.parse(input.readBytes().decodeToString())
            }
        }.getOrNull().orEmpty()
        if (parsed.isNotEmpty()) {
            overlayCues = parsed
            externalSubtitleName = displayName
            subtitleDisabled = false
            runCatching { player.setSpuTrack(-1) }
            trackTick++
            return true
        }
        overlayCues = emptyList()
        val added = runCatching {
            player.addSlave(IMedia.Slave.Type.Subtitle, uri, true)
        }.getOrDefault(false)
        if (added) {
            externalSubtitleName = displayName
            subtitleDisabled = false
        }
        trackTick++
        return added
    }

    fun addSecondarySubtitle(uri: Uri, displayName: String): Boolean {
        val parsed = runCatching {
            appContext.contentResolver.openInputStream(uri)?.use {
                SubtitleCues.parse(it.readBytes().decodeToString())
            }
        }.getOrNull().orEmpty()
        if (parsed.isEmpty()) return false
        setSecondaryCues(parsed, displayName)
        return true
    }

    fun adjustSubtitleDelay(deltaMs: Long) {
        spuDelayMs = (spuDelayMs + deltaMs).coerceIn(-60_000L, 60_000L)
        player.setSpuDelay(spuDelayMs * 1000L)
    }

    fun resetSubtitleDelay() {
        spuDelayMs = 0L
        player.setSpuDelay(0L)
    }

    fun adjustAudioDelay(deltaMs: Long) {
        audioDelayMs = (audioDelayMs + deltaMs).coerceIn(-60_000L, 60_000L)
        player.setAudioDelay(audioDelayMs * 1000L)
    }

    fun resetAudioDelay() {
        audioDelayMs = 0L
        player.setAudioDelay(0L)
    }


    @JvmName("setSubtitleSizeAction")
    fun setSubtitleSize(size: String) {
        if (size == subtitleSize) return
        subtitleSize = size
        if (overlayCues.isEmpty()) reloadPreservingPosition()
    }

    fun syncSubtitleSizeFromSettings(size: String) {
        if (size != subtitleSize) setSubtitleSize(size)
    }


    @JvmName("setSubtitleStyleAction")
    fun setSubtitleStyle(style: SubtitleStyle) {
        subtitleStyle = style
        when (style) {
            SubtitleStyle.WHITE -> { subtitleColor = 0xFFFFFF; subtitleBgOpacity = 0; subtitleOutline = 4 }
            SubtitleStyle.YELLOW -> { subtitleColor = 0xFFFF00; subtitleBgOpacity = 0; subtitleOutline = 4 }
            SubtitleStyle.BOXED -> { subtitleColor = 0xFFFFFF; subtitleBgOpacity = 160; subtitleOutline = 0 }
        }
        persistSubtitleCustomization()
        if (overlayCues.isEmpty()) reloadPreservingPosition()
    }

    @JvmName("setSubtitleColorAction")
    fun setSubtitleColor(color: Int) {
        subtitleColor = color
        persistSubtitleCustomization()
        if (overlayCues.isEmpty()) reloadPreservingPosition()
    }

    @JvmName("setSubtitleBgOpacityAction")
    fun setSubtitleBgOpacity(opacity: Int) {
        subtitleBgOpacity = opacity.coerceIn(0, 255)
        persistSubtitleCustomization()
        if (overlayCues.isEmpty()) reloadPreservingPosition()
    }

    @JvmName("setSubtitleOutlineAction")
    fun setSubtitleOutline(thickness: Int) {
        subtitleOutline = thickness.coerceIn(0, 8)
        persistSubtitleCustomization()
        if (overlayCues.isEmpty()) reloadPreservingPosition()
    }

    /** Live drag update (overlay follows instantly; nothing persisted yet). */
    fun moveSubtitle(xFraction: Float, yFraction: Float) {
        subtitlePosX = xFraction.coerceIn(0.05f, 0.95f)
        subtitlePosY = yFraction.coerceIn(0.08f, 0.92f)
        subtitlePositionCustom = true
    }

    /** Drag finished: persist. Embedded tracks get the new vertical margin. */
    fun commitSubtitlePosition() {
        prefs.edit()
            .putFloat(KEY_SUB_POS_X, subtitlePosX)
            .putFloat(KEY_SUB_POS_Y, subtitlePosY)
            .putBoolean(KEY_SUB_POS_CUSTOM, true)
            .apply()
        if (overlayCues.isEmpty()) reloadPreservingPosition()
    }

    fun resetSubtitleCustomization() {
        subtitleColor = 0xFFFFFF
        subtitleBgOpacity = 0
        subtitleOutline = 4
        subtitlePosX = 0.5f
        subtitlePosY = 0.88f
        subtitlePositionCustom = false
        subtitleStyle = SubtitleStyle.WHITE
        persistSubtitleCustomization()
        prefs.edit()
            .putFloat(KEY_SUB_POS_X, 0.5f)
            .putFloat(KEY_SUB_POS_Y, 0.88f)
            .putBoolean(KEY_SUB_POS_CUSTOM, false)
            .apply()
        if (overlayCues.isEmpty()) reloadPreservingPosition()
    }

    private fun persistSubtitleCustomization() {
        prefs.edit()
            .putString(KEY_SUB_STYLE, subtitleStyle.name)
            .putInt(KEY_SUB_COLOR, subtitleColor)
            .putInt(KEY_SUB_BG, subtitleBgOpacity)
            .putInt(KEY_SUB_OUTLINE, subtitleOutline)
            .apply()
    }

    /**
     * Subtitle size/style are renderer options, so applying them mid-playback
     * means reopening the same media at the same position with the same
     * audio/subtitle tracks restored.
     */
    private fun reloadPreservingPosition() {
        val current = item ?: return
        val wasPlaying = player.isPlaying
        pendingTrackRestore = player.audioTrack to player.spuTrack
        openMedia(current, positionMs, autoplay = wasPlaying, softwareDecode = currentSoftwareDecode)
        player.rate = speed
        player.setSpuDelay(spuDelayMs * 1000L)
        player.setAudioDelay(audioDelayMs * 1000L)
    }

    private fun subtitleStyleOptions(): List<String> {
        val options = mutableListOf(
            "--freetype-color=$subtitleColor",
            "--freetype-background-color=0",
            "--freetype-background-opacity=$subtitleBgOpacity",
            "--freetype-outline-thickness=$subtitleOutline"
        )
        // Dragged position for embedded tracks: libVLC can only shift
        // subtitles vertically (--sub-margin, px from the bottom on a
        // 1080p reference). Sideways placement needs the overlay renderer.
        // Always set a safe bottom margin: with no margin libVLC renders
        // at the video's bottom edge, which Fill/fullscreen cropping
        // pushes below the visible screen.
        val marginPx = subtitleMarginPx(subtitlePosY)
        options += "--sub-margin=$marginPx"
        return options
    }

    // ---- chapters / stats -------------------------------------------------------

    fun refreshChapters() {
        chapters = runCatching {
            player.getChapters(-1)?.mapIndexed { index, chapter ->
                ChapterInfo(
                    index = index,
                    name = chapter.name?.takeIf { it.isNotBlank() } ?: "Chapter ${index + 1}",
                    timeOffsetMs = chapter.timeOffset
                )
            }.orEmpty()
        }.getOrDefault(emptyList())
    }

    fun selectChapter(chapter: ChapterInfo) {
        seekTo(chapter.timeOffsetMs)
    }

    fun refreshStats() {
        stats = readStats()
    }

    private fun readStats(): PlayerStats {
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
        val engineStats = runCatching { media?.stats }.getOrNull()
        return PlayerStats(
            width = video?.width ?: 0,
            height = video?.height ?: 0,
            videoCodec = video?.codec?.takeIf { it.isNotBlank() } ?: "-",
            audioCodec = audio?.codec?.takeIf { it.isNotBlank() } ?: "-",
            sampleRate = audio?.rate ?: 0,
            channels = audio?.channels ?: 0,
            droppedFrames = engineStats?.lostPictures ?: -1,
            displayedFrames = engineStats?.displayedPictures ?: -1,
            frameRate = if (video != null && video.frameRateDen > 0) {
                video.frameRateNum.toFloat() / video.frameRateDen
            } else {
                0f
            },
            inputBitrateKbps = ((engineStats?.inputBitrate ?: 0f) * 8f / 1000f).toInt(),
            sarNum = video?.sarNum ?: 1,
            sarDen = video?.sarDen ?: 1,
            orientation = video?.orientation ?: 0
        )
    }

    // ---- equalizer ---------------------------------------------------------------

    private fun loadEqBands(): List<Float> {
        val saved = prefs.getString(KEY_EQ_BANDS, null)
            ?.split(",")
            ?.mapNotNull { it.toFloatOrNull() }
            .orEmpty()
        val count = runCatching { MediaPlayer.Equalizer.getBandCount() }.getOrDefault(10)
        return List(count) { index -> saved.getOrElse(index) { 0f } }
    }


    @JvmName("setEqEnabledAction")
    fun setEqEnabled(enabled: Boolean) {
        eqEnabled = enabled
        prefs.edit().putBoolean(KEY_EQ_ENABLED, enabled).apply()
        applyEqualizer()
    }

    fun selectEqPreset(index: Int) {
        val preset = runCatching { MediaPlayer.Equalizer.createFromPreset(index) }.getOrNull()
            ?: return
        eqPresetIndex = index
        eqPreAmp = runCatching { preset.preAmp }.getOrDefault(0f)
        eqBands = eqBands.indices.map { band ->
            runCatching { preset.getAmp(band) }.getOrDefault(0f)
        }
        if (!eqEnabled) eqEnabled = true
        persistEq()
        applyEqualizer()
    }

    /** Live-update one band while its slider moves; persist on release. */
    fun setEqBand(index: Int, value: Float, persist: Boolean) {
        eqBands = eqBands.toMutableList().also { bands ->
            if (index in bands.indices) bands[index] = value.coerceIn(-20f, 20f)
        }
        eqPresetIndex = -1
        if (persist) persistEq()
        if (eqEnabled) applyEqualizer()
        applyBoost()
    }

    fun setEqPreAmp(value: Float, persist: Boolean) {
        eqPreAmp = value.coerceIn(-20f, 20f)
        eqPresetIndex = -1
        if (persist) persistEq()
        if (eqEnabled) applyEqualizer()
        applyBoost()
    }

    private fun persistEq() {
        prefs.edit()
            .putBoolean(KEY_EQ_ENABLED, eqEnabled)
            .putInt(KEY_EQ_PRESET, eqPresetIndex)
            .putFloat(KEY_EQ_PREAMP, eqPreAmp)
            .putString(KEY_EQ_BANDS, eqBands.joinToString(","))
            .apply()
    }

    private fun applyEqualizer() {
        runCatching {
            if (!eqEnabled) {
                player.setEqualizer(null)
                equalizer = null
                return
            }
            val fresh = MediaPlayer.Equalizer.create() ?: return
            fresh.preAmp = eqPreAmp
            eqBands.forEachIndexed { index, value -> fresh.setAmp(index, value) }
            player.setEqualizer(fresh)
            equalizer = fresh
        }
    }

    // ---- background play ------------------------------------------------------------


    @JvmName("setBackgroundPlayAction")
    fun setBackgroundPlay(enabled: Boolean) {
        backgroundPlay = enabled
        if (!enabled && inBackground) {
            pause()
            cancelNotification()
        }
    }

    fun syncBackgroundPlayFromSettings(enabled: Boolean) {
        if (enabled != backgroundPlay) backgroundPlay = enabled
    }

    /**
     * App went to background. With background play on, playback continues
     * (audio only: the surface is detached) with a media notification.
     * Without it, pause and remember to resume on return. PiP is still
     * visible, so it is left completely alone.
     */
    fun onAppStop(inPictureInPicture: Boolean) {
        if (inPictureInPicture) return
        inBackground = true
        saveProgress()
        if (backgroundPlay && player.isPlaying) {
            detachViews()
            showNotification()
        } else {
            resumeOnReturn = player.isPlaying
            if (resumeOnReturn) player.pause()
            isPlaying = false
            detachViews()
        }
        updateMediaSession()
    }

    fun onAppStart() {
        val wasInBackground = inBackground
        inBackground = false
        cancelNotification()
        if (!wasInBackground) return
        if (layoutRef != null && (!viewsAttached || voutLost)) forceAttach()
        if (resumeOnReturn) {
            resumeOnReturn = false
            play()
        } else if (player.isPlaying) {
            startWatchdog()
        }
        updateMediaSession()
    }

    // ---- notification + media session -------------------------------------------------

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID, "Playback", NotificationManager.IMPORTANCE_LOW
        ).apply { description = "Background playback controls" }
        notificationManager.createNotificationChannel(channel)
    }

    private fun registerActionReceiver() {
        val filter = IntentFilter().apply {
            addAction(ACTION_TOGGLE)
            addAction(ACTION_NEXT)
            addAction(ACTION_PREVIOUS)
            addAction(ACTION_STOP)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            appContext.registerReceiver(actionReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            appContext.registerReceiver(actionReceiver, filter)
        }
    }

    private fun actionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(action).setPackage(appContext.packageName)
        return PendingIntent.getBroadcast(
            appContext, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun showNotification() {
        if (Build.VERSION.SDK_INT >= 33 &&
            appContext.checkSelfPermission(
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val current = item ?: return
        val launchIntent = appContext.packageManager
            .getLaunchIntentForPackage(appContext.packageName)
        val contentIntent = launchIntent?.let {
            PendingIntent.getActivity(
                appContext, 0, it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val playing = player.isPlaying
        val notification = Notification.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(current.title)
            .setContentText(if (playing) "Playing in background" else "Paused")
            .setContentIntent(contentIntent)
            .setOngoing(playing)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_previous, "Previous",
                    actionPendingIntent(ACTION_PREVIOUS, 1)
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    if (playing) {
                        android.R.drawable.ic_media_pause
                    } else {
                        android.R.drawable.ic_media_play
                    },
                    if (playing) "Pause" else "Play",
                    actionPendingIntent(ACTION_TOGGLE, 2)
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_next, "Next",
                    actionPendingIntent(ACTION_NEXT, 3)
                ).build()
            )
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
            .build()
        runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
    }

    private fun cancelNotification() {
        runCatching { notificationManager.cancel(NOTIFICATION_ID) }
    }

    private fun updateMediaSession() {
        val current = item
        if (current != null) {
            mediaSession.setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, current.title)
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs)
                    .build()
            )
        }
        val state = if (player.isPlaying) {
            PlaybackState.STATE_PLAYING
        } else {
            PlaybackState.STATE_PAUSED
        }
        mediaSession.setPlaybackState(
            PlaybackState.Builder()
                .setState(state, positionMs, if (player.isPlaying) speed else 0f)
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_SKIP_TO_NEXT or
                        PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP
                )
                .build()
        )
    }

    // ---- engine events / poll ---------------------------------------------------------

    private fun onPlayerEvent(event: MediaPlayer.Event) {
        mainHandler.post {
            if (released) return@post
            when (event.type) {
                MediaPlayer.Event.Playing -> {
                    isPlaying = true
                    applyPendingSidecarAndTracks()
                    refreshChapters()
                    updateMediaSession()
                }
                MediaPlayer.Event.Paused -> {
                    isPlaying = false
                    applyPendingSidecarAndTracks()
                    updateMediaSession()
                }
                MediaPlayer.Event.Stopped -> {
                    isPlaying = false
                    updateMediaSession()
                }
                MediaPlayer.Event.TimeChanged ->
                    positionMs = player.time.coerceAtLeast(0L)
                MediaPlayer.Event.LengthChanged ->
                    durationMs = player.length.coerceAtLeast(0L)
                MediaPlayer.Event.SeekableChanged -> seekable = player.isSeekable
                MediaPlayer.Event.Buffering ->
                    bufferingPercent = event.getBuffering().coerceIn(0f, 100f)
                MediaPlayer.Event.Vout -> {
                    refreshStats()
                    refreshChapters()
                    trackTick++
                }
                MediaPlayer.Event.ESAdded,
                MediaPlayer.Event.ESDeleted,
                MediaPlayer.Event.ESSelected -> {
                    trackTick++
                    refreshStats()
                }
                MediaPlayer.Event.EndReached -> handleEndReached()
                MediaPlayer.Event.EncounteredError -> {
                    val current = item
                    val next = if (current != null && attemptItemId == current.id) {
                        nextPlaybackAttempt(playbackAttempt)
                    } else {
                        null
                    }
                    android.util.Log.w(
                        "MuviPlayer",
                        "error attempt=$playbackAttempt next=$next title=${current?.title} uri=${current?.uri} codec=${stats.videoCodec}",
                    )
                    when {
                        current != null && next == 1 -> {
                            playbackAttempt = 1
                            openMedia(current, positionMs, autoplay = true, softwareDecode = true)
                        }
                        current != null && next == 2 -> {
                            playbackAttempt = 2
                            copyToCacheAndPlay(current)
                        }
                        else -> {
                            isPlaying = false
                            val codec = stats.videoCodec.takeIf { it.isNotBlank() && it != "-" }
                            toast(
                                if (codec != null) "This file could not be played ($codec video)"
                                else "This file could not be played",
                            )
                            updateMediaSession()
                        }
                    }
                }
            }
        }
    }

    private fun applyPendingSidecarAndTracks() {
        pendingSidecar?.let { file ->
            pendingSidecar = null
            if (overlayCues.isNotEmpty()) {
                // Already parsed into the draggable overlay in openMedia.
                externalSubtitleName = file.name
                subtitleDisabled = false
                runCatching { player.setSpuTrack(-1) }
                trackTick++
                return@let
            }
            val added = runCatching {
                player.addSlave(IMedia.Slave.Type.Subtitle, Uri.fromFile(file), true)
            }.getOrDefault(false)
            if (added) {
                externalSubtitleName = file.name
                subtitleDisabled = false
                trackTick++
            }
        }
        pendingTrackRestore?.let { (audioId, spuId) ->
            pendingTrackRestore = null
            if (audioId >= 0) runCatching { player.setAudioTrack(audioId) }
            if (subtitleDisabled) {
                runCatching { player.setSpuTrack(-1) }
            } else if (spuId >= 0) {
                runCatching { player.setSpuTrack(spuId) }
            }
            trackTick++
        }
    }

    private fun startPositionPoll() {
        viewModelScope.launch {
            while (!released) {
                delay(250L)
                if (released) break
                positionMs = player.time.coerceAtLeast(0L)
                // Cover factor needs the video size; keep refreshing
                // until the track dimensions are known.
                if (stats.width <= 0 && player.isPlaying) refreshStats()
                val length = player.length
                if (length > 0L) durationMs = length
                if (abStartMs >= 0L && abEndMs > abStartMs && positionMs >= abEndMs) {
                    seekTo(abStartMs)
                }
                val now = System.currentTimeMillis()
                if (player.isPlaying && now - lastProgressSaveAt > 5_000L) {
                    lastProgressSaveAt = now
                    saveProgress()
                }
            }
        }
    }

    fun saveProgress() {
        val current = item ?: return
        val pos = player.time.coerceAtLeast(0L)
        val dur = player.length.takeIf { it > 0L } ?: current.durationMs
        if (pos <= 0L) return
        ioScope.launch {
            runCatching {
                // Every entry point records history: library/folder/download/
                // playlist/network rows update in place; external URIs get a row
                // so they also appear in Continue Watching, most recent first.
                if (isExternalItem) {
                    repository.recordExternalVideoProgress(current.title, current.uri, pos, dur)
                } else {
                    repository.saveVideoProgress(current.id, pos, dur)
                }
            }
        }
    }

    fun toast(message: String) {
        toastMessage = message
        toastCounter++
    }

    override fun onCleared() {
        released = true
        saveProgress()
        watchdogJob?.cancel()
        sleepJob?.cancel()
        cancelNotification()
        runCatching { appContext.unregisterReceiver(actionReceiver) }
        runCatching {
            mediaSession.isActive = false
            mediaSession.release()
        }
        runCatching { player.getVLCVout().removeCallback(voutCallback) }
        runCatching { player.setEventListener(null) }
        detachViews()
        runCatching { player.stop() }
        runCatching { player.release() }
        runCatching { libVlc.release() }
        runCatching { openDescriptor?.close() }
        super.onCleared()
    }

    companion object {
        const val ACTION_TOGGLE = "com.muvi.player.action.TOGGLE_PLAY"
        const val ACTION_NEXT = "com.muvi.player.action.NEXT"
        const val ACTION_PREVIOUS = "com.muvi.player.action.PREVIOUS"
        const val ACTION_STOP = "com.muvi.player.action.STOP"

        private const val PREFS_NAME = "muvi_player"
        private const val CHANNEL_ID = "muvi_playback"
        private const val NOTIFICATION_ID = 4201
        private const val KEY_SUB_STYLE = "subtitle_style"
        private const val KEY_SUB_COLOR = "subtitle_color"
        private const val KEY_SUB_BG = "subtitle_bg_opacity"
        private const val KEY_SUB_OUTLINE = "subtitle_outline"
        private const val KEY_SUB_POS_X = "subtitle_pos_x"
        private const val KEY_SUB_POS_Y = "subtitle_pos_y"
        private const val KEY_SUB_POS_CUSTOM = "subtitle_pos_custom"
        private const val KEY_ASPECT = "aspect_mode"
        private const val KEY_EQ_ENABLED = "eq_enabled"
        private const val KEY_EQ_PRESET = "eq_preset"
        private const val KEY_EQ_PREAMP = "eq_preamp"
        private const val KEY_EQ_BANDS = "eq_bands"
        private const val KEY_BOOST = "audio_boost"
        private const val KEY_DIALOGUE = "dialogue_clear"
        private const val KEY_NIGHT = "night_mode"
        private const val KEY_NIGHT_INT = "night_intensity"
        private const val KEY_STATS_OVERLAY = "stats_overlay"

        fun factory(
            context: Context,
            repository: MediaRepository,
            videoId: String,
            resumePlayback: Boolean,
            backgroundPlay: Boolean,
            subtitleSize: String
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                PlayerController(
                    context.applicationContext,
                    repository,
                    videoId,
                    resumePlayback,
                    backgroundPlay,
                    subtitleSize
                ) as T
        }
    }
}
