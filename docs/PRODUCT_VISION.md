# Product Vision

## 1. Identity

- **Name:** MUVI
- **Tagline:** One App. Every Media.
- **Category:** Universal multimedia Android application
- **Platform:** Android native (Kotlin, Jetpack Compose)
- **Package (proposed):** `com.muvi.player`
- **Theme:** Dark Liquid Glass only

## 2. Vision Statement

MUVI is a local-first, premium Android multimedia platform that unifies downloading, video playback, music playback, and media/file management into one coherent experience. Users should be able to acquire media, organize it, play it, and manage it without switching apps or learning different interaction models.

## 3. Problem

Android users commonly rely on separate apps for downloading, video playback, music playback, and file browsing. This fragments:
- media discovery and organization
- playback continuity (history, queues, resume)
- visual consistency and usability
- storage management and permissions

## 4. Product Goals

1. **Unified media lifecycle:** URL/download → library record → playback → management.
2. **Premium identity:** a consistent dark Liquid Glass UI (Backdrop/AndroidLiquidGlass) across all modules.
3. **Local-first reliability:** core playback/library works offline; online features are optional and provider-abstracted.
4. **Power-user capability:** advanced video/music controls without cluttering primary flows.
5. **Maintainability:** modular Clean Architecture with strict boundaries and testable use cases.
6. **Compliance-aware downloader:** realistic source support, no DRM circumvention, no unauthorized access claims.

## 5. Target Users

- Users who keep local video/music collections and want a modern player.
- Users who download media for offline use from permitted sources.
- Power users needing subtitle/audio track control, queue/equalizer, and file management.
- Privacy-conscious users who prefer no mandatory account and local data.

## 6. Non-Goals (Phase 0 / MVP guardrails)

- No cloud account system or mandatory sign-in.
- No social feed, comments, or UGC platform.
- No DRM bypass, paid-content ripping, or login/cookie bypass tooling.
- No iOS/web/desktop clients.
- No light theme.
- No “supports every website” claim; support is adapter/capability based.
- No copying LastWave source code (feature reference only).

## 7. Product Principles

- **One system, many media types:** shared media records, shared design tokens/components, shared playback conventions.
- **Honest capabilities:** show what a source/codec/device supports; degrade gracefully.
- **Performance over spectacle:** glass effects must not compromise playback/scroll smoothness.
- **User control:** clear download locations, queue controls, permissions, and privacy settings.
- **Modular evolution:** online providers, extractors, and advanced audio features plug in behind interfaces.

## 8. Success Criteria (MVP)

- User can paste/share a URL, inspect available formats, download video/audio, and play it from Library/Video/Music.
- User can browse local videos/music and resume playback.
- Video playback supports Media3 core features (tracks/subtitles/speed/PiP where supported).
- Music playback supports background playback, queue, notification/session controls.
- All five tabs share one dark Liquid Glass design and navigation model.
- App functions offline for local media; no account required.
- No critical crashes in core flows on supported API range (target defined in Platform/Testing docs).

## 9. Key Constraints

- Android native, Kotlin, Jetpack Compose, Media3, Room/SQLite.
- Backdrop (`io.github.kyant0:backdrop`) requires Android rendering constraints (effects API 31/33 as documented) and GPU-backed drawing; fallbacks required.
- yt-dlp/NewPipeExtractor based downloading has legal/compatibility/maintenance risks; must be abstracted.
- Android scoped storage and FGS/media permissions constrain scanning/background behavior.

## 10. MVP vs Later

- **MVP:** foundation, local scan, basic downloader (direct + limited extractor path), video/music playback, library, settings, dark glass UI.
- **Advanced:** playlist/batch downloads, broader adapters, lyrics/EQ/online music provider(s), advanced audio.
- **Future:** Android Auto deep integration, advanced DAC/hi-res tuning, more providers/automation.

(See DEVELOPMENT_ROADMAP.md for phased detail.)

## 11. Evidence Notes

- Backdrop is a Compose Multiplatform liquid-glass library (Apache-2.0) providing backdrop/effect primitives, not full app components — verified: https://github.com/Kyant0/AndroidLiquidGlass, https://kyant.gitbook.io/backdrop
- LastWave-native demonstrates feature scope (local/online music, lyrics, EQ, bit-perfect/USB DAC claims, Android Auto) but is GPL-3.0 and not reusable — verified: https://github.com/Clash-Projects/LastWave-native
- Media3 provides ExoPlayer, MediaSession/Service, Transformer, download support components — verified: https://developer.android.com/media/media3
