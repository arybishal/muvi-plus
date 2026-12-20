package com.muvi.feature.downloader.engine

import java.io.File

/** One yt-dlp option with an optional value. Values are separate argv entries, never a shell string. */
data class Arg(val name: String, val value: String? = null)

/**
 * Pure policy: structured intent ([FormatRequest] + [DownloadOptions] + [EngineSettings]) → validated yt-dlp
 * arguments. Nothing from the UI or a shared link is ever passed through as a raw argument.
 */
object ArgsPolicy {
    const val PROGRESS_PREFIX = "[muvi]"

    val progressTemplate = "download:$PROGRESS_PREFIX %(progress.status)s|%(progress.downloaded_bytes)s|" +
        "%(progress.total_bytes)s|%(progress.total_bytes_estimate)s|%(progress.speed)s|%(progress.eta)s|%(info.format_id)s"

    /** Throws [IllegalArgumentException] with the message to show when the request is not acceptable. */
    fun validate(request: FormatRequest) {
        when (request) {
            is FormatRequest.Video -> {
                request.maxHeight?.let { require(it in 144..4320) { "Choose a video quality from 144p to 4K." } }
                require(request.container in setOf("mp4", "mkv", "webm")) { "Choose MP4, MKV or WebM." }
                require(request.codec in setOf("auto", "h264", "hevc", "vp9", "av1")) { "That video codec isn't supported." }
            }
            is FormatRequest.Audio -> {
                require(request.target in setOf("mp3", "m4a", "opus", "flac", "wav", "best")) { "Choose MP3, M4A, Opus, FLAC or WAV." }
                require(request.quality in setOf("best", "320", "256", "192", "128")) { "Choose an audio quality." }
            }
            is FormatRequest.Gallery -> require(request.count in 1..100_000) { "This post has no files to download." }
        }
    }

    fun preset(preset: DownloadPreset, container: String = "mp4"): FormatRequest = when (preset) {
        DownloadPreset.BEST -> FormatRequest.Video(container = container)
        DownloadPreset.P2160 -> FormatRequest.Video(maxHeight = 2160, container = container)
        DownloadPreset.P1440 -> FormatRequest.Video(maxHeight = 1440, container = container)
        DownloadPreset.P1080 -> FormatRequest.Video(maxHeight = 1080, container = container)
        DownloadPreset.P720 -> FormatRequest.Video(maxHeight = 720, container = container)
        DownloadPreset.P480 -> FormatRequest.Video(maxHeight = 480, container = container)
        DownloadPreset.MP3 -> FormatRequest.Audio("mp3", "best")
        DownloadPreset.M4A -> FormatRequest.Audio("m4a", "best")
        DownloadPreset.OPUS -> FormatRequest.Audio("opus", "best")
        DownloadPreset.FLAC -> FormatRequest.Audio("flac", "best")
    }

    fun kind(request: FormatRequest): MediaKind = when (request) {
        is FormatRequest.Audio -> MediaKind.AUDIO
        is FormatRequest.Gallery -> MediaKind.PHOTOS
        is FormatRequest.Video -> MediaKind.VIDEO
    }

    /** Short row label, e.g. "Full HD · 1080p · MP4" or "Audio · MP3". */
    fun label(request: FormatRequest, media: MediaInfo? = null): String = when (request) {
        is FormatRequest.Gallery -> PhotoPosts.label(request)
        is FormatRequest.Audio -> DownloadPreset.entries.firstOrNull { it.audio && it.wire.endsWith(request.target) }?.label
            ?: "Audio · ${request.target.uppercase()}"
        is FormatRequest.Video -> {
            val quality = request.formatId?.let { id -> media?.video?.firstOrNull { it.formatId == id } }
            when {
                quality != null -> "${quality.height}p" + (quality.fps?.takeIf { it >= 50 }?.let { " ${it}fps" } ?: "") +
                    " · ${quality.ext.uppercase()}" + sizeText(quality.size) + if (quality.hasAudio) "" else " · video only"
                request.maxHeight == null -> "Best quality · ${request.container.uppercase()}"
                else -> DownloadPreset.entries.firstOrNull { it.wire == request.maxHeight.toString() }?.label
                    ?: "${request.maxHeight}p · ${request.container.uppercase()}"
            }
        }
    }

    private fun sizeText(size: Long?): String = size?.takeIf { it > 0 }?.let { " · ~${it / (1024 * 1024)} MB" } ?: ""

    /** Estimated bytes at enqueue time; null when the inspection gave no usable size. */
    fun expectedSize(request: FormatRequest, media: MediaInfo?): Long? {
        if (media == null) return null
        return when (request) {
            is FormatRequest.Gallery -> null
            is FormatRequest.Audio -> {
                val format = request.formatId?.let { id -> media.audio.firstOrNull { it.formatId == id } } ?: media.audio.maxByOrNull { it.size ?: 0 }
                format?.size
            }
            is FormatRequest.Video -> request.formatId
                ?.let { id -> media.video.firstOrNull { it.formatId == id }?.size }
                ?: media.video.filter { request.maxHeight == null || it.height <= request.maxHeight }.maxByOrNull { it.height }?.size
        }
    }

    /**
     * The format selection and the options of a download, in the order the engine receives them.
     * When [ffmpegAvailable] is false the job degrades instead of failing at merge time: embeds are
     * skipped, video prefers a single progressive file (no merge), audio keeps the site's own format
     * (no extract/convert). [clearFormatId] drops a pinned format that vanished since inspection.
     */
    fun download(
        request: FormatRequest,
        options: DownloadOptions,
        ffmpegAvailable: Boolean = true,
        clearFormatId: Boolean = false,
    ): List<Arg> = buildList {
        val effectiveOptions = if (ffmpegAvailable) options else options.copy(
            embedThumbnail = false, embedMetadata = false, embedChapters = false,
            subtitles = options.subtitles.copy(embed = false),
            sponsorBlock = if (options.sponsorBlock == "remove") "mark" else options.sponsorBlock,
        )
        when (request) {
            is FormatRequest.Video -> {
                add(Arg("--format", videoSelector(request, ffmpegAvailable, clearFormatId)))
                if (ffmpegAvailable) {
                    add(Arg("--merge-output-format", request.container))
                    // moov atom first: merged MP4s otherwise put the index at the end,
                    // which players reading through a non-seekable descriptor cannot open.
                    if (request.container == "mp4") {
                        add(Arg("--postprocessor-args", "ffmpeg:-movflags +faststart"))
                    }
                }
                // Resolution first, then codec: at the same resolution H.264+AAC must beat a
                // higher-fps VP9/AV1 (phone evidence: AV1/VP9-in-MP4 downloads black-screened
                // the player while H.264 files played). fps only breaks ties within a codec.
                val codec = if (request.codec == "auto") "h264" else request.codec
                add(Arg("--format-sort", "res,vcodec:$codec,acodec:aac,fps"))
            }
            is FormatRequest.Audio -> {
                // Audio-only selector: never download the full video just to extract its audio.
                val pinned = request.formatId?.takeUnless { clearFormatId }
                add(Arg("--format", if (pinned != null) "$pinned/ba/b" else "ba/b"))
                if (ffmpegAvailable && request.target != "best") {
                    add(Arg("--extract-audio"))
                    add(Arg("--audio-format", request.target))
                    add(Arg("--audio-quality", if (request.quality == "best") "0" else "${request.quality}K"))
                }
            }
            is FormatRequest.Gallery -> Unit
        }
        addAll(optionArgs(effectiveOptions, request !is FormatRequest.Audio))
    }

    private fun videoSelector(request: FormatRequest.Video, ffmpegAvailable: Boolean, clearFormatId: Boolean): String {
        val id = request.formatId?.takeUnless { clearFormatId }
        val height = request.maxHeight
        if (!ffmpegAvailable) {
            // Progressive single file only; merging separate video+audio needs ffmpeg.
            return if (height != null) "b[height<=$height]/b" else "b"
        }
        return when {
            // Pinned format may be gone at download time: fall back to the best at that height, then best.
            id != null && height != null -> "$id+bestaudio/$id/bv*[height<=$height]+ba/b[height<=$height]/b"
            id != null -> "$id+bestaudio/$id/bv*+ba/b"
            height != null -> "bv*[height<=$height]+ba/b[height<=$height]/b"
            else -> "bv*+ba/b"
        }
    }

    /** Escapes a literal title for an output template: a raw % would start a template field. */
    fun escapeTemplate(name: String): String = name.replace("%", "%%")

    private fun optionArgs(options: DownloadOptions, video: Boolean): List<Arg> = buildList {
        if (options.embedThumbnail) add(Arg("--embed-thumbnail"))
        if (options.embedMetadata) add(Arg("--embed-metadata"))
        if (video && options.embedChapters) add(Arg("--embed-chapters"))
        if (options.writeThumbnail) add(Arg("--write-thumbnail"))
        if (options.subtitles.enabled) {
            val langs = options.subtitles.languages.ifBlank { "en.*" }
            add(Arg("--sub-langs", langs))
            if (options.subtitles.auto) add(Arg("--write-auto-subs")) else add(Arg("--write-subs"))
            if (options.subtitles.embed) add(Arg("--embed-subs"))
        }
        when (options.sponsorBlock) {
            "mark" -> add(Arg("--sponsorblock-mark", "all"))
            "remove" -> add(Arg("--sponsorblock-remove", "sponsor,selfpromo"))
        }
    }

    fun isSubtitleLanguages(value: String): Boolean {
        if (value.isBlank() || value.length > 200) return false
        return value.split(',').map { it.trim() }.filter { it.isNotEmpty() }.all { token ->
            token.matches(Regex("[A-Za-z0-9.*_-]{1,20}(\\.\\*)?|all|-?[A-Za-z]{2,3}"))
        }
    }

    /** Output flags, reliability flags and the progress template. */
    fun output(template: String, playlist: Boolean = false): List<Arg> = buildList {
        add(Arg("--ignore-config"))
        add(Arg("--newline"))
        add(Arg("--no-colors"))
        // No --no-warnings: extractor warnings (PO-token, SABR, client changes) are the diagnosis.
        add(Arg("--progress"))
        add(Arg("--progress-template", progressTemplate))
        add(Arg("--print", "after_move:filepath"))
        add(Arg("--no-simulate"))
        add(Arg("--no-quiet"))
        add(Arg("--no-mtime"))
        if (!playlist) add(Arg("--no-playlist"))
        add(Arg("-o", template))
    }

    fun reliability(fragments: Int): List<Arg> = listOf(
        Arg("--retries", "5"), Arg("--fragment-retries", "5"), Arg("--extractor-retries", "2"),
        Arg("--retry-sleep", "exp=2:30"), Arg("--retry-sleep", "fragment:exp=2:30"),
        Arg("--socket-timeout", "30"), Arg("--concurrent-fragments", fragments.coerceIn(1, 8).toString()),
        Arg("--continue"),
    )

    /** aria2c for plain http(s) streams only; HLS/DASH stay on the native downloader. */
    fun aria2c(caCertificate: String?, connections: Int = 4): List<Arg> = listOf(
        Arg("--downloader", "http:libaria2c.so"),
        Arg("--downloader", "m3u8:native"),
        Arg("--downloader", "dash:native"),
        Arg(
            "--downloader-args",
            buildString {
                append("aria2c:-x $connections -s $connections -k 1M --summary-interval=1 --console-log-level=warn")
                if (caCertificate != null) append(" --ca-certificate=").append(caCertificate.replace(" ", "\\ "))
            },
        ),
    )

    /** YouTube pacing: space out the metadata requests of a burst of video jobs. */
    fun pacing(youtube: Boolean): List<Arg> = if (youtube) listOf(Arg("--sleep-requests", "1")) else emptyList()

    fun cookies(file: File): List<Arg> = listOf(Arg("--cookies", file.absolutePath))

    /** Pins one YouTube player client; null keeps yt-dlp's own default client selection. */
    fun youtubeClient(client: String?): List<Arg> =
        if (client == null) emptyList()
        else listOf(Arg("--extractor-args", "youtube:player_client=$client"))

    fun engineCache(dir: File): List<Arg> = listOf(Arg("--cache-dir", dir.absolutePath))

    /**
     * Retry headers for generic/CDN sites that 403 the engine's default client: a current
     * Android Chrome user-agent plus the page origin as Referer. (True TLS impersonation needs
     * curl_cffi, which youtubedl-android's Python does not bundle — headers are the on-device
     * fallback; sites that still refuse need cookies.)
     */
    fun browserFallback(url: String): List<Arg> {
        val host = Providers.host(url)
        return listOf(
            Arg("--user-agent", "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"),
            Arg("--add-header", "Referer:https://$host/"),
        )
    }
}

/**
 * YouTube player-client fallback chain. Evidence from Bishal's phone (v1.0.3, 2026-12-20): the
 * engine-default clients get bot-checked ("Sign in to confirm you're not a bot") and only a
 * fallback client succeeds, so starting with default made every inspect pay a failed attempt plus
 * a scary "blocked" message before options appeared. PO-token-free clients that succeed go first
 * (visionos, android_vr, web_embedded); the engine default is last, kept for networks where it
 * works and gives the richest formats. The last client that succeeded is persisted (MediaEngine)
 * and tried first next time via [ordered]. A PO-token provider (bgutil) needs a Node/server
 * sidecar and is not feasible on-device, so this chain + optional cookies is the honest
 * on-device strategy. Unknown client names on an older engine fail fast and the chain moves on.
 */
object YoutubeClients {
    /** Attempt order: PO-token-free clients first, engine default (null) last. */
    val attempts: List<String?> = listOf("visionos", "android_vr", "web_embedded", "mweb", "web_safari", null)

    /** Persisted name for the engine-default client (null in the chain). */
    const val DEFAULT_NAME = "default"

    fun name(client: String?): String = client ?: DEFAULT_NAME

    /**
     * Chain with the last successful client first. [preferred] is a persisted [name]; unknown or
     * missing values keep the default order.
     */
    fun ordered(preferred: String?): List<String?> {
        val first = when {
            preferred == null -> return attempts
            preferred == DEFAULT_NAME -> null
            preferred in attempts -> preferred
            else -> return attempts
        }
        return listOf(first) + attempts.filter { it != first }
    }

    /** True when another player client might succeed where this attempt failed. */
    fun shouldFallback(raw: String?): Boolean = ErrorMessages.clientFallbackWorthy(raw)

    /** Next attempt index after [index] in [chain] for this failure, or null when exhausted. */
    fun next(index: Int, raw: String?, chain: List<String?> = attempts): Int? =
        if (index + 1 < chain.size && shouldFallback(raw)) index + 1 else null
}
