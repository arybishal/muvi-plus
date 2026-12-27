package com.muvi.core.model

import java.util.UUID

enum class MediaKind { VIDEO, MUSIC, AUDIO, DOCUMENT, OTHER }
enum class SourceType { LOCAL_SCAN, DOWNLOAD, IMPORTED }
enum class DownloadState { QUEUED, RUNNING, PAUSED, COMPLETED, FAILED, CANCELED }

/** How a download is fetched: direct HTTP(S), or resolved by the bundled yt-dlp engine (YouTube, TikTok, FB, 1000+ sites). */
enum class DownloadEngine { DIRECT, YTDLP }

data class VideoItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val uri: String,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val dateAdded: Long = 0L,
    val folder: String = "",
    val mimeType: String? = null,
    val positionMs: Long = 0L,
    val durationSeenMs: Long = 0L,
    /** Epoch ms of the most recent playback; 0 = never watched. Drives Continue Watching order. */
    val lastPlayedAt: Long = 0L,
)

data class MusicItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val artist: String = "Unknown artist",
    val album: String = "Unknown album",
    val uri: String,
    val durationMs: Long = 0L,
    val dateAdded: Long = 0L,
    val mimeType: String? = null,
    /** Tag genre, or empty when the file has none. */
    val genre: String = "",
)

data class LibraryItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val uri: String,
    val kind: MediaKind,
    val source: SourceType,
    val sizeBytes: Long = 0L,
    val dateAdded: Long = 0L,
    val folder: String = "",
)

data class DownloadJob(
    val id: String = UUID.randomUUID().toString(),
    val sourceUrl: String,
    val fileName: String,
    val state: DownloadState = DownloadState.QUEUED,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long? = null,
    val error: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val outputUri: String? = null,
    val kind: MediaKind = MediaKind.OTHER,
    val engine: DownloadEngine = DownloadEngine.DIRECT,
    /** Sub-folder for the saved file, e.g. the playlist title. */
    val folder: String? = null,
    /** Video quality ceiling requested for yt-dlp downloads (720, 1080, …); null = best available. */
    val maxHeight: Int? = null,
    /** Total files this job will save (playlist entry count); null when unknown or a single file. */
    val entryCount: Int? = null,
)


data class MusicPlaylist(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val trackCount: Int = 0,
)

enum class NetworkProtocol(val label: String, val defaultPort: Int) {
    FTP("FTP", 21),
    FTPS("FTPS", 21),
    SFTP("SFTP", 22),
    SMB("SMB", 445),
}

/** A saved file server. [password] is stored in the app database. */
data class NetworkServer(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val protocol: NetworkProtocol,
    val host: String,
    val port: Int = protocol.defaultPort,
    val username: String = "",
    val password: String = "",
    val anonymous: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

/** A folder or a file seen on a network server. */
data class RemoteEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long = 0L,
)

/** A queue of videos. Items keep their own resume position. */
data class VideoPlaylist(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val itemCount: Int = 0,
)
