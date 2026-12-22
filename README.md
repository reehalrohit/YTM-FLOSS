# YTM Floss

A lightweight, ad-free Android music player built with Jetpack Compose, Material 3, Media3 (ExoPlayer), and [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor).

## Features

- Home feed with India & Global charts, Quick Picks, mood filters, Speed Dial history, and recommendations
- Search powered by YouTube Music via NewPipeExtractor
- Background playback service (`MediaSessionService`) with lock-screen/notification/Bluetooth controls
- Queue management with auto-advance, shuffle, repeat-one, playback speed, and service-backed sleep timer
- Synced and plain lyrics via [LRCLIB](https://lrclib.net)
- Local Liked Songs and Listening History stored on-device (backups disabled for privacy)

## Requirements

- JDK 17+
- Android SDK 35 (Build Tools 35.0.0)
- Gradle 8.10.2 (or `./gradlew`)

## Build & Verify

```bash
gradle testDebugUnitTest lintDebug assembleDebug assembleRelease
```

If using the Gradle wrapper, replace `gradle` with `./gradlew`.

## License

No license file is currently included in this repository. Since this project depends on NewPipeExtractor (GPL-3.0-or-later), consider adding a compatible `LICENSE` before distributing binaries.
