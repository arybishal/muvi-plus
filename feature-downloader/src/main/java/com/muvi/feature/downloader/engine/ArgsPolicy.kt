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

    /** The format selection and the options of a download, in the order the engine receives them. */
    fun download(request: FormatRequest, options: DownloadOptions): List<Arg> = buildList {
        when (request) {
            is FormatRequest.Video -> {
                add(Arg("--format", videoSelector(request)))
                add(Arg("--merge-output-format", request.container))
                // Phone hardware decodes H.264/AAC far more reliably than AV1 or VP9 + Opus in an MP4, and a
                // file the player cannot decode is a broken download even when the transfer succeeded.
                add(Arg("--format-sort", if (request.codec == "auto") "vcodec:h264,acodec:aac" else "vcodec:${request.codec},acodec:aac"))
            }
            is FormatRequest.Audio -> {
                request.formatId?.let { add(Arg("--format", it)) }
                if (request.target != "best") {
                    add(Arg("--extract-audio"))
                    add(Arg("--audio-format", request.target))
                }
                add(Arg("--audio-quality", if (request.quality == "best") "0" else "${request.quality}K"))
            }
            is FormatRequest.Gallery -> Unit
        }
        addAll(optionArgs(options, request !is FormatRequest.Audio))
    }

    private fun videoSelector(request: FormatRequest.Video): String {
        val id = request.formatId
        val height = request.maxHeight
        return when {
            id != null -> "$id+bestaudio/$id/best"
            height != null -> "bv*[height<=$height]+ba/b[height<=$height]/b"
            else -> "bv*+ba/b"
        }
    }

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
        add(Arg("--no-warnings"))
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
        Arg("--retries", "10"), Arg("--fragment-retries", "10"), Arg("--extractor-retries", "3"),
        Arg("--retry-sleep", "exp=1:20"), Arg("--retry-sleep", "fragment:exp=1:20"),
        Arg("--socket-timeout", "20"), Arg("--concurrent-fragments", fragments.coerceIn(1, 16).toString()),
        Arg("--continue"),
    )

    /** aria2c for plain http(s) streams only; HLS/DASH stay on the native downloader. */
    fun aria2c(caCertificate: String?, connections: Int = 8): List<Arg> = listOf(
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
    fun pacing(youtube: Boolean): List<Arg> = if (youtube) listOf(Arg("--sleep-requests", "0.75")) else emptyList()

    fun cookies(file: File): List<Arg> = listOf(Arg("--cookies", file.absolutePath))

    fun engineCache(dir: File): List<Arg> = listOf(Arg("--cache-dir", dir.absolutePath))
}
