package com.muvi.core.storage

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.muvi.core.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaStoreScanner(private val context: Context) {
    /**
     * Lists the videos on the device. [verifyFiles] also opens each file, so an entry that
     * MediaStore still lists after the file was deleted from a file manager is dropped.
     */
    suspend fun scanVideos(verifyFiles: Boolean = true): List<VideoItem> = withContext(Dispatchers.IO) {
        val collection = if (Build.VERSION.SDK_INT >= 29) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL) else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME, MediaStore.Video.Media.DURATION, MediaStore.Video.Media.SIZE, MediaStore.Video.Media.DATE_ADDED, MediaStore.Video.Media.BUCKET_DISPLAY_NAME, MediaStore.Video.Media.MIME_TYPE)
        context.contentResolver.query(collection, projection, null, null, "${MediaStore.Video.Media.DATE_ADDED} DESC")?.use { c ->
            val id = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val name = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val dur = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            val size = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            val date = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
            val folder = c.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val mime = c.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
            buildList {
                while (c.moveToNext()) {
                    val mediaId = c.getLong(id)
                    val contentUri = ContentUris.withAppendedId(collection, mediaId)
                    if (verifyFiles && !canOpen(contentUri)) continue
                    add(VideoItem(id = "video:$mediaId", title = c.getString(name) ?: "Video", uri = contentUri.toString(), durationMs = c.getLong(dur), sizeBytes = c.getLong(size), dateAdded = c.getLong(date) * 1000, folder = c.getString(folder) ?: "", mimeType = c.getString(mime)))
                }
            }
        } ?: emptyList()
    }

    private fun canOpen(uri: android.net.Uri): Boolean = runCatching {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
    }.getOrDefault(false)

}
