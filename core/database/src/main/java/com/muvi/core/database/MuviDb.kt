package com.muvi.core.database

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.muvi.core.model.DownloadJob
import com.muvi.core.model.DownloadState
import com.muvi.core.model.LibraryItem
import com.muvi.core.model.MediaKind
import com.muvi.core.model.MusicItem
import com.muvi.core.model.SourceType
import com.muvi.core.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MuviDb(context: Context) : SQLiteOpenHelper(context, "muvi.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE media_items(
            id TEXT PRIMARY KEY, type TEXT NOT NULL, source TEXT NOT NULL, title TEXT NOT NULL,
            uri TEXT NOT NULL UNIQUE, mime TEXT, size INTEGER NOT NULL, duration INTEGER NOT NULL,
            date_added INTEGER NOT NULL, folder TEXT, artist TEXT, album TEXT,
            position_ms INTEGER NOT NULL DEFAULT 0, duration_seen_ms INTEGER NOT NULL DEFAULT 0
        )""")
        db.execSQL("""CREATE TABLE downloads(
            id TEXT PRIMARY KEY, source_url TEXT NOT NULL, file_name TEXT NOT NULL, state TEXT NOT NULL,
            bytes_downloaded INTEGER NOT NULL, total_bytes INTEGER, error TEXT, created_at INTEGER NOT NULL,
            output_uri TEXT, kind TEXT NOT NULL
        )""")
        db.execSQL("CREATE INDEX idx_media_type_date ON media_items(type, date_added DESC)")
        db.execSQL("CREATE INDEX idx_downloads_created ON downloads(created_at DESC)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE media_items ADD COLUMN position_ms INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE media_items ADD COLUMN duration_seen_ms INTEGER NOT NULL DEFAULT 0")
        }
    }

    suspend fun upsertVideo(v: VideoItem) = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("media_items", null, ContentValues().apply {
            put("id", v.id); put("type", MediaKind.VIDEO.name); put("source", SourceType.LOCAL_SCAN.name)
            put("title", v.title); put("uri", v.uri); put("mime", v.mimeType); put("size", v.sizeBytes)
            put("duration", v.durationMs); put("date_added", v.dateAdded); put("folder", v.folder)
        }, SQLiteDatabase.CONFLICT_IGNORE)
        writableDatabase.execSQL(
            "UPDATE media_items SET title=?, mime=?, size=?, duration=?, date_added=?, folder=? WHERE id=?",
            arrayOf(v.title, v.mimeType, v.sizeBytes, v.durationMs, v.dateAdded, v.folder, v.id)
        )
    }
    suspend fun upsertMusic(m: MusicItem) = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("media_items", null, ContentValues().apply {
            put("id", m.id); put("type", MediaKind.MUSIC.name); put("source", SourceType.LOCAL_SCAN.name)
            put("title", m.title); put("uri", m.uri); put("mime", m.mimeType); put("size", 0L)
            put("duration", m.durationMs); put("date_added", m.dateAdded); put("artist", m.artist); put("album", m.album)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }
    suspend fun upsertDownload(d: DownloadJob) = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("downloads", null, ContentValues().apply {
            put("id", d.id); put("source_url", d.sourceUrl); put("file_name", d.fileName); put("state", d.state.name)
            put("bytes_downloaded", d.bytesDownloaded); if (d.totalBytes != null) put("total_bytes", d.totalBytes) else putNull("total_bytes")
            put("error", d.error); put("created_at", d.createdAt); put("output_uri", d.outputUri); put("kind", d.kind.name)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }
    suspend fun updateDownloadState(id: String, state: DownloadState, error: String? = null) = withContext(Dispatchers.IO) {
        writableDatabase.execSQL("UPDATE downloads SET state=?, error=? WHERE id=?", arrayOf(state.name, error, id))
    }
    suspend fun updateDownloadProgress(id: String, bytes: Long, total: Long?, state: DownloadState) = withContext(Dispatchers.IO) {
        writableDatabase.execSQL("UPDATE downloads SET bytes_downloaded=?, total_bytes=?, state=?, error=NULL WHERE id=?", arrayOf(bytes, total, state.name, id))
    }
    suspend fun completeDownload(id: String, outputUri: String, fileName: String, kind: MediaKind, size: Long) = withContext(Dispatchers.IO) {
        writableDatabase.execSQL("UPDATE downloads SET state=?, output_uri=?, file_name=?, kind=?, bytes_downloaded=?, total_bytes=?, error=NULL WHERE id=?",
            arrayOf(DownloadState.COMPLETED.name, outputUri, fileName, kind.name, size, size, id))
    }
    suspend fun getDownload(id: String): DownloadJob? = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery("SELECT id,source_url,file_name,state,bytes_downloaded,total_bytes,error,created_at,output_uri,kind FROM downloads WHERE id=? LIMIT 1", arrayOf(id)).use { c ->
            if (c.moveToFirst()) DownloadJob(c.getString(0), c.getString(1), c.getString(2), DownloadState.valueOf(c.getString(3)), c.getLong(4), if (c.isNull(5)) null else c.getLong(5), c.getString(6), c.getLong(7), c.getString(8), MediaKind.valueOf(c.getString(9))) else null
        }
    }
    suspend fun nextQueuedDownload(): DownloadJob? = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery("SELECT id,source_url,file_name,state,bytes_downloaded,total_bytes,error,created_at,output_uri,kind FROM downloads WHERE state='QUEUED' ORDER BY created_at ASC LIMIT 1", null).use { c ->
            if (c.moveToFirst()) DownloadJob(c.getString(0), c.getString(1), c.getString(2), DownloadState.valueOf(c.getString(3)), c.getLong(4), if (c.isNull(5)) null else c.getLong(5), c.getString(6), c.getLong(7), c.getString(8), MediaKind.valueOf(c.getString(9))) else null
        }
    }

    suspend fun upsertDownloadedVideo(jobId: String, fileName: String, uri: String, size: Long) = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("media_items", null, ContentValues().apply {
            put("id", "dl:$jobId"); put("type", MediaKind.VIDEO.name); put("source", SourceType.DOWNLOAD.name)
            put("title", fileName); put("uri", uri); put("mime", guessMime(fileName)); put("size", size)
            put("duration", 0L); put("date_added", System.currentTimeMillis()); put("folder", "MUVI Downloads")
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }
    suspend fun upsertDownloadedMusic(jobId: String, fileName: String, uri: String, size: Long) = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("media_items", null, ContentValues().apply {
            put("id", "dl:$jobId"); put("type", MediaKind.MUSIC.name); put("source", SourceType.DOWNLOAD.name)
            put("title", fileName.substringBeforeLast('.')); put("uri", uri); put("mime", guessMime(fileName)); put("size", size)
            put("duration", 0L); put("date_added", System.currentTimeMillis()); put("artist", "Downloaded"); put("album", "MUVI Downloads")
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }
    suspend fun upsertDownloadedGeneric(jobId: String, fileName: String, uri: String, kind: MediaKind, size: Long) = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("media_items", null, ContentValues().apply {
            put("id", "dl:$jobId"); put("type", kind.name); put("source", SourceType.DOWNLOAD.name)
            put("title", fileName); put("uri", uri); put("mime", guessMime(fileName)); put("size", size)
            put("duration", 0L); put("date_added", System.currentTimeMillis()); put("folder", "MUVI Downloads")
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    suspend fun videos(): List<VideoItem> = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery("SELECT id,title,uri,duration,size,date_added,folder,mime,position_ms,duration_seen_ms FROM media_items WHERE type='VIDEO' ORDER BY date_added DESC", null).use { c ->
            buildList { while (c.moveToNext()) add(VideoItem(c.getString(0), c.getString(1), c.getString(2), c.getLong(3), c.getLong(4), c.getLong(5), c.getString(6) ?: "", c.getString(7), c.getLong(8), c.getLong(9))) }
        }
    }
    suspend fun video(id: String): VideoItem? = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery("SELECT id,title,uri,duration,size,date_added,folder,mime,position_ms,duration_seen_ms FROM media_items WHERE id=? LIMIT 1", arrayOf(id)).use { c ->
            if (c.moveToFirst()) VideoItem(c.getString(0), c.getString(1), c.getString(2), c.getLong(3), c.getLong(4), c.getLong(5), c.getString(6) ?: "", c.getString(7), c.getLong(8), c.getLong(9)) else null
        }
    }
    suspend fun saveVideoProgress(id: String, positionMs: Long, durationMs: Long) = withContext(Dispatchers.IO) {
        writableDatabase.execSQL("UPDATE media_items SET position_ms=?, duration_seen_ms=? WHERE id=?", arrayOf(positionMs, durationMs, id))
    }
    suspend fun music(): List<MusicItem> = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery("SELECT id,title,artist,album,uri,duration,date_added,mime FROM media_items WHERE type='MUSIC' ORDER BY date_added DESC", null).use { c ->
            buildList { while (c.moveToNext()) add(MusicItem(c.getString(0), c.getString(1), c.getString(2) ?: "Unknown artist", c.getString(3) ?: "Unknown album", c.getString(4), c.getLong(5), c.getLong(6), c.getString(7))) }
        }
    }
    suspend fun library(): List<LibraryItem> = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery("SELECT id,title,uri,type,source,size,date_added FROM media_items ORDER BY date_added DESC", null).use { c ->
            buildList { while (c.moveToNext()) add(LibraryItem(c.getString(0), c.getString(1), c.getString(2), MediaKind.valueOf(c.getString(3)), SourceType.valueOf(c.getString(4)), c.getLong(5), c.getLong(6))) }
        }
    }
    suspend fun downloads(): List<DownloadJob> = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery("SELECT id,source_url,file_name,state,bytes_downloaded,total_bytes,error,created_at,output_uri,kind FROM downloads ORDER BY created_at DESC", null).use { c ->
            buildList { while (c.moveToNext()) add(DownloadJob(c.getString(0), c.getString(1), c.getString(2), DownloadState.valueOf(c.getString(3)), c.getLong(4), if (c.isNull(5)) null else c.getLong(5), c.getString(6), c.getLong(7), c.getString(8), MediaKind.valueOf(c.getString(9)))) }
        }
    }

    suspend fun deleteMedia(id: String) = withContext(Dispatchers.IO) {
        writableDatabase.execSQL("DELETE FROM media_items WHERE id=?", arrayOf(id))
    }

    private fun guessMime(name: String): String? = when (name.substringAfterLast('.', "").lowercase()) {
        "mp4" -> "video/mp4"; "mkv" -> "video/x-matroska"; "webm" -> "video/webm"; "mov" -> "video/quicktime"
        "mp3" -> "audio/mpeg"; "m4a" -> "audio/mp4"; "aac" -> "audio/aac"; "wav" -> "audio/wav"; "ogg" -> "audio/ogg"; "flac" -> "audio/flac"
        "jpg", "jpeg" -> "image/jpeg"; "png" -> "image/png"; "pdf" -> "application/pdf"
        else -> null
    }
}
