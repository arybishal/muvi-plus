# Product Requirements

## 1. Scope

MUVI v1 (MVP target) delivers a local-first Android multimedia app with five sections: Home (Downloader), Video, Music, Library, Settings. Requirements below are Phase 0 specifications; implementation requires approval.

## 2. Functional Requirements

### 2.1 Global
- **FR-G1:** App launches to a 5-tab shell (Home, Video, Music, Library, Settings) with persistent dark Liquid Glass styling.
- **FR-G2:** No account/registration required for any MVP feature.
- **FR-G3:** All core local features work offline (scan, playback, library, settings).
- **FR-G4:** Shared media database is the source of truth for downloaded/indexed media metadata and playback state references.
- **FR-G5:** App handles permissions gracefully with rationale, denied, and limited-access states.
- **FR-G6:** Share intents (`ACTION_SEND` text/URL) route to Home downloader prefill.

### 2.2 Home / Downloader
- **FR-D1:** Accept pasted/typed/shared URL; validate scheme and basic format.
- **FR-D2:** Detect source capability via extractor registry; show supported/unsupported/limited state.
- **FR-D3:** Extract metadata (title, uploader/source, duration, thumbnail, available formats) when supported.
- **FR-D4:** User selects video/audio mode, format/quality, and destination (app-managed default or user-selected allowed location).
- **FR-D5:** Queue downloads with start/pause/resume/cancel/retry; show progress/speed/ETA where calculable.
- **FR-D6:** Background downloads use FGS with notification controls (Android 14+ `dataSync` type as applicable) and persist job state.
- **FR-D7:** On completion, verify file, extract metadata/artwork, and register in central library.
- **FR-D8:** Support direct HTTP/HTTPS file downloads in MVP; HLS/DASH/extractor-based downloads via adapter capability flags.
- **FR-D9:** Recent downloads list with open/play/share/delete/open-location actions.
- **FR-D10:** No DRM circumvention, no login bypass, no unauthorized premium-content access.

### 2.3 Video
- **FR-V1:** Scan/index local videos via MediaStore; manual rescan.
- **FR-V2:** Browse All/Folders/Movies/Series/Recently added/Recently played/Continue watching.
- **FR-V3:** Series grouping by filename/folder heuristics; manual override.
- **FR-V4:** Player: play/pause/seek, gestures (brightness/volume/seek), speed, resize/zoom, orientation, lock, PiP (supported devices), audio/subtitle track selection, external subtitle open.
- **FR-V5:** Persist playback position and resume per media item.
- **FR-V6:** Background audio mode optional; video playback lifecycle-safe.

### 2.4 Music
- **FR-M1:** Scan/index local audio via MediaStore (songs/albums/artists/genres/folders).
- **FR-M2:** Playlists (create/rename/delete/add/remove/reorder), favorites, recent played.
- **FR-M3:** Player: queue, next/prev/seek/shuffle/repeat, gapless (where supported), speed/pitch (advanced), sleep timer.
- **FR-M4:** Background playback via MediaSessionService + notification/lockscreen/Bluetooth controls.
- **FR-M5:** Now Playing screen with artwork, queue, lyrics panel slot.
- **FR-M6:** Metadata read/edit for local files where permitted.
- **FR-M7:** Online provider abstraction; no hard dependency on unofficial APIs. MVP may ship local-only if no compliant provider selected.

### 2.5 Library
- **FR-L1:** Unified views: All media, Downloads, Videos, Music, Audio, Documents, Other files.
- **FR-L2:** Search/filter/sort by name, date, size, type, source.
- **FR-L3:** File actions: details, rename, delete, share, move/copy where storage permissions allow.
- **FR-L4:** Storage usage summary and cache cleanup.
- **FR-L5:** Duplicate detection (hash/size+name heuristic) as advanced/post-MVP unless low-risk.

### 2.6 Settings
- **FR-S1:** Download defaults (location, wifi-only, concurrency, default video/audio quality/format).
- **FR-S2:** Playback defaults (resume, speed, subtitle style, audio behavior).
- **FR-S3:** Library/scan controls (included folders, rescan, hide short audio).
- **FR-S4:** Privacy/security (clear history/cache, network diagnostics toggle, provider connections).
- **FR-S5:** About/licenses/diagnostics/export logs (privacy-safe).
- **FR-S6:** Dark Liquid Glass only; optional reduced-effects/performance mode.

## 3. Non-Functional Requirements

- **NFR-P1:** Cold start to interactive shell target < 2.5s on mid-range device (proposed target).
- **NFR-P2:** List scroll/jank-free target 60fps; glass effects degrade before dropping frames.
- **NFR-P3:** Playback start < 1s for local files (proposed target).
- **NFR-R1:** Download jobs recover state after process death/app restart.
- **NFR-R2:** No data loss for playback position/queue on normal app lifecycle events.
- **NFR-S1:** No secrets in logs; HTTPS only; validate URLs/paths.
- **NFR-A11y:** Minimum touch targets 48dp, contrast-safe text over glass, content descriptions, TalkBack labels.
- **NFR-M1:** Modules follow Clean Architecture boundaries; no feature-to-feature data-layer coupling.
- **NFR-T1:** Core domain/data/use cases unit-tested; critical flows instrumented.

## 4. Constraints

- Kotlin, Jetpack Compose, Material3 base components allowed internally but visual direction is custom dark Liquid Glass.
- Media3 for playback/session; Room for persistence; DataStore for settings.
- Foreground service types must be declared per Android 14 rules (mediaPlayback/dataSync as applicable).
- Scoped storage: use MediaStore/SAF/app-specific storage; avoid broad legacy storage permissions.
- Min SDK recommendation: 26 (practical Media3/modern APIs) with feature gating; target SDK latest stable at implementation time (verify). *Unverified final target SDK at Phase 0.*

## 5. Assumptions / Unverified

- Backdrop latest published version 2.0.2 (Maven Central badge/docs) — **Verified**.
- Backdrop lens/blur require Android 13+/12+ for some effects — **Verified** from docs.
- LastWave feature set is reference only; feasibility varies (USB DAC/bit-perfect/online streaming) — **Verified as reference / feasibility unverified per feature**.
- youtubedl-android is technically viable for some sources but carries size/legal/maintenance risk — **Verified** from project README; policy/legal acceptance unverified.
