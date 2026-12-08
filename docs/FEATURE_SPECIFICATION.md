# Feature Specification

## 1. Global UX Rules

- All screens use dark Liquid Glass surfaces over dynamic dark backdrops.
- Every major screen defines: Loading, Empty, Success, Error, Permission denied, Offline/Unsupported/No-results variants as applicable.
- Primary actions are bottom-reachable; destructive actions require confirmation.
- Playback and download state are visible globally (mini player / download indicator).

## 2. Home — Universal Downloader

### 2.1 Screens
- Downloader Home
- URL Input / Share target
- Media Preview & Format Selection
- Download Queue
- Download Details
- Recent Downloads

### 2.2 User Journey
1. User pastes URL or shares to MUVI.
2. App validates URL and resolves source adapter.
3. Adapter returns media metadata + formats + capability flags.
4. User selects mode (video/audio), quality/format, destination.
5. User confirms download; job enters queue.
6. Worker downloads/merges/converts as needed; progress shown.
7. Completion registers file in Library and offers Play/Share/Open.

### 2.3 URL Input
| Capability | Spec |
|---|---|
| Paste/clipboard | Detect clipboard URL on focus with user opt-in; never auto-fetch without action. |
| Share intent | Accept `ACTION_SEND` text/plain containing URL. |
| Validation | Require http/https; normalize; reject unsupported schemes/file paths. |
| Source identification | Show domain + adapter name + support level (Supported/Limited/Unsupported). |
| Multiple URLs | Advanced: one-per-line input; create batch jobs (post-MVP default). |

### 2.4 Media Extraction
| Field | Spec |
|---|---|
| Metadata | title, source, duration, uploader/channel (if available), thumbnail. |
| Formats | video+audio, video-only, audio-only; resolution/codec/bitrate/container/size estimate. |
| Playlist | detect playlist; allow whole playlist or item selection (Advanced). |
| Errors | unsupported, login required, DRM, geo/age restricted, network, extractor failure. |

### 2.5 Download Configuration
- Modes: Video, Audio-only.
- Video options: best, 1080p/720p/480p/360p/data-saver (available-only).
- Audio options: original/best, m4a/mp3/opus (transcode only if FFmpeg available).
- Output: default app-managed Downloads/MUVI; SAF-selected folder for advanced users.
- Naming template: `{title} [{quality}] [{id}].{ext}` (sanitized).

### 2.6 Download Manager
| State | Behavior |
|---|---|
| Queued | Waiting for slot/network. |
| Running | Progress %, bytes, speed, ETA. |
| Paused | User/system pause; resumable when server supports ranges. |
| Completed | File verified, library indexed. |
| Failed | Reason + Retry. |
| Blocked | Needs permission/network policy/unsupported. |

Controls: pause/resume/cancel/retry/reorder (later), concurrent limit (Settings).

### 2.7 Recent Downloads
Card shows thumbnail/icon, title, type, size, date, status. Actions: Play, Share, Delete (file+record optional), Open location/details.

## 3. Video — Local Library and Player

### 3.1 Screens
Video Home, Folder Browser, Movies, Series, Season Details, Episode List, Video Player, Subtitle Selection, Audio Track Selection, Playback Settings.

### 3.2 Media Discovery
- Scan MediaStore Video collection; observe changes.
- Grouping: Folders, Movies (flat), Series (heuristic), Recently added/played, Continue watching, Favorites.
- Search by title/filename/series; sort by name/date/duration/size.

### 3.3 Series Detection
- Patterns: `S01E01`, `1x01`, `Season 1 Episode 1`, folder `Season 01`.
- Confidence score; low-confidence items go to "Unsorted/Movies".
- Manual actions: assign to series/season/episode, merge/split series.

### 3.4 Player Features
| Feature | MVP | Notes |
|---|---|---|
| Play/pause/seek | Yes | Media3 ExoPlayer. |
| Brightness/volume swipe | Yes | Player gesture layer. |
| Seek gesture/double-tap | Yes | Configurable. |
| Playback speed | Yes | 0.25x–4x. |
| Resize (fit/fill/zoom/stretch) | Yes | |
| Subtitles embedded | Yes | Media3 track selection. |
| Subtitles external | Yes | SAF picker; SRT/VTT/ASS/SSA per support. |
| Audio tracks | Yes | Select Media3 audio tracks. |
| PiP | Yes | Android O+; device dependent. |
| Background audio | Advanced | FGS/media session implications. |
| Sleep timer/AB repeat/frame step | Advanced | Player custom controls. |
| Resume | Yes | Per mediaId. |

Decoder support follows device Media3/codec capabilities; unsupported codecs show clear error.

## 4. Music — Independent Platform

### 4.1 Screens
Music Home, Songs, Albums, Artists, Genres, Folders, Playlists, Playlist Details, Search, Now Playing, Queue, Lyrics, Equalizer, Online Discovery (provider-gated).

### 4.2 Local Music
- Scan MediaStore Audio; filter by duration/min size.
- Metadata: title, artist, album, genre, duration, year, artwork, track number.
- Playlists local DB; import/export M3U (later).
- Metadata editing: safe fields via MediaStore where permitted.

### 4.3 Playback
- MediaSessionService + ExoPlayer.
- Queue management, shuffle/repeat, next/prev, seek.
- Gapless/crossfade (configurable; device/performance gated).
- Sleep timer, speed, pitch (advanced).
- Audio focus, noisy unplug handling.

### 4.4 Advanced Audio (staged)
| Feature | Stage | Feasibility note |
|---|---|---|
| Equalizer presets | Advanced | Android AudioEffect/Equalizer or custom DSP. |
| Parametric EQ/AutoEQ | Advanced | Requires DSP implementation/import format; complexity high. |
| ReplayGain/LUFS | Advanced | Needs gain metadata/analysis. |
| Hi-res/USB DAC/bit-perfect | Future/Research | Device/OEM dependent; cannot guarantee universally. |

### 4.5 Lyrics
- Local .lrc sidecar / embedded where available.
- Online lyrics provider interface (licensed/API-compliant) — Research.
- Synced display, offset, translation/romanization optional (provider dependent).

### 4.6 Online Music
- Provider registry interface: search, browse, stream URL resolution, auth, metadata.
- MVP default: local only. Online enabled only for compliant providers with documented terms.
- No unofficial YouTube Music/Spotify stream extraction.

## 5. Library — Central Media Management

### 5.1 Screens
All Files, Downloads, Videos, Music, Audio, Documents, File Details, Storage Info.

### 5.2 Features
- Unified media records across sources (downloaded/scanned/imported).
- Filters: type, source, date, size.
- Actions: open/play, share, rename, delete, move/copy (SAF/MediaStore constraints), view details.
- Storage: used by videos/music/downloads/cache; clear cache.
- Duplicates: hash/size heuristic (Advanced).

## 6. Settings

Sections: Appearance (reduced effects toggle only), Playback, Downloads, Library/Scanning, Storage/Permissions, Notifications, Privacy, About/Diagnostics.

No light theme. No account settings.

## 7. UI States Matrix (Required)

| Screen group | Loading | Empty | Error | Permission denied | Offline | No results | In progress |
|---|---|---|---|---|---|---|---|
| Home downloader | extracting metadata | no recent downloads | extraction/download failed | storage/notification denied | no network | unsupported URL | downloading |
| Video library | scanning | no videos found | scan failed | media permission denied | n/a | no search match | scanning/importing |
| Music library | scanning | no music found | scan failed | audio permission denied | n/a | no search match | scanning |
| Library/files | indexing | no files | read failed | storage denied | n/a | no match | copy/move/delete |
| Settings | loading prefs | n/a | pref save failed | permission required | n/a | n/a | export/clear cache |

## 8. Acceptance Criteria (Feature-level MVP)

- Downloader: direct URL download completes in background and appears in Library.
- Video: local video plays with seek/speed/subtitle selection and resume.
- Music: local song plays in background with notification controls and queue.
- Library: downloaded item visible and playable from correct module.
- Settings: download location and scan preferences persist.
