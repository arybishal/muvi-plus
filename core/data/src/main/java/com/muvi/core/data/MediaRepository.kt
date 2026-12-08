package com.muvi.core.data

import android.content.Context
import android.os.Build
import com.muvi.core.database.MuviDb
import com.muvi.core.model.DownloadJob
import com.muvi.core.model.DownloadState
import com.muvi.core.model.LibraryItem
import com.muvi.core.model.MediaKind
import com.muvi.core.model.MusicItem
import com.muvi.core.model.SourceType
import com.muvi.core.model.VideoItem
import com.muvi.core.storage.MediaStoreScanner

class MediaRepository(context: Context) {
    private val db = MuviDb(context.applicationContext)
    private val scanner = MediaStoreScanner(context.applicationContext)

    suspend fun videos(): List<VideoItem> = db.videos()
    suspend fun video(id: String): VideoItem? = db.video(id)
    suspend fun music(): List<MusicItem> = db.music()
    suspend fun library(): List<LibraryItem> = db.library()
    suspend fun saveVideoProgress(id: String, positionMs: Long, durationMs: Long) = db.saveVideoProgress(id, positionMs, durationMs)

    suspend fun scanVideos(): List<VideoItem> {
        val items = scanner.scanVideos()
        items.forEach { db.upsertVideo(it) }
        return db.videos()
    }
    suspend fun scanMusic(): List<MusicItem> {
        val items = scanner.scanMusic()
        items.forEach { db.upsertMusic(it) }
        return db.music()
    }

    suspend fun downloads(): List<DownloadJob> = db.downloads()
    suspend fun getDownload(id: String): DownloadJob? = db.getDownload(id)
    suspend fun nextQueuedDownload(): DownloadJob? = db.nextQueuedDownload()
    suspend fun upsertDownload(job: DownloadJob) = db.upsertDownload(job)
    suspend fun updateDownloadState(id: String, state: DownloadState, error: String? = null) = db.updateDownloadState(id, state, error)
    suspend fun updateDownloadProgress(id: String, bytes: Long, total: Long?, state: DownloadState) = db.updateDownloadProgress(id, bytes, total, state)
    suspend fun completeDownload(id: String, outputUri: String, fileName: String, kind: MediaKind, size: Long) = db.completeDownload(id, outputUri, fileName, kind, size)

    suspend fun registerDownloadedFile(jobId: String, fileName: String, uri: String, kind: MediaKind, size: Long) {
        when (kind) {
            MediaKind.VIDEO -> db.upsertDownloadedVideo(jobId, fileName, uri, size)
            MediaKind.MUSIC, MediaKind.AUDIO -> db.upsertDownloadedMusic(jobId, fileName, uri, size)
            else -> db.upsertDownloadedGeneric(jobId, fileName, uri, kind, size)
        }
    }

    suspend fun deleteMedia(id: String) = db.deleteMedia(id)

    fun requiredVideoPermission(): String =
        if (Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_VIDEO else android.Manifest.permission.READ_EXTERNAL_STORAGE
    fun requiredAudioPermission(): String =
        if (Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_AUDIO else android.Manifest.permission.READ_EXTERNAL_STORAGE
}
