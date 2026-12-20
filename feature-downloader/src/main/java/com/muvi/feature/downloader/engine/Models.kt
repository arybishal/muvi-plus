package com.muvi.feature.downloader.engine

/**
 * The typed engine model of MUVI's download feature: jobs, media info, format intents and settings.
 * Ported from the MUVI desktop/Android studio engine so the phone speaks the same product language.
 */

enum class JobStatus(val wire: String) {
    QUEUED("queued"), PREPARING("preparing"), DOWNLOADING("downloading"), PROCESSING("processing"),
    COMPLETED("completed"), FAILED("failed"), CANCELLED("cancelled"), PAUSED("paused");

    val active: Boolean get() = this == QUEUED || this == PREPARING || this == DOWNLOADING || this == PROCESSING

    companion object {
        fun of(value: String?): JobStatus = entries.firstOrNull { it.wire == value } ?: FAILED
    }
}

enum class MediaKind(val wire: String) { VIDEO("video"), AUDIO("audio"), PHOTOS("gallery") }

data class VideoOption(
    val id: String,
    val height: Int,
    val width: Int?,
    val fps: Int?,
    val codec: String,
    val ext: String,
    val formatId: String,
    val hasAudio: Boolean,
    val size: Long?,
    val sizeApprox: Boolean,
    val tbr: Double?,
)

data class AudioOption(
    val id: String,
    val formatId: String,
    val codec: String,
    val ext: String,
    val abr: Double?,
    val size: Long?,
    val sizeApprox: Boolean,
    val language: String?,
)

data class SubtitleTrack(val lang: String, val name: String?, val auto: Boolean)

/** One file of a photo post; [position] is 1-based and is what a range selects. */
data class GalleryItem(val position: Int, val url: String, val photo: Boolean)

data class GalleryPost(val count: Int, val previews: List<String>, val items: List<GalleryItem>, val truncated: Boolean)

data class MediaInfo(
    val url: String,
    val webpageUrl: String?,
    val title: String,
    val uploader: String?,
    val duration: Double?,
    val thumbnail: String?,
    val extractor: String?,
    val provider: String,
    val isLive: Boolean,
    val video: List<VideoOption>,
    val audio: List<AudioOption>,
    val subtitles: List<SubtitleTrack>,
    val chapters: Int,
    val playlistUrl: String? = null,
    val gallery: GalleryPost? = null,
    /** Cached inspect info-json on disk; the download reuses it via --load-info-json when still fresh. */
    val infoJsonPath: String? = null,
)

/** Structured intent. Only [ArgsPolicy] turns this into validated yt-dlp arguments. */
sealed interface FormatRequest {
    data class Video(
        val maxHeight: Int? = null,
        val formatId: String? = null,
        /** mp4 | mkv | webm */
        val container: String = "mp4",
        /** auto | h264 | hevc | vp9 | av1 */
        val codec: String = "auto",
    ) : FormatRequest

    data class Audio(
        /** mp3 | m4a | opus | flac | wav | best */
        val target: String = "mp3",
        /** best | 320 | 256 | 192 | 128 */
        val quality: String = "best",
        val formatId: String? = null,
    ) : FormatRequest

    /** The photos of a post: [items] are the chosen 1-based positions (null = all [count]). */
    data class Gallery(val count: Int, val items: List<Int>? = null) : FormatRequest
}

data class SubtitleOptions(val enabled: Boolean = false, val languages: String = "en.*", val auto: Boolean = false, val embed: Boolean = true)

data class DownloadOptions(
    val subtitles: SubtitleOptions = SubtitleOptions(),
    // Embeds default OFF: they need ffmpeg post-processing, which is the most fragile step
    // (incl. 16 KB-page devices where the bundled ffmpeg may not load at all).
    val embedThumbnail: Boolean = false,
    val embedMetadata: Boolean = false,
    val embedChapters: Boolean = false,
    /** off | mark | remove */
    val sponsorBlock: String = "off",
    val writeThumbnail: Boolean = false,
)

/** Presets used for defaults and collection downloads. Order is the UI order. */
enum class DownloadPreset(val wire: String, val label: String) {
    BEST("best", "Best quality"),
    P2160("2160", "4K · 2160p"),
    P1440("1440", "2K · 1440p"),
    P1080("1080", "Full HD · 1080p"),
    P720("720", "HD · 720p"),
    P480("480", "SD · 480p"),
    MP3("audio-mp3", "Audio · MP3"),
    M4A("audio-m4a", "Audio · M4A"),
    OPUS("audio-opus", "Audio · Opus"),
    FLAC("audio-flac", "Audio · FLAC");

    val audio: Boolean get() = wire.startsWith("audio")

    companion object {
        fun of(value: String?): DownloadPreset = entries.firstOrNull { it.wire == value } ?: BEST
    }
}

/** Collection a job belongs to when the user keeps a playlist together. */
data class JobGroup(val id: String, val title: String, val url: String, val kind: String = "playlist")

data class Job(
    val id: String,
    val url: String,
    val title: String,
    val thumbnail: String?,
    val uploader: String?,
    val duration: Double?,
    val provider: String?,
    val label: String,
    val kind: MediaKind,
    val status: JobStatus,
    /** 0–100 */
    val percent: Float = 0f,
    /** bytes/second */
    val speed: Long? = null,
    /** seconds */
    val eta: Long? = null,
    val downloadedBytes: Long? = null,
    val totalBytes: Long? = null,
    val expectedSize: Long? = null,
    val fileSize: Long? = null,
    /** Human processing phase, e.g. "Merging", "Converting to MP3". */
    val phase: String? = null,
    val error: String? = null,
    val file: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val attempt: Int = 1,
    val group: JobGroup? = null,
    /** Automatic retries already used (0–[RetryPolicy.MAX]). */
    val retryCount: Int = 0,
    /** Epoch millis when a pending automatic retry starts. */
    val retryAt: Long? = null,
    /** Scrubbed raw failure text behind [error]. */
    val errorDetail: String? = null,
    /** Folder the files landed in, relative to the downloads root (playlists). */
    val folder: String? = null,
)

data class PlaylistEntry(
    val url: String,
    val title: String?,
    val thumbnail: String?,
    val uploader: String?,
    val duration: Double?,
    val position: Int,
    /** Why it cannot be downloaded (private, deleted); shown, never selected. */
    val unavailable: String? = null,
)

data class PlaylistDiscovery(
    val id: String,
    val url: String,
    val title: String?,
    val entries: List<PlaylistEntry>,
    /** discovering | completed | cancelled | failed */
    val state: String,
    val error: String?,
    val truncated: Boolean,
)

data class ToolStatus(val name: String, val state: String, val version: String?, val message: String? = null)

/**
 * Visible engine state for UI/diagnostics. [phase] is one of
 * checking | updating | ready | error. [lastError] is the most recent scrubbed
 * failure detail (inspect or download), kept so users can copy it for support.
 */
data class EngineState(
    val phase: String = "checking",
    val version: String? = null,
    val lastUpdatedAt: Long = 0L,
    val updateError: String? = null,
    val ffmpegAvailable: Boolean? = null,
    val aria2cAvailable: Boolean? = null,
    val lastError: String? = null,
)

data class EngineSettings(
    /** platform | flat — a folder per site, or everything in the root. */
    val organization: String = "platform",
    /** Parallel downloads 1–4. */
    val concurrency: Int = 2,
    /** Concurrent fragments per download 1–16. */
    val fragments: Int = 4,
    val defaultPreset: DownloadPreset = DownloadPreset.BEST,
    val options: DownloadOptions = DownloadOptions(),
    /** stable | nightly */
    val channel: String = "stable",
    val autoUpdate: Boolean = true,
    val wifiOnly: Boolean = false,
    /** aria2c multi-connection transfers for direct https streams. */
    val turbo: Boolean = false,
)

sealed interface InspectResult {
    data class Media(val media: MediaInfo) : InspectResult
    data class Collection(val url: String, val title: String?) : InspectResult
}
