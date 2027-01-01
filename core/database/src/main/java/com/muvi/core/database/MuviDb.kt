package com.muvi.core.database

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.muvi.core.model.DownloadEngine
import com.muvi.core.model.DownloadJob
import com.muvi.core.model.DownloadState
import com.muvi.core.model.LibraryItem
import com.muvi.core.model.MediaKind
import com.muvi.core.model.MusicItem
import com.muvi.core.model.SourceType
import com.muvi.core.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MuviDb(context: Context) : SQLiteOpenHelper(context, "muvi.db", null, 10) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE media_items(
            id TEXT PRIMARY KEY, type TEXT NOT NULL, source TEXT NOT NULL, title TEXT NOT NULL,
            uri TEXT NOT NULL UNIQUE, mime TEXT, size INTEGER NOT NULL, duration INTEGER NOT NULL,
            date_added INTEGER NOT NULL, folder TEXT, artist TEXT, album TEXT, genre TEXT,
            position_ms INTEGER NOT NULL DEFAULT 0, duration_seen_ms INTEGER NOT NULL DEFAULT 0,
            last_played_at INTEGER NOT NULL DEFAULT 0
        )""")
        db.execSQL("""CREATE TABLE downloads(
            id TEXT PRIMARY KEY, source_url TEXT NOT NULL, file_name TEXT NOT NULL, state TEXT NOT NULL,
            bytes_downloaded INTEGER NOT NULL, total_bytes INTEGER, error TEXT, created_at INTEGER NOT NULL,
            output_uri TEXT, kind TEXT NOT NULL, folder TEXT, engine TEXT NOT NULL DEFAULT 'DIRECT',
            max_height INTEGER, entry_count INTEGER
        )""")
        db.execSQL("""CREATE TABLE playlists(
            id TEXT PRIMARY KEY, name TEXT NOT NULL, created_at INTEGER NOT NULL
        )""")
        db.execSQL("""CREATE TABLE playlist_items(
            playlist_id TEXT NOT NULL, music_id TEXT NOT NULL, added_at INTEGER NOT NULL,
            position INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(playlist_id, music_id)
        )""")
        db.execSQL("""CREATE TABLE video_playlists(
            id TEXT PRIMARY KEY, name TEXT NOT NULL, created_at INTEGER NOT NULL
        )""")
        db.execSQL("""CREATE TABLE video_playlist_items(
            playlist_id TEXT NOT NULL, video_id TEXT NOT NULL, position INTEGER NOT NULL,
            added_at INTEGER NOT NULL, PRIMARY KEY(playlist_id, video_id)
        )""")
        db.execSQL("CREATE INDEX idx_video_playlist_items ON video_playlist_items(playlist_id, position)")
        db.execSQL("""CREATE TABLE network_servers(
            id TEXT PRIMARY KEY, name TEXT NOT NULL, protocol TEXT NOT NULL, host TEXT NOT NULL,
            port INTEGER NOT NULL, username TEXT, password TEXT, anonymous INTEGER NOT NULL DEFAULT 0,
            created_at INTEGER NOT NULL
        )""")
        db.execSQL("CREATE INDEX idx_media_type_date ON media_items(type, date_added DESC)")
        db.execSQL("CREATE INDEX idx_media_date ON media_items(date_added DESC)")
        db.execSQL("CREATE INDEX idx_downloads_created ON downloads(created_at DESC)")
        db.execSQL("CREATE INDEX idx_playlist_items_playlist ON playlist_items(playlist_id, added_at DESC)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE media_items ADD COLUMN position_ms INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE media_items ADD COLUMN duration_seen_ms INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE downloads ADD COLUMN folder TEXT")
            db.execSQL("ALTER TABLE downloads ADD COLUMN engine TEXT NOT NULL DEFAULT 'DIRECT'")
            db.execSQL("ALTER TABLE downloads ADD COLUMN max_height INTEGER")
            db.execSQL("ALTER TABLE downloads ADD COLUMN entry_count INTEGER")
        }
        if (oldVersion < 4) {
            db.execSQL("""CREATE TABLE IF NOT EXISTS playlists(
                id TEXT PRIMARY KEY, name TEXT NOT NULL, created_at INTEGER NOT NULL
            )""")
            db.execSQL("""CREATE TABLE IF NOT EXISTS playlist_items(
                playlist_id TEXT NOT NULL, music_id TEXT NOT NULL, added_at INTEGER NOT NULL,
                PRIMARY KEY(playlist_id, music_id)
            )""")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_playlist_items_playlist ON playlist_items(playlist_id, added_at DESC)")
        }
        if (oldVersion < 5) {
            db.execSQL("""CREATE TABLE IF NOT EXISTS video_playlists(
                id TEXT PRIMARY KEY, name TEXT NOT NULL, created_at INTEGER NOT NULL
            )""")
            db.execSQL("""CREATE TABLE IF NOT EXISTS video_playlist_items(
                playlist_id TEXT NOT NULL, video_id TEXT NOT NULL, position INTEGER NOT NULL,
                added_at INTEGER NOT NULL, PRIMARY KEY(playlist_id, video_id)
            )""")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_video_playlist_items ON video_playlist_items(playlist_id, position)")
        }
        if (oldVersion < 7) {
            db.execSQL("ALTER TABLE media_items ADD COLUMN genre TEXT")
        }
        if (oldVersion < 8) {
            runCatching { db.execSQL("ALTER TABLE playlist_items ADD COLUMN position INTEGER NOT NULL DEFAULT 0") }
            // Keep the order the user already sees: newest first becomes position 0.
            runCatching {
                db.execSQL(
                    """UPDATE playlist_items SET position = (
                        SELECT COUNT(*) FROM playlist_items p2
                        WHERE p2.playlist_id = playlist_items.playlist_id AND p2.added_at > playlist_items.added_at)""".trimIndent(),
                )
            }
        }
        if (oldVersion < 10) {
            runCatching { db.execSQL("ALTER TABLE media_items ADD COLUMN last_played_at INTEGER NOT NULL DEFAULT 0") }
            // Preserve existing Continue Watching order as best we can: rows with
            // saved progress were watched sometime after they were added.
            runCatching { db.execSQL("UPDATE media_items SET last_played_at=date_added WHERE position_ms>0 AND last_played_at=0") }
            runCatching { db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_last_played ON media_items(type, last_played_at DESC)") }
        }
        if (oldVersion < 9) {
            // The Library tab sorts every media row by date. Without this index that is a full scan.
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_date ON media_items(date_added DESC)")
        }
        if (oldVersion < 6) {
            db.execSQL("""CREATE TABLE IF NOT EXISTS network_servers(
                id TEXT PRIMARY KEY, name TEXT NOT NULL, protocol TEXT NOT NULL, host TEXT NOT NULL,
                port INTEGER NOT NULL, username TEXT, password TEXT, anonymous INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )""")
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
            arrayOf<Any?>(v.title, v.mimeType, v.sizeBytes, v.durationMs, v.dateAdded, v.folder, v.id)
        )
    }
    suspend fun upsertMusic(m: MusicItem) = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("media_items", null, ContentValues().apply {
            put("id", m.id); put("type", MediaKind.MUSIC.name); put("source", SourceType.LOCAL_SCAN.name)
            put("title", m.title); put("uri", m.uri); put("mime", m.mimeType); put("size", 0L)
            put("duration", m.durationMs); put("date_added", m.dateAdded); put("artist", m.artist); put("album", m.album)
            put("genre", m.genre)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }
    /** One transaction for a full scan: much faster than one write per row. */
    suspend fun upsertVideos(items: List<VideoItem>) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val db = writableDatabase
        db.beginTransaction()
        try {
            items.forEach { v ->
                db.insertWithOnConflict("media_items", null, ContentValues().apply {
                    put("id", v.id); put("type", MediaKind.VIDEO.name); put("source", SourceType.LOCAL_SCAN.name)
                    put("title", v.title); put("uri", v.uri); put("mime", v.mimeType); put("size", v.sizeBytes)
                    put("duration", v.durationMs); put("date_added", v.dateAdded); put("folder", v.folder)
                }, SQLiteDatabase.CONFLICT_IGNORE)
                db.execSQL(
                    "UPDATE media_items SET title=?, mime=?, size=?, duration=?, date_added=?, folder=? WHERE id=?",
                    arrayOf<Any?>(v.title, v.mimeType, v.sizeBytes, v.durationMs, v.dateAdded, v.folder, v.id)
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun upsertMusic(items: List<MusicItem>) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val db = writableDatabase
        db.beginTransaction()
        try {
            items.forEach { m ->
                db.insertWithOnConflict("media_items", null, ContentValues().apply {
                    put("id", m.id); put("type", MediaKind.MUSIC.name); put("source", SourceType.LOCAL_SCAN.name)
                    put("title", m.title); put("uri", m.uri); put("mime", m.mimeType); put("size", 0L)
                    put("duration", m.durationMs); put("date_added", m.dateAdded); put("artist", m.artist); put("album", m.album)
                    put("genre", m.genre)
                }, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun upsertDownload(d: DownloadJob) = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("downloads", null, ContentValues().apply {
            put("id", d.id); put("source_url", d.sourceUrl); put("file_name", d.fileName); put("state", d.state.name)
            put("bytes_downloaded", d.bytesDownloaded); if (d.totalBytes != null) put("total_bytes", d.totalBytes) else putNull("total_bytes")
            put("error", d.error); put("created_at", d.createdAt); put("output_uri", d.outputUri); put("kind", d.kind.name)
            if (d.folder != null) put("folder", d.folder) else putNull("folder")
            put("engine", d.engine.name)
            if (d.maxHeight != null) put("max_height", d.maxHeight) else putNull("max_height")
            if (d.entryCount != null) put("entry_count", d.entryCount) else putNull("entry_count")
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }
    suspend fun updateDownloadState(id: String, state: DownloadState, error: String? = null) = withContext(Dispatchers.IO) {
        writableDatabase.execSQL("UPDATE downloads SET state=?, error=? WHERE id=?", arrayOf(state.name, error, id))
    }
    suspend fun updateDownloadProgress(id: String, bytes: Long, total: Long?, state: DownloadState) = withContext(Dispatchers.IO) {
        writableDatabase.execSQL("UPDATE downloads SET bytes_downloaded=?, total_bytes=?, state=?, error=NULL WHERE id=?", arrayOf<Any?>(bytes, total, state.name, id))
    }
    suspend fun completeDownload(id: String, outputUri: String, fileName: String, kind: MediaKind, size: Long) = withContext(Dispatchers.IO) {
        writableDatabase.execSQL("UPDATE downloads SET state=?, output_uri=?, file_name=?, kind=?, bytes_downloaded=?, total_bytes=?, error=NULL WHERE id=?",
            arrayOf<Any?>(DownloadState.COMPLETED.name, outputUri, fileName, kind.name, size, size, id))
    }
    /** Stores what the engine learned about the link: real title, playlist folder and entry count. */
    suspend fun updateDownloadInfo(id: String, fileName: String, folder: String?, entryCount: Int?) = withContext(Dispatchers.IO) {
        writableDatabase.update(
            "downloads",
            ContentValues().apply {
                put("file_name", fileName)
                put("folder", folder)
                if (entryCount != null) put("entry_count", entryCount) else putNull("entry_count")
            },
            "id=?",
            arrayOf(id),
        )
    }
    suspend fun getDownload(id: String): DownloadJob? = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery("SELECT $DOWNLOAD_COLUMNS FROM downloads WHERE id=? LIMIT 1", arrayOf(id)).use { c ->
            if (c.moveToFirst()) downloadRow(c) else null
        }
    }
    suspend fun nextQueuedDownload(): DownloadJob? = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery("SELECT $DOWNLOAD_COLUMNS FROM downloads WHERE state='QUEUED' ORDER BY created_at ASC LIMIT 1", null).use { c ->
            if (c.moveToFirst()) downloadRow(c) else null
        }
    }

    suspend fun upsertDownloadedVideo(jobId: String, fileName: String, uri: String, size: Long, folder: String? = null) = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("media_items", null, ContentValues().apply {
            put("id", "dl:$jobId"); put("type", MediaKind.VIDEO.name); put("source", SourceType.DOWNLOAD.name)
            put("title", fileName); put("uri", uri); put("mime", guessMime(fileName)); put("size", size)
            put("duration", 0L); put("date_added", System.currentTimeMillis()); put("folder", folder ?: "MUVI Downloads")
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }
    suspend fun upsertDownloadedMusic(jobId: String, fileName: String, uri: String, size: Long, folder: String? = null) = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("media_items", null, ContentValues().apply {
            put("id", "dl:$jobId"); put("type", MediaKind.MUSIC.name); put("source", SourceType.DOWNLOAD.name)
            put("title", fileName.substringBeforeLast('.')); put("uri", uri); put("mime", guessMime(fileName)); put("size", size)
            put("duration", 0L); put("date_added", System.currentTimeMillis()); put("artist", "Downloaded"); put("album", folder ?: "MUVI Downloads")
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }
    suspend fun upsertDownloadedGeneric(jobId: String, fileName: String, uri: String, kind: MediaKind, size: Long, folder: String? = null) = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("media_items", null, ContentValues().apply {
            put("id", "dl:$jobId"); put("type", kind.name); put("source", SourceType.DOWNLOAD.name)
            put("title", fileName); put("uri", uri); put("mime", guessMime(fileName)); put("size", size)
            put("duration", 0L); put("date_added", System.currentTimeMillis()); put("folder", folder ?: "MUVI Downloads")
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    suspend fun videos(): List<VideoItem> = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery("SELECT id,title,uri,duration,size,date_added,folder,mime,position_ms,duration_seen_ms,last_played_at FROM media_items WHERE type='VIDEO' ORDER BY date_added DESC", null).use { c ->
            buildList { while (c.moveToNext()) add(VideoItem(c.getString(0), c.getString(1), c.getString(2), c.getLong(3), c.getLong(4), c.getLong(5), c.getString(6) ?: "", c.getString(7), c.getLong(8), c.getLong(9), c.getLong(10))) }
        }
    }
    suspend fun video(id: String): VideoItem? = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery("SELECT id,title,uri,duration,size,date_added,folder,mime,position_ms,duration_seen_ms,last_played_at FROM media_items WHERE id=? LIMIT 1", arrayOf(id)).use { c ->
            if (c.moveToFirst()) VideoItem(c.getString(0), c.getString(1), c.getString(2), c.getLong(3), c.getLong(4), c.getLong(5), c.getString(6) ?: "", c.getString(7), c.getLong(8), c.getLong(9), c.getLong(10)) else null
        }
    }
    suspend fun saveVideoProgress(id: String, positionMs: Long, durationMs: Long) = withContext(Dispatchers.IO) {
        // Stamp last_played_at on every real playback save so Continue Watching
        // orders by most-recently-watched, whichever screen playback started from.
        // A 0 position (restart) keeps the previous stamp.
        writableDatabase.execSQL(
            "UPDATE media_items SET position_ms=?, duration_seen_ms=?, " +
                "last_played_at=CASE WHEN ?>0 THEN ? ELSE last_played_at END WHERE id=?",
            arrayOf<Any?>(positionMs, durationMs, positionMs, System.currentTimeMillis(), id),
        )
    }

    /**
     * Records playback of a video opened from outside the library (file manager
     * intent, Downloads fallback) so it also lands in Continue Watching.
     * Reuses the existing row when the URI is already known.
     */
    suspend fun recordExternalVideoProgress(title: String, uri: String, positionMs: Long, durationMs: Long) =
        withContext(Dispatchers.IO) {
            val existing = readableDatabase.rawQuery(
                "SELECT id FROM media_items WHERE uri=? LIMIT 1", arrayOf(uri),
            ).use { c -> if (c.moveToFirst()) c.getString(0) else null }
            val id = existing ?: "ext:${uri.hashCode().toUInt().toString(16)}"
            if (existing == null) {
                writableDatabase.insertWithOnConflict("media_items", null, ContentValues().apply {
                    put("id", id); put("type", MediaKind.VIDEO.name); put("source", SourceType.IMPORTED.name)
                    put("title", title); put("uri", uri); put("size", 0L); put("duration", durationMs)
                    put("date_added", System.currentTimeMillis()); put("folder", "Device")
                }, SQLiteDatabase.CONFLICT_IGNORE)
            }
            saveVideoProgress(id, positionMs, durationMs)
        }
    /** Updates the title of a video row, and its URI when the file was moved by a rename. */
    suspend fun renameVideo(id: String, title: String, uri: String? = null) = withContext(Dispatchers.IO) {
        if (uri != null) {
            writableDatabase.execSQL("UPDATE media_items SET title=?, uri=? WHERE id=?", arrayOf<Any?>(title, uri, id))
        } else {
            writableDatabase.execSQL("UPDATE media_items SET title=? WHERE id=?", arrayOf<Any?>(title, id))
        }
    }
    /** Drops scanned video rows whose files are no longer on the device. */
    suspend fun pruneLocalVideos(keepUris: Set<String>) = withContext(Dispatchers.IO) {
        val stale = mutableListOf<String>()
        readableDatabase.rawQuery("SELECT id, uri FROM media_items WHERE type='VIDEO' AND source=?", arrayOf(SourceType.LOCAL_SCAN.name)).use { c ->
            while (c.moveToNext()) if (c.getString(1) !in keepUris) stale.add(c.getString(0))
        }
        if (stale.isEmpty()) return@withContext
        val db = writableDatabase
        db.beginTransaction()
        try {
            stale.forEach { db.execSQL("DELETE FROM media_items WHERE id=?", arrayOf(it)) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
    suspend fun music(): List<MusicItem> = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery("SELECT id,title,artist,album,uri,duration,date_added,mime,genre FROM media_items WHERE type='MUSIC' ORDER BY date_added DESC", null).use { c ->
            buildList { while (c.moveToNext()) add(MusicItem(c.getString(0), c.getString(1), c.getString(2) ?: "Unknown artist", c.getString(3) ?: "Unknown album", c.getString(4), c.getLong(5), c.getLong(6), c.getString(7), c.getString(8).orEmpty())) }
        }
    }
    suspend fun library(): List<LibraryItem> = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery("SELECT id,title,uri,type,source,size,date_added,folder FROM media_items ORDER BY date_added DESC", null).use { c ->
            buildList { while (c.moveToNext()) add(LibraryItem(c.getString(0), c.getString(1), c.getString(2), MediaKind.valueOf(c.getString(3)), SourceType.valueOf(c.getString(4)), c.getLong(5), c.getLong(6), c.getString(7).orEmpty())) }
        }
    }
    suspend fun downloads(): List<DownloadJob> = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery("SELECT $DOWNLOAD_COLUMNS FROM downloads ORDER BY created_at DESC", null).use { c ->
            buildList { while (c.moveToNext()) add(downloadRow(c)) }
        }
    }

    private fun downloadRow(c: android.database.Cursor) = DownloadJob(
        id = c.getString(0), sourceUrl = c.getString(1), fileName = c.getString(2), state = DownloadState.valueOf(c.getString(3)),
        bytesDownloaded = c.getLong(4), totalBytes = if (c.isNull(5)) null else c.getLong(5), error = c.getString(6),
        createdAt = c.getLong(7), outputUri = c.getString(8), kind = MediaKind.valueOf(c.getString(9)),
        folder = c.getString(10), engine = DownloadEngine.valueOf(c.getString(11)),
        maxHeight = if (c.isNull(12)) null else c.getInt(12), entryCount = if (c.isNull(13)) null else c.getInt(13),
    )

    /** Updates the folder label of the given videos after a folder rename. */
    suspend fun renameFolder(ids: List<String>, folder: String) = withContext(Dispatchers.IO) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            ids.forEach { id -> db.execSQL("UPDATE media_items SET folder=? WHERE id=?", arrayOf<Any?>(folder, id)) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun deleteMedia(id: String) = withContext(Dispatchers.IO) {
        writableDatabase.execSQL("DELETE FROM media_items WHERE id=?", arrayOf(id))
    }

    suspend fun playlists(): List<com.muvi.core.model.MusicPlaylist> = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery(
            "SELECT p.id,p.name,p.created_at,COUNT(pi.music_id) FROM playlists p LEFT JOIN playlist_items pi ON pi.playlist_id=p.id GROUP BY p.id,p.name,p.created_at ORDER BY p.created_at DESC",
            null
        ).use { c ->
            buildList { while (c.moveToNext()) add(com.muvi.core.model.MusicPlaylist(c.getString(0), c.getString(1), c.getLong(2), c.getInt(3))) }
        }
    }

    suspend fun createPlaylist(name: String): com.muvi.core.model.MusicPlaylist = withContext(Dispatchers.IO) {
        val p = com.muvi.core.model.MusicPlaylist(name = name.trim())
        writableDatabase.insertWithOnConflict("playlists", null, ContentValues().apply {
            put("id", p.id); put("name", p.name); put("created_at", p.createdAt)
        }, SQLiteDatabase.CONFLICT_REPLACE)
        p
    }

    suspend fun deletePlaylist(id: String) = withContext(Dispatchers.IO) {
        writableDatabase.execSQL("DELETE FROM playlist_items WHERE playlist_id=?", arrayOf(id))
        writableDatabase.execSQL("DELETE FROM playlists WHERE id=?", arrayOf(id))
    }

    suspend fun renamePlaylist(id: String, name: String) = withContext(Dispatchers.IO) {
        writableDatabase.execSQL("UPDATE playlists SET name=? WHERE id=?", arrayOf(name.trim(), id))
    }

    suspend fun addToPlaylist(playlistId: String, musicId: String) = withContext(Dispatchers.IO) {
        val nextPosition = readableDatabase.rawQuery(
            "SELECT COALESCE(MAX(position),-1)+1 FROM playlist_items WHERE playlist_id=?",
            arrayOf(playlistId),
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        writableDatabase.insertWithOnConflict("playlist_items", null, ContentValues().apply {
            put("playlist_id", playlistId); put("music_id", musicId); put("added_at", System.currentTimeMillis())
            put("position", nextPosition)
        }, SQLiteDatabase.CONFLICT_IGNORE)
    }

    /** Moves [musicId] to [newIndex] (0-based) inside the playlist. */
    suspend fun movePlaylistItem(playlistId: String, musicId: String, newIndex: Int) = withContext(Dispatchers.IO) {
        val ids = readableDatabase.rawQuery(
            "SELECT music_id FROM playlist_items WHERE playlist_id=? ORDER BY position ASC, added_at ASC",
            arrayOf(playlistId),
        ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
        if (musicId !in ids) return@withContext
        val reordered = ids.toMutableList().apply {
            remove(musicId)
            add(newIndex.coerceIn(0, size), musicId)
        }
        writableDatabase.beginTransaction()
        try {
            reordered.forEachIndexed { index, id ->
                writableDatabase.execSQL(
                    "UPDATE playlist_items SET position=? WHERE playlist_id=? AND music_id=?",
                    arrayOf(index, playlistId, id),
                )
            }
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    suspend fun removeFromPlaylist(playlistId: String, musicId: String) = withContext(Dispatchers.IO) {
        writableDatabase.execSQL("DELETE FROM playlist_items WHERE playlist_id=? AND music_id=?", arrayOf(playlistId, musicId))
    }

    suspend fun playlistMusic(playlistId: String): List<MusicItem> = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery(
            """SELECT m.id,m.title,m.artist,m.album,m.uri,m.duration,m.date_added,m.mime,m.genre
               FROM playlist_items pi JOIN media_items m ON m.id = pi.music_id
               WHERE pi.playlist_id=? ORDER BY pi.position ASC, pi.added_at ASC""".trimIndent(),
            arrayOf(playlistId)
        ).use { c ->
            buildList { while (c.moveToNext()) add(MusicItem(c.getString(0), c.getString(1), c.getString(2) ?: "Unknown artist", c.getString(3) ?: "Unknown album", c.getString(4), c.getLong(5), c.getLong(6), c.getString(7), c.getString(8).orEmpty())) }
        }
    }

    // ---- Saved network streams (kept as video rows in the "Streams" folder) ----

    suspend fun addStream(title: String, url: String): String? = withContext(Dispatchers.IO) {
        val id = "stream:${java.util.UUID.randomUUID()}"
        val values = ContentValues().apply {
            put("id", id)
            put("type", MediaKind.VIDEO.name)
            put("source", SourceType.IMPORTED.name)
            put("title", title.trim().ifBlank { url })
            put("uri", url.trim())
            put("size", 0L)
            put("duration", 0L)
            put("date_added", System.currentTimeMillis())
            put("folder", STREAM_FOLDER)
        }
        if (writableDatabase.insertWithOnConflict("media_items", null, values, SQLiteDatabase.CONFLICT_IGNORE) != -1L) id else null
    }

    suspend fun streams(): List<VideoItem> = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery(
            "SELECT id,title,uri,duration,size,date_added,folder,mime,position_ms,duration_seen_ms,last_played_at " +
                "FROM media_items WHERE type='VIDEO' AND folder=? ORDER BY date_added DESC",
            arrayOf(STREAM_FOLDER)
        ).use { c ->
            buildList { while (c.moveToNext()) add(VideoItem(c.getString(0), c.getString(1), c.getString(2), c.getLong(3), c.getLong(4), c.getLong(5), c.getString(6) ?: "", c.getString(7), c.getLong(8), c.getLong(9), c.getLong(10))) }
        }
    }

    // ---- Saved network servers (SMB, FTP, FTPS, SFTP) ----

    suspend fun networkServers(): List<com.muvi.core.model.NetworkServer> = withContext(Dispatchers.IO) {
        // One-time migration: any legacy plaintext password is re-saved encrypted.
        runCatching {
            readableDatabase.rawQuery("SELECT id,password FROM network_servers WHERE password IS NOT NULL AND password<>'' AND password NOT LIKE 'enc:v1:%'", null).use { c ->
                while (c.moveToNext()) {
                    writableDatabase.execSQL("UPDATE network_servers SET password=? WHERE id=?",
                        arrayOf(SecretCipher.encrypt(c.getString(1) ?: ""), c.getString(0)))
                }
            }
        }
        readableDatabase.rawQuery(
            "SELECT id,name,protocol,host,port,username,password,anonymous,created_at FROM network_servers ORDER BY created_at DESC",
            null
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(
                    com.muvi.core.model.NetworkServer(
                        id = c.getString(0), name = c.getString(1),
                        protocol = com.muvi.core.model.NetworkProtocol.valueOf(c.getString(2)),
                        host = c.getString(3), port = c.getInt(4),
                        username = c.getString(5) ?: "", password = SecretCipher.decrypt(c.getString(6) ?: ""),
                        anonymous = c.getInt(7) == 1, createdAt = c.getLong(8)
                    )
                )
            }
        }
    }

    suspend fun saveNetworkServer(server: com.muvi.core.model.NetworkServer) = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("network_servers", null, ContentValues().apply {
            put("id", server.id); put("name", server.name); put("protocol", server.protocol.name)
            put("host", server.host); put("port", server.port); put("username", server.username)
            put("password", SecretCipher.encrypt(server.password)); put("anonymous", if (server.anonymous) 1 else 0)
            put("created_at", server.createdAt)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    suspend fun deleteNetworkServer(id: String) = withContext(Dispatchers.IO) {
        writableDatabase.execSQL("DELETE FROM network_servers WHERE id=?", arrayOf(id))
    }

    /** Saves a network file as a playable video row and returns its id. */
    suspend fun addRemoteVideo(title: String, url: String, folder: String): String? = withContext(Dispatchers.IO) {
        val existing = readableDatabase.rawQuery(
            "SELECT id FROM media_items WHERE uri=? LIMIT 1", arrayOf(url)
        ).use { c -> if (c.moveToFirst()) c.getString(0) else null }
        if (existing != null) return@withContext existing
        val id = "remote:${java.util.UUID.randomUUID()}"
        writableDatabase.insertWithOnConflict("media_items", null, ContentValues().apply {
            put("id", id); put("type", MediaKind.VIDEO.name); put("source", SourceType.IMPORTED.name)
            put("title", title); put("uri", url); put("size", 0L); put("duration", 0L)
            put("date_added", System.currentTimeMillis()); put("folder", folder)
        }, SQLiteDatabase.CONFLICT_IGNORE)
        id
    }

    // ---- Video playlists ----

    suspend fun videoPlaylists(): List<com.muvi.core.model.VideoPlaylist> = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery(
            "SELECT p.id,p.name,p.created_at,COUNT(i.video_id) FROM video_playlists p " +
                "LEFT JOIN video_playlist_items i ON i.playlist_id=p.id GROUP BY p.id ORDER BY p.created_at DESC",
            null
        ).use { c ->
            buildList { while (c.moveToNext()) add(com.muvi.core.model.VideoPlaylist(c.getString(0), c.getString(1), c.getLong(2), c.getInt(3))) }
        }
    }

    suspend fun createVideoPlaylist(name: String): com.muvi.core.model.VideoPlaylist = withContext(Dispatchers.IO) {
        val playlist = com.muvi.core.model.VideoPlaylist(name = name.trim().ifBlank { "New playlist" })
        writableDatabase.insertWithOnConflict("video_playlists", null, ContentValues().apply {
            put("id", playlist.id); put("name", playlist.name); put("created_at", playlist.createdAt)
        }, SQLiteDatabase.CONFLICT_REPLACE)
        playlist
    }

    suspend fun renameVideoPlaylist(id: String, name: String) = withContext(Dispatchers.IO) {
        writableDatabase.execSQL("UPDATE video_playlists SET name=? WHERE id=?", arrayOf(name.trim(), id))
    }

    suspend fun deleteVideoPlaylist(id: String) = withContext(Dispatchers.IO) {
        writableDatabase.execSQL("DELETE FROM video_playlist_items WHERE playlist_id=?", arrayOf(id))
        writableDatabase.execSQL("DELETE FROM video_playlists WHERE id=?", arrayOf(id))
    }

    suspend fun addVideoToPlaylist(playlistId: String, videoId: String) = withContext(Dispatchers.IO) {
        val next = readableDatabase.rawQuery(
            "SELECT COALESCE(MAX(position), -1) + 1 FROM video_playlist_items WHERE playlist_id=?", arrayOf(playlistId)
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        writableDatabase.insertWithOnConflict("video_playlist_items", null, ContentValues().apply {
            put("playlist_id", playlistId); put("video_id", videoId); put("position", next)
            put("added_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_IGNORE)
    }

    suspend fun removeVideoFromPlaylist(playlistId: String, videoId: String) = withContext(Dispatchers.IO) {
        writableDatabase.execSQL("DELETE FROM video_playlist_items WHERE playlist_id=? AND video_id=?", arrayOf(playlistId, videoId))
    }

    /** Swap this item with its neighbour so the queue order changes. */
    suspend fun moveVideoInPlaylist(playlistId: String, videoId: String, up: Boolean) = withContext(Dispatchers.IO) {
        val rows = mutableListOf<Pair<String, Int>>()
        readableDatabase.rawQuery(
            "SELECT video_id,position FROM video_playlist_items WHERE playlist_id=? ORDER BY position ASC", arrayOf(playlistId)
        ).use { c -> while (c.moveToNext()) rows.add(c.getString(0) to c.getInt(1)) }
        val index = rows.indexOfFirst { it.first == videoId }
        val swapWith = if (up) index - 1 else index + 1
        if (index < 0 || swapWith !in rows.indices) return@withContext
        val (otherId, otherPos) = rows[swapWith]
        val thisPos = rows[index].second
        writableDatabase.execSQL("UPDATE video_playlist_items SET position=? WHERE playlist_id=? AND video_id=?", arrayOf<Any?>(otherPos, playlistId, videoId))
        writableDatabase.execSQL("UPDATE video_playlist_items SET position=? WHERE playlist_id=? AND video_id=?", arrayOf<Any?>(thisPos, playlistId, otherId))
    }

    suspend fun videoPlaylistItems(playlistId: String): List<VideoItem> = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery(
            """SELECT m.id,m.title,m.uri,m.duration,m.size,m.date_added,m.folder,m.mime,m.position_ms,m.duration_seen_ms,m.last_played_at
               FROM video_playlist_items i JOIN media_items m ON m.id = i.video_id
               WHERE i.playlist_id=? ORDER BY i.position ASC""".trimIndent(),
            arrayOf(playlistId)
        ).use { c ->
            buildList { while (c.moveToNext()) add(VideoItem(c.getString(0), c.getString(1), c.getString(2), c.getLong(3), c.getLong(4), c.getLong(5), c.getString(6) ?: "", c.getString(7), c.getLong(8), c.getLong(9), c.getLong(10))) }
        }
    }

    /** The item that follows [videoId] in a playlist, for auto-play next. */
    suspend fun nextVideoInPlaylist(videoId: String): String? = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery(
            """SELECT n.video_id FROM video_playlist_items cur
               JOIN video_playlist_items n ON n.playlist_id = cur.playlist_id AND n.position > cur.position
               WHERE cur.video_id=? ORDER BY n.position ASC LIMIT 1""".trimIndent(),
            arrayOf(videoId)
        ).use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }

    suspend fun playlistsContaining(videoId: String): List<com.muvi.core.model.VideoPlaylist> = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery(
            "SELECT p.id,p.name,p.created_at,COUNT(i.video_id) FROM video_playlists p " +
                "JOIN video_playlist_items i ON i.playlist_id=p.id GROUP BY p.id ORDER BY p.created_at DESC",
            null
        ).use { c ->
            buildList { while (c.moveToNext()) add(com.muvi.core.model.VideoPlaylist(c.getString(0), c.getString(1), c.getLong(2), c.getInt(3))) }
        }
    }

    private fun guessMime(name: String): String? = when (name.substringAfterLast('.', "").lowercase()) {
        "mp4" -> "video/mp4"; "mkv" -> "video/x-matroska"; "webm" -> "video/webm"; "mov" -> "video/quicktime"
        "mp3" -> "audio/mpeg"; "m4a" -> "audio/mp4"; "aac" -> "audio/aac"; "wav" -> "audio/wav"; "ogg" -> "audio/ogg"; "flac" -> "audio/flac"
        "jpg", "jpeg" -> "image/jpeg"; "png" -> "image/png"; "pdf" -> "application/pdf"
        else -> null
    }

    private companion object {
        const val STREAM_FOLDER = "Streams"
        const val DOWNLOAD_COLUMNS =
            "id,source_url,file_name,state,bytes_downloaded,total_bytes,error,created_at,output_uri,kind,folder,engine,max_height,entry_count"
    }
}
