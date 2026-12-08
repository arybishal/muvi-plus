# Design Specification (Dark Liquid Glass)

## 1. Design Direction

MUVI uses a single dark Liquid Glass visual language inspired by **AndroidLiquidGlass / Backdrop** (`io.github.kyant0:backdrop`, Apache-2.0). The UI should feel like layered dark glass over living content, not generic Material dark theme.

### Visual pillars
- **Dark translucent surfaces:** layered glass with controlled opacity and blur.
- **Refraction depth:** lens/refraction used sparingly on key surfaces (nav bar, mini player, sheets, primary cards).
- **Soft illumination:** subtle highlights/gradients; no neon overload.
- **Content-first:** media artwork/thumbnails remain primary.
- **Motion with restraint:** fluid transitions, no constant expensive animations.

## 2. Backdrop Capability Mapping (Verified)

| Capability | Backdrop evidence | MUVI use |
|---|---|---|
| Layer backdrop drawing | `rememberLayerBackdrop` / `layerBackdrop` (docs) | Capture content behind floating bars/sheets. |
| Blur effect | `blur(radius, edgeTreatment)` (API 12+) | Glass softness on panels. |
| Lens/refraction | `lens(refractionHeight, refractionAmount, depthEffect, chromaticAberration)` (API 13+, CornerBasedShape) | Primary nav/mini-player/hero cards only. |
| Color controls/vibrancy | `saturation/brightness/contrast`, `vibrancy()` | Dark-theme legibility tuning. |
| Compose Multiplatform | build config/README | Use in Jetpack Compose Android UI. |
| No high-level components | README states create your own | Build MUVI design-system module. |

**Constraints (verified):** lens needs Android 13+ and `CornerBasedShape`; effects are RenderEffect/RuntimeShader based; FAQ warns setup crash if `layerBackdrop` not used correctly. Unverified: exact FPS/memory on low-end devices for full-screen continuous use.

## 3. Color & Surface Tokens (Proposed)

Dark-only palette (tokens, final values tuned during implementation):

| Token | Value (proposed) | Use |
|---|---:|---|
| `bg.canvas` | #0A0D12 | App background base |
| `bg.elevated` | #121722 | Behind-glass backdrop |
| `glass.surface` | #FFFFFF @ 8-14% | Glass panels |
| `glass.border` | #FFFFFF @ 12-20% | Edge highlight |
| `glass.highlight` | #BFE3FF @ 10-18% | Specular/lens accent |
| `text.primary` | #F5F7FA | Primary text |
| `text.secondary` | #B7C0CC | Secondary text |
| `accent.primary` | #7DD3FC | Active/seek/progress |
| `accent.success` | #7EE787 | Completed/downloaded |
| `accent.warning` | #F2CC60 | Limited/attention |
| `accent.danger` | #FF7B72 | Errors/destructive |
| `scrim` | #000000 @ 35-60% | Over media/video overlays |

Accessibility: maintain WCAG AA contrast for text; provide "Reduce glass effects" toggle that lowers blur/lens and increases surface opacity.

## 4. Glass Surface Hierarchy

| Level | Component | Blur | Lens | Border | Notes |
|---|---|---:|---:|---:|---|
| G0 | Background canvas | none | none | none | artwork/gradient/noise. |
| G1 | Cards/list containers | low | none | subtle | default content surface. |
| G2 | Floating nav/mini-player | medium | low | visible | primary persistent glass. |
| G3 | Sheets/dialogs/player controls | medium-high | medium | strong | transient focus surfaces. |
| G4 | Hero now-playing / featured | high | selective | strong | limited to 1 area/screen. |

## 5. Typography (Proposed)

- **Display/Title:** rounded geometric sans (e.g., Google Sans/Outfit equivalent; verify license/availability). 
- **Body/UI:** readable sans (e.g., Inter/Roboto Flex). 
- **Mono/meta:** for codec/bitrate/file paths.
- Scale: 12/14/16/20/24/32sp; line heights 1.3–1.5; tab labels 12-13sp medium.

## 6. Navigation

### Bottom navigation (5 destinations)
1. Home
2. Video
3. Music
4. Library
5. Settings

Behavior:
- Glass floating bar (G2) above system nav inset; rounded CornerBasedShape.
- Selected: accent icon/label + subtle lens/glow pill.
- Unselected: muted icon/label.
- Tap reselect scrolls to top/resets section.
- State preserved per tab via Navigation saved state.
- Deep links: `muvi://home`, `.../video`, `.../music`, `.../library`, `.../settings`, plus content IDs.

### Global overlays
- Mini-player above nav when playback active (Video audio mode/Music).
- Download progress chip in Home tab and global snackbar for completion/failure.

## 7. Screen Inventory

### Home
- Downloader Home (input + recent downloads)
- URL Preview/Metadata
- Format Selection sheet
- Download Queue
- Download Details
- Recent Downloads

### Video
- Video Home (Continue watching, Recently added, categories)
- Folder Browser
- Movies list
- Series list
- Season Details
- Episode List
- Video Player
- Subtitle/Audio Track selectors
- Video Playback Settings

### Music
- Music Home
- Songs / Albums / Artists / Genres / Folders
- Playlist list / Playlist details
- Search
- Now Playing
- Queue
- Lyrics
- Equalizer
- Online Discovery (provider-gated)

### Library
- All Files
- Downloads
- Videos / Music / Audio / Documents
- File Details
- Storage Info

### Settings
- Main Settings
- Downloader Settings
- Video Settings
- Music Settings
- Storage/Permissions
- Privacy & Diagnostics
- About/Licenses

## 8. Key Screen Layouts (Text Wireframes)

### Home / Downloader
```
[Status bar]
[Title: MUVI Home] [Paste] [Share]
[Glass URL Input Card________________________]
[Detected source chip] [Support status]
[Preview card: thumbnail | title | duration]
[Format selector: Video/Audio | Quality | Size]
[Primary CTA: Download]
[Queue summary: 2 running, 1 queued]
[Recent downloads list cards...]
[Floating Glass Bottom Nav]
```

### Video Player
```
[Video surface]
[Top glass bar: back | title | audio/subtitle/settings]
[Center gestures: brightness/seek/volume]
[Bottom glass controls: progress | prev/next | play | speed | aspect | PiP | lock]
```

### Music Now Playing
```
[Backdrop artwork blur]
[Artwork]
[Title/Artist]
[Progress]
[Controls: shuffle prev play next repeat]
[Queue | Lyrics | EQ]
[Mini player collapses to nav-adjacent bar]
```

## 9. UI States

All major screens implement:
- **Loading:** skeleton/shimmer on G1 cards.
- **Empty:** illustration/icon + action CTA.
- **Success/content:** normal data.
- **Error:** message, reason, retry.
- **Permission denied:** rationale + open settings.
- **Offline:** local content still available; online actions disabled.
- **Unsupported source/codec:** explicit capability message.
- **No search results:** clear query suggestion.

## 10. Motion & Interaction

- Tab switch: 200-250ms fade/slide with shared backdrop continuity.
- Glass surfaces: subtle scale/opacity on press (0.98), no excessive bounce.
- Player controls auto-hide after 3-5s.
- Progress/seek updates throttled to avoid recomposition storms.
- Respect system "Reduce motion"/MUVI "Reduce effects".

## 11. Accessibility

- Dynamic type support; text does not truncate critical controls.
- Contrast-safe overlays over artwork (scrim).
- Focus order for DPAD/keyboard (future Android TV not in scope but no blockers).
- Content descriptions for icon-only buttons.
- Haptics optional and subtle.

## 12. Performance Fallbacks

| Condition | Fallback |
|---|---|
| API < 33 (no RuntimeShader lens) | Use blur/color filter only; no lens. |
| Low GPU / jank detected | Disable lens, reduce blur radius, increase opaque tint. |
| Video playback active | Disable expensive backdrop effects behind player controls except static scrim. |
| Power saver | Reduce animations/effects. |

## 13. Implementation Mapping (Phase 1+)

Design-system module to expose:
- `MuviGlassSurface`, `MuviGlassCard`, `MuviGlassBottomBar`, `MuviMiniPlayer`, `MuviTopBar`, `MuviSheet`, `MuviButton`, `MuviIconButton`, `MuviProgress`, `MuviEmptyState`.
- Tokens in `design-system/theme` and `design-system/backdrop`.
- No direct Backdrop calls from feature modules except through design-system wrappers.
