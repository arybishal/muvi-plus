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
    @Volatile private var lastVideoScanAt: Long? = null

    suspend fun videos(): List<VideoItem> = db.videos()
    suspend fun video(id: String): VideoItem? = db.video(id)
    suspend fun library(): List<LibraryItem> = db.library()
    suspend fun saveVideoProgress(id: String, positionMs: Long, durationMs: Long) = db.saveVideoProgress(id, positionMs, durationMs)
    suspend fun recordExternalVideoProgress(title: String, uri: String, positionMs: Long, durationMs: Long) =
        db.recordExternalVideoProgress(title, uri, positionMs, durationMs)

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
        db.videos().filterNot { it.id.startsWith("ext:") }.forEach { video ->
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


    /**
     * Renames a folder by moving its videos to a sibling folder with the new name
     * (MediaStore RELATIVE_PATH on Android 10+, real directory rename for file:// rows).
     * Scoped-storage consent is requested once for the whole batch on Android 11+;
     * retry the call after consent. Never throws.
     */
    suspend fun renameFolder(videos: List<VideoItem>, newName: String): VideoFileResult = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return@withContext VideoFileResult.Failure("Folder name cannot be empty")
        if (trimmed.any { it in "/\\:*?\"<>|" } || trimmed == "." || trimmed == "..") {
            return@withContext VideoFileResult.Failure("Folder name cannot contain / \\ : * ? \" < > |")
        }
        if (videos.isEmpty()) return@withContext VideoFileResult.Failure("This folder has no videos")
        val contentUris = videos.map { Uri.parse(it.uri) }.filter { it.scheme?.lowercase() == ContentResolver.SCHEME_CONTENT }
        val fileVideos = videos.filter { Uri.parse(it.uri).scheme?.lowercase() == ContentResolver.SCHEME_FILE }
        try {
            if (contentUris.isNotEmpty()) {
                if (Build.VERSION.SDK_INT < 29) {
                    // Pre-scoped-storage: rename the real directory when all files share one parent.
                    val parents = contentUris.mapNotNull { mediaStorePath(it)?.let { path -> File(path).parentFile } }.distinctBy { it.absolutePath }
                    val parent = parents.singleOrNull()
                        ?: return@withContext VideoFileResult.Failure("These videos are in different places, so the folder cannot be renamed")
                    val target = File(parent.parentFile, trimmed)
                    if (target.exists() && target.canonicalPath != parent.canonicalPath) {
                        return@withContext VideoFileResult.Failure("A folder with that name already exists")
                    }
                    if (!parent.renameTo(target)) return@withContext VideoFileResult.Failure("Could not rename this folder")
                    MediaScannerConnection.scanFile(appContext, target.listFiles()?.map { it.absolutePath }?.toTypedArray() ?: emptyArray(), null, null)
                } else {
                    for (uri in contentUris) {
                        val current = relativePathOf(uri)
                        val segments = current.split('/').filter { it.isNotBlank() }
                        val moved = (segments.dropLast(1) + trimmed).joinToString("/") + "/"
                        val values = ContentValues().apply { put(MediaStore.MediaColumns.RELATIVE_PATH, moved) }
                        appContext.contentResolver.update(uri, values, null, null)
                    }
                }
            }
            if (fileVideos.isNotEmpty()) {
                val parents = fileVideos.mapNotNull { Uri.parse(it.uri).path?.let { path -> File(path).parentFile } }.distinctBy { it.absolutePath }
                val parent = parents.singleOrNull()
                    ?: return@withContext VideoFileResult.Failure("These videos are in different places, so the folder cannot be renamed")
                val target = File(parent.parentFile, trimmed)
                if (target.exists() && target.canonicalPath != parent.canonicalPath) {
                    return@withContext VideoFileResult.Failure("A folder with that name already exists")
                }
                if (!parent.renameTo(target)) return@withContext VideoFileResult.Failure("Could not rename this folder")
            }
        } catch (e: SecurityException) {
            batchConsent(contentUris, write = true)?.let { return@withContext VideoFileResult.NeedsConsent(it) }
            consentFor(e)?.let { return@withContext VideoFileResult.NeedsConsent(it) }
            return@withContext VideoFileResult.Failure("Permission is needed to rename this folder")
        } catch (e: Exception) {
            return@withContext VideoFileResult.Failure(e.message ?: "Could not rename this folder")
        }
        db.renameFolder(videos.map { it.id }, trimmed)
        lastVideoScanAt = null
        VideoFileResult.Success
    }

    /**
     * Deletes every video in a folder from storage and the library. On Android 11+ a single
     * system consent covers the batch (the system performs the delete; the retry call then
     * just cleans the library rows). Never throws, never silent: failures come back as
     * [VideoFileResult.Failure]/[VideoFileResult.NeedsConsent].
     */
    suspend fun deleteFolder(videos: List<VideoItem>): VideoFileResult = withContext(Dispatchers.IO) {
        if (videos.isEmpty()) return@withContext VideoFileResult.Success
        val contentUris = videos.map { Uri.parse(it.uri) }.filter { it.scheme?.lowercase() == ContentResolver.SCHEME_CONTENT }
        try {
            for (video in videos) {
                val uri = Uri.parse(video.uri)
                when (uri.scheme?.lowercase()) {
                    ContentResolver.SCHEME_CONTENT -> appContext.contentResolver.delete(uri, null, null)
                    ContentResolver.SCHEME_FILE -> uri.path?.let { path ->
                        val file = File(path)
                        if (file.exists() && !file.delete()) {
                            return@withContext VideoFileResult.Failure("Could not delete \"${video.title}\"")
                        }
                    }
                    else -> Unit
                }
            }
        } catch (e: SecurityException) {
            batchConsent(contentUris, write = false)?.let { return@withContext VideoFileResult.NeedsConsent(it) }
            consentFor(e)?.let { return@withContext VideoFileResult.NeedsConsent(it) }
            return@withContext VideoFileResult.Failure("Permission is needed to delete this folder")
        } catch (e: Exception) {
            return@withContext VideoFileResult.Failure(e.message ?: "Could not delete this folder")
        }
        videos.forEach { db.deleteMedia(it.id) }
        lastVideoScanAt = null
        VideoFileResult.Success
    }

    private fun relativePathOf(uri: Uri): String = runCatching {
        appContext.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.RELATIVE_PATH), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0).orEmpty() else ""
        }.orEmpty()
    }.getOrDefault("")

    /** One system consent for a batch write/delete (Android 11+), or null when unavailable. */
    private fun batchConsent(uris: List<Uri>, write: Boolean): IntentSender? {
        if (Build.VERSION.SDK_INT < 30 || uris.isEmpty()) return null
        return runCatching {
            if (write) MediaStore.createWriteRequest(appContext.contentResolver, uris).intentSender
            else MediaStore.createDeleteRequest(appContext.contentResolver, uris).intentSender
        }.getOrNull()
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

    private companion object {
        /** How long a completed scan stays fresh for the next screen entry. */
        const val SCAN_TTL_MS = 15_000L
    }
}
