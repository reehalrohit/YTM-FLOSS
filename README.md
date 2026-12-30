<div align="center">

# YTM Floss

**A fast, ad-free, open-source music player for Android & Desktop powered by YouTube Music.**

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Platform-Android%207.0%2B-3DDC84?logo=android&logoColor=white)](https://github.com/reehalrohit/YTM-FLOSS/releases)
[![Desktop](https://img.shields.io/badge/Platform-Windows%20%7C%20Linux%20%7C%20macOS-0078D4?logo=windows&logoColor=white)](https://github.com/reehalrohit/YTM-FLOSS/releases)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20%26%20Compose%20Multiplatform-7F52FF?logo=kotlin&logoColor=white)](#tech-stack)
[![Latest Release](https://img.shields.io/github/v/release/reehalrohit/YTM-FLOSS?label=Release)](https://github.com/reehalrohit/YTM-FLOSS/releases)

</div>

---

## Features

### Theme & Font Studio
- **16 Curated Themes (Android) / 14 (Desktop):** Balanced palettes across **Dark**, **Vibrant**, **Soft**, and **Light** (*Paper Light*, *Warm Cream*) categories with automatic WCAG 2.1 contrast ink selection.
- **Bundled Offline Fonts (Android):** Choose between **Plus Jakarta Sans** *(default)*, **Inter**, **Outfit**, **Space Grotesk**, or **System** — bundled offline as static SIL OFL 1.1 `.ttf` fonts with zero Google Play Services dependency.
- **AMOLED True Black Overlay:** Layer a pure `#000000` background on top of *any* theme while preserving your selected accent color.
- **Custom Accent Colors & Share Codes:** 12 curated accent swatches plus validated `#RRGGBB` hex input, dynamic album-art color extraction, smooth animated transitions, and copy/paste **`YTMTHEME`** share codes.
- **Theme-Aware Surfaces:** Adaptive hairlines, borders, chips, light/dark status & navigation bar icons, and full backup/restore support.

### Synced Lyrics & Lock Screen Player
- **Multi-Provider Synced Lyrics:** Fetches from [LRCLIB](https://lrclib.net/) with automatic fallback across **SimpMusic**, **KuGou**, **NetEase**, **LyricsPlus**, and **lyrics.ovh**, plus offline `.lrc` caching.
- **Accurate Sync Tools:** Binary-search line lookup, per-track saved timing offset with inline `−0.5s` / reset / `+0.5s` nudge controls, full-album / long-mix mismatch detection (*Show anyway* toggle), and instrumental outro indicator.
- **Romanization, Translation & Cards:** Optional Hindi / Punjabi / Korean romanization, on-demand translation, custom lyrics editor, and shareable lyric quote / Wrapped stats cards.
- **Lock Screen Player (Android, opt-in):** Full-screen lock-screen player with direct `120ms` `MediaController` polling, 3-line animated lyrics preview, tap-to-expand scrollable synced lyrics (tap any line to seek), offset nudge bar, and animated Like toggle.
- **Floating Lyrics Overlay (Android, opt-in):** Draggable bubble overlay with theme accent border, offline `.lrc` fallback, mismatch guard, and cached offset sync.

### Playback, Audio & Video
- **Audio & Video Modes:** Toggle between audio-only streaming and music video playback directly from the player or Settings (fullscreen landscape video on Android; embedded MP4 view on Desktop).
- **Smart Automix & Crossfade:** Auto-tuned `3–9s` DJ S-curve transitions (Android & Desktop) plus manual `0–12s` crossfade slider.
- **Resilient Background Playback:** Media3 (`ExoPlayer` + `MediaLibraryService`) with 128 MB audio caching, next-track prefetch, multi-stage HTTP `403` / `UNPLAYABLE` recovery, **SponsorBlock**, **Skip Silence**, **10-band Equalizer**, audio offload, and sleep timer.
- **Playback Memory (Android):** Remembers custom speed/pitch per track and automatically resumes long tracks (`≥ 10 min`) where you left off.
- **Theme-Aware Home Screen Widget (Android):** Rounded album artwork, active theme tinting, **Like** toggle button, playback controls, and live offline synced lyric preview.
- **Android Auto & Deep Links:** `MediaLibraryService` / `MediaBrowserService` browsing for Liked Songs, History, Downloads, and Playlists, voice search (`MEDIA_PLAY_FROM_SEARCH`), and `music.youtube.com` / `youtube.com` / `youtu.be` deep links.

### Offline Downloads, Library & Sync
- **Resumable Downloads (Android & Desktop):** HTTP `Range` resume, `Content-Length` completeness verification, automatic retries with backoff, live speed & bytes queue, **Active / Failed Downloads** cards (`Retry All` / `Cancel All`), and adaptive concurrency (Wi-Fi vs mobile data).
- **Download Quality & Export:** Independent Download Audio Quality setting, automatic `.lrc` lyrics caching, one-tap **Fetch Lyrics** bulk backfill in Library → Downloads, and **Export to `Music/YTM-Floss`** with clean `Artist - Title.ext` filenames.
- **Library & Smart Playlists:** Room-backed Liked Songs, Listening History, Downloads, local audio scanner, auto-generated **Smart Playlists**, and improved normalized **title + artist duplicate detection** across different YouTube URLs.
- **Search & Offline Mode:** Live autocomplete, recent history, **Songs / Artists / Audius Open**, and an instant **Offline** filter chip (Android) to search downloads, liked, and recent tracks with zero network requests.
- **Account Login & Sync (Android & Desktop):** Optional YouTube Music sign-in via browser/WebView or cookie header (encrypted locally with Android Keystore AES-256-GCM on Android and `~/.ytm-floss/account.json` on Desktop) to sync likes, playlists, and listening history.
- **Backup, Export & Import:** SAF zero-permission export/restore for full library backups (**JSON** — never includes cookies or local paths), plus playlist export/import in **JSON**, **M3U (`.m3u`)**, **CSV (`.csv`)**, and **Plain Text**.
- **In-App Updates & Diagnostics:** Signed direct APK updates on Android (ignoring partial releases without an APK asset), local secret-redacted crash reports, and zero telemetry.

---

## Platform Overview

| Feature | Android | Desktop (PC) |
| :--- | :---: | :---: |
| YouTube Music Charts, Search & Radio | Yes | Yes |
| Audio & Video Playback Toggle | Yes (fullscreen landscape) | Yes (embedded MP4) |
| Smart Automix & 10-Band EQ | Yes | Yes |
| Theme Studio & Custom Accents | 16 presets + 5 fonts + `YTMTHEME` codes | 14 presets + custom accents |
| Encrypted Cookies, Google Login & Sync | Yes | Yes |
| Resumable Offline Downloads & `.lrc` Cache | Yes (+ `Music/` export & bulk lyrics) | Yes (+ sanitized export) |
| Multi-Provider Synced Lyrics | Yes (+ Lock Screen & Floating overlay) | Yes |
| Offline Search & CSV / M3U / JSON Export | Yes | JSON / M3U / Library |
| Home Screen Widget & Android Auto | Yes | — |

---

## Installation

### Android (7.0+ / API 24+)
1. Open the [**Releases**](https://github.com/reehalrohit/YTM-FLOSS/releases) page.
2. Download the latest signed `ytm-floss-v*.apk` file.
3. Allow **Install from unknown sources** if prompted, then install.

### Desktop (PC — Windows, Linux & macOS)
Download the matching package from [**Releases**](https://github.com/reehalrohit/YTM-FLOSS/releases):
- **Windows:** `ytm-floss-windows-setup.exe` / `.msi`, or `ytm-floss-windows-portable.zip`
- **Linux:** `ytm-floss-linux-amd64.deb` (Debian/Ubuntu) or `ytm-floss-linux-portable.jar`
- **macOS (Apple Silicon):** `ytm-floss-macos-arm64.dmg`

> Community updates: [t.me/modzone01](https://t.me/modzone01)

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| **UI & Typography** | Jetpack Compose, Material 3, Coil, AndroidX Palette, bundled SIL OFL 1.1 fonts (Compose for Desktop on PC) |
| **Audio, Video & Auto** | AndroidX Media3 `1.8.0` (ExoPlayer, `MediaLibraryService`, OkHttp DataSource, Cache); JavaFX Media + loopback HTTP proxy on PC |
| **Extraction** | [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) (`v0.27.1`) |
| **Local Storage** | Room `2.7.2`, Keystore-encrypted preferences, SAF JSON / M3U / CSV (`~/.ytm-floss/` on PC) |
| **Lyrics** | [LRCLIB](https://lrclib.net/) + SimpMusic, KuGou, NetEase, LyricsPlus & lyrics.ovh fallbacks |

---

## Build from Source

### Requirements
- **JDK 17+** (**JDK 21** recommended for Desktop `jpackage` builds)
- **Android SDK 36** (Build Tools `35.0.0+`, `minSdk 24`) for `:app`
- **Gradle Wrapper** (`./gradlew`, Gradle `8.14.9`; pinned for AGP `8.13.2` / Kotlin `2.1.21` / `NewPipeExtractor:v0.27.1`)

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

Tagging a commit `v*` triggers `.github/workflows/release.yml` (Android) and `.github/workflows/release-desktop.yml` (PC). Every push to `main` refreshes the rolling `nightly` pre-release via `.github/workflows/build-apk.yml`. Run the interactive helper locally (never commit `.jks` files or passwords) to generate a keystore and upload the GitHub Actions secrets:

```bash
./scripts/setup-signing.sh
```

Or configure the secrets manually (both Android CI workflows fail fast if any secret is missing and verify the APK signature with `apksigner`):

| Variable / Secret | Description |
| :--- | :--- |
| `RELEASE_STORE_FILE` | Path to your `.jks`/`.keystore` file (use `RELEASE_KEYSTORE_BASE64` in CI) |
| `RELEASE_STORE_PASSWORD` | Keystore password |
| `RELEASE_KEY_ALIAS` | Signing key alias |
| `RELEASE_KEY_PASSWORD` | Signing key password |

For local signed builds, place a gitignored `keystore.properties` file at the repo root with `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`.

Default `applicationId` is `io.github.reehalrohit.ytmfloss`. Override at build time if desired:

```bash
./gradlew :app:assembleRelease -PappId=io.github.you.ytmfloss
```

---

## Privacy & Disclaimer

All audio, video, metadata, lyrics, and optional account sync requests go directly from your device to YouTube / lyrics providers. Session cookies are encrypted locally and are never included in backups or crash reports.

This project is an independent, open-source client and is not affiliated with, endorsed by, or connected to Google LLC or YouTube.

---

## License

Licensed under the **GNU General Public License v3.0** — see [LICENSE](LICENSE) for details.
