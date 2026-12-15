package com.muvi.core.storage

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.muvi.core.model.MusicItem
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

    suspend fun scanMusic(): List<MusicItem> = withContext(Dispatchers.IO) {
        val collection = if (Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL) else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.MIME_TYPE, MediaStore.Audio.Media.SIZE,
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC}!=0"
        // Not every device or Android version has a genre column. Ask for it, then fall back.
        val withGenre = runCatching {
            context.contentResolver.query(collection, projection + MediaStore.Audio.Media.GENRE, selection, null, "${MediaStore.Audio.Media.DATE_ADDED} DESC")
        }
        val hasGenre = withGenre.isSuccess
        val cursor = if (hasGenre) withGenre.getOrNull() else context.contentResolver.query(collection, projection, selection, null, "${MediaStore.Audio.Media.DATE_ADDED} DESC")
        cursor?.use { c ->
            val id = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val title = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val album = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val dur = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val date = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val mime = c.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
            val size = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val genre = if (hasGenre) c.getColumnIndex(MediaStore.Audio.Media.GENRE) else -1
            buildList {
                while (c.moveToNext()) {
                    val durationMs = c.getLong(dur)
                    val sizeBytes = c.getLong(size)
                    // Skip short clips (notifications, voice notes) and files with no readable header.
                    if (durationMs < MIN_TRACK_DURATION_MS || sizeBytes < MIN_TRACK_BYTES) continue
                    val mediaId = c.getLong(id)
                    add(
                        MusicItem(
                            id = "music:$mediaId",
                            title = c.getString(title) ?: "Track",
                            artist = c.getString(artist) ?: "Unknown artist",
                            album = c.getString(album) ?: "Unknown album",
                            uri = ContentUris.withAppendedId(collection, mediaId).toString(),
                            durationMs = durationMs,
                            dateAdded = c.getLong(date) * 1000,
                            mimeType = c.getString(mime),
                            genre = if (genre >= 0) c.getString(genre).orEmpty() else "",
                        ),
                    )
                }
            }
        } ?: emptyList()
    }

    companion object {
        /** Clips shorter than 15 s are not put in the music library. */
        const val MIN_TRACK_DURATION_MS = 15_000L

        /** Files below 32 KB are treated as broken. */
        const val MIN_TRACK_BYTES = 32L * 1024L
    }
}
