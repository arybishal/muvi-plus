# Testing Strategy

## 1. Test Layers

| Layer | Scope | Tools (proposed) |
|---|---|---|
| Unit | use cases, formatters, heuristics, reducers | JUnit, Kotlin test, Turbine |
| Repository/DB | Room DAOs, migrations, scanners mapping | Room testing, Robolectric/instrumented |
| Service/integration | download worker, playback controller/session | AndroidX test, Media3 test utils |
| UI | Compose screens, navigation, states | Compose UI test |
| E2E/manual | real flows on devices | device lab/manual checklist |

## 2. Critical Test Cases

### Downloader
- URL validation/rejection.
- Direct download success, pause/resume, cancel, retry.
- No-range server resume fallback.
- Network loss/process death recovery.
- Unsupported/DRM/login-required source messaging.

### Video
- MediaStore scan and series grouping heuristics.
- Playback start/resume/seek/speed.
- Subtitle/audio track selection.
- PiP enter/exit lifecycle.

### Music
- Scan songs/albums/artists.
- Queue/shuffle/repeat persistence.
- Background playback notification controls.
- Audio focus/headset unplug.

### Library
- Unified item appears after download/scan.
- Delete/rename/share flows.
- Permission denied/partial access handling.

## 3. Device Matrix (Minimum)

- Android 8.0/9 (min support if 26)
- Android 13 (RuntimeShader/lens boundary)
- Android 14 (selected media access + FGS type enforcement)
- Android 15/16 latest behavior (if target)
- 1 low-RAM device, 1 mid-range, 1 OEM-heavy skin (Samsung/Xiaomi)

## 4. Non-Functional Tests

- Startup Macrobenchmark.
- Scroll/frame jank.
- Memory leak checks (LeakCanary debug).
- Battery drain observation for playback/download.
- Large-library stress (5k+ items).

## 5. Release Gates (MVP)

- No P0 crash in core flows.
- Download/playback/scan pass on matrix.
- Permission and background restrictions verified on Android 14+.
- Accessibility pass for main screens.
