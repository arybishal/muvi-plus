# Video Player Architecture

## 1. Goals

Deliver a smooth local video library and advanced player using Media3 ExoPlayer, with resume/continue watching, series grouping, and subtitle/audio track control.

## 2. Components

```mermaid
flowchart LR
  MS[MediaStore Scanner] --> VR[VideoRepository]
  VR --> DB[(Room)]
  DB --> VM[Video ViewModels]
  VM --> UI[Video UI]
  UI --> PC[PlayerController]
  PC --> EXO[Media3 ExoPlayer]
  EXO --> SES[MediaSession optional]
  PC --> PS[PlaybackStateStore]
  PS --> DB
```

### 2.1 VideoScanner
- Queries `MediaStore.Video.Media` for ID, name, duration, size, resolution, date, relative path.
- Incremental scan using generation/date checks.
- Maps to `media_items` + `video_metadata`.

### 2.2 SeriesGroupingService
- Regex heuristics: `S(\d{1,2})E(\d{1,2})`, `(\d{1,2})x(\d{1,2})`, `Season\s*(\d+)`.
- Folder hints: parent folder as series candidate.
- Confidence: high/medium/low; low confidence not auto-grouped.
- Manual override stored in DB.

### 2.3 Playback Engine
- **Media3 ExoPlayer** (verified: https://developer.android.com/media/media3).
- `PlayerView`/Compose PlayerSurface integration (Media3 UI supports Compose).
- Audio attributes for video.
- Track selection via `TrackSelector`.

### 2.4 Subtitle & Audio
- Embedded tracks: exposed by Media3.
- External subtitles: user picks via SAF; attach as `MediaItem.SubtitleConfiguration`.
- Supported by Media3/player capability: WebVTT/TTML/SRT/SSA/ASS containers vary by platform/extractor; verify per format. Media3 supported formats doc confirms WebVTT, TTML, SubRip, SSA/ASS standalone subtitle formats (verified: https://developer.android.com/media/media3/exoplayer/supported-formats).
- Controls: track selection, subtitle on/off, size/style (advanced), sync offset (advanced).

### 2.5 Resume/Continue Watching
- Save position every 5-10s and on pause/stop.
- Mark completed when >95% watched or near end threshold.
- Continue watching row excludes completed.

## 3. Player Features Mapping

| Feature | Implementation | Feasibility |
|---|---|---|
| Multi-audio tracks | Media3 tracks API | Feasible |
| External audio | advanced mux/alternate source | Research |
| Embedded/external subtitles | Media3 + SubtitleConfiguration | Feasible/limits by format |
| Subtitle sync/style | custom UI + offset | Feasible (offset custom) |
| Gestures | Compose gesture detector overlay | Feasible |
| Speed 0.25-4x | ExoPlayer setPlaybackSpeed | Feasible |
| PiP | Android PiP + Player | Feasible (API/OEM dependent) |
| Background audio | MediaSessionService + audio-only mode | Advanced |
| Sleep timer/AB repeat/frame step | custom controller logic | Advanced |
| Hardware acceleration | MediaCodec default | Feasible |

## 4. Performance

- Use `SurfaceView`/PlayerSurface for video; avoid overlaying heavy blur over video frame.
- Release player on background when not in PiP/audio mode.
- Preload next episode metadata only, not full streams.

## 5. Risks

- Codec support varies by device (AV1/HEVC/HDR). Verified: Media3 relies on platform decoders.
- SSA/ASS styling fidelity may vary.
- PiP/background behavior differs by OEM.
