# Music Player Architecture (Independent)

## 1. Goal

Build an independent MUVI music platform inspired by LastWave-native feature categories, but implemented with MUVI's own architecture and no copied code.

## 2. Reference Analysis (LastWave-native)

**Verified observed features (README, 2026-12-08):** local/YouTube Music streaming, background playback, lockscreen/Android Auto controls, downloads/cache, Automix/crossfade, skip silence, sleep timer, tempo/pitch, bit-perfect USB DAC claim, lossless add-on claim, parametric EQ/AutoEQ, ReplayGain/LUFS, synced lyrics (LRCLIB), romanization/translation, Spotify/Last.fm/Discord integrations, playlist import/sync, Material/Liquid Glass UI. License: GPL-3.0. Repo contains `audio/`, `core/`, `app/` modules.

**Implication for MUVI:** feature-rich benchmark; many items are advanced and some depend on third-party services/hardware. MUVI must implement independently and stage by risk.

## 3. Architecture

```mermaid
flowchart TD
  UI[Music UI] --> VM[Music ViewModels]
  VM --> UC[Music Use Cases]
  UC --> MR[MusicRepository]
  UC --> PR[PlaylistRepository]
  UC --> LR[LyricsRepository]
  UC --> OR[OnlineProviderRegistry]
  MR --> MS[MediaStore Scanner]
  MR --> DB[(Room)]
  PR --> DB
  LR --> DB
  LR --> LP[Lyrics Provider Adapter]
  OR --> OP[Online Music Provider Adapter]
  VM --> CTRL[PlaybackController]
  CTRL --> SVC[MusicSessionService]
  SVC --> EXO[Media3 ExoPlayer]
  SVC --> SESSION[MediaSession]
```

## 4. Local Music

- Scanner reads MediaStore.Audio: id, title, artist, album, duration, genre, track, year, uri, album art.
- Filters: ignore < 30s (configurable), ignore ringtones/notifications optionally.
- Repositories expose paging flows for songs/albums/artists/genres/folders.
- Playlist manager uses Room playlist tables.

## 5. Playback

- `MusicSessionService` extends Media3 session service; foreground `mediaPlayback`.
- ExoPlayer with audio attributes `contentType=music`.
- Queue from local lists/playlists/search results.
- Controls: play/pause/seek/next/prev/shuffle/repeat.
- MediaSession publishes metadata/artwork for notification/lockscreen/Bluetooth/Android Auto surface.
- Sleep timer, playback speed, pitch (advanced; affects audio pipeline).

## 6. Audio Effects

| Feature | Approach | Stage |
|---|---|---|
| Basic EQ presets | Android `Equalizer`/`DynamicsProcessing` | Advanced |
| 15-band parametric EQ | custom DSP or AudioProcessor chain | Advanced/Research |
| AutoEQ profiles | import profile -> parametric bands | Advanced/Research |
| ReplayGain/LUFS normalization | metadata read + gain adjustment | Advanced |
| Gapless | ExoPlayer gapless where supported | Advanced |
| Crossfade/Automix | player transition/audio mixing logic | Advanced |
| USB DAC bit-perfect | device-specific audio output control; limited on Android | Future/Not guaranteed |

## 7. Lyrics

- `LyricsRepository` resolves: local .lrc -> cached -> remote provider.
- Synced LRC parser and time-indexed renderer.
- Translation/romanization only via provider capability flags.
- Cache with TTL and source attribution.

## 8. Online Music (Provider Abstraction)

```text
interface MusicProvider {
  id: String
  capabilities: Set<Search|Browse|Stream|Playlists|Auth|Recommendations>
  search(query): Result<List<MusicItem>>
  getStream(itemId): Result<StreamInfo>
  getLyrics(itemId): Result<Lyrics>
}
```

Rules:
- No hardcoded unofficial endpoints in core.
- Providers disabled by default until configured and compliant.
- Local playback remains fully functional without providers.
- Official APIs/OAuth only where required (e.g., Spotify SDK/API has strict terms; no downloading/stream ripping).

## 9. Feasibility Matrix (Music)

| Feature | Status | Notes |
|---|---|---|
| Local scan/playlists/queue | Feasible | MediaStore + Room + Media3. |
| Background/notification/lockscreen | Feasible | Media3 MediaSessionService. |
| Android Auto | Feasible with limitations | Requires MediaLibraryService/Auto support and testing. |
| Gapless | Feasible with limitations | Depends on format/encoder/device. |
| Crossfade/Automix | Feasible with limitations | Custom implementation; CPU/battery impact. |
| Equalizer basic | Feasible | Android audio effects. |
| Parametric EQ/AutoEQ | Feasible with high effort | Custom DSP/UI. |
| ReplayGain/LUFS | Feasible with high effort | Analysis/tag support. |
| Synced lyrics | Feasible | LRC + provider adapter. |
| Lyrics translation/romanization | Requires external provider | API/quality/licensing. |
| Online YouTube Music/Spotify-like streaming | Requires external provider/legal review | No unofficial stream extraction. |
| Bit-perfect USB DAC | Not guaranteed | Hardware/OS dependent; may be limited to specific devices. |

## 10. Recommendation

MVP: local music + background playback + queue + playlists + notifications. Phase 2: lyrics/equalizer. Phase 3: provider-based online features only with compliant APIs.
