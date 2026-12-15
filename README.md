# MUVI Plus

MUVI Plus is an Android media app for downloading, playing, and managing local media. It runs on Android 8.0 (API 26) and later.

## Features

### Downloads
- Paste a link from supported platforms and download video or audio.
- Pick quality and format (MP4, MP3, audio-only).
- Track active downloads with progress, pause, and resume.
- Browse recently downloaded files by date.
- Open a share link straight into the app.

### Music (powered by LastWave)
- Full music player with queue, lyrics, search, and playlists.
- Jam: listen together in real time with a code.
- Mini player stays on screen while you browse.
- Synced lyrics (`.lrc` sidecar files).
- Themes: light, dark, AMOLED, and artwork colors.

### Video
- Browse device videos and folders.
- Search, sort, and switch grid or list view.
- Hero card for the last played video.
- Resume where you left off.

### Library
- All local media in one place: videos, music, and downloads.
- Filter by type, search, and sort.
- Storage overview and permission banner.

### Settings
- Appearance, audio, and playback quality.
- Library paths and scan options.
- App updates from GitHub.

## Build

```sh
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

APKs are written to `app/build/outputs/apk/`.

## Release signing

Release builds are signed with a fixed keystore so future updates install over previous versions without a signature mismatch. The keystore and `keystore.properties` are kept local (not committed). To build a signed release locally, provide `keystore/muvi-release.jks` and `keystore.properties` (or the `MUVI_KEYSTORE_*` environment variables).

## Credits

- **[LastWave (Clash-Projects/LastWave-Native)](https://github.com/Clash-Projects/LastWave-Native)** by Clash Projects — the music player module integrated into MUVI Plus is based on LastWave (GPL-3.0). Huge thanks to the LastWave authors and contributors.
- **[youtubedl-android](https://github.com/junkfood02/youtubedl-android)** by JunkFood02 — download engine (yt-dlp/FFmpeg/Aria2c Android builds).
- **[Jetpack Compose](https://developer.android.com/jetpack/compose)** / **[Material 3](https://m3.material.io/)** — UI toolkit.
- **[AndroidX Media3](https://developer.android.com/media/media3)** (ExoPlayer, MediaSession) — media playback.
- **[libVLC (VideoLAN)](https://www.videolan.org/vlc/libvlc.html)** — video playback engine.
- **[Hilt](https://dagger.dev/hilt/)** / Dagger — dependency injection.
- **[Room](https://developer.android.com/training/data-storage/room)** — local database.
- **[DataStore](https://developer.android.com/topic/libraries/architecture/datastore)** — preferences storage.
- **[Coil](https://coil-kt.github.io/coil/)** — image loading.
- **[OkHttp](https://square.github.io/okhttp/)** & **[Retrofit](https://square.github.io/retrofit/)** — networking.
- **[Kotlin Coroutines](https://github.com/Kotlin/kotlinx.coroutines)** & **[kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization)** — async and serialization.
- **[Oboe](https://github.com/google/oboe)** — low-latency/USB audio (LastWave).
- **[Jellyfin Media3 FFmpeg decoder](https://github.com/jellyfin/jellyfin-androidx-media)** — extended audio decoding.
- **[Innertube (MetrolistGroup)](https://github.com/MetrolistGroup/innertubex)** — YouTube Music integration (LastWave).
- **[Jsoup](https://jsoup.org/)** — HTML parsing.
- **[Backdrop](https://github.com/Kyant0/AndroidLiquidGlass)**, **[Shapes](https://github.com/Kyant0/shapes)** (Kyant0), **[Liquid](https://github.com/fletchmckee/liquid)** — visual effects.
- **[Glance](https://developer.android.com/jetpack/compose/glance)** — app widgets.
- **[NanoHTTPD](https://github.com/NanoHttpd/nanohttpd)** — local HTTP server (LastWave).
- **[commons-net](https://commons.apache.org/proper/commons-net/)**, **[JSch](https://github.com/mwiede/jsch)**, **[jcifs-ng](https://github.com/AgNO3/jcifs-ng)** — network protocol support.

If you believe a library or contributor is missing from this list, please open an issue.

## License

See the repository for license details. The integrated LastWave module is derived from LastWave (GPL-3.0); see the LastWave project for its license terms.
