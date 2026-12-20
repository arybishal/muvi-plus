# MUVI Plus — Project Map (v1.0.0)

Download it. Watch it. Yours. Video downloader + movie player + local video library.
No music section, no accounts, local-first.

## Modules
- `app` — entry, onboarding, 4-tab shell (Downloads · Videos · Library · Settings), theme wiring, update popup
- `core:common` / `core:model` — shared types
- `core:database` — raw SQLite (`muvi.db` v9, schema kept from earlier versions)
- `core:datastore` — settings preferences (theme, playback, onboarding, update state)
- `core:storage` — MediaStore video scan
- `core:data` — MediaRepository
- `core:permissions` — permission helpers
- `design-system:theme` — MUVI theme (dark-first, orange #FF7A1A, Light/Dark/AMOLED/System)
- `design-system:components` / `design-system:backdrop` — shared Compose components
- `feature-downloader` — yt-dlp engine (inspect, queue, FGS, engine self-update) + Downloads UI
- `feature-video` — Videos hub, network shares, libVLC movie player
- `feature-library` — Library (storage, All/Videos/Downloads)
- `feature-settings` — Settings + GitHub update checker/installer + Creator section

## Key decisions
- Player engine: libVLC (MKV/HEVC/AC3/DTS/ASS coverage).
- Downloader: youtubedl-android (yt-dlp + FFmpeg + aria2c); engine updates are gated and
  failures are surfaced in-app; downloads go to public storage and are MediaStore-scanned.
- Signing: one fixed release key for every release; keystore never committed.
- Build: ABI splits (arm64-v8a primary + universal), R8 minify + resource shrink.

## Release checklist
1. `./gradlew test` green, lint clean.
2. Player regression: pause/resume (short/long), seek while paused, background return,
   rotate, PiP in/out, aspect/track switch while paused.
3. Download acceptance: share + paste, YouTube + one other site, file in Gallery/Library, plays.
4. Upgrade install over previous version keeps downloads/resume/playlists.
5. GitHub release with per-ABI + universal APKs; in-app updater picks the matching ABI asset.
