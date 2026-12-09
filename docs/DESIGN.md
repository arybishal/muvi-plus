# Design Specification (Clean Light Gradient UI)

## 1. Design Direction

MUVI uses a **Clean Light Gradient** visual language inspired by modern mobile media & downloader apps (VidSnap reference): crisp `#FFFFFF` surface cards on a soft lavender-tinted `#F6F6FB` canvas, anchored by vibrant **Purple → Pink → Coral** gradients for primary hero actions, mode selectors, progress indicators, and player accents.

### Visual Pillars
- **Airy Light Canvas:** Soft off-white `#F6F6FB` background with crisp `#FFFFFF` cards and subtle `#EEEEF6` borders.
- **Vibrant Gradient Accents:** High-energy linear gradients (`#7C5CFF → #EC4899` hero, `#7C5CFF → #5B6CFF` video, `#FF5E7E → #FF8A5B` audio/MP3) used purposefully on hero banners, mode cards, primary CTAs, and progress bars.
- **High-Legibility Hierarchy:** Deep ink `#161622` primary text, `#6B6E82` secondary text, `#9A9DB0` muted captions.
- **Content & Action Clarity:** Pill-shaped inputs, segmented tab switches, circular play buttons, and green status banners (`#E7F8EF` / `#16A34A`) for completed downloads.
- **Motion with Restraint:** Fast 150ms transitions with a `Reduced Effects` accessibility toggle that disables shadows and animations.

## 2. Color & Surface Tokens (`MuviTokens.kt`)

| Token | Value | Use |
|---|---:|---|
| `Canvas` | `#F6F6FB` | Main app background |
| `CanvasRaised` | `#FFFFFF` | Raised input/surface background |
| `Surface` | `#FFFFFF` | Standard cards, bottom bar, mini-player |
| `SurfaceElevated` | `#F0F0F8` | Segmented tab tracks, secondary pills |
| `CanvasDeep` | `#ECECF5` | Deep contrast container |
| `Border` | `#E2E3EE` | Outlined controls & active borders |
| `BorderSubtle` | `#EEEEF6` | Card outlines & dividers |
| `TextPrimary` | `#161622` | Headings & primary titles |
| `TextSecondary` | `#6B6E82` | Subtitles, metadata, inactive icons |
| `TextMuted` | `#9A9DB0` | Placeholders & tertiary captions |
| `Accent` | `#7C5CFF` | Active tab, links, primary accent |
| `AccentPink` | `#EC4899` | Gradient endpoint & audio slider |
| `AccentCoral` | `#FF6B8B` | Audio highlights |
| `AccentOrange` | `#FF8A5B` | Audio gradient endpoint |
| `Success` | `#16A34A` | Completed badges & status banners |
| `SuccessContainer` | `#E7F8EF` | Status banner background |
| `Warning` | `#D97706` | Queued / paused states |
| `Danger` | `#EF4444` | Errors / cancel / delete |
| `HeroGradient` | `#7C5CFF → #EC4899` | Hero card, primary CTA, progress bars |
| `VideoGradient` | `#7C5CFF → #5B6CFF` | Video downloader & video fallback art |
| `AudioGradient` | `#FF5E7E → #FF8A5B` | MP3 downloader & audio fallback art |

## 3. Typography (`MuviTheme.kt`)

- **Font Family:** Clean geometric `FontFamily.SansSerif`.
- **Scale:**
  - `headlineLarge`: 28sp Bold (`-0.5sp` tracking)
  - `headlineMedium`: 22sp Bold (`-0.25sp` tracking) — Hero & Now Playing titles
  - `titleLarge`: 20sp Bold — Brand header & top bar titles
  - `titleMedium`: 15sp SemiBold — Card titles & section headers
  - `titleSmall`: 13sp SemiBold — Compact rows & mini-player
  - `bodyLarge`: 15sp Regular
  - `bodyMedium`: 13sp Regular
  - `bodySmall`: 12sp Regular — Metadata & file sizes
  - `labelLarge`: 13sp SemiBold — Chips, segmented tabs, buttons
  - `labelMedium` / `labelSmall`: 11sp / 10sp Medium — Nav labels & badges

## 4. Core Design System Components (`design-system/components`)

- **`MuviBrandHeader`**: Gradient rounded-square download icon + `"Welcome back"` / `"MUVI"` title + trailing status badge or action button.
- **`MuviSurfaceCard`**: Rounded `#FFFFFF` card with `1.dp` `#EEEEF6` border.
- **`MuviPrimaryButton` / `MuviSecondaryButton` / `MuviGhostButton`**: Pill-shaped CTAs (`HeroGradient` for primary, white outlined for secondary).
- **`MuviSegmentedTabs`**: Pill-shaped `#F0F0F8` track with elevated white active pill (`Active | Completed`, `All | Videos | MP3 | Saved`).
- **`MuviGradientProgressBar`**: Rounded pill progress bar with `HeroGradient` / `AudioGradient` fill.
- **`MuviStatusBanner`**: `#E7F8EF` pill banner with checkmark icon and `#16A34A` text.
- **`MuviGradientIconBadge`**: Rounded square gradient icon container for media types.
- **`MuviCirclePlayButton`**: Circular `#F0F0F8` play button with `#7C5CFF` icon.

## 5. Navigation & Global Chrome (`MuviRoot.kt`)

### Bottom Navigation (5 Destinations)
1. **Home** — Downloader hero, Video/MP3 mode cards, platforms, active progress, recent downloads
2. **Video** — Local video library, Continue Watching, Folders, History, ExoPlayer playback
3. **Music** — Audio library, Songs/Albums/Artists/Playlists, Full-screen Now Playing, Queue, EQ, Lyrics
4. **Library** — Unified Downloads & device files (`All | Videos | MP3 | Saved`), storage bar
5. **Settings** — Playback, Downloads, Experimental feature flags, Storage, Reduced Effects

### Global Overlays
- **Floating Mini-Player**: White rounded card with `#E2E3EE` border, subtle shadow, album thumbnail, play/pause, next, and pink progress bar anchored above the bottom bar.

## 6. Key Screen Specifications

### Home & Downloader Flow (`HomeScreen.kt`)
- **Brand Header**: Gradient app badge + `"Welcome back"` / `"MUVI"` + active download count pill.
- **Hero Card**: `HeroGradient` rounded card (`24.dp`) with `"Download anything, anytime."` and embedded white pill URL input (`Paste` chip + circular gradient submit arrow).
- **Choose Downloader**: 2-column gradient cards (`Video Downloader` in `VideoGradient`, `MP3 Downloader` in `AudioGradient`) that open the **Downloader Config Dialog**:
  - Platform selector (`Facebook`, `Instagram`, `TikTok`)
  - URL input pill with `Paste`
  - Media preview card
  - Quality radio cards (`1080p Full HD BEST`, `720p HD`, `480p SD`, `360p Low` or `320k / 192k / 128k`)
  - Full-width gradient CTA (`Download Video` / `Download MP3`)
- **Supported Platforms**: Horizontal row of white bordered platform chips.
- **Progress & Downloads**: `MuviSegmentedTabs` (`Active` / `Completed`), `HeroGradient` active summary banner with circular progress ring, and individual job cards with gradient progress bars and Pause/Resume/Cancel controls.

### Downloads / Library (`LibraryScreen.kt`)
- `"Downloads"` header with Search & Sort actions.
- `MuviSegmentedTabs`: `All` | `Videos` | `MP3` | `Saved`.
- **Storage Used Card**: White card showing used vs. total device storage with `MuviGradientProgressBar`.
- **Media List**: White cards with `MuviMediaThumbnail`, file metadata, and `MuviCirclePlayButton` (tap card for details/delete).

### Music Now Playing (`MusicScreen.kt`)
- Light `#F6F6FB` canvas with `"Now Playing"` header, green `MuviStatusBanner`, large centered rounded-square artwork (`HeroGradient` fallback), centered title/artist, `AccentPink` slider, and `AudioGradient` circular Play/Pause button.

### Video Player (`VideoPlayerScreen.kt`)
- Edge-to-edge Media3 `PlayerView` with dark translucent scrim overlay, white transport icons, `Accent` primary play button, subtitle/audio track/speed selectors, and gesture brightness/volume/seek controls.
