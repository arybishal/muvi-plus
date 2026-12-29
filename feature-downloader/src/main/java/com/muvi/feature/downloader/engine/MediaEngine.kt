package com.muvi.feature.downloader.engine

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.webkit.MimeTypeMap
import com.muvi.core.data.MediaRepository
import com.muvi.core.model.MediaKind as LibraryMediaKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Engine-private job state: the public [Job] plus the intent needed to (re)run it. */
internal data class Record(
    val job: Job,
    val format: FormatRequest,
    val options: DownloadOptions,
    val template: String? = null,
    /** Cached inspect info-json path for --load-info-json reuse; null for un-inspected links. */
    val infoJsonPath: String? = null,
) {
    val id: String get() = job.id
}

/**
 * The download engine: one queue for every source, a worker pool sized by [EngineSettings.concurrency],
 * immutable records guarded by a lock, throttled state flows and queue.json persistence on structural or
 * terminal changes only.
 *
 * Three engines do the work: yt-dlp (YouTube, TikTok, Facebook, Instagram, X and 1,000+ other sites),
 * gallery-dl (photo posts and carousels) and ffmpeg/aria2c behind them for merging, converting,
 * embedding and multi-connection transfers.
 */
class MediaEngine(private val context: Context, private val repo: MediaRepository) {
    private val lock = Any()
    private val scope = Executors.newSingleThreadScheduledExecutor { task -> Thread(task, "muvi-engine-tick").apply { isDaemon = true } }
    private val pool = Executors.newCachedThreadPool { task -> Thread(task, "muvi-download").apply { isDaemon = true } }

    private val queueFile = File(context.filesDir, "download-queue.json")
    private val settingsPrefs = context.getSharedPreferences("download-engine", Context.MODE_PRIVATE)

    /**
     * Last YouTube player client that succeeded (YoutubeClients.name), persisted so the next
     * inspect/download tries it first instead of paying a bot-checked failed attempt.
     */
    internal var lastYoutubeClient: String?
        get() = settingsPrefs.getString("youtube_client", null)
        set(value) { settingsPrefs.edit().putString("youtube_client", value).apply() }

    private var records: List<Record> = emptyList()
    private val running = HashSet<String>()
    private val processes = HashMap<String, String>()
    private val cancelled = HashSet<String>()
    private val lastProgressAt = HashMap<String, Long>()

    private val _jobs = MutableStateFlow<List<Job>>(emptyList())
    val jobs: StateFlow<List<Job>> = _jobs.asStateFlow()

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<EngineSettings> = _settings.asStateFlow()

    private val _tools = MutableStateFlow(
        listOf(ToolStatus("yt-dlp", "idle", null), ToolStatus("ffmpeg", "ready", null), ToolStatus("photo engine", "ready", null)),
    )
    val tools: StateFlow<List<ToolStatus>> = _tools.asStateFlow()

    @Volatile private var phaseWatchdogToken = 0L

    private val updatingTools = java.util.concurrent.atomic.AtomicBoolean(false)
    private val _hasCookies = MutableStateFlow(false)
    val hasCookies: StateFlow<Boolean> = _hasCookies.asStateFlow()

    private val _engineState = MutableStateFlow(EngineState())
    /** Visible engine state: phase, version, last update, update failure, ffmpeg/aria2c, last error. */
    val engineState: StateFlow<EngineState> = _engineState.asStateFlow()

    /** Absolute downloads root. Files live here and are registered in the library database. */
    val output: File = (context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: File(context.filesDir, "Download")).apply { mkdirs() }

    internal val cacheDir: File = File(context.cacheDir, "engine").apply { mkdirs() }
    internal val cookiesFile: File = File(context.filesDir, "cookies.txt")
    internal val engineTools = Tools(context)
    internal val galleryEngine = GalleryEngine(context, engineTools)
    internal val inspector = Inspector(this)
    internal val photoCache = java.util.concurrent.ConcurrentHashMap<String, GalleryRead.Post>()
    private val runner = DownloadRunner(this)

    init {
        records = runCatching { loadQueue() }.getOrDefault(emptyList())
        publish()
        _hasCookies.value = cookiesFile.isFile
        publishTools(phase = "idle")
        // A restart cannot keep a process alive: interrupted transfers come back paused and resume manually.
        records = records.map { record ->
            if (record.job.status.active) record.copy(job = record.job.copy(status = JobStatus.PAUSED, phase = "Interrupted · tap resume", speed = null, eta = null))
            else record
        }
        save()
        publish()
        scope.scheduleWithFixedDelay({ runCatching { tick() } }, 2, 2, TimeUnit.SECONDS)
        // Warm up init + update check in the background; the first inspect/download also gates on
        // awaitEngineReady(), so it can never race ahead with the stale bundled engine.
        // v1.0.26 LDPlayer launch-crash fix: NO native engine warm-up at app
        // startup. yt-dlp/python/ffmpeg extraction+init now runs lazily on the
        // first inspect/download/manual update (awaitEngineReady gates those),
        // so MainActivity opens even if a native engine fails on x86/emulator.
    }

    /**
     * Blocks until engine init + (when enabled and stale) the yt-dlp update attempt have finished.
     * [onStatus] receives human phase text for the UI. Safe to call from any background thread.
     */
    internal fun awaitEngineReady(onStatus: ((String) -> Unit)? = null) {
        try {
            val settings = _settings.value
            engineTools.ensureReadyAndUpdated(settings.channel, settings.autoUpdate) { phase ->
                publishTools(phase = if (phase.contains("Updating")) "updating" else "checking")
                onStatus?.invoke(phase)
            }
        } catch (error: Throwable) {
            // Belt and braces: init/update already convert failures to state, but this gate is
            // called from warm-up, inspect and download threads — it must never kill the process
            // or leave the UI stuck on "checking".
            Log.e(TAG, "engine readiness check failed", error)
            noteError(EngineStateLogic.describe(error))
        }
        publishTools(
            phase = EngineStateLogic.phaseAfterAttempt(engineTools.ytDlpReady, engineTools.lastUpdateError),
        )
    }

    /**
     * Publishes tool/engine state. "checking"/"updating" get a watchdog: if no terminal state
     * arrives within [PHASE_TIMEOUT_MS] (hung native init/update), an error state is published
     * instead of spinning forever; a late real result still overwrites it.
     */
    private fun publishTools(phase: String, errorOverride: String? = null) {
        val token = ++phaseWatchdogToken
        if (phase == "checking" || phase == "updating") {
            scope.schedule({
                if (phaseWatchdogToken == token && _engineState.value.phase == phase) {
                    val message = "Download engine is taking too long to ${if (phase == "updating") "update" else "start"}. " +
                        "Check your connection, then tap Update download engine to retry."
                    noteError(message)
                    publishTools(phase = "error", errorOverride = message)
                }
            }, PHASE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        }
        val version = engineTools.version()
        val attempted = engineTools.isInitialized
        val ffmpeg = if (attempted) engineTools.ffmpegAvailable else null
        val aria = if (attempted) engineTools.aria2cAvailable else null
        val failure = errorOverride ?: engineTools.initError ?: engineTools.lastUpdateError
        _engineState.value = _engineState.value.copy(
            phase = phase,
            version = version,
            lastUpdatedAt = engineTools.lastUpdatedAt(),
            updateError = failure?.let { ErrorMessages.friendly(it) },
            ffmpegAvailable = ffmpeg,
            aria2cAvailable = aria,
        )
        _tools.value = listOf(
            ToolStatus(
                "yt-dlp",
                if (phase == "error" && !engineTools.ytDlpReady) "error" else phase,
                version,
                failure?.takeIf { phase == "error" }?.let { ErrorMessages.friendly(it) },
            ),
            ToolStatus(
                "ffmpeg",
                EngineStateLogic.toolState(ffmpeg, attempted, phase),
                null,
                if (ffmpeg == false) "Merging/converting unavailable on this device; single-file formats are used." else null,
            ),
            ToolStatus("photo engine", EngineStateLogic.toolState(if (attempted) engineTools.ytDlpReady else null, attempted, phase), null),
            ToolStatus(
                "aria2c",
                EngineStateLogic.toolState(aria, attempted, phase),
                null,
                if (aria == false) "Multi-connection transfers unavailable; standard downloader is used." else null,
            ),
        )
    }

    internal fun noteError(raw: String?) {
        val detail = ErrorMessages.detail(raw).takeIf { it.isNotBlank() } ?: return
        _engineState.value = _engineState.value.copy(lastError = detail)
    }

    fun hasActiveJobs(): Boolean = synchronized(lock) { records.any { it.job.status.active } }

    /** Fresh cached inspect info-json for this record, or null (signed URLs expire; 30 min budget). */
    internal fun infoJsonFor(record: Record): File? =
        record.infoJsonPath?.let(::File)?.takeIf {
            it.isFile && System.currentTimeMillis() - it.lastModified() < INFO_JSON_FRESH_MS
        }

    // ---- persistence & state ---------------------------------------------------------------

    private fun publish() {
        _jobs.value = synchronized(lock) { records.map { it.job } }
    }

    internal fun record(id: String): Record? = synchronized(lock) { records.firstOrNull { it.id == id } }

    /** Atomically replaces one record. Returning null from [transform] leaves it unchanged. */
    internal fun mutate(id: String, persist: Boolean = false, transform: (Record) -> Record?): Record? {
        val next = synchronized(lock) {
            val index = records.indexOfFirst { it.id == id }
            if (index < 0) return null
            val next = transform(records[index]) ?: return null
            records = records.toMutableList().also { it[index] = next }
            if (persist) saveQuietly()
            next
        }
        publish()
        return next
    }

    private fun replace(record: Record) {
        records = records.map { if (it.id == record.id) record else it }
    }

    private fun loadQueue(): List<Record> {
        if (!queueFile.isFile) return emptyList()
        return runCatching {
            val root = JSONObject(queueFile.readText())
            val array = root.optJSONArray("jobs") ?: JSONArray()
            (0 until array.length()).mapNotNull { index -> array.optJSONObject(index)?.let { decode(it) } }
        }.getOrElse { emptyList() }
    }

    private fun saveQuietly() = runCatching { save() }

    private fun save() {
        val root = JSONObject().put("version", 1).put("jobs", JSONArray().also { array -> records.forEach { array.put(encode(it)) } })
        val temporary = File(queueFile.parentFile, queueFile.name + ".tmp")
        temporary.writeText(root.toString())
        if (!temporary.renameTo(queueFile)) {
            queueFile.delete()
            temporary.renameTo(queueFile)
        }
    }

    /** The filter the queue rows use: keep only playlist folders and the file itself, not engine sidecars. */
    internal fun folderLabel(record: Record): String {
        val template = record.template ?: return "MUVI Downloads"
        val folder = File(template).parentFile ?: return "MUVI Downloads"
        val relative = folder.absolutePath.removePrefix(output.absolutePath).trim('/')
        return relative.ifBlank { "MUVI Downloads" }
    }

    // ---- inspection ------------------------------------------------------------------------

    fun inspect(url: String, session: String, onPhase: ((String) -> Unit)? = null): InspectResult =
        try {
            inspector.inspect(url, session, onPhase = onPhase)
        } catch (error: Exception) {
            noteError(error.message)
            throw error
        }

    fun cancelInspection(session: String) = inspector.cancel(session)

    fun discover(url: String, session: String, start: Int, end: Int, onEntry: (PlaylistEntry) -> Unit): PlaylistDiscovery =
        inspector.discover(url, session, start, end, onEntry)

    // ---- queue -----------------------------------------------------------------------------

    /** Queues one inspected link with the chosen format and options; returns the job id. */
    fun enqueue(media: MediaInfo, format: FormatRequest, options: DownloadOptions): String {
        ArgsPolicy.validate(format)
        val gallery = format as? FormatRequest.Gallery
        val kind = ArgsPolicy.kind(format)
        val expected = if (gallery != null) null else ArgsPolicy.expectedSize(format, media)
        val job = Job(
            id = UUID.randomUUID().toString(),
            url = media.url,
            title = media.title,
            thumbnail = media.thumbnail,
            uploader = media.uploader,
            duration = media.duration,
            provider = media.provider,
            label = ArgsPolicy.label(format, media),
            kind = kind,
            status = JobStatus.QUEUED,
            expectedSize = expected,
            createdAt = System.currentTimeMillis(),
            folder = if (kind == MediaKind.VIDEO || kind == MediaKind.AUDIO) (format as? FormatRequest.Audio)?.target?.let { null } else null,
        )
        synchronized(lock) {
            records = listOf(Record(job, format, options, infoJsonPath = media.infoJsonPath)) + records
            saveQuietly()
        }
        publish()
        notifyService()
        pump()
        return job.id
    }

    /** Queues a link without inspection (direct media files and single links with the default preset). */
    fun enqueueLink(url: String, preset: DownloadPreset = _settings.value.defaultPreset, options: DownloadOptions = _settings.value.options): String {
        val link = Providers.validateUrl(url)
        val media = MediaInfo(
            url = link, webpageUrl = link, title = Providers.safeName(link.substringAfterLast('/')),
            uploader = null, duration = null, thumbnail = null, extractor = null,
            provider = Providers.name(link), isLive = false, video = emptyList(), audio = emptyList(),
            subtitles = emptyList(), chapters = 0,
        )
        return enqueue(media, ArgsPolicy.preset(preset), options)
    }

    /** Queues a playlist's chosen entries as one kept-together collection. */
    fun enqueueEntries(
        entries: List<PlaylistEntry>,
        preset: DownloadPreset,
        options: DownloadOptions,
        group: JobGroup?,
        collectionTitle: String? = null,
    ): Int {
        val usable = entries.filter { it.unavailable == null }
        if (usable.isEmpty()) return 0
        val format = ArgsPolicy.preset(preset)
        val created = usable.map { entry ->
            val media = MediaInfo(
                url = entry.url, webpageUrl = entry.url, title = entry.title ?: "Untitled",
                uploader = entry.uploader, duration = entry.duration, thumbnail = entry.thumbnail,
                extractor = null, provider = Providers.name(entry.url), isLive = false,
                video = emptyList(), audio = emptyList(), subtitles = emptyList(), chapters = 0,
            )
            Record(
                Job(
                    id = UUID.randomUUID().toString(), url = entry.url, title = media.title, thumbnail = media.thumbnail,
                    uploader = media.uploader, duration = media.duration, provider = media.provider,
                    label = ArgsPolicy.label(format), kind = ArgsPolicy.kind(format), status = JobStatus.QUEUED,
                    createdAt = System.currentTimeMillis(), group = group,
                    folder = group?.title ?: collectionTitle,
                ),
                format, options,
            )
        }
        synchronized(lock) {
            records = created + records
            saveQuietly()
        }
        publish()
        notifyService()
        pump()
        return created.size
    }

    /** Starts queued jobs (oldest first) until the concurrency limit is reached. */
    internal fun pump() {
        val block = networkBlock()
        if (block != null) {
            val waiting = synchronized(lock) { records.filter { it.job.status == JobStatus.QUEUED } }
            waiting.forEach { record ->
                if (record.job.phase != block) mutate(record.id) { it.copy(job = it.job.copy(phase = block)) }
            }
            return
        }
        val start = mutableListOf<String>()
        val limit = _settings.value.concurrency
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val queued = records.filter { it.job.status == JobStatus.QUEUED && it.id !in running }.sortedBy { it.job.createdAt }
            var youtubeRunning = records.count { it.id in running && Pacing.isYouTube(it.job.url) }
            for (record in queued) {
                if (running.size >= limit) break
                val retryAt = record.job.retryAt
                if (retryAt != null && retryAt > now) continue
                val youtube = Pacing.isYouTube(record.job.url)
                if (!Pacing.canStart(youtube, youtubeRunning, running.size, limit, now)) continue
                running += record.id
                start += record.id
                if (youtube) youtubeRunning++
            }
        }
        start.forEach { id -> pool.execute { runJob(id) } }
    }

    private fun runJob(id: String) {
        try {
            val started = mutate(id) {
                if (it.job.status != JobStatus.QUEUED) null
                else it.copy(job = it.job.copy(
                    status = JobStatus.PREPARING, phase = if (it.job.retryCount > 0) "Retry ${it.job.retryCount} of ${RetryPolicy.MAX}" else null,
                    error = null, errorDetail = null, speed = null, eta = null, retryAt = null, percent = 0f,
                ))
            } ?: return
            runner.run(started)
        } catch (error: Throwable) {
            failOrRetry(id, error.message ?: "The download engine stopped unexpectedly.")
        } finally {
            synchronized(lock) { running.remove(id); processes.remove(id) }
            if (synchronized(lock) { records.none { it.job.status.active } }) DownloadService.stop(context)
            pump()
        }
    }

    private fun tick() {
        val now = System.currentTimeMillis()
        val pendingRetry = synchronized(lock) { records.any { it.job.status == JobStatus.QUEUED && it.job.retryAt != null } }
        if (pendingRetry || synchronized(lock) { records.any { it.job.status == JobStatus.QUEUED && it.id !in running } }) pump()
        synchronized(lock) {
            records.filter { it.job.status == JobStatus.QUEUED && it.job.retryAt != null && it.job.retryAt!! <= now && it.id !in running }
                .forEach { record ->
                    val seconds = (record.job.retryAt!! - now) / 1000
                    if (record.job.phase != RetryPolicy.waitingText(seconds, record.job.retryCount)) {
                        mutate(record.id) { it.copy(job = it.job.copy(phase = RetryPolicy.waitingText(seconds, record.job.retryCount))) }
                    }
                }
        }
    }

    // ---- network ---------------------------------------------------------------------------

    private fun networkBlock(): String? {
        if (!_settings.value.wifiOnly) return null
        val manager = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return null
        val metered = runCatching { manager.isActiveNetworkMetered }.getOrDefault(true)
        return if (metered) "Waiting for Wi-Fi" else null
    }

    // ---- progress & terminal transitions ----------------------------------------------------

    internal fun progress(id: String, snapshot: ProgressParser.Snapshot) {
        val now = System.currentTimeMillis()
        if (now - (lastProgressAt[id] ?: 0L) < 250 && !snapshot.processing && snapshot.percent < 99f) {
            synchronized(lock) {
                val index = records.indexOfFirst { it.id == id }
                if (index < 0) return
                val record = records[index]
                if (!record.job.status.active) return
                records = records.toMutableList().also { list ->
                    list[index] = record.copy(job = record.job.copy(
                        percent = maxOf(snapshot.percent, record.job.percent),
                        speed = snapshot.speed, eta = snapshot.eta,
                        downloadedBytes = snapshot.downloadedBytes ?: record.job.downloadedBytes,
                        totalBytes = snapshot.totalBytes ?: record.job.totalBytes,
                    ))
                }
            }
            return
        }
        lastProgressAt[id] = now
        mutate(id) { record ->
            if (!record.job.status.active) null
            else record.copy(job = record.job.copy(
                status = if (snapshot.processing) JobStatus.PROCESSING else JobStatus.DOWNLOADING,
                percent = maxOf(snapshot.percent, if (record.job.status.active) record.job.percent else 0f).coerceAtMost(99f),
                speed = snapshot.speed, eta = snapshot.eta,
                downloadedBytes = snapshot.downloadedBytes ?: record.job.downloadedBytes,
                totalBytes = snapshot.totalBytes ?: record.job.totalBytes,
                phase = snapshot.phase,
            ))
        }
    }

    internal fun registerProcess(id: String, process: String): Boolean = synchronized(lock) {
        val status = records.firstOrNull { it.id == id }?.job?.status
        if (status == null || !status.active) return false
        processes[id] = process
        true
    }

    internal fun unregisterProcess(id: String) = synchronized(lock) { processes.remove(id) }

    internal fun stopped(id: String): Boolean = record(id)?.job?.status?.active != true || cancelled.contains(id)

    internal fun noteRateLimit() {
        Pacing.cappedUntil = Pacing.capEnd(System.currentTimeMillis())
    }

    /** Marks a job failed, or schedules an automatic retry when the failure deserves one. */
    internal fun failOrRetry(id: String, raw: String?) {
        if (ErrorMessages.throttled(raw)) noteRateLimit()
        val used = record(id)?.job?.retryCount ?: RetryPolicy.MAX
        val decision = RetryPolicy.next(used, raw)
        if (decision == null) {
            fail(id, ErrorMessages.friendly(raw, exhausted = true), raw)
            return
        }
        mutate(id, persist = true) {
            if (!it.job.status.active) null
            else it.copy(job = it.job.copy(
                status = JobStatus.QUEUED, retryCount = decision.retry,
                retryAt = System.currentTimeMillis() + decision.delayMs,
                phase = RetryPolicy.waitingText(decision.delayMs / 1000, decision.retry),
                error = ErrorMessages.friendly(raw), errorDetail = ErrorMessages.detail(raw),
                speed = null, eta = null,
            ))
        }
        notifyService()
    }

    internal fun fail(id: String, message: String, raw: String? = null) {
        noteError(raw ?: message)
        mutate(id, persist = true) {
            if (!it.job.status.active) null
            else it.copy(job = it.job.copy(
                status = JobStatus.FAILED, error = message,
                errorDetail = ErrorMessages.detail(raw)?.takeIf { text -> text.isNotBlank() },
                speed = null, eta = null, phase = null, retryAt = null,
            ))
        }
        notifyService()
    }

    /**
     * Publishes produced files to public Download/MUVI (MediaStore, so they appear in Gallery/Files),
     * registers them in the library database and completes the job. Registration/publish failures are
     * surfaced on the job instead of swallowed; the file itself is never lost silently.
     */
    internal fun complete(id: String, files: List<File>, kind: MediaKind) {
        if (files.isEmpty()) { fail(id, "The download finished without saving a file."); return }
        val record = record(id) ?: return
        val folder = if (record.job.group != null) Providers.safeName(record.job.group.title) else folderLabel(record)
        val warnings = mutableListOf<String>()
        val published = files.map { file -> publishToDownloads(file, folder, warnings) }
        var total = 0L
        runBlocking {
            published.forEachIndexed { index, item ->
                total += item.file.length()
                val libraryKind = when (kind) {
                    MediaKind.VIDEO -> LibraryMediaKind.VIDEO
                    MediaKind.AUDIO -> LibraryMediaKind.MUSIC
                    MediaKind.PHOTOS -> LibraryMediaKind.OTHER
                }
                runCatching {
                    repo.registerDownloadedFile(
                        jobId = "$id-$index", fileName = item.file.name,
                        uri = item.uri?.toString() ?: item.file.toURI().toString(),
                        kind = libraryKind, size = item.file.length(), folder = folder,
                    )
                }.onFailure { error ->
                    Log.w(TAG, "library registration failed for ${item.file.name}: ${error.message}")
                    warnings += "Saved, but couldn't add it to the Library: ${error.message ?: "unknown error"}"
                }
            }
        }
        val first = published.first()
        mutate(id, persist = true) {
            it.copy(job = it.job.copy(
                status = JobStatus.COMPLETED, percent = 100f, speed = null, eta = null,
                file = first.file.absolutePath, fileSize = total.takeIf { size -> size > 0 } ?: files.sumOf(File::length),
                completedAt = System.currentTimeMillis(), phase = null,
                error = warnings.takeIf { it.isNotEmpty() }?.joinToString("\n"),
                errorDetail = warnings.takeIf { it.isNotEmpty() }?.joinToString("\n"),
                folder = folder, retryAt = null, retryCount = 0,
            ))
        }
        if (warnings.isNotEmpty()) noteError(warnings.joinToString("\n"))
        DownloadService.notifyCompleted(context, record.job.title, first.uri)
        notifyService()
    }

    private data class Published(val file: File, val uri: Uri?)

    /**
     * Copies [file] into public Download/MUVI[/folder] via MediaStore (API 29+; no permission needed)
     * and removes the app-private original. Falls back to scanning the original in place, recording a
     * warning, so the download is still findable and the failure is visible.
     */
    private fun publishToDownloads(file: File, folder: String, warnings: MutableList<String>): Published {
        val relative = "Download/MUVI" + folder.takeIf { it.isNotBlank() && it != "MUVI Downloads" }
            ?.let { "/" + Providers.safeName(it) }.orEmpty()
        if (Build.VERSION.SDK_INT >= 29) {
            val mime = MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(file.extension.lowercase()) ?: "application/octet-stream"
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, relative)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = runCatching { resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) }.getOrNull()
            if (uri != null) {
                val copied = runCatching {
                    resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                        ?: throw IllegalStateException("no output stream")
                    val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                    resolver.update(uri, done, null, null)
                    true
                }.getOrDefault(false)
                if (copied) {
                    // MediaStore may rename on collision ("name (1).mp4"); read back the real name.
                    val actualName = runCatching {
                        resolver.query(uri, arrayOf(MediaStore.Downloads.DISPLAY_NAME), null, null, null)?.use { cursor ->
                            if (cursor.moveToFirst()) cursor.getString(0) else null
                        }
                    }.getOrNull() ?: file.name
                    val publicFile = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                        relative.removePrefix("Download/") + "/" + actualName,
                    )
                    // Keep the public copy as the job's file; drop the app-private duplicate.
                    runCatching { file.delete() }
                    return Published(publicFile, uri)
                }
                runCatching { resolver.delete(uri, null, null) }
            }
            warnings += "Saved inside the app; couldn't publish it to Download/MUVI, so it may not appear in Gallery."
        }
        // Pre-29 or publish failed: at least make the file visible to media scanners.
        runCatching {
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
        }
        return Published(file, null)
    }

    // ---- user actions ----------------------------------------------------------------------

    fun cancel(id: String) {
        cancelled += id
        synchronized(lock) {
            val record = records.firstOrNull { it.id == id } ?: return
            processes[id]?.let { process -> runCatching { com.yausername.youtubedl_android.YoutubeDL.getInstance().destroyProcessById(process) } }
            records = records.map {
                if (it.id == id) it.copy(job = it.job.copy(status = JobStatus.CANCELLED, speed = null, eta = null, phase = null, retryAt = null)) else it
            }
            saveQuietly()
        }
        publish()
        notifyService()
        pump()
    }

    fun pause(id: String) {
        synchronized(lock) {
            val record = records.firstOrNull { it.id == id } ?: return
            if (record.job.status !in setOf(JobStatus.QUEUED, JobStatus.PREPARING, JobStatus.DOWNLOADING)) return
            processes[id]?.let { process -> runCatching { com.yausername.youtubedl_android.YoutubeDL.getInstance().destroyProcessById(process) } }
            records = records.map {
                if (it.id == id) it.copy(job = it.job.copy(status = JobStatus.PAUSED, speed = null, eta = null, phase = null, retryAt = null)) else it
            }
            saveQuietly()
        }
        publish()
        notifyService()
    }

    fun resume(id: String) {
        mutate(id, persist = true) {
            if (it.job.status != JobStatus.PAUSED) null
            else it.copy(job = it.job.copy(status = JobStatus.QUEUED, phase = null, error = null, errorDetail = null))
        }
        cancelled.remove(id)
        notifyService()
        pump()
    }

    fun retry(id: String) {
        cancelled.remove(id)
        mutate(id, persist = true) {
            if (it.job.status != JobStatus.FAILED && it.job.status != JobStatus.CANCELLED) null
            else it.copy(
                job = it.job.copy(
                    status = JobStatus.QUEUED, percent = 0f, attempt = it.job.attempt + 1, error = null, errorDetail = null,
                    file = null, fileSize = null, completedAt = null, phase = null, speed = null, eta = null,
                    downloadedBytes = null, totalBytes = null, retryCount = 0, retryAt = null,
                ),
                template = null,
            )
        }
        notifyService()
        pump()
    }

    /** Removes a finished row from the list; the saved file stays. */
    fun remove(id: String) {
        synchronized(lock) {
            val record = records.firstOrNull { it.id == id } ?: return
            require(record.job.status.active.not()) { "Finish or cancel this download before removing it." }
            records = records.filterNot { it.id == id }
            saveQuietly()
        }
        publish()
        notifyService()
    }

    fun clearHistory() {
        synchronized(lock) {
            records = records.filter { it.job.status.active }
            saveQuietly()
        }
        publish()
        notifyService()
    }

    /** Deletes the saved file(s) and the row. */
    fun deleteFile(id: String) {
        val record = record(id) ?: return
        record.job.file?.let { path ->
            val file = File(path)
            if (!runCatching { file.delete() }.getOrDefault(false) && Build.VERSION.SDK_INT >= 29) {
                // Public Download/MUVI copy: delete through MediaStore (scoped storage).
                runCatching {
                    val relative = "Download/" + path.substringAfter("/Download/", "")
                        .substringBeforeLast('/', "")
                    context.contentResolver.delete(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        "${MediaStore.Downloads.DISPLAY_NAME}=? AND ${MediaStore.Downloads.RELATIVE_PATH} LIKE ?",
                        arrayOf(file.name, "$relative%"),
                    )
                }
            }
        }
        synchronized(lock) {
            records = records.filterNot { it.id == id }
            saveQuietly()
        }
        publish()
        notifyService()
    }

    fun fileOf(id: String): File? = record(id)?.job?.file?.let(::File)?.takeIf { it.isFile }

    fun removeAllForGroup(groupId: String) {
        synchronized(lock) {
            records = records.filterNot { record -> record.job.group?.id == groupId && !record.job.status.active }
            saveQuietly()
        }
        publish()
    }

    // ---- settings & auth -------------------------------------------------------------------

    fun updateSettings(transform: (EngineSettings) -> EngineSettings) {
        val next = transform(_settings.value).let {
            it.copy(concurrency = it.concurrency.coerceIn(1, 4), fragments = it.fragments.coerceIn(1, 8), organization = if (it.organization == "flat") "flat" else "platform")
        }
        _settings.value = next
        settingsPrefs.edit()
            .putString("organization", next.organization)
            .putInt("concurrency", next.concurrency)
            .putInt("fragments", next.fragments)
            .putString("defaultPreset", next.defaultPreset.wire)
            .putBoolean("autoUpdate", next.autoUpdate)
            .putBoolean("wifiOnly", next.wifiOnly)
            .putBoolean("turbo", next.turbo)
            .putString("channel", next.channel)
            .putString("options", encodeOptionsJson(next.options))
            .putBoolean("defaultsV2", true)
            .apply()
        pump()
    }

    private fun loadSettings(): EngineSettings {
        val prefs = settingsPrefs
        // One-time gentler-defaults migration (v2): parallel 3->2, fragments 8->4, aria2c turbo
        // on->off, embeds on->off. Old stored values were mostly untouched defaults, and the old
        // defaults are part of why downloads got throttled/failed; users can re-enable any of them.
        val migrated = prefs.getBoolean("defaultsV2", false)
        val storedOptions = decodeOptions(prefs.getString("options", null))
        return EngineSettings(
            organization = prefs.getString("organization", "platform") ?: "platform",
            concurrency = if (migrated) prefs.getInt("concurrency", 2).coerceIn(1, 4) else 2,
            fragments = if (migrated) prefs.getInt("fragments", 4).coerceIn(1, 8) else 4,
            defaultPreset = DownloadPreset.of(prefs.getString("defaultPreset", null)),
            options = if (migrated) storedOptions else storedOptions.copy(
                embedThumbnail = false, embedMetadata = false, embedChapters = false,
            ),
            autoUpdate = prefs.getBoolean("autoUpdate", true),
            wifiOnly = prefs.getBoolean("wifiOnly", false),
            turbo = if (migrated) prefs.getBoolean("turbo", false) else false,
            channel = prefs.getString("channel", "stable") ?: "stable",
        )
    }

    /** Persists Extras (embeds/subtitles/SponsorBlock) as the defaults for the next download. */
    fun updateOptionsDefaults(options: DownloadOptions) {
        updateSettings { it.copy(options = options) }
    }

    /**
     * Validates and imports Netscape-format cookies; returns how many cookies were loaded.
     * Throws [IllegalArgumentException] with a user-facing reason when the text is not usable.
     */
    fun importCookies(text: String): Int {
        require(text.length < 2_000_000) { "That cookies file is too large." }
        val count = Providers.countValidCookies(text)
        require(count > 0) {
            "No valid cookies found. Export a Netscape-format cookies.txt from your browser and paste the whole file."
        }
        cookiesFile.writeText(text)
        _hasCookies.value = true
        inspector.invalidate()
        return count
    }

    fun clearCookies() {
        cookiesFile.delete()
        _hasCookies.value = false
        inspector.invalidate()
    }

    fun importCookiesFrom(file: File): Int {
        val text = runCatching { file.readText() }.getOrNull()
            ?: throw IllegalArgumentException("Couldn't read that cookies file.")
        return importCookies(text)
    }

    companion object {
        private const val TAG = "MuviEngine"
        private const val INFO_JSON_FRESH_MS = 30 * 60_000L
        private const val PHASE_TIMEOUT_MS = 90_000L

    }

    /**
     * Refreshes yt-dlp from its channel; progress/result are reflected in [tools] and [engineState].
     * Single-flight and crash-proof: any failure (including native Errors) becomes a visible,
     * copyable error state — this tap must never close the app.
     */
    fun updateTools(force: Boolean = false) {
        if (!updatingTools.compareAndSet(false, true)) return
        publishTools(phase = "updating")
        pool.execute {
            try {
                val result = engineTools.update(_settings.value.channel, force)
                if (result.isFailure) {
                    val message = result.exceptionOrNull()?.message ?: engineTools.lastUpdateError
                    noteError(message)
                    publishTools(phase = "error", errorOverride = message)
                } else {
                    publishTools(phase = "ready")
                }
            } catch (error: Throwable) {
                Log.e(TAG, "engine update failed", error)
                val message = EngineStateLogic.describe(error)
                noteError(message)
                publishTools(phase = "error", errorOverride = message)
            } finally {
                updatingTools.set(false)
            }
        }
    }

    // ---- helpers for the runner ------------------------------------------------------------

    /** Collision-safe output template, reused across pause/resume/retry so partial downloads continue. */
    internal fun reserveTemplate(id: String): String? = synchronized(lock) {
        val record = records.firstOrNull { it.id == id } ?: return null
        record.template?.takeIf { File(it).parentFile?.absolutePath?.startsWith(output.absolutePath) == true }?.let { return it }
        val base = when {
            record.job.group != null -> Providers.safeName(record.job.group.title)
            _settings.value.organization == "platform" -> Providers.folder(record.job.url)
            else -> ""
        }
        val folder = if (base.isBlank()) output else File(output, base)
        folder.mkdirs()
        val name = ArgsPolicy.escapeTemplate(Providers.safeName(record.job.title))
        val existing = folder.list()?.toList().orEmpty()
        var suffix = 0
        var template: String
        while (true) {
            val stem = if (suffix == 0) name else "$name (${suffix + 1})"
            template = File(folder, "$stem.%(ext)s").absolutePath
            val reserved = records.any { it.id != id && it.template == template }
            val plainStem = stem.replace("%%", "%")
            if (!reserved && existing.none { it.startsWith("$plainStem.") }) break
            suffix++
        }
        replace(record.copy(template = template))
        saveQuietly()
        template
    }

    /** The folder a photo job downloads into. */
    internal fun galleryFolder(id: String): File {
        val record = record(id) ?: return output
        val base = when {
            record.job.group != null -> Providers.safeName(record.job.group.title)
            _settings.value.organization == "platform" -> Providers.folder(record.job.url)
            else -> ""
        }
        val folder = if (base.isBlank()) File(output, Providers.safeName(record.job.title)) else File(output, "$base/${Providers.safeName(record.job.title)}")
        folder.mkdirs()
        return folder
    }

    internal fun guessKind(name: String): MediaKind {
        val extension = name.substringAfterLast('.', "").lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension).orEmpty()
        return when {
            mime.startsWith("video/") || extension in setOf("mp4", "mkv", "webm", "mov", "3gp") -> MediaKind.VIDEO
            mime.startsWith("audio/") || extension in setOf("mp3", "m4a", "aac", "wav", "ogg", "opus", "flac") -> MediaKind.AUDIO
            else -> MediaKind.VIDEO
        }
    }

    internal fun stopProcess(process: String) {
        runCatching { com.yausername.youtubedl_android.YoutubeDL.getInstance().destroyProcessById(process) }
    }

    internal fun notifyService() {
        if (synchronized(lock) { records.any { it.job.status.active } }) DownloadService.beginWork(context)
    }

    /** Waits for the queue to go idle (tests and teardown). */
    fun awaitIdle(timeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (synchronized(lock) { running.isEmpty() && records.none { it.job.status.active } }) return true
            Thread.sleep(100)
        }
        return false
    }

    fun shutdown() {
        scope.shutdownNow()
        synchronized(lock) { processes.values.forEach { stopProcess(it) } }
        pool.shutdown()
        pool.awaitTermination(10, TimeUnit.SECONDS)
    }

    // ---- queue.json ------------------------------------------------------------------------

    private fun encode(record: Record): JSONObject {
        val job = record.job
        return JSONObject()
            .put("id", job.id).put("url", job.url).put("title", job.title).put("thumbnail", job.thumbnail)
            .put("uploader", job.uploader).put("duration", job.duration).put("provider", job.provider)
            .put("label", job.label).put("kind", job.kind.wire).put("status", job.status.wire)
            .put("percent", job.percent.toDouble()).put("downloadedBytes", job.downloadedBytes)
            .put("totalBytes", job.totalBytes).put("expectedSize", job.expectedSize).put("fileSize", job.fileSize)
            .put("error", job.error).put("errorDetail", job.errorDetail).put("file", job.file)
            .put("createdAt", job.createdAt).put("completedAt", job.completedAt).put("attempt", job.attempt)
            .put("retryCount", job.retryCount).put("retryAt", job.retryAt).put("folder", job.folder)
            .put("group", job.group?.let { JSONObject().put("id", it.id).put("title", it.title).put("url", it.url).put("kind", it.kind) })
            .put("format", encodeFormat(record.format))
            .put("options", encodeOptionsJson(record.options))
            .put("template", record.template)
            .put("infoJsonPath", record.infoJsonPath)
    }

    private fun decode(json: JSONObject): Record {
        val status = JobStatus.of(json.optString("status"))
        val job = Job(
            id = json.optString("id"), url = json.optString("url"), title = json.optString("title", "Untitled"),
            thumbnail = json.optString("thumbnail").takeIf { it.isNotBlank() && it != "null" },
            uploader = json.optString("uploader").takeIf { it.isNotBlank() && it != "null" },
            duration = json.optDouble("duration", 0.0).takeIf { it.isFinite() && it > 0 },
            provider = json.optString("provider").takeIf { it.isNotBlank() },
            label = json.optString("label", "Video"), kind = MediaKind.entries.firstOrNull { it.wire == json.optString("kind") } ?: MediaKind.VIDEO,
            status = status, percent = json.optDouble("percent", 0.0).toFloat().coerceIn(0f, 100f),
            downloadedBytes = json.optLong("downloadedBytes", 0L).takeIf { it > 0 },
            totalBytes = json.optLong("totalBytes", 0L).takeIf { it > 0 },
            expectedSize = json.optLong("expectedSize", 0L).takeIf { it > 0 },
            fileSize = json.optLong("fileSize", 0L).takeIf { it > 0 },
            phase = json.optString("phase").takeIf { it.isNotBlank() && it != "null" },
            error = json.optString("error").takeIf { it.isNotBlank() && it != "null" },
            errorDetail = json.optString("errorDetail").takeIf { it.isNotBlank() && it != "null" },
            file = json.optString("file").takeIf { it.isNotBlank() && it != "null" },
            createdAt = json.optLong("createdAt", System.currentTimeMillis()),
            completedAt = json.optLong("completedAt", 0L).takeIf { it > 0 },
            attempt = json.optInt("attempt", 1).coerceAtLeast(1),
            retryCount = json.optInt("retryCount", 0).coerceIn(0, RetryPolicy.MAX),
            retryAt = null,
            folder = json.optString("folder").takeIf { it.isNotBlank() && it != "null" },
            group = json.optJSONObject("group")?.let { group ->
                JobGroup(
                    group.optString("id"), group.optString("title", "Collection"),
                    group.optString("url"), group.optString("kind", "playlist"),
                )
            },
        )
        return Record(
            job, decodeFormat(json.optJSONObject("format")), decodeOptions(json.optString("options", null)),
            json.optString("template").takeIf { it.isNotBlank() && it != "null" },
            json.optString("infoJsonPath").takeIf { it.isNotBlank() && it != "null" },
        )
    }

    private fun encodeFormat(format: FormatRequest): JSONObject = when (format) {
        is FormatRequest.Video -> JSONObject().put("type", "video").put("maxHeight", format.maxHeight).put("formatId", format.formatId)
            .put("container", format.container).put("codec", format.codec)
        is FormatRequest.Audio -> JSONObject().put("type", "audio").put("target", format.target).put("quality", format.quality).put("formatId", format.formatId)
        is FormatRequest.Gallery -> JSONObject().put("type", "gallery").put("count", format.count)
            .put("items", format.items?.let { JSONArray(it) })
    }

    private fun decodeFormat(json: JSONObject?): FormatRequest = when (json?.optString("type")) {
        "audio" -> FormatRequest.Audio(json.optString("target", "mp3"), json.optString("quality", "best"), json.optString("formatId").takeIf { it.isNotBlank() })
        "gallery" -> FormatRequest.Gallery(json.optInt("count", 1), json.optJSONArray("items")?.let { items -> (0 until items.length()).map { items.getInt(it) } })
        else -> FormatRequest.Video(
            json?.optInt("maxHeight", 0)?.takeIf { it > 0 }, json?.optString("formatId")?.takeIf { it.isNotBlank() },
            json?.optString("container", "mp4") ?: "mp4", json?.optString("codec", "auto") ?: "auto",
        )
    }

    private fun encodeOptionsJson(options: DownloadOptions): String = JSONObject()
        .put("subtitles", JSONObject().put("enabled", options.subtitles.enabled).put("languages", options.subtitles.languages)
            .put("auto", options.subtitles.auto).put("embed", options.subtitles.embed))
        .put("embedThumbnail", options.embedThumbnail).put("embedMetadata", options.embedMetadata)
        .put("embedChapters", options.embedChapters).put("sponsorBlock", options.sponsorBlock)
        .put("writeThumbnail", options.writeThumbnail)
        .toString()

    private fun decodeOptions(raw: String?): DownloadOptions {
        if (raw.isNullOrBlank()) return DownloadOptions()
        return runCatching {
            val json = JSONObject(raw)
            val subs = json.optJSONObject("subtitles")
            DownloadOptions(
                subtitles = SubtitleOptions(
                    subs?.optBoolean("enabled") ?: false, subs?.optString("languages", "en.*") ?: "en.*",
                    subs?.optBoolean("auto") ?: false, subs?.optBoolean("embed", true) ?: true,
                ),
                embedThumbnail = json.optBoolean("embedThumbnail", false),
                embedMetadata = json.optBoolean("embedMetadata", false),
                embedChapters = json.optBoolean("embedChapters", false),
                sponsorBlock = json.optString("sponsorBlock", "off"),
                writeThumbnail = json.optBoolean("writeThumbnail", false),
            )
        }.getOrDefault(DownloadOptions())
    }
}
