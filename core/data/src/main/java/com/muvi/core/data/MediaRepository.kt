package com.muvi.core.data

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Result of a rename or delete on a video file. */
sealed interface VideoFileResult {
    data object Success : VideoFileResult
    /** Android asks the user to allow the change to this file. Retry the call after consent. */
    data class NeedsConsent(val intentSender: IntentSender) : VideoFileResult
    data class Failure(val message: String) : VideoFileResult
}

class MediaRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db = MuviDb(appContext)
    private val scanner = MediaStoreScanner(appContext)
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
    suspend fun scanVideos(force: Boolean = false): List<VideoItem> = videoScanLock.withLock {
        val now = SystemClock.elapsedRealtime()
        val last = lastVideoScanAt
        if (!force && last != null && now - last in 0 until SCAN_TTL_MS) return@withLock db.videos()
        val scanned = scanner.scanVideos(verifyFiles = true)
        val scannedUris = scanned.map { it.uri }.toSet()
        // Drop video rows whose file is gone (deleted in a file manager app).
        db.videos().forEach { video ->
            val uri = Uri.parse(video.uri)
            val missing = when (uri.scheme?.lowercase()) {
                ContentResolver.SCHEME_CONTENT -> video.uri !in scannedUris
                ContentResolver.SCHEME_FILE -> uri.path?.let { !File(it).exists() } ?: true
                else -> false // saved streams and network links stay in the library
            }
            if (missing) db.deleteMedia(video.id)
        }
        db.pruneLocalVideos(scannedUris)
        db.upsertVideos(scanned)
        lastVideoScanAt = SystemClock.elapsedRealtime()
        db.videos()
    }

    /** Forces the next [scanVideos] call to read the device again. */
    fun invalidateVideoScan() {
        lastVideoScanAt = null
    }

    /**
     * Renames a video. For a file on the phone this also renames it in MediaStore or on disk,
     * so the file manager and other apps see the new name. Streams only change their label.
     */
    suspend fun renameVideo(item: VideoItem, newName: String): VideoFileResult = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return@withContext VideoFileResult.Failure("Name cannot be empty")
        val displayName = withExtension(trimmed, item.title)
        val uri = Uri.parse(item.uri)
        when (uri.scheme?.lowercase()) {
            ContentResolver.SCHEME_CONTENT -> {
                // Android 9 and older update the MediaStore row but keep the old file name,
                // so rename the real file on disk and rescan it.
                if (Build.VERSION.SDK_INT < 29) {
                    val path = mediaStorePath(uri)
                    val source = path?.let { File(it) }
                    if (source != null && source.exists()) {
                        val target = File(source.parentFile, displayName)
                        if (target.exists() && target.canonicalPath != source.canonicalPath) {
                            return@withContext VideoFileResult.Failure("A file with that name already exists")
                        }
                        if (!source.renameTo(target)) {
                            return@withContext VideoFileResult.Failure("Could not rename this file")
                        }
                        runCatching { appContext.contentResolver.delete(uri, null, null) }
                        MediaScannerConnection.scanFile(appContext, arrayOf(target.absolutePath), null, null)
                        db.renameVideo(item.id, displayName)
                        lastVideoScanAt = null
                        return@withContext VideoFileResult.Success
                    }
                }
                try {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    }
                    val updated = appContext.contentResolver.update(uri, values, null, null)
                    if (updated <= 0) return@withContext VideoFileResult.Failure("Could not rename this file")
                } catch (e: SecurityException) {
                    consentFor(e)?.let { return@withContext VideoFileResult.NeedsConsent(it) }
                    return@withContext VideoFileResult.Failure("Permission is needed to rename this file")
                } catch (e: Exception) {
                    return@withContext VideoFileResult.Failure(e.message ?: "Could not rename this file")
                }
                db.renameVideo(item.id, displayName)
            }
            ContentResolver.SCHEME_FILE -> {
                val source = uri.path?.let { File(it) }
                    ?: return@withContext VideoFileResult.Failure("Could not rename this file")
                val target = File(source.parentFile, displayName)
                if (target.exists() && target.canonicalPath != source.canonicalPath) {
                    return@withContext VideoFileResult.Failure("A file with that name already exists")
                }
                if (!source.renameTo(target)) return@withContext VideoFileResult.Failure("Could not rename this file")
                db.renameVideo(item.id, displayName, Uri.fromFile(target).toString())
            }
            else -> db.renameVideo(item.id, displayName)
        }
        lastVideoScanAt = null
        VideoFileResult.Success
    }

    /**
     * Deletes a video. For a file on the phone this removes the file from storage as well as
     * from the library. Streams and remote links only lose their saved row.
     */
    suspend fun deleteVideo(item: VideoItem): VideoFileResult = withContext(Dispatchers.IO) {
        val uri = Uri.parse(item.uri)
        when (uri.scheme?.lowercase()) {
            ContentResolver.SCHEME_CONTENT -> {
                try {
                    appContext.contentResolver.delete(uri, null, null)
                } catch (e: SecurityException) {
                    consentFor(e)?.let { return@withContext VideoFileResult.NeedsConsent(it) }
                    return@withContext VideoFileResult.Failure("Permission is needed to delete this file")
                } catch (e: Exception) {
                    return@withContext VideoFileResult.Failure(e.message ?: "Could not delete this file")
                }
            }
            ContentResolver.SCHEME_FILE -> {
                uri.path?.let { path ->
                    val file = File(path)
                    if (file.exists() && !file.delete()) {
                        return@withContext VideoFileResult.Failure("Could not delete this file")
                    }
                }
            }
            else -> Unit
        }
        db.deleteMedia(item.id)
        lastVideoScanAt = null
        VideoFileResult.Success
    }

    private fun mediaStorePath(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun consentFor(error: SecurityException): IntentSender? {
        if (Build.VERSION.SDK_INT < 29) return null
        val recoverable = error as? android.app.RecoverableSecurityException ?: return null
        return recoverable.userAction.actionIntent.intentSender
    }

    private fun withExtension(newName: String, original: String): String {
        val given = newName.substringAfterLast('.', "")
        val hasExtension = given.isNotEmpty() && given.length <= 8 && given.none { it.isWhitespace() } && given != newName
        if (hasExtension) return newName
        val ext = original.substringAfterLast('.', "")
        val hasExt = ext.isNotEmpty() && ext.length <= 8 && ext != original && ext.none { it.isWhitespace() }
        return if (hasExt) "$newName.$ext" else newName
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
