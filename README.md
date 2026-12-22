# YTM Floss

A lightweight, ad-free Android music player built with Jetpack Compose, Material 3, Room, Media3 (ExoPlayer), and [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor).

## Features

- **Home Feed & Pull-to-Refresh**: Regional & Global YouTube Charts, Quick Picks, mood filters, Speed Dial history, and track recommendations
- **Search**: YouTube Music song search via NewPipeExtractor with track overflow actions
- **Background Playback**: `MediaSessionService` with lock-screen, notification, and Bluetooth controls, plus automatic one-shot stream refresh on expired HTTP 403/410 links
- **Queue Editing**: Reorder (`Move Up` / `Move Down`), remove, `Play Next`, and `Add to Queue`
- **Library & Custom Playlists**: Stored in a local Room database (with automatic migration from legacy SharedPreferences) — Liked Songs, Listening History, and full playlist CRUD with track reordering
- **Synced & Plain Lyrics**: Powered by [LRCLIB](https://lrclib.net) with tap-to-seek and manual scroll protection
- **Dynamic Colors & Gestures**: Palette-based accent tinting from album artwork, swipe-down to minimize the full player, and swipe left/right on the mini player to skip tracks
- **Settings**: Charts region selector, audio quality (`High`, `Balanced ~128 kbps`, `Data Saver`), autoplay related toggle, dynamic artwork colors toggle, and clear history

## Requirements

- JDK 17+
- Android SDK 36 (Build Tools 35.0.0+)
- Gradle wrapper (`./gradlew`, Gradle 8.14.9)

## Build & Verify

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
```

### Signed Release Builds

Set the following environment variables (or configure matching GitHub Actions repository secrets for tag-triggered releases via `.github/workflows/release.yml`):

- `RELEASE_STORE_FILE` (or `RELEASE_KEYSTORE_BASE64` in CI)
- `RELEASE_STORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

You can optionally override `applicationId` with `-PappId=io.github.you.ytmfloss`.

## License

Licensed under the [GNU General Public License v3.0](LICENSE).
