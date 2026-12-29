package com.muvi.feature.downloader.engine

import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/** Hard time budget for one link inspection: never an infinite spinner. Pure logic, unit-tested. */
object InspectBudget {
    /** Whole inspection (gallery + media + every client fallback) must finish within this. */
    const val OVERALL_MS = 90_000L
    /** First client attempt cap (JS challenge solving on a budget phone needs headroom). */
    const val FIRST_ATTEMPT_MS = 45_000L
    /** Each fallback client attempt cap. */
    const val FALLBACK_ATTEMPT_MS = 25_000L
    /** Photo/gallery read cap. */
    const val GALLERY_MS = 30_000L
    /** Below this much remaining time, starting another attempt is pointless. */
    const val MIN_ATTEMPT_MS = 8_000L

    /** Timeout for attempt [index] given [remainingMs] of overall budget; null = out of time. */
    fun attemptTimeout(index: Int, remainingMs: Long): Long? {
        if (remainingMs < MIN_ATTEMPT_MS) return null
        val cap = if (index == 0) FIRST_ATTEMPT_MS else FALLBACK_ATTEMPT_MS
        return minOf(cap, remainingMs)
    }

    fun galleryTimeout(remainingMs: Long): Long? =
        if (remainingMs < MIN_ATTEMPT_MS) null else minOf(GALLERY_MS, remainingMs)
}

/**
 * Inspection and collection discovery. Single items are inspected once with `-J`; collections are
 * discovered with bounded flat pages streamed line by line. Every run inside this class is owned by a
 * session id, so cancelling an inspection destroys exactly its process.
 */
class Inspector(private val engine: MediaEngine) {
    private val lock = Any()
    private val cache = LinkedHashMap<String, Pair<InspectResult, Long>>()
    private val cancelled: MutableSet<String> = ConcurrentHashMap.newKeySet()

    private fun key(url: String): String =
        MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }

    fun cancel(session: String) {
        cancelled += session
        runCatching { YoutubeDL.getInstance().destroyProcessById(session) }
    }

    fun invalidate() {
        synchronized(lock) { cache.clear() }
    }

    /**
     * Reads one link. [onPhase] reports human progress ("Preparing download engine…", "Reading link…")
     * so a slow extraction never looks frozen. Hard overall budget [InspectBudget.OVERALL_MS]
     * across gallery + media + client fallbacks; every attempt is capped too, so the sheet can
     * never spin forever — it ends in options, an error with Download anyway, or Cancel.
     */
    fun inspect(
        input: String,
        session: String,
        timeoutMs: Long = INSPECT_TIMEOUT_MS,
        onPhase: ((String) -> Unit)? = null,
    ): InspectResult {
        val url = Providers.validateUrl(input)
        engine.awaitEngineReady(onPhase)
        synchronized(lock) {
            cache[url]?.takeIf { System.currentTimeMillis() - it.second < CACHE_MS }?.let { return it.first }
        }
        onPhase?.invoke("Reading link…")
        val started = System.currentTimeMillis()
        val deadline = started + timeoutMs
        val result = try {
            if (Providers.isGalleryHost(url)) inspectGalleryFirst(url, session, deadline, onPhase)
            else inspectMediaFirst(url, session, deadline, onPhase)
        } catch (error: Exception) {
            cancelled.remove(session)
            android.util.Log.i("MuviInspect", "inspect failed in ${System.currentTimeMillis() - started} ms: ${error.message?.take(160)}")
            throw error
        }
        cancelled.remove(session)
        android.util.Log.i("MuviInspect", "inspect ok in ${System.currentTimeMillis() - started} ms (${result::class.simpleName})")
        synchronized(lock) {
            while (cache.size >= 50) cache.remove(cache.keys.first())
            cache[url] = result to System.currentTimeMillis()
        }
        return result
    }

    private fun inspectGalleryFirst(
        url: String, session: String, deadline: Long, onPhase: ((String) -> Unit)?,
    ): InspectResult = try {
        inspectPhotos(url, session, deadline)
    } catch (error: Exception) {
        if (cancelled.contains(session)) throw error
        if (System.currentTimeMillis() >= deadline) throw timeoutError()
        onPhase?.invoke("Reading link as video…")
        try { inspectMedia(url, session, deadline, onPhase) } catch (mediaError: Exception) { throw moreInformative(error, mediaError) }
    }

    private fun timeoutError() = IllegalStateException(
        "Reading this link timed out. Check your connection, then retry or download anyway.",
    )

    private fun inspectMediaFirst(
        url: String, session: String, deadline: Long, onPhase: ((String) -> Unit)?,
    ): InspectResult = try {
        inspectMedia(url, session, deadline, onPhase)
    } catch (error: Exception) {
        if (cancelled.contains(session)) throw error
        if (error.message?.contains("cancelled", true) == true) throw error
        if (System.currentTimeMillis() >= deadline) throw error
        // Video/audio-only hosts (YouTube & co.) have no photos to find: never send them
        // to the gallery engine — surface the real media error at once.
        if (Providers.isVideoOnlyHost(url)) throw error
        // The download engine found no video: its photos, if any.
        onPhase?.invoke("Checking for photos…")
        try { inspectPhotos(url, session, deadline) } catch (photoError: Exception) { throw moreInformative(error, photoError) }
    }

    /** When both engines fail, surface the error that tells the user what to do next. */
    private fun moreInformative(first: Exception, second: Exception): Exception {
        fun score(error: Exception): Int {
            val text = error.message.orEmpty()
            return when {
                ErrorMessages.throttled(text) || ErrorMessages.isBotCheck(text) -> 4
                text.contains("sign in", true) || text.contains("private", true) ||
                    text.contains("age", true) || text.contains("403") -> 3
                text.contains("timed out", true) -> 1
                text.isBlank() -> 0
                else -> 2
            }
        }
        return if (score(second) > score(first)) second else first
    }

    private fun inspectMedia(
        url: String, session: String, deadline: Long, onPhase: ((String) -> Unit)? = null,
    ): InspectResult {
        // YouTube: on bot-check / PO-token / 403 / no-formats, walk the player-client chain
        // before surfacing an error (cookies are the last resort, not the first).
        val youtube = Providers.isYouTubeHost(url)
        // Last successful client first: on networks where default is bot-checked, this skips
        // the guaranteed-failed first attempt (and its delay) entirely.
        val clients = if (youtube) YoutubeClients.ordered(engine.lastYoutubeClient) else listOf<String?>(null)
        var lastError: Exception? = null
        for ((index, client) in clients.withIndex()) {
            if (cancelled.contains(session)) throw IllegalStateException("Inspection cancelled. Ready items are kept.")
            // Fallback is normal, not an alarm: calm stage copy that still shows progress.
            if (index > 0) onPhase?.invoke("Still reading link…")
            val attemptTimeout = InspectBudget.attemptTimeout(index, deadline - System.currentTimeMillis())
                ?: throw (lastError ?: timeoutError())
            try {
                val result = inspectMediaOnce(url, session, attemptTimeout, client)
                val media = (result as? InspectResult.Media)?.media
                if (youtube && media != null && media.video.isEmpty() && media.audio.isEmpty() &&
                    index + 1 < clients.size
                ) {
                    // Extraction "succeeded" but this client returned no usable formats (SABR/DRM).
                    lastError = IllegalStateException("No downloadable formats found for this video.")
                    continue
                }
                if (youtube) engine.lastYoutubeClient = YoutubeClients.name(client)
                return result
            } catch (error: Exception) {
                lastError = error
                if (cancelled.contains(session)) throw error
                // A timed-out attempt also earns the next client, while overall budget remains.
                val timedOut = error.message?.contains("timed out", true) == true
                if (!youtube || (YoutubeClients.next(index, error.message, clients) == null && !timedOut) ||
                    index + 1 >= clients.size
                ) throw error
                android.util.Log.i("MuviInspect", "client ${client ?: "default"} failed, falling back: ${error.message?.take(140)}")
            }
        }
        throw lastError ?: IllegalStateException("This link didn't return any media.")
    }

    private fun inspectMediaOnce(url: String, session: String, timeoutMs: Long, client: String?): InspectResult {
        val request = request(url, client).apply {
            addOption("--dump-single-json")
            // Playlist/collection links (incl. watch?v=...&list=...) list the whole playlist so
            // every entry can be queued; single videos stay single.
            if (Providers.isCollectionUrl(url)) addOption("--yes-playlist") else addOption("--no-playlist")
            addOption("--flat-playlist")
            addOption("--playlist-end", "1")
        }
        val text = execute(request, session, timeoutMs)
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        check(start in 0 until end) { "This link didn't return any media." }
        val info = JSONObject(text.substring(start, end + 1))
        if (Formats.isCollection(info)) return InspectResult.Collection(url, info.optString("title").takeIf { it.isNotBlank() })
        // Cache the raw info-json so the download can reuse this extraction (--load-info-json)
        // instead of re-extracting (and re-solving challenges) from scratch.
        val infoFile = runCatching {
            val dir = File(engine.cacheDir, "info").apply { mkdirs() }
            File(dir, "${key(url)}.json").apply { writeText(info.toString()) }
        }.getOrNull()
        return InspectResult.Media(Formats.mediaInfo(url, info).copy(infoJsonPath = infoFile?.absolutePath))
    }

    private fun inspectPhotos(url: String, session: String, deadline: Long): InspectResult {
        val budgetMs = InspectBudget.galleryTimeout(deadline - System.currentTimeMillis()) ?: throw timeoutError()
        val listing = engine.galleryEngine.inspect(url, cookiesFile = cookiesFile()?.absolutePath, timeoutSeconds = (budgetMs / 1000).coerceAtLeast(5), cancelled = { cancelled.contains(session) })
        check(!cancelled.contains(session)) { "Inspection cancelled. Ready items are kept." }
        val post = GalleryRead.read(listing, url)
            ?: throw IllegalStateException("This link has no downloadable video or images.")
        engine.photoCache[url] = post
        return InspectResult.Media(PhotoPosts.media(post, url))
    }

    fun cachedPost(url: String): GalleryRead.Post? = engine.photoCache[url]

    private fun request(url: String, client: String? = null): YoutubeDLRequest = YoutubeDLRequest(url).apply {
        ArgsPolicy.youtubeClient(client).forEach { arg -> arg.value?.let { addOption(arg.name, it) } }
        addOption("--ignore-config")
        // No --no-warnings: PO-token/SABR/client warnings are exactly the diagnosis we need.
        addOption("--socket-timeout", "20")
        addOption("--extractor-retries", "2")
        ArgsPolicy.engineCache(engine.cacheDir).forEach { option ->
            if (option.value == null) addOption(option.name) else addOption(option.name, option.value)
        }
        cookiesFile()?.let { addOption("--cookies", it.absolutePath) }
    }

    private fun cookiesFile(): File? = engine.cookiesFile.takeIf { it.isFile }

    /** Runs one request with a deadline; returns its stdout. */
    private fun execute(request: YoutubeDLRequest, session: String, timeoutMs: Long, onLine: ((String) -> Unit)? = null): String {
        engine.awaitEngineReady()
        val finished = java.util.concurrent.atomic.AtomicBoolean(false)
        val watchdog = Thread {
            try {
                val end = System.currentTimeMillis() + timeoutMs
                while (System.currentTimeMillis() < end && !finished.get() && !cancelled.contains(session)) Thread.sleep(150)
                if (!finished.get() && !cancelled.contains(session)) {
                    timedOut += session
                    runCatching { YoutubeDL.getInstance().destroyProcessById(session) }
                }
            } catch (_: InterruptedException) {
                // The request finished first: nothing to watch any more.
            } catch (_: Exception) { }
        }.apply { isDaemon = true; start() }
        try {
            val response = engine.engineTools.withExecution {
                YoutubeDL.getInstance().execute(request, session) { _, _, line -> onLine?.invoke(line) }
            }
            if (cancelled.contains(session)) throw IllegalStateException("Inspection cancelled. Ready items are kept.")
            if (timedOut.remove(session)) throw IllegalStateException("Reading this link timed out. Try again.")
            return response.out
        } finally {
            finished.set(true)
            watchdog.interrupt()
        }
    }

    private val timedOut: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Streams a collection's entries; the callback runs on this thread as the engine prints them. */
    fun discover(input: String, session: String, start: Int, end: Int, onEntry: (PlaylistEntry) -> Unit): PlaylistDiscovery =
        discoverWithClient(input, session, start, end, onEntry, clientIndex = 0,
            chain = YoutubeClients.ordered(engine.lastYoutubeClient),
            deadline = System.currentTimeMillis() + InspectBudget.OVERALL_MS)

    private fun discoverWithClient(
        input: String, session: String, start: Int, end: Int,
        onEntry: (PlaylistEntry) -> Unit, clientIndex: Int,
        chain: List<String?> = YoutubeClients.attempts,
        deadline: Long = System.currentTimeMillis() + InspectBudget.OVERALL_MS,
    ): PlaylistDiscovery {
        val url = Providers.validateUrl(input)
        require(start >= 1 && end >= start && end - start < 1000) { "Choose a valid playlist range." }
        val entries = LinkedHashMap<String, PlaylistEntry>()
        var title: String? = null
        var truncated = false
        var position = start - 1
        var state = "completed"
        var error: String? = null

        val request = request(url, if (Providers.isYouTubeHost(url)) chain[clientIndex] else null).apply {
            addOption("--flat-playlist")
            addOption("--lazy-playlist")
            addOption("--dump-json")
            addOption("--playlist-start", start.toString())
            addOption("--playlist-end", (end + 1).toString())
        }
        try {
            val remaining = deadline - System.currentTimeMillis()
            if (remaining < InspectBudget.MIN_ATTEMPT_MS) throw timeoutError()
            execute(request, session, minOf(PAGE_DEADLINE_MS, remaining)) { line ->
                if (!line.trimStart().startsWith("{")) return@execute
                val info = runCatching { JSONObject(line) }.getOrNull() ?: return@execute
                position = info.optInt("playlist_index", position + 1).takeIf { it > position } ?: (position + 1)
                if (position > end) { truncated = true; return@execute }
                if (title == null) {
                    title = listOf("playlist_title", "playlist", "title").firstNotNullOfOrNull { key ->
                        info.optString(key, "").takeIf { it.isNotBlank() && info.has(key) }
                    }
                }
                val entryUrl = entryUrl(info) ?: return@execute
                if (entries.containsKey(entryUrl)) return@execute
                val rawTitle = info.optString("title", "").take(300).ifBlank { null }
                val uploader = listOf("channel", "uploader", "creator").firstNotNullOfOrNull { key ->
                    info.optString(key, "").takeIf { it.isNotBlank() }
                }
                val duration = info.optDouble("duration", 0.0).takeIf { it.isFinite() && it > 0 }
                val unavailable = when {
                    rawTitle == null -> "Unavailable"
                    rawTitle.startsWith("[Private", true) -> "Private video"
                    rawTitle.startsWith("[Deleted", true) -> "Deleted video"
                    else -> null
                }
                val entry = PlaylistEntry(entryUrl, rawTitle, Formats.thumbnail(info), uploader, duration, position, unavailable)
                entries[entryUrl] = entry
                onEntry(entry)
            }
        } catch (failure: Exception) {
            val message = failure.message.orEmpty()
            state = if (message.contains("cancelled", true)) "cancelled" else "failed"
            error = if (message.contains("timed out", true)) "Loading stopped after ${PAGE_DEADLINE_MS / 1000} s. Loaded items are kept."
            else if (state == "cancelled") "Loading cancelled. Loaded items are kept."
            else ErrorMessages.friendly(message)
        }
        // YouTube blocked this client while listing the playlist: try the next player client.
        if (entries.isEmpty() && state == "failed" && Providers.isYouTubeHost(url) &&
            YoutubeClients.next(clientIndex, error, chain) != null && !cancelled.contains(session)
        ) {
            return discoverWithClient(input, session, start, end, onEntry, clientIndex + 1, chain, deadline)
        }
        if (entries.isNotEmpty() && Providers.isYouTubeHost(url)) {
            engine.lastYoutubeClient = YoutubeClients.name(chain[clientIndex])
        }
        val all = entries.values.sortedBy { it.position }
        if (all.isEmpty() && state == "completed") { state = "failed"; error = "No downloadable items were found in this collection." }
        return PlaylistDiscovery(session, url, title, all, state, error, truncated)
    }

    private fun entryUrl(entry: JSONObject): String? {
        listOf("url", "webpage_url").forEach { key ->
            val value = entry.optString(key, "")
            if (value.startsWith("http://") || value.startsWith("https://")) return runCatching { Providers.validateUrl(value) }.getOrNull()
        }
        val id = entry.optString("id", "")
        if (entry.optString("ie_key", "").startsWith("Youtube") && id.matches(Regex("[A-Za-z0-9_-]{11}"))) {
            return "https://www.youtube.com/watch?v=$id"
        }
        return null
    }

    companion object {
        const val CACHE_MS = 10 * 60_000L
        /** Overall inspection budget; see [InspectBudget]. */
        const val INSPECT_TIMEOUT_MS = InspectBudget.OVERALL_MS
        const val PAGE_DEADLINE_MS = 60_000L
    }
}
