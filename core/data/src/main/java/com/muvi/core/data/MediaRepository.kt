package com.muvi.core.data

import android.content.Context
import android.os.Build
import android.os.SystemClock
import com.muvi.core.database.MuviDb
import com.muvi.core.model.DownloadJob
import com.muvi.core.model.DownloadState
import com.muvi.core.model.LibraryItem
import com.muvi.core.model.MediaKind
import com.muvi.core.model.MusicItem
import com.muvi.core.model.SourceType
import com.muvi.core.model.VideoItem
import com.muvi.core.model.NetworkServer
import com.muvi.core.model.VideoPlaylist
import com.muvi.core.storage.MediaStoreScanner
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class MediaRepository(context: Context) {
    private val db = MuviDb(context.applicationContext)
    private val scanner = MediaStoreScanner(context.applicationContext)
    private val videoScanLock = Mutex()
    private val musicScanLock = Mutex()
    @Volatile private var lastVideoScanAt: Long? = null
    @Volatile private var lastMusicScanAt: Long? = null

    suspend fun videos(): List<VideoItem> = db.videos()
    suspend fun video(id: String): VideoItem? = db.video(id)
    suspend fun music(): List<MusicItem> = db.music()
    suspend fun library(): List<LibraryItem> = db.library()
    suspend fun saveVideoProgress(id: String, positionMs: Long, durationMs: Long) = db.saveVideoProgress(id, positionMs, durationMs)

    /**
     * Scans the device on an IO thread and writes all rows in one transaction.
     * A repeat call within [SCAN_TTL_MS] returns the stored rows, so tab switches do not rescan.
     */
    suspend fun scanVideos(): List<VideoItem> = videoScanLock.withLock {
        val now = SystemClock.elapsedRealtime()
        val last = lastVideoScanAt
        if (last != null && now - last in 0 until SCAN_TTL_MS) return@withLock db.videos()
        val items = scanner.scanVideos()
        db.upsertVideos(items)
        lastVideoScanAt = SystemClock.elapsedRealtime()
        db.videos()
    }

    suspend fun scanMusic(): List<MusicItem> = musicScanLock.withLock {
        val now = SystemClock.elapsedRealtime()
        val last = lastMusicScanAt
        if (last != null && now - last in 0 until SCAN_TTL_MS) return@withLock db.music()
        val items = scanner.scanMusic()
        db.upsertMusic(items)
        lastMusicScanAt = SystemClock.elapsedRealtime()
        db.music()
    }

    suspend fun downloads(): List<DownloadJob> = db.downloads()
    suspend fun getDownload(id: String): DownloadJob? = db.getDownload(id)
    suspend fun nextQueuedDownload(): DownloadJob? = db.nextQueuedDownload()
    suspend fun upsertDownload(job: DownloadJob) = db.upsertDownload(job)
    suspend fun updateDownloadState(id: String, state: DownloadState, error: String? = null) = db.updateDownloadState(id, state, error)
    suspend fun updateDownloadProgress(id: String, bytes: Long, total: Long?, state: DownloadState) = db.updateDownloadProgress(id, bytes, total, state)
    suspend fun completeDownload(id: String, outputUri: String, fileName: String, kind: MediaKind, size: Long) = db.completeDownload(id, outputUri, fileName, kind, size)
    suspend fun updateDownloadInfo(id: String, fileName: String, folder: String?, entryCount: Int?) = db.updateDownloadInfo(id, fileName, folder, entryCount)

    suspend fun registerDownloadedFile(jobId: String, fileName: String, uri: String, kind: MediaKind, size: Long, folder: String? = null) {
        when (kind) {
            MediaKind.VIDEO -> db.upsertDownloadedVideo(jobId, fileName, uri, size, folder)
            MediaKind.MUSIC, MediaKind.AUDIO -> db.upsertDownloadedMusic(jobId, fileName, uri, size, folder)
            else -> db.upsertDownloadedGeneric(jobId, fileName, uri, kind, size, folder)
        }
    }

    suspend fun deleteMedia(id: String) = db.deleteMedia(id)

    suspend fun playlists(): List<com.muvi.core.model.MusicPlaylist> = db.playlists()
    suspend fun createPlaylist(name: String): com.muvi.core.model.MusicPlaylist = db.createPlaylist(name)
    suspend fun deletePlaylist(id: String) = db.deletePlaylist(id)
    suspend fun addToPlaylist(playlistId: String, musicId: String) = db.addToPlaylist(playlistId, musicId)
    suspend fun removeFromPlaylist(playlistId: String, musicId: String) = db.removeFromPlaylist(playlistId, musicId)
    suspend fun renamePlaylist(id: String, name: String) = db.renamePlaylist(id, name)
    suspend fun movePlaylistItem(playlistId: String, musicId: String, newIndex: Int) = db.movePlaylistItem(playlistId, musicId, newIndex)
    suspend fun playlistMusic(playlistId: String): List<com.muvi.core.model.MusicItem> = db.playlistMusic(playlistId)

    // Saved network streams (http, rtsp, mms, and similar protocols)
    suspend fun addStream(title: String, url: String): String? = db.addStream(title, url)
    suspend fun streams(): List<VideoItem> = db.streams()

    // Saved network servers
    suspend fun networkServers(): List<NetworkServer> = db.networkServers()
    suspend fun saveNetworkServer(server: NetworkServer) = db.saveNetworkServer(server)
    suspend fun deleteNetworkServer(id: String) = db.deleteNetworkServer(id)
    suspend fun addRemoteVideo(title: String, url: String, folder: String): String? = db.addRemoteVideo(title, url, folder)

    // Video playlists (queues with auto-play next)
    suspend fun videoPlaylists(): List<VideoPlaylist> = db.videoPlaylists()
    suspend fun createVideoPlaylist(name: String): VideoPlaylist = db.createVideoPlaylist(name)
    suspend fun renameVideoPlaylist(id: String, name: String) = db.renameVideoPlaylist(id, name)
    suspend fun deleteVideoPlaylist(id: String) = db.deleteVideoPlaylist(id)
    suspend fun addVideoToPlaylist(playlistId: String, videoId: String) = db.addVideoToPlaylist(playlistId, videoId)
    suspend fun removeVideoFromPlaylist(playlistId: String, videoId: String) = db.removeVideoFromPlaylist(playlistId, videoId)
    suspend fun moveVideoInPlaylist(playlistId: String, videoId: String, up: Boolean) = db.moveVideoInPlaylist(playlistId, videoId, up)
    suspend fun videoPlaylistItems(playlistId: String): List<VideoItem> = db.videoPlaylistItems(playlistId)
    suspend fun nextVideoInPlaylist(videoId: String): String? = db.nextVideoInPlaylist(videoId)

    fun requiredVideoPermission(): String =
        if (Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_VIDEO else android.Manifest.permission.READ_EXTERNAL_STORAGE
    fun requiredAudioPermission(): String =
        if (Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_AUDIO else android.Manifest.permission.READ_EXTERNAL_STORAGE

    private companion object {
        /** How long a completed scan stays fresh for the next screen entry. */
        const val SCAN_TTL_MS = 15_000L
    }
}
