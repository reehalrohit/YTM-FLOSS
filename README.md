<div align="center">

# YTM Floss

**A lightweight, ad-free, open-source Android music player powered by YouTube Music.**

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white)](https://github.com/reehalrohit/YTM-FLOSS/releases)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)](#tech-stack)
[![Latest Release](https://img.shields.io/github/v/release/reehalrohit/YTM-FLOSS?include_prereleases&label=Release)](https://github.com/reehalrohit/YTM-FLOSS/releases)

</div>

---

## Features

- **Home Feed & Mood Filters:** Browse regional and global YouTube Music charts, Quick Picks, mood filters, Speed Dial history, and personalized recommendations with pull-to-refresh.
- **Smart Search & Artist Pages:** Search songs and artists/channels with live autocomplete suggestions, recent search history, and full artist/channel pages (top songs, albums, videos, playlists).
- **Resilient Background Playback:** Powered by Media3 (`ExoPlayer` + `MediaLibraryService`) with lock-screen/Bluetooth controls, 128 MB audio caching, next-track prefetch, multi-stage HTTP `403` / `UNPLAYABLE` stream recovery, Skip Silence, playback speed, sleep timer, and system equalizer shortcut.
- **Queue Persistence & Editing:** Reorder (`Move Up` / `Move Down`), remove, `Play Next`, and `Add to Queue`, with the active queue and resume position restored across app restarts.
- **Local Library & Custom Playlists:** Room-backed Liked Songs, Listening History, Offline Downloads, and custom playlists with track reordering.
- **Account Login & Sync (Optional):** Sign in via YouTube Music WebView or cookie header (encrypted on-device with Android Keystore AES-256-GCM) to sync likes, playlists, and listening history.
- **Offline Downloads:** Download tracks for offline-first playback directly from local storage with progress tracking and storage usage display.
- **Backup, Export & Import:** Zero-permission Storage Access Framework (SAF) export/restore for full library backups (JSON — never exports cookies or local paths), plus playlist export as **JSON**, **M3U (`.m3u`)**, or **Plain Text**.
- **Home Screen Widget:** Dark playback widget with cached rounded album artwork, track/artist info, and play/pause/previous/next controls.
- **Android Auto Support:** `MediaLibraryService` / `MediaBrowserService` browsing for Liked Songs, Recently Played, Downloads, and Playlists, plus `MEDIA_PLAY_FROM_SEARCH` voice search.
- **Deep Links & Share Sheet:** Open `music.youtube.com`, `youtube.com`, and `youtu.be` track, playlist, and channel links directly in the app.
- **Synced Lyrics & Dynamic UI:** [LRCLIB](https://lrclib.net/) synced lyrics with tap-to-seek, album-art dynamic accent colors, optional **AMOLED Pure Black** mode, and swipe gestures.
- **On-Device Crash Reports & About:** Local, secret-redacted crash logs with device diagnostics and one-tap sharing or GitHub issue reporting. Zero telemetry.

---

## Installation

### Android
1. Visit the [**Releases**](https://github.com/reehalrohit/YTM-FLOSS/releases) page.
2. Download the latest signed `ytm-floss-v*.apk` file to your Android device.
3. Enable **Install from unknown sources** if prompted, then install.

### Desktop (PC — Windows, Linux & macOS)
Download the matching package from [**Releases**](https://github.com/reehalrohit/YTM-FLOSS/releases):
- **Windows:** `ytm-floss-windows-setup.exe` / `.msi` installer, or `ytm-floss-windows-portable.zip`
- **Linux:** `ytm-floss-linux-amd64.deb` (Debian/Ubuntu) or `ytm-floss-linux-portable.jar`
- **macOS (Apple Silicon):** `ytm-floss-macos-arm64.dmg`

> Community updates: [t.me/modzone01](https://t.me/modzone01)

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| **UI & Design** | Jetpack Compose, Material 3, Coil, AndroidX Palette (Compose for Desktop on PC) |
| **Audio & Auto** | AndroidX Media3 (ExoPlayer, `MediaLibraryService`, OkHttp DataSource, Cache); JavaFX Media + loopback HTTP proxy on PC |
| **Extraction** | [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) (`v0.27.1`) |
| **Local Storage** | Room Database, Encrypted Keystore preferences, SAF JSON/M3U (`~/.ytm-floss/library.json` on PC) |
| **Lyrics** | [LRCLIB](https://lrclib.net/) |

---

## Build from Source

### Requirements

- **JDK 17+** (**JDK 21** recommended for desktop packaging via `jpackage`)
- **Android SDK 36** (Build Tools `35.0.0+`) for `:app`
- **Gradle Wrapper** (`./gradlew`, Gradle `8.14.9` — latest patched 8.x; pinned for AGP `8.13.2` / Kotlin `2.1.21` / `NewPipeExtractor:v0.27.1` compatibility)

### Clone & Build

```bash
git clone https://github.com/reehalrohit/YTM-FLOSS.git
cd YTM-FLOSS

# Android app
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease

# Desktop (PC) app
./gradlew :desktop:test :desktop:run
```

### Signed Release Builds

Tagging a commit `v*` triggers `.github/workflows/release.yml`, and every push to `main` refreshes the rolling `nightly` pre-release via `.github/workflows/build-apk.yml`. **Signed release APKs are required for both `v*` tags and `main` nightly releases** (pull request checks remain unsigned). Run the interactive helper locally (never commit `.jks` files or passwords) to generate a release keystore and upload all 4 GitHub Actions secrets at once:

```bash
./scripts/setup-signing.sh
```

Or configure the secrets manually (both CI workflows fail fast if any secret is missing, and verify the APK signature with `apksigner`):

| Variable / Secret | Description |
| :--- | :--- |
| `RELEASE_STORE_FILE` | Path to your `.jks`/`.keystore` file (use `RELEASE_KEYSTORE_BASE64` in CI) |
| `RELEASE_STORE_PASSWORD` | Keystore password |
| `RELEASE_KEY_ALIAS` | Signing key alias |
| `RELEASE_KEY_PASSWORD` | Signing key password |

For local signed builds, you can also place a gitignored `keystore.properties` file at the repo root with `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`.

Default `applicationId` is `io.github.reehalrohit.ytmfloss`. You can optionally override it at build time:

```bash
./gradlew assembleRelease -PappId=io.github.you.ytmfloss
```

---

## Privacy & Disclaimer

All audio, metadata, lyrics, and optional account sync requests go directly from your device to YouTube / LRCLIB. Session cookies are encrypted with Android Keystore and never included in backups or crash reports.

This project is an independent, open-source client and is not affiliated with, endorsed by, or connected to Google LLC or YouTube.

---

## License

Licensed under the **GNU General Public License v3.0** — see [LICENSE](LICENSE) for details.
