# Performance Strategy

## 1. Goals (Proposed Targets)

| Metric | Target (proposed) | Measurement |
|---|---:|---|
| Cold start to home interactive | < 2.5s mid-range | Macrobenchmark/startup trace |
| Scroll jank | < 5% janky frames | JankStats/Macrobenchmark |
| Local playback start | < 1s | player event timing |
| Tab switch | < 250ms perceived | manual + frame metrics |
| Download progress update | 2-4 Hz UI | logs/profiler |
| Memory (idle) | < 250MB mid-range | Android Profiler |

*No benchmark results in Phase 0; targets only.*

## 2. Glass Rendering

- Wrap Backdrop in `design-system` and centralize effect parameters.
- Limit lens/refraction to 1-2 focal surfaces per screen (nav, mini-player).
- Disable lens on API < 33; reduce blur radius on low-end.
- During video playback, use static dark scrim over player controls (no live expensive backdrop sampling).
- Cache thumbnails/artwork; avoid full-screen recomposition.

## 3. Lists & Data

- Use Paging 3 for large libraries.
- Stable keys in Lazy lists.
- Thumbnails via Coil with size constraints and disk cache.
- Incremental MediaStore scans; avoid full scans on every launch.

## 4. Playback

- Separate ExoPlayer instances for music/video only when needed; release aggressively.
- Use MediaSessionService for background playback only.
- Pre-buffer defaults; avoid excessive logging in release.

## 5. Downloads

- Concurrency limit default 2 (configurable).
- Throttled DB/progress updates.
- Streaming writes to file (no full-buffer in memory).
- WorkManager constraints for wifi-only/charging optional.

## 6. Battery

- No polling loops; event-driven updates.
- Stop scanners when complete.
- Respect Doze/background restrictions; use FGS only for active user-visible tasks.

## 7. Measurement Plan

- Baseline profile (Macrobenchmark) before release.
- Perf scenarios: 5k songs, 1k videos, 3 concurrent downloads, now-playing over scrolling list.
- Low-end device gate required before MVP release.
