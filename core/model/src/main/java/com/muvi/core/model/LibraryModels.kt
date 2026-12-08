package com.muvi.core.model

import java.util.UUID

enum class MediaKind { VIDEO, MUSIC, AUDIO, DOCUMENT, OTHER }
enum class SourceType { LOCAL_SCAN, DOWNLOAD, IMPORTED }
enum class DownloadState { QUEUED, RUNNING, PAUSED, COMPLETED, FAILED, CANCELED }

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
)

data class LibraryItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val uri: String,
    val kind: MediaKind,
    val source: SourceType,
    val sizeBytes: Long = 0L,
    val dateAdded: Long = 0L,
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
)
