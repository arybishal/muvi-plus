# MUVI Plus

<p align="center"><img src="docs/logo.png" width="160" alt="MUVI Plus logo" /></p>

MUVI Plus is an Android video downloader and movie player. Download it. Watch it. Yours.
It runs on Android 8.0 (API 26) and later.

## Features

### Downloads
- Paste a link or share it to MUVI Plus from any app, and download video or audio.
- Pick quality and format (1080p / 720p / 480p / audio, MP4, MP3 and more).
- Track active downloads with progress, pause, resume and cancel.
- Downloads land in your public Downloads folder and show up in your gallery and library.

### Videos
- Browse device videos and folders, search and sort, grid or list view.
- Continue watching where you left off.
- Playlists, streams and network servers (FTP / SFTP / SMB).

### Movie player
- Clean, minimal player: centered title, thin orange seek bar, elapsed and remaining time.
- Gestures: double-tap seek, swipe brightness/volume, pinch zoom, long-press 2x.
- Subtitle and audio tracks, subtitle delay and style, playback speed, aspect ratio,
  picture-in-picture, background play, sleep timer, A-B repeat, screen lock.
- Plays MKV, HEVC, AC3/DTS audio and embedded subtitles.

### Library
- Downloads and device videos in one place, with storage overview and filters.

### Settings
- Appearance (System / Light / Dark / AMOLED), downloads, playback, library and storage.
- In-app updates from GitHub releases.

## Build

```sh
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

APKs are written to `app/build/outputs/apk/` (per-ABI plus universal).

## Release signing

Release builds are signed with a fixed keystore so future updates install over previous
versions without a signature mismatch. The keystore and `keystore.properties` are kept
local (not committed). To build a signed release locally, provide
`keystore/muvi-release.jks` and `keystore.properties` (or the `MUVI_KEYSTORE_*`
environment variables).

## Creator

Made by **Bishal Aryal** — [bishalaryal.com.np](https://bishalaryal.com.np) ·
[mail@bishalaryal.com.np](mailto:mail@bishalaryal.com.np)

- ☕ [Buy me a coffee](https://paypal.me/vishalaryal) — help me grow this project
- ⭐ [Give a star on GitHub](https://github.com/arybishal/muvi-plus)

## Credits

- **[yt-dlp](https://github.com/yt-dlp/yt-dlp)** via
  **[youtubedl-android](https://github.com/junkfood02/youtubedl-android)** by JunkFood02 —
  download engine (yt-dlp/FFmpeg/Aria2c Android builds).
- **[libVLC (VideoLAN)](https://www.videolan.org/vlc/libvlc.html)** — video playback engine.
- **[Jetpack Compose](https://developer.android.com/jetpack/compose)** /
  **[Material 3](https://m3.material.io/)** — UI toolkit.
- **[Coil](https://coil-kt.github.io/coil/)** — image loading.
- **[OkHttp](https://square.github.io/okhttp/)** — networking.
- **[Kotlin Coroutines](https://github.com/Kotlin/kotlinx.coroutines)** — async.
- **[commons-net](https://commons.apache.org/proper/commons-net/)**,
  **[JSch](https://github.com/mwiede/jsch)**,
  **[jcifs-ng](https://github.com/AgNO3/jcifs-ng)** — network protocol support.

If you believe a library or contributor is missing from this list, please open an issue.

## License

See the repository for license details. MUVI Plus bundles libVLC and yt-dlp; see those
projects for their license terms (GPL family).
