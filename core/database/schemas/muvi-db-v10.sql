-- MUVI database schema v10 (exported 2027-01-01, raw SQLiteOpenHelper, no Room)
CREATE TABLE media_items(id TEXT PRIMARY KEY, type TEXT NOT NULL, source TEXT NOT NULL, title TEXT NOT NULL, uri TEXT NOT NULL UNIQUE, mime TEXT, size INTEGER NOT NULL, duration INTEGER NOT NULL, date_added INTEGER NOT NULL, folder TEXT, artist TEXT, album TEXT, genre TEXT, position_ms INTEGER NOT NULL DEFAULT 0, duration_seen_ms INTEGER NOT NULL DEFAULT 0, last_played_at INTEGER NOT NULL DEFAULT 0);
CREATE TABLE downloads(id TEXT PRIMARY KEY, source_url TEXT NOT NULL, file_name TEXT NOT NULL, state TEXT NOT NULL, bytes_downloaded INTEGER NOT NULL, total_bytes INTEGER, error TEXT, created_at INTEGER NOT NULL, output_uri TEXT, kind TEXT NOT NULL, folder TEXT, engine TEXT NOT NULL DEFAULT 'DIRECT', max_height INTEGER, entry_count INTEGER);
CREATE TABLE playlists(id TEXT PRIMARY KEY, name TEXT NOT NULL, created_at INTEGER NOT NULL);
CREATE TABLE playlist_items(playlist_id TEXT NOT NULL, music_id TEXT NOT NULL, added_at INTEGER NOT NULL, position INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(playlist_id, music_id));
CREATE TABLE video_playlists(id TEXT PRIMARY KEY, name TEXT NOT NULL, created_at INTEGER NOT NULL);
CREATE TABLE video_playlist_items(playlist_id TEXT NOT NULL, video_id TEXT NOT NULL, position INTEGER NOT NULL, added_at INTEGER NOT NULL, PRIMARY KEY(playlist_id, video_id));
CREATE TABLE network_servers(id TEXT PRIMARY KEY, name TEXT NOT NULL, protocol TEXT NOT NULL, host TEXT NOT NULL, port INTEGER NOT NULL, username TEXT, password TEXT, anonymous INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL);
-- network_servers.password stores SecretCipher enc:v1: AES-GCM (Keystore) from v1.0.29; legacy plaintext migrated on read.
