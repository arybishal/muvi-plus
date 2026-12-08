# Dependency and License Audit

## 1. Audit Method

- Inspected official repos/docs/license files reachable during Phase 0.
- Versions marked "verified" only when observed in official source/docs during audit.
- "Latest at implementation" must be re-verified before Phase 1.

## 2. Core Dependencies (Recommended)

| Dependency | Purpose | License (verified/expected) | Source | Status | Risk | Recommendation |
|---|---|---|---|---|---|---|
| AndroidX Media3 (ExoPlayer, session, ui, transformer) | Playback, session, UI, editing/download-adjacent | Apache-2.0 (expected AndroidX) | https://developer.android.com/media/media3 | Verified docs | Medium: API surface large | Use as primary media stack |
| Jetpack Compose BOM / Material3 / Navigation | UI | Apache-2.0 | developer.android.com | Verified ecosystem | Low/Medium | Use; custom design-system on top |
| Room | Local DB | Apache-2.0 | developer.android.com | Verified ecosystem | Low | Use |
| DataStore | Settings | Apache-2.0 | developer.android.com | Verified ecosystem | Low | Use |
| Kotlin Coroutines/Flow | Async/state | Apache-2.0 | kotlinlang.org | Verified ecosystem | Low | Use |
| Hilt (Dagger) | DI | Apache-2.0 | developer.android.com | Verified ecosystem | Medium: build complexity | Recommended |
| OkHttp/Retrofit or Ktor | Networking | Apache-2.0 | official repos | Unverified exact pick | Low | Pick one; OkHttp+Retrofit common |
| Coil | Image loading | Apache-2.0 | https://coil-kt.github.io/coil/ | Unverified latest | Low | Use for thumbnails/artwork |
| WorkManager | Background jobs | Apache-2.0 | developer.android.com | Verified ecosystem | Low | Use for scans/deferred work |

## 3. UI / Rendering

| Dependency | Purpose | Version observed | License | Source | Notes |
|---|---|---:|---|---|---|
| `io.github.kyant0:backdrop` | Liquid glass/backdrop effects | 2.0.2 observed in README/build.gradle | Apache-2.0 (verified LICENSE) | https://github.com/Kyant0/AndroidLiquidGlass | No high-level components; Android 12+/13+ effect constraints; lens needs CornerBasedShape. Use wrapper module + fallbacks. |

## 4. Downloader / Extraction Candidates

| Dependency | Purpose | License | Source | Status | Risks | Recommendation |
|---|---|---|---|---|---|---|
| youtubedl-android (`io.github.junkfood02.youtubedl-android`) | yt-dlp wrapper for Android | GPL-3.0 repo license observed | https://github.com/yausername/youtubedl-android | Verified repo/README | Large APK, Python/FFmpeg binaries, process management, update churn, legal/policy risk, GPL obligations | Spike only behind feature flag; legal review before shipping |
| NewPipeExtractor | Stream metadata/extraction for supported services | GPL-3.0 (repo ecosystem) | https://github.com/TeamNewPipe/NewPipeExtractor | Verified README | Service breakage, ToS/legal risk, GPL obligations | Spike as adapter candidate; not core dependency for MVP |
| FFmpegKit / custom ffmpeg | Merge/transcode | depends (LGPL/GPL builds) | unverified current maintained fork | Unverified | Maintenance/size/licensing complexity | Defer; MVP avoid transcode/merge where possible |
| Android DownloadManager / OkHttp custom | Direct downloads | platform/Apache-2.0 | Android docs/OkHttp | Verified | Limited features in DownloadManager | Prefer custom OkHttp downloader for control |

## 5. LastWave-native (Reference Only)

| Item | Value |
|---|---|
| Repo | https://github.com/Clash-Projects/LastWave-native |
| License | GPL-3.0 (verified metadata) |
| Role | Feature/UX reference only |
| Reuse | **Prohibited** (no code copying) |

## 6. Security / Compliance Notes

- GPL dependencies can impose copyleft obligations; avoid in MVP until legal strategy is explicit.
- Unofficial extractors may violate service terms; app must present compliance warnings and capability limits.
- No dependency should enable DRM bypass.
- Prefer AndroidX/official libs for core playback/storage/work.

## 7. Decisions

- **Adopt now (planning):** Media3, Compose, Room, DataStore, WorkManager, Hilt, Coil, Backdrop.
- **Defer pending spike/legal:** youtubedl-android, NewPipeExtractor, FFmpeg integration.
- **Reject for MVP:** abandoned FFmpeg mobile forks unless verified maintained.
