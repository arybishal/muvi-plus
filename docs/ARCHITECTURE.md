# System Architecture

## 1. Architectural Style

MUVI uses **Modular Clean Architecture + MVVM + UDF**.

- **UI (Compose):** renders state, emits intents/events.
- **Presentation:** ViewModels expose `StateFlow<UiState>` and handle `UiEvent`.
- **Domain:** use cases, entities, repository interfaces, engine interfaces.
- **Data:** Room/MediaStore/DataStore/network/extractor implementations.
- **Platform services:** playback/download/scanner foreground services.

Rules:
- Feature modules depend on core + design-system, not on other feature data implementations.
- Domain has no Android UI/framework dependencies (except minimal annotations if justified).
- Data implements domain interfaces.
- No circular dependencies.

## 2. Proposed Module Structure

```text
muvi/
├── app/                        # entry, nav host, DI root, app lifecycle
├── core/
│   ├── common/                 # Result, dispatcher providers, time, logger, constants
│   ├── model/                  # shared domain models (lightweight)
│   ├── database/               # Room DB, DAOs, entities, migrations
│   ├── datastore/              # settings/preferences
│   ├── network/                # OkHttp/Retrofit/Ktor client, interceptors
│   ├── media/                  # Media3 player/session abstractions
│   ├── storage/                # MediaStore/SAF/file operations
│   ├── permissions/            # permission state helpers
│   ├── notifications/          # channels/notification builders
│   └── testing/                # test fixtures/fakes
├── design-system/
│   ├── backdrop/               # Backdrop wrappers
│   ├── components/             # glass components
│   ├── navigation/             # bottom bar, nav models
│   ├── theme/                  # tokens, typography, shapes
│   ├── icons/
│   └── animation/
├── feature-home/
├── feature-downloader/
├── feature-video/
├── feature-music/
├── feature-library/
└── feature-settings/
```

**Adjustment from prompt:** added `core/model` to avoid entity/model duplication and keep domain models stable. `feature-home` can host downloader UI shell; `feature-downloader` owns extraction/download domain/data. Alternatively merge into one feature; keep split if download logic grows.

## 3. Dependency Rules

```text
app -> feature-* + core/* + design-system
feature-* -> core/common + core/model + core/* needed + design-system
core/database -> core/model
core/media -> core/model + core/common
core/network -> core/common
domain interfaces -> core/model
No feature -> feature
No core -> feature
```

## 4. Core Components

### 4.1 App Shell
- Single-activity Compose (`MainActivity`).
- `MuviNavHost` with 5 top-level destinations.
- Global controllers: `PlaybackController`, `DownloadController`, `PermissionController`.

### 4.2 Navigation
- Top-level routes: `home`, `video`, `music`, `library`, `settings`.
- Nested graphs per feature.
- Deep links for share URL and media IDs.
- SavedStateHandle for player/download IDs.

### 4.3 State Model
```kotlin
// illustrative only (no implementation in Phase 0)
data class UiState<T>(val loading: Boolean, val data: T?, val error: UiError?)
sealed interface UiEvent
sealed interface UiEffect
```

## 5. Data Flow

```mermaid
flowchart LR
  UI[Compose UI] --> VM[ViewModel]
  VM --> UC[Use Case]
  UC --> REPO[Repository Interface]
  REPO --> DATA[Data Impl]
  DATA --> ROOM[(Room)]
  DATA --> MS[MediaStore]
  DATA --> NET[Network/Extractor]
  DATA --> DS[(DataStore)]
  DATA --> SVC[Playback/Download Service]
  SVC --> REPO
  ROOM --> REPO
  REPO --> UC --> VM --> UI
```

## 6. Downloader Architecture (summary)

See DOWNLOADER_ARCHITECTURE.md. Key: `DownloadCoordinator` + `ExtractorRegistry` + source adapters + `DownloadScheduler` + `DownloadWorker` + `MediaRepository` sync.

## 7. Video Architecture (summary)

- `VideoScanner` (MediaStore) -> `VideoRepository` -> Room.
- `SeriesGroupingService` applies heuristics.
- `VideoPlaybackService/Manager` uses Media3 ExoPlayer.
- `PlaybackStateStore` persists resume/continue watching.

## 8. Music Architecture (summary)

- `MusicScanner` -> `MusicRepository`/Room.
- `MusicPlaybackService` (MediaSessionService) + ExoPlayer.
- `AudioEffectsManager` (Equalizer/ReplayGain later).
- `LyricsRepository` (local/remote provider).
- `OnlineMusicProviderRegistry` for compliant providers.

## 9. Library Architecture (summary)

Central `MediaLibraryRepository` unifies downloads, scanned videos, scanned audio, and user files. Features query filtered views; mutations go through repository/use cases.

## 10. Background Work

| Task | Owner | Mechanism |
|---|---|---|
| User-initiated download | feature-downloader | FGS (`dataSync`) + WorkManager/worker handoff |
| Music playback | core/media/music | MediaSessionService FGS (`mediaPlayback`) |
| Video background audio (optional) | core/media/video | MediaSessionService FGS (`mediaPlayback`) |
| Media scan/rescan | feature-video/music/library | WorkManager (expedited/long-running as needed) |
| Metadata/artwork extraction | downloader/library | WorkManager/background coroutine bounded to job |

Android 14+ requires FGS type declarations and permissions; `mediaPlayback` and `dataSync` runtime prerequisites must be satisfied. Verified: https://developer.android.com/about/versions/14/changes/fgs-types-required

## 11. Dependency Injection

- Hilt recommended (mature Android/Compose integration) — *recommendation, not implemented*.
- Bind repositories/engines/provider registries in core modules.
- Feature-scoped ViewModels via Hilt navigation Compose.

## 12. Error Handling

- Domain `Result`/error types: Network, Permission, Unsupported, DRM/Restricted, Storage, Decode, Database, Unknown.
- Map to user-safe messages; keep technical details in diagnostics logs.
- Never crash on extractor/network failure; return recoverable state.

## 13. Configuration / Feature Flags

DataStore-backed flags:
- `reduced_glass_effects`
- `enable_online_music`
- `enable_experimental_extractor`
- `download_wifi_only`
- `background_video_audio`

## 14. Key Decisions

| Decision | Choice | Rationale |
|---|---|---|
| Playback engine | Media3 ExoPlayer | Official Android stack, session/UI/codec support. Verified. |
| UI | Compose + Backdrop wrappers | Matches requirement; isolates risky rendering API. |
| Downloader core | Adapter registry | Avoids hard dependency on one extractor; legal/technical flexibility. |
| Music online | Provider interface, local-first MVP | Compliance and reliability. |
| DB | Room over SQLite | Type-safe schema/migrations/Flow. |
| Theme | Dark only | Product decision; simplifies glass contrast tuning. |

## 15. Open Questions

- Final min/target SDK (recommend min 26, target latest stable).
- Whether to use youtubedl-android in MVP given package/process/legal complexity.
- Which compliant online music/lyrics providers to support first.
- FFmpeg strategy for merges/transcodes (mobile-ffmpeg forks are stale; verify maintained option).
