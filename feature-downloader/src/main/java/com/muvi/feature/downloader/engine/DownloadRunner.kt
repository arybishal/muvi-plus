package com.muvi.feature.downloader.engine

import android.util.Log
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File

/**
 * Executes one job: a yt-dlp run built only from the job's structured intent, progress parsing,
 * automatic fallbacks (native downloader when aria2c fails) and library registration. Photo posts go
 * through the gallery engine instead. Pause/cancel are observed through the job status.
 */
internal class DownloadRunner(private val engine: MediaEngine) {
    private data class Attempt(
        val aria2c: Boolean,
        /** Reuse the inspect extraction via --load-info-json (first attempt only, when fresh). */
        val useInfoJson: Boolean = false,
        /** Pinned format vanished: retry with the best matching preset instead of failing forever. */
        val clearFormatId: Boolean = false,
        /** YouTube client chain for this job: last successful client first, then fallbacks. */
        val clientChain: List<String?> = YoutubeClients.attempts,
        /** Index into [clientChain] (YouTube bot-check/PO-token fallback chain). */
        val clientIndex: Int = 0,
        /** Generic-site 403 retry with browser user-agent + referer headers. */
        val browserHeaders: Boolean = false,
    )

    private class Stopped : RuntimeException()

    fun run(record: Record) {
        (record.format as? FormatRequest.Gallery)?.let { photos(record, it); return }
        try {
            download(record)
        } catch (_: Stopped) {
            cleanup()
        } catch (error: Exception) {
            if (engine.stopped(record.id)) return
            engine.failOrRetry(record.id, error.message ?: "The download engine stopped unexpectedly.")
        }
    }

    private fun cleanup() = Unit

    private fun download(initial: Record) {
        val id = initial.id
        // First download of the process waits for engine init + update check, with visible phase.
        engine.awaitEngineReady { phase ->
            engine.progress(id, ProgressParser.Snapshot(0f, null, null, null, null, phase, false))
        }
        if (!engine.engineTools.ffmpegAvailable) {
            engine.progress(
                id,
                ProgressParser.Snapshot(
                    0f, null, null, null, null,
                    "Merging isn't available on this device — saving a single-file format without embeds", false,
                ),
            )
        }
        val template = engine.reserveTemplate(id) ?: throw IllegalStateException("Could not reserve a file name.")
        val settings = engine.settings.value
        val youtube = Pacing.isYouTube(initial.job.url)
        // aria2c: opt-in only (default off) and never for YouTube — multi-connection bursts on
        // signed YouTube URLs invite 403/bot flags.
        var attempt = Attempt(
            aria2c = settings.turbo && !youtube && engine.engineTools.aria2cAvailable,
            useInfoJson = engine.infoJsonFor(initial) != null,
            clientChain = if (youtube) YoutubeClients.ordered(engine.lastYoutubeClient) else YoutubeClients.attempts,
        )
        var transient = 0
        while (true) {
            val record = engine.record(id) ?: throw Stopped()
            if (!record.job.status.active) throw Stopped()
            val outcome = execute(record, template, attempt)
            if (outcome == null) {
                // Remember the client that worked so the next link skips bot-checked attempts.
                if (youtube && !attempt.useInfoJson) {
                    engine.lastYoutubeClient = YoutubeClients.name(attempt.clientChain[attempt.clientIndex])
                }
                return
            }
            if (engine.stopped(id) || !(engine.record(id)?.job?.status?.active ?: false)) return
            // Stale inspect extraction (expired signed URLs): re-extract normally once,
            // unless the site is throttling/bot-checking — then don't hammer it.
            if (attempt.useInfoJson && !ErrorMessages.throttled(outcome)) {
                Log.i(TAG, "${id.take(8)} info-json attempt failed, re-extracting: ${outcome.take(160)}")
                attempt = attempt.copy(useInfoJson = false)
                continue
            }
            // Pinned format id gone at download time: fall back to best matching preset.
            if (!attempt.clearFormatId && outcome.contains("requested format is not available", true)) {
                Log.i(TAG, "${id.take(8)} pinned format missing, falling back to preset")
                attempt = attempt.copy(clearFormatId = true, useInfoJson = false)
                engine.progress(id, ProgressParser.Snapshot(0f, null, null, null, null, "That quality is gone — using the closest match", false))
                continue
            }
            // YouTube bot-check / PO-token / 403 / no-formats: walk the player-client chain
            // (visionos, android_vr, web_embedded, ...) before failing or asking for cookies.
            val nextClient = if (youtube) YoutubeClients.next(attempt.clientIndex, outcome, attempt.clientChain) else null
            if (nextClient != null) {
                Log.i(TAG, "${id.take(8)} client ${YoutubeClients.name(attempt.clientChain[attempt.clientIndex])} blocked, trying ${YoutubeClients.name(attempt.clientChain[nextClient])}")
                attempt = attempt.copy(clientIndex = nextClient, useInfoJson = false)
                // Fallback is normal, not an alarm: calm progress copy.
                engine.progress(id, ProgressParser.Snapshot(0f, null, null, null, null, "Preparing download…", false))
                continue
            }
            if (!youtube && !attempt.browserHeaders &&
                (outcome.contains("403") || outcome.contains("forbidden", true))
            ) {
                Log.i(TAG, "${id.take(8)} 403, retrying with browser headers")
                attempt = attempt.copy(browserHeaders = true, useInfoJson = false)
                engine.progress(id, ProgressParser.Snapshot(0f, null, null, null, null, "Site refused — retrying as a browser", false))
                continue
            }
            // ANY aria2c failure gets one native attempt first (TLS/CA/signed-URL failures included).
            if (attempt.aria2c) {
                Log.i(TAG, "${id.take(8)} retrying with the standard downloader")
                attempt = attempt.copy(aria2c = false)
                engine.progress(id, ProgressParser.Snapshot(0f, null, null, null, null, "Retrying with the standard downloader", false))
                continue
            }
            if (ErrorMessages.transient(outcome) && transient++ < 2) {
                Log.w(TAG, "${id.take(8)} transient failure, retrying: ${outcome.take(200)}")
                engine.progress(id, ProgressParser.Snapshot(0f, null, null, null, null, "Retrying", false))
                Thread.sleep(5_000L * transient)
                continue
            }
            engine.failOrRetry(id, outcome)
            return
        }
    }

    /** Runs yt-dlp once. Returns null on success, else the raw failure text. */
    private fun execute(record: Record, template: String, attempt: Attempt): String? {
        val id = record.id
        val settings = engine.settings.value
        val request = YoutubeDLRequest(record.job.url)
        val youtube = Pacing.isYouTube(record.job.url)
        val infoJson = if (attempt.useInfoJson) engine.infoJsonFor(record) else null
        val args = buildList {
            addAll(ArgsPolicy.engineCache(engine.cacheDir))
            addAll(ArgsPolicy.output(template))
            addAll(
                ArgsPolicy.download(
                    record.format, record.options,
                    ffmpegAvailable = engine.engineTools.ffmpegAvailable,
                    clearFormatId = attempt.clearFormatId,
                ),
            )
            addAll(ArgsPolicy.pacing(youtube))
            if (youtube && infoJson == null) addAll(ArgsPolicy.youtubeClient(attempt.clientChain[attempt.clientIndex]))
            if (attempt.browserHeaders) addAll(ArgsPolicy.browserFallback(record.job.url))
            addAll(ArgsPolicy.reliability(settings.fragments))
            if (attempt.aria2c) addAll(ArgsPolicy.aria2c(engine.engineTools.caCertificate(), connections = 4))
            if (engine.cookiesFile.isFile) add(Arg("--cookies", engine.cookiesFile.absolutePath))
            // Reuse the inspect extraction; yt-dlp loads the info instead of re-extracting.
            // The URL stays on the request for the library API; load-info-json takes precedence.
            if (infoJson != null) add(Arg("--load-info-json", infoJson.absolutePath))
        }
        args.forEach { arg -> if (arg.value == null) request.addOption(arg.name) else request.addOption(arg.name, arg.value) }
        Log.i(TAG, "${id.take(8)} args=${args.joinToString(" ") { listOfNotNull(it.name, it.value?.take(80)).joinToString(" ") }}")

        val parser = ProgressParser(record.job.expectedSize)
        val process = "dl-$id-${System.nanoTime()}"
        if (!engine.registerProcess(id, process)) throw Stopped()
        val tail = ArrayDeque<String>()
        try {
            val response = engine.engineTools.withExecution {
                YoutubeDL.getInstance().execute(request, process) { _, _, line ->
                    synchronized(tail) { tail.addLast(line); if (tail.size > 40) tail.removeFirst() }
                    if (line.isNotBlank() && !line.contains(ArgsPolicy.PROGRESS_PREFIX) && !aria2Noise.containsMatchIn(line)) {
                        Log.i(TAG, "${id.take(8)} ${line.take(200)}")
                    }
                    if (parser.accept(line)) engine.progress(id, parser.snapshot)
                    if (engine.stopped(id)) engine.stopProcess(process)
                }
            }
            if (engine.stopped(id)) throw Stopped()
            val folder = File(template).parentFile ?: throw IllegalStateException("The download folder is unavailable.")
            val printed = response.out.lineSequence().map { it.trim() }.filter { it.startsWith("/") }.map(::File).toList()
            // Template stem has %% escapes; the real file name has single %.
            val stem = File(template).name.substringBefore(".%(ext)s").replace("%%", "%")
            val file = printed.lastOrNull { it.isFile && it.canonicalPath.startsWith(folder.canonicalPath + File.separator) }
                ?: folder.listFiles()?.filter { it.isFile && it.name.startsWith(stem) }
                    ?.maxByOrNull { it.lastModified() }
            if (file == null) return "Could not locate the downloaded file.\n" + response.err
            val kind = if (record.job.kind == MediaKind.AUDIO) MediaKind.AUDIO else engine.guessKind(file.name)
            engine.complete(id, listOf(file), kind)
            return null
        } catch (stopped: Stopped) {
            throw stopped
        } catch (error: Exception) {
            if (engine.stopped(id)) throw Stopped()
            val lines = synchronized(tail) { tail.joinToString("\n") }
            return listOfNotNull(error.message, lines).joinToString("\n")
        } finally {
            engine.unregisterProcess(id)
        }
    }

    /** Photo posts: the gallery engine saves the chosen files, progress is files done of files asked for. */
    private fun photos(record: Record, request: FormatRequest.Gallery) {
        val id = record.id
        engine.awaitEngineReady { phase ->
            engine.progress(id, ProgressParser.Snapshot(0f, null, null, null, null, phase, false))
        }
        val expected = request.items?.size ?: request.count
        val folder = engine.galleryFolder(id)
        val seen = LinkedHashSet<String>()
        fun report(phase: String) = engine.progress(
            id,
            ProgressParser.Snapshot(seen.size * 100f / expected.coerceAtLeast(1), null, null, null, null, phase, false),
        )
        report("Starting")
        val output = try {
            engine.galleryEngine.run(
                args = GalleryLogic.downloadArgs(record.job.url, folder.absolutePath, PhotoPosts.range(request), engine.cookiesFile.takeIf { it.isFile }?.absolutePath),
                timeoutSeconds = 20 * 60,
                onLine = { line -> GalleryLogic.savedPath(line)?.let { path -> if (seen.add(path)) report("${seen.size} of $expected") } },
                cancelled = { engine.stopped(id) },
            )
        } catch (error: Exception) {
            engine.failOrRetry(id, error.message)
            return
        }
        if (engine.stopped(id) || !(engine.record(id)?.job?.status?.active ?: false)) return
        val files = seen.map(::File).filter { it.isFile && it.canonicalPath.startsWith(folder.canonicalPath + File.separator) }
        if (files.isEmpty()) {
            engine.failOrRetry(id, GalleryLogic.errorText(output.stderr, output.timedOut))
            return
        }
        engine.complete(id, files, MediaKind.PHOTOS)
    }

    companion object {
        private const val TAG = "MuviRunner"
        private val aria2Noise = Regex("^(\\[#|\\s*\\*\\*\\* Download Progress|=====|-----|FILE:)")
    }
}
