# PHASE 0 FINAL REPORT — MUVI

## 1. Executive Summary

Phase 0 research and planning is complete. MUVI is feasible as a **local-first, modular Android (Kotlin + Jetpack Compose + Media3 + Room)** multimedia app with a custom dark Liquid Glass design system built around the Backdrop library. The highest-risk areas are (1) universal downloading/extraction (legal, ToS, fragility, GPL dependencies), (2) glass-effect performance on low-end devices, and (3) Android 14+ background/permission policy compliance. MVP should focus on local playback + direct HTTP downloads + unified library, while advanced extraction/online music remain feature-flagged spikes.

## 2. Repository Research Results

### AndroidLiquidGlass / Backdrop (Verified)
- Repo: https://github.com/Kyant0/AndroidLiquidGlass (5k stars, 414 forks at inspection time; Apache-2.0). 
- Library: `io.github.kyant0:backdrop` version 2.0.2 observed in build config; Compose Multiplatform; no high-level components, only primitives.
- Docs: backdrop/layer/canvas/combined/empty backdrops; effects include color controls, blur, lens/refraction (RuntimeShader) and custom RenderEffect. Lens requires CornerBasedShape; blur Android 12+; lens Android 13+. FAQ notes setup crash if `layerBackdrop` missing.
- **Implication:** suitable as rendering foundation for MUVI's design-system wrappers; not a drop-in app UI kit.

### LastWave-native (Verified, reference only)
- Repo: https://github.com/Clash-Projects/LastWave-native (GPL-3.0). Feature-rich music client: local/online YT Music, downloads/cache, background/Auto, lyrics, EQ/AutoEQ, ReplayGain, crossfade/automix, USB DAC/bit-perfect claims, integrations.
- **Implication:** use only as feature benchmark. No code reuse. Many features are post-MVP/high-risk.

## 3. Backdrop Integration Assessment

| Question | Assessment |
|---|---|
| App-wide Liquid Glass system? | Feasible with limitations. Build MUVI design-system wrappers; avoid direct use in features. |
| Compose navigation? | Yes. Backdrop is Compose; use in Scaffold/bottom bar overlays. |
| Bottom navigation? | Custom `MuviGlassBottomBar` using `layerBackdrop` + blur/lens on CornerBasedShape. |
| Floating media controls? | Yes as glass surface over content; reduce effects during video playback. |
| Different backgrounds? | Yes; layer backdrop captures content behind surface. |
| Low-end GPU devices? | Risk. Fallback: disable lens, lower blur, more opaque tint. Unverified perf. |
| Fallback strategy? | API-gated (no lens <33), reduced-effects setting, power-saver mode. |
| Smooth during video playback? | Must avoid live heavy effects over video; use static scrim. Needs device test. |
| Reusable component architecture? | `design-system/backdrop` wrappers + tokens + component slots. |
| Risks of excessive blur/refraction? | Jank, GPU cost, readability loss, touch-target obscurity. |

## 4. LastWave Independent Feature Analysis

- **Feasible MVP:** local scan/library/playlists/queue/background playback/notification controls.
- **Feasible later:** lyrics sync, basic EQ, sleep timer, crossfade, metadata edit.
- **High effort/research:** parametric EQ/AutoEQ, ReplayGain/LUFS, translation/romanization, Automix.
- **Device-dependent / not guaranteed:** bit-perfect USB DAC.
- **External provider/legal review:** online streaming (YouTube Music/Spotify integrations), imports, scrobbling, cloud sync.
- **Not for MUVI MVP:** unofficial service extraction/streaming claims.

## 5. Downloader Feasibility Assessment

| Capability | Status |
|---|---|
| Direct HTTP/HTTPS download with progress/resume | Feasible (MVP) |
| Queue/concurrency/background FGS | Feasible |
| HLS/DASH/playlist | Feasible with limitations (post-MVP) |
| yt-dlp adapter | Feasible with major caveats (size, Python/FFmpeg binaries, GPL, update/legal risk) |
| NewPipeExtractor adapter | Feasible with caveats (fragile, ToS/legal risk, GPL) |
| DRM/protected/login-gated premium content | Not recommended / blocked |

No universal website support claim. Capability matrix and warnings required.

## 6. Video Playback Architecture

- Media3 ExoPlayer + session for playback; Compose UI/PlayerView.
- Local MediaStore scan, series grouping heuristics, Room-backed resume/continue watching.
- Embedded/external subtitles and audio track selection supported by Media3; format/device dependent.

## 7. Music Playback Architecture

- Independent MediaSessionService + ExoPlayer.
- Local-first library/queue/playlists; optional provider abstraction for online features.
- Advanced audio staged; no bit-perfect guarantee.

## 8. Online Provider Feasibility

- **Local music:** no provider needed.
- **Online music/lyrics:** requires compliant provider APIs/terms; no unofficial YouTube Music/Spotify stream ripping.
- Provider registry interface recommended; all providers optional and disabled by default.

## 9. Complete Product Specification

Defined in `PRODUCT_REQUIREMENTS.md` and `FEATURE_SPECIFICATION.md` for all 5 sections, including journeys, states, and acceptance criteria.

## 10. System Architecture

Modular Clean Architecture proposed (`app`, `core/*`, `design-system/*`, `feature-*`). Shared media model/DB, adapter-based downloader, Media3 playback services. See `ARCHITECTURE.md`.

## 11. Database Design

Proposed Room entities for media items, metadata, folders, series, playlists, download jobs, playback state, lyrics. See `DATABASE_DESIGN.md`.

## 12. UI/UX Design Strategy

Dark-only Liquid Glass design with tokenized surfaces, 5-tab nav, mini-player, explicit state handling, accessibility and performance fallbacks. See `DESIGN.md`.

## 13. Dependency and License Audit

Core stack is standard AndroidX/Apache-2.0. Backdrop is Apache-2.0 (good fit). youtubedl-android/NewPipeExtractor/LastWave are GPL-3.0 and/or risky for direct integration. See `DEPENDENCY_AND_LICENSE_AUDIT.md`.

## 14. Android Compatibility Analysis

minSdk 26 proposed; target latest stable. Key constraints: MediaStore/SAF scoped storage, Android 13/14 media permission changes, Android 14 FGS type/permission enforcement, API 13 for lens effects. See `PLATFORM_COMPATIBILITY.md`.

## 15. Security and Privacy Assessment

Local-first, no accounts, no sensitive logs, HTTPS/URL validation, no DRM bypass, scoped storage. See `SECURITY_AND_PRIVACY.md`.

## 16. Performance Strategy

Effect budgets/fallbacks, paging, incremental scans, throttled progress updates, release player aggressively. Targets proposed, not measured. See `PERFORMANCE_STRATEGY.md`.

## 17. Testing Strategy

Unit/repo/UI/instrumentation/device matrix including Android 14 FGS/permission cases. See `TESTING_STRATEGY.md`.

## 18. Technical Risks

Top risks: extraction legality/fragility, glass performance, FGS compliance, GPL contamination, OEM background limits. See `TECHNICAL_RISKS.md`.

## 19. Development Roadmap

Phases 1-6 deliver MVP; Phase 7 adds advanced flagged features. See `DEVELOPMENT_ROADMAP.md`.

## 20. Open Technical Decisions

1. Final min/target/compile SDK.
2. Downloader MVP engine: direct-only vs NewPipeExtractor spike vs youtubedl-android spike.
3. Legal distribution policy for extractor features.
4. FFmpeg/merge strategy (if needed post-MVP).
5. Online lyrics/music provider(s) with compliant terms.
6. Audio effects implementation (Android AudioEffect vs custom DSP).
7. Series grouping heuristics and manual override UX.

## 21. Final Recommendations

- Approve **MVP scope** as: Foundation + dark Liquid Glass shell + local video/music playback + direct HTTP downloader + unified library + settings.
- Defer extractor-based "universal" downloads and online music providers until legal/technical spikes.
- Treat Backdrop as a low-level rendering dependency behind MUVI wrappers with strict performance fallback.
- Keep LastWave as reference only.

## Area Status

| Area | Status |
|---|---|
| Repository research (Backdrop, LastWave, Media3, downloader candidates) | Research completed (web/docs-based) |
| Backdrop integration assessment | Research completed; device perf unverified |
| LastWave feature analysis | Research completed (reference-only) |
| Downloader feasibility | Research partially completed (needs spike/legal review) |
| Video playback architecture | Research completed |
| Music playback architecture | Research completed |
| Online provider feasibility | Needs further investigation / blocked by provider terms |
| Product specification | Research completed |
| System/database architecture | Research completed |
| UI/UX design strategy | Research completed |
| Dependency/license audit | Research partially completed (GPL/legal review needed) |
| Android compatibility/security/perf/testing | Research completed (targets unverified by benchmarks) |
| Development roadmap | Research completed |

## STOP AFTER PHASE 0

No Phase 1 implementation started. Await explicit user approval: **"MUVI Phase 0 Approved. Start Phase 1."**
