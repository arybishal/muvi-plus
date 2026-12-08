# Database Design (Proposed)

## 1. Storage Strategy

- **Room/SQLite** for structured app data (metadata, downloads, playlists, playback state).
- **MediaStore** as system source for local media files (IDs/URIs) where applicable.
- **DataStore** for key-value settings/preferences.
- **Filesystem/SAF** for actual downloaded files.

No DB code in Phase 0.

## 2. Design Principles

- Stable internal IDs (`UUID`/`Long`) decoupled from MediaStore IDs.
- Store MediaStore `contentUri` + `mediaStoreId` + volume/name for local scans.
- Keep source-specific metadata in normalized tables or JSON columns (limited).
- Indices for list/filter queries (type, date, folder, series, artist/album).

## 3. Entity Relationship (Mermaid)

```mermaid
erDiagram
  MEDIA_ITEM ||--o{ DOWNLOAD_JOB : "produces"
  MEDIA_ITEM ||--o{ PLAYBACK_STATE : "has"
  MEDIA_ITEM ||--o{ PLAYLIST_ITEM : "referenced"
  MEDIA_ITEM ||--o{ LYRICS : "may have"
  MEDIA_ITEM }o--|| FOLDER : "stored in"
  MEDIA_ITEM }o--o| SERIES : "episode of"
  SERIES ||--o{ SEASON : "has"
  SEASON ||--o{ EPISODE_REF : "has"
  EPISODE_REF ||--|| MEDIA_ITEM : "points to"
  ARTIST ||--o{ ALBUM : "owns"
  ALBUM ||--o{ MEDIA_ITEM : "contains"
  PLAYLIST ||--o{ PLAYLIST_ITEM : "contains"
  DOWNLOAD_JOB ||--o{ DOWNLOAD_SEGMENT : "optional"
```

## 4. Proposed Entities

### 4.1 `media_items` (central)
| Field | Type | Notes |
|---|---|---|
| media_id (PK) | TEXT | UUID |
| media_type | TEXT | VIDEO/MUSIC/AUDIO/DOCUMENT/OTHER |
| source_type | TEXT | LOCAL_SCAN/DOWNLOAD/IMPORTED |
| title | TEXT | display title |
| display_name | TEXT | filename |
| uri | TEXT | content/file URI string |
| media_store_id | INTEGER? | nullable |
| mime_type | TEXT? | |
| size_bytes | INTEGER? | |
| duration_ms | INTEGER? | |
| date_added | INTEGER | epoch ms |
| date_modified | INTEGER | epoch ms |
| folder_id | TEXT? | FK |
| parent_path | TEXT? | display only |
| thumbnail_uri | TEXT? | |
| artwork_uri | TEXT? | |
| is_favorite | INTEGER | bool |
| is_deleted | INTEGER | soft-delete marker for DB sync |

Indices: `(media_type, date_added)`, `(source_type)`, `(display_name)`, `(media_store_id)`.

### 4.2 `folders`
| Field | Type | Notes |
|---|---|---|
| folder_id (PK) | TEXT | |
| path | TEXT | unique |
| name | TEXT | |
| volume | TEXT? | |
| last_scanned_at | INTEGER | |

### 4.3 `video_metadata`
| Field | Type | Notes |
|---|---|---|
| media_id (PK/FK) | TEXT | -> media_items |
| width | INTEGER? | |
| height | INTEGER? | |
| codec | TEXT? | |
| series_id | TEXT? | FK |
| season_number | INTEGER? | |
| episode_number | INTEGER? | |
| episode_title | TEXT? | |
| manual_override | INTEGER | bool |

### 4.4 `music_metadata`
| Field | Type | Notes |
|---|---|---|
| media_id (PK/FK) | TEXT | -> media_items |
| artist_id | TEXT? | |
| album_id | TEXT? | |
| artist_name | TEXT? | denormalized for fast list |
| album_name | TEXT? | |
| genre | TEXT? | |
| track_number | INTEGER? | |
| year | INTEGER? | |
| bitrate | INTEGER? | |

### 4.5 `artists` / `albums`
Minimal normalized tables for browsing; rebuilt/updated by scanner.

### 4.6 `series` / `seasons`
| series | |
|---|---|
| series_id PK | TEXT |
| title | TEXT |
| poster_uri | TEXT? |

| seasons | |
|---|---|
| season_id PK | TEXT |
| series_id FK | TEXT |
| season_number | INTEGER |

### 4.7 `playlists` / `playlist_items`
| playlists | |
|---|---|
| playlist_id PK | TEXT |
| name | TEXT |
| type | TEXT | MUSIC/VIDEO/MIXED |
| created_at | INTEGER |
| updated_at | INTEGER |

| playlist_items | |
|---|---|
| playlist_item_id PK | TEXT |
| playlist_id FK | TEXT |
| media_id FK | TEXT |
| position | INTEGER |
| added_at | INTEGER |

Indices: `(playlist_id, position)` unique.

### 4.8 `download_jobs`
| Field | Type | Notes |
|---|---|---|
| job_id (PK) | TEXT | UUID |
| source_url | TEXT | |
| normalized_url | TEXT | |
| source_adapter | TEXT | |
| status | TEXT | QUEUED/RUNNING/PAUSED/COMPLETED/FAILED/BLOCKED/CANCELED |
| media_type | TEXT | VIDEO/AUDIO/FILE |
| requested_format | TEXT? | JSON/label |
| selected_quality | TEXT? | |
| output_uri | TEXT? | |
| temp_uri | TEXT? | |
| bytes_downloaded | INTEGER | |
| total_bytes | INTEGER? | |
| eta_ms | INTEGER? | |
| speed_bps | INTEGER? | |
| error_code | TEXT? | |
| error_message | TEXT? | user-safe |
| created_at | INTEGER | |
| updated_at | INTEGER | |
| completed_at | INTEGER? | |
| result_media_id | TEXT? | FK |

Indices: `(status, updated_at)`, `(created_at)`.

### 4.9 `playback_state`
| Field | Type | Notes |
|---|---|---|
| media_id (PK/FK) | TEXT | |
| position_ms | INTEGER | |
| duration_ms | INTEGER | |
| last_played_at | INTEGER | |
| completed | INTEGER | bool |
| speed | REAL | |
| audio_track_id | TEXT? | |
| subtitle_track_id | TEXT? | |

### 4.10 `lyrics`
| Field | Type | Notes |
|---|---|---|
| lyrics_id (PK) | TEXT | |
| media_id (FK) | TEXT | |
| source | TEXT | LOCAL/REMOTE |
| language | TEXT? | |
| synced | INTEGER | bool |
| content | TEXT | LRC/plain |
| provider | TEXT? | |
| updated_at | INTEGER | |

### 4.11 `provider_accounts` (future, optional)
Stores provider id, auth state metadata, encrypted tokens reference. No secrets in plain text.

## 5. Relationships & Cascading

- Delete media item: cascade playlist_items, playback_state, lyrics, video/music metadata; set download_jobs.result_media_id null.
- Delete playlist: cascade playlist_items.
- Delete series: set video_metadata.series_id null (or cascade by policy).

## 6. Migrations

- Room schema migrations versioned from v1.
- Destructive migration only in debug/dev builds.
- Additive columns/tables preferred; backfill via migration scripts.
- Store schema JSON in version control once implementation begins.

## 7. Query Patterns

- Home recent downloads: `download_jobs ORDER BY updated_at DESC LIMIT N`.
- Continue watching: join `media_items` + `playback_state` where not completed.
- Music album view: index by `album_id`, `track_number`.
- Library unified list: `media_items` filtered by `media_type/source_type`.

## 8. Risks

- MediaStore IDs/URIs can change; rescan reconciliation needed.
- Large libraries require paging (Paging 3) and indices.
- Storing URIs as strings requires careful parsing/permission persistence (SAF).
