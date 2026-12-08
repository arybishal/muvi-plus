# Downloader Architecture

## 1. Goal

Provide a modular, compliance-aware download system that supports direct downloads in MVP and can add source extractors (e.g., yt-dlp/NewPipeExtractor adapters) without coupling UI to any specific engine.

## 2. Non-Negotiable Constraints

- No DRM circumvention.
- No claim of universal site support.
- Respect site terms, copyright, robots/access controls, and authentication boundaries.
- Unsupported/protected sources return clear "unsupported/restricted" results.

## 3. High-Level Flow

```mermaid
flowchart TD
  A[User URL/share] --> B[DownloadCoordinator]
  B --> C[SourceDetector]
  C --> D[ExtractorRegistry]
  D --> E[SourceAdapter.extract]
  E --> F[MediaInfo + Formats + CapabilityFlags]
  F --> G[User format selection]
  G --> H[DownloadScheduler]
  H --> I[DownloadWorker/FGS]
  I --> J[FileStore]
  J --> K[PostProcessor optional]
  K --> L[MediaScanner/LibraryRepository]
  L --> M[DownloadJob completed]
```

## 4. Components

### 4.1 DownloadCoordinator
Orchestrates validation, extraction, job creation, queue commands, and completion events.

### 4.2 SourceDetector
- Normalizes URL.
- Identifies domain/scheme.
- Rejects non-http(s), local private endpoints unless explicitly allowed.
- Produces `SourceHint`.

### 4.3 ExtractorRegistry
Registers adapters by priority/capability.
```text
interface SourceAdapter {
  id: String
  canHandle(url): Boolean
  capabilities(): CapabilitySet
  extract(url): ExtractionResult
  buildDownloadPlan(selection): DownloadPlan
}
```

### 4.4 Source Adapters (proposed)
| Adapter | MVP | Notes |
|---|---:|---|
| `DirectHttpAdapter` | Yes | Direct file URLs, range/resume where server supports. |
| `HlsDashAdapter` | Later | Media3 download/transform or custom segment downloader; complex. |
| `YtDlpAdapter` | Spike/Later | Powerful but heavy (Python/FFmpeg binaries), GPL ecosystem impact, operational risk. |
| `NewPipeExtractorAdapter` | Spike | Good for supported services metadata/streams; service-specific/legal/fragility risk. |

### 4.5 DownloadScheduler
- Persists jobs in Room.
- Applies concurrency limit, wifi-only, retry/backoff.
- Emits WorkManager/FGS work requests.

### 4.6 DownloadWorker
- Runs under foreground service for active downloads (user-initiated).
- Supports pause/resume/cancel.
- Writes to temp file then atomically moves/renames on success.
- Updates progress throttled (e.g., 500ms).

### 4.7 PostProcessor
Optional pipeline: merge audio/video, remux, extract audio, embed metadata/thumbnail. Only enabled when toolchain available.

### 4.8 Library Synchronization
On success: probe file -> create `media_items` + metadata row -> emit event to refresh Home/Library/Video/Music.

## 5. Data Models (Conceptual)

- `ExtractionResult`: sourceId, title, duration, thumbnail, formats[], playlists?, warnings[], isRestricted.
- `MediaFormat`: formatId, container, videoCodec, audioCodec, width/height, bitrate, sizeEstimate, url/manifest, requiresMerge, drmFlag.
- `DownloadPlan`: steps [fetch/manifest/merge/postprocess], outputName, mimeType.
- `DownloadJob`: id, url, status, progress, bytes, error, outputUri.

## 6. Progress & Resume

- HTTP range resume when `Accept-Ranges` present and server returns 206.
- Persist `bytesDownloaded`, ETag/Last-Modified when available.
- If range unsupported, restart from zero with warning.
- HLS/DASH segment state persisted per segment (later).

## 7. Foreground Service & Notifications

- Use `dataSync` FGS type for user-initiated transfer (verify final policy fit) and post notification with pause/cancel.
- Android 14 requires declared FGS type/permission and runtime prerequisites. Verified: https://developer.android.com/about/versions/14/changes/fgs-types-required
- Also evaluate `FOREGROUND_SERVICE_TYPE_SPECIAL_USE` only if `dataSync` policy disallows use case; document justification.

## 8. Error Taxonomy

| Error | User message | Action |
|---|---|---|
| Unsupported URL/source | "This source isn't supported." | show supported patterns |
| Login required | "This content requires sign-in." | no bypass |
| DRM/protected | "Protected content can't be downloaded." | block |
| Geo/age restricted | "This content is restricted." | block/explain |
| Network timeout | "Network interrupted." | retry/resume |
| No space | "Not enough storage." | manage storage |
| Mux/merge failed | "Download completed but processing failed." | keep raw files optionally |

## 9. Capability Matrix (Realistic, Phase 0)

| Capability | Status | Notes |
|---|---|---|
| Direct HTTP/HTTPS file download | Feasible | MVP. |
| Progress/speed/ETA | Feasible | Based on bytes/time window. |
| Pause/resume (range) | Feasible with limits | Server-dependent. |
| HLS/DASH | Feasible with limitations | Needs dedicated engine; complex. |
| Playlist extraction/download | Feasible with adapter | Adapter-dependent. |
| YouTube/Social extraction via yt-dlp | Feasible with major caveats | APK size, Python runtime, update churn, legal/policy risk. |
| YouTube extraction via NewPipeExtractor | Feasible with caveats | Fragile; service terms risk; no official API. |
| DRM services (Netflix/Prime etc.) | Not recommended | DRM/legal. |
| Authenticated/private media | Not recommended for MVP | security/legal complexity. |

## 10. Security/Compliance

- Allowlist URL schemes `http/https`.
- Block localhost/private IP ranges by default (SSRF protection).
- Sanitize filenames; prevent path traversal.
- Store downloads in app-managed or user-authorized location.
- Do not log full signed URLs/tokens.

## 11. Recommendation

MVP: `DirectHttpAdapter` + robust download manager + library sync. Run extraction adapter spikes (NewPipeExtractor and youtubedl-android) behind feature flags after legal/policy review.
