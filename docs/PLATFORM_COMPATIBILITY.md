# Platform Compatibility

## 1. Target Android Support (Proposed)

| Item | Proposed | Rationale |
|---|---:|---|
| minSdk | 26 (Android 8.0) | Broad device support + modern media/notification APIs; simplifies some backports. |
| targetSdk | Latest stable at implementation (verify) | Play/policy compliance. |
| compileSdk | Latest stable at implementation | Latest APIs/tooling. |

*Unverified at Phase 0: final target/compile SDK numbers.*

## 2. API/Behavior Matrix

| Area | API/Version notes | MUVI handling |
|---|---|---|
| Media3 ExoPlayer/Session | AndroidX library; device codec support varies | Use Media3; capability checks; graceful unsupported codec errors. |
| Backdrop blur | RenderEffect blur Android 12+ | Fallback to translucent scrim on <12. |
| Backdrop lens/RuntimeShader | Android 13+ | Disable lens below 13; keep color/blur fallback. |
| Runtime permissions (media) | Android 13+ `READ_MEDIA_VIDEO/IMAGES/AUDIO`; Android 14+ selected photos/videos; Android 14+ `READ_MEDIA_VISUAL_USER_SELECTED` | Request minimal permissions; support partial access. Verified: https://developer.android.com/about/versions/14/changes/partial-photo-video-access |
| Notifications | Android 13+ `POST_NOTIFICATIONS` | Request when starting download/playback features needing notifications. |
| Foreground services | Android 14+ requires FGS type + permission declarations | Declare `mediaPlayback` and `dataSync` as needed. Verified: https://developer.android.com/about/versions/14/changes/fgs-types-required |
| Storage | Scoped storage Android 10+ | Use MediaStore/SAF/app-specific dirs; no broad storage access by default. Verified: https://developer.android.com/training/data-storage/shared/media |
| Photo picker | Android 13+ / backported | Use when user selects specific media/subtitle files where appropriate. |
| PiP | Android 8+ (better 12+) | Feature gate and OEM checks. |

## 3. Device Classes

| Class | Expected behavior |
|---|---|
| Low-end (low RAM/GPU) | Reduced glass effects, smaller thumbnails, limited concurrency. |
| Mid-range | Full MVP experience. |
| High-end | Full effects and advanced audio features where supported. |

## 4. Hardware/Codec Considerations

- HDR/AV1/HEVC/Atmos/DTS depend on device decoder support. Media3 reports supported formats by device/platform. Verified: https://developer.android.com/media/media3/exoplayer/supported-formats
- USB DAC/bit-perfect not universally controllable by apps; mark as device-dependent.

## 5. Permissions Plan

| Permission | When | Required |
|---|---|---|
| READ_MEDIA_VIDEO | Video scan | when user opens Video/library scan |
| READ_MEDIA_AUDIO | Music scan | when user opens Music |
| READ_MEDIA_IMAGES | artwork/photo access if needed | optional |
| READ_MEDIA_VISUAL_USER_SELECTED | partial access on Android 14+ | when targeting 34+ |
| POST_NOTIFICATIONS | downloads/playback notifications | Android 13+ |
| FOREGROUND_SERVICE_MEDIA_PLAYBACK | playback service | if playback FGS used |
| FOREGROUND_SERVICE_DATA_SYNC | download service | if dataSync FGS used |
| INTERNET | downloads/online metadata | yes |
| ACCESS_NETWORK_STATE | network policy | yes |

## 6. OEM Risks

- Aggressive battery optimizers may kill background downloads/playback.
- PiP/codec behavior varies (Samsung/Xiaomi/Oppo etc.).
- File picker/SAF implementations vary.

Mitigation: foreground services for active user tasks, clear settings help, robust resume.
