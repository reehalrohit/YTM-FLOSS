<div align="center">

# YTM Floss

**A fast, ad-free, open-source music player for Android & Desktop powered by YouTube Music.**

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-7.0%2B%20(v1.9.18)-3DDC84?logo=android&logoColor=white)](https://github.com/reehalrohit/YTM-FLOSS/releases/tag/v1.9.18)
[![Desktop](https://img.shields.io/badge/Desktop-Windows%20%7C%20Linux%20%7C%20macOS%20(v1.9.16)-0078D4?logo=windows&logoColor=white)](https://github.com/reehalrohit/YTM-FLOSS/releases)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20%26%20Compose%20for%20Desktop-7F52FF?logo=kotlin&logoColor=white)](#tech-stack)
[![Latest Release](https://img.shields.io/github/v/release/reehalrohit/YTM-FLOSS?label=Release)](https://github.com/reehalrohit/YTM-FLOSS/releases/latest)
[![Total Downloads](https://img.shields.io/github/downloads/reehalrohit/YTM-FLOSS/total?label=Downloads&color=brightgreen)](https://github.com/reehalrohit/YTM-FLOSS/releases)
[![Latest Downloads](https://img.shields.io/github/downloads/reehalrohit/YTM-FLOSS/latest/total?label=Latest%20Downloads&color=blue)](https://github.com/reehalrohit/YTM-FLOSS/releases/latest)

</div>

---

## Features

### Theme & Font Studio
- **16 Curated Themes (Android) / 14 (Desktop):** Balanced palettes across **Dark**, **Vibrant**, **Soft**, and **Light** (*Paper Light*, *Warm Cream*) categories with automatic WCAG 2.1 contrast ink selection.
- **Bundled Offline Fonts (Android):** Choose between **Plus Jakarta Sans** *(default)*, **Inter**, **Outfit**, **Space Grotesk**, or **System** — bundled offline as static SIL OFL 1.1 `.ttf` files with zero Google Play Services dependency.
- **AMOLED True Black Overlay:** Layer a pure `#000000` background on top of *any* theme while preserving your selected accent color.
- **Custom Accent Colors & Share Codes:** 12 curated accent swatches plus validated `#RRGGBB` hex input, dynamic album-art color extraction, smooth animated transitions, and copy/paste **`YTMTHEME`** share codes (Android).
- **Theme-Aware Surfaces:** Adaptive hairlines, borders, chips, automatic light/dark status & navigation bar icons (Android), and backup/restore support.

### Synced Lyrics & Lock Screen Player
- **Multi-Provider Synced Lyrics:**
  - **Android:** [LRCLIB](https://lrclib.net/) with fallbacks across **SimpMusic**, **KuGou**, **NetEase**, **LyricsPlus**, and **lyrics.ovh**, plus offline `.lrc` caching.
  - **Desktop:** [LRCLIB](https://lrclib.net/) with fallbacks across **SimpMusic**, **KuGou**, and **lyrics.ovh**.
- **Accurate Sync Tools:** Binary-search active line lookup, per-track saved timing offset with inline `−0.5s` / reset / `+0.5s` nudge controls, full-album / long-mix mismatch detection (*Show anyway* toggle), and instrumental outro indicator.
- **Romanization, Translation & Cards:** Optional Hindi / Punjabi / Korean romanization, on-demand translation (Android), custom lyrics editor, and shareable lyric quote & Wrapped stats cards.
- **Lock Screen Player (Android, opt-in):** Full-screen lock-screen player with direct `120ms` `MediaController` polling, 3-line animated lyrics preview, tap-to-expand scrollable synced lyrics (tap any line to seek), offset nudge bar, and animated Like toggle.
- **Floating Lyrics Overlay (Android, opt-in):** Draggable overlay bubble with theme accent border, offline `.lrc` fallback, mismatch guard, and cached offset sync.

### Playback, Audio & Video
- **Audio & Video Modes:** Switch between audio-only streaming and music video playback directly from the player or Settings (fullscreen landscape video on Android; embedded MP4 view on Desktop).
- **Smart Automix & Crossfade:** Auto-tuned `3–9s` DJ S-curve transitions (Android & Desktop) plus manual `0–12s` crossfade slider.
- **Resilient Background Playback:** Media3 (`ExoPlayer` + `MediaLibraryService`) with 128 MB LRU audio cache, next-track prefetch, multi-stage HTTP `403` / `UNPLAYABLE` recovery, **Piped / Invidious / Audius Open** fallback sources, **SponsorBlock**, **Skip Silence**, **10-band Equalizer** (`32Hz–16kHz`), audio offload, and sleep timer.
- **Playback Memory (Android):** Remembers custom speed/pitch per track and automatically resumes long tracks (`≥ 10 min`) where you left off.
- **Theme-Aware Home Screen Widget & Quick Settings Tile (Android):** Rounded album artwork, active theme tinting, **Like** toggle, playback controls, live offline synced lyric preview, and a Quick Settings tile (`PlaybackTileService`).
- **Android Auto & Deep Links:** `MediaLibraryService` browsing for Liked Songs, Recently Played, Downloads, and Playlists, voice search (`MEDIA_PLAY_FROM_SEARCH`), and `music.youtube.com` / `youtube.com` / `youtu.be` deep links.
- **Scrobbling (Android & Desktop):** Optional **ListenBrainz** & **Last.fm** scrobbling with encrypted credentials and an offline retry outbox.

### Offline Downloads, Library & Sync
- **Resumable Downloads (Android & Desktop):** HTTP `Range` resume, `Content-Length` completeness verification, automatic retries with backoff, live speed/bytes progress, **Active / Failed Downloads** cards (`Retry All` / `Cancel All` on Android), and adaptive concurrency (Wi-Fi vs mobile data).
- **Download Quality & Export:** Independent Download Audio Quality setting (Android), automatic `.lrc` lyrics caching, one-tap **Fetch Lyrics** bulk backfill in Library → Downloads (Android), and **Export to `Music/YTM-Floss`** with clean `Artist - Title.ext` filenames.
- **Library & Smart Playlists:** Room-backed Liked Songs, Listening History, Downloads, local audio scanner, auto-generated **Smart Playlists**, and normalized **title + artist duplicate detection** across different YouTube URLs.
- **Search & Offline Mode:** Live autocomplete, recent history, **Songs / Artists / Audius Open**, and an instant **Offline** filter chip (Android) searching downloads, liked, and recent tracks with zero network requests.
- **Account Login & Sync (Android & Desktop):** Optional YouTube Music sign-in via WebView/browser or cookie header (encrypted locally with Android Keystore AES-256-GCM on Android, and AES-256-GCM in `~/.ytm-floss/account.json` on Desktop) to sync likes, playlists, and listening history.
- **Backup, Export & Import:** SAF zero-permission export/restore for full library backups (**JSON** — never includes cookies or local paths). Playlists export as **JSON**, **M3U (`.m3u`)**, **CSV (`.csv`, Android)**, or **Plain Text (Android)**; Desktop supports **JSON / M3U** export and **JSON / M3U / CSV** import.
- **In-App Updates & Diagnostics:** Signed direct APK updates on Android (ignoring partial releases without an APK asset), local secret-redacted crash reports, and zero telemetry.

---

## Platform Overview

| Feature | Android (`v1.9.18`) | Desktop (`v1.9.16`) |
| :--- | :---: | :---: |
| YouTube Music Charts, Search & Radio | Yes | Yes |
| Audio & Video Playback Toggle | Yes (fullscreen landscape) | Yes (embedded MP4) |
| Smart Automix & 10-Band EQ (`32Hz–16kHz`) | Yes | Yes |
| Scrobbling (ListenBrainz & Last.fm) | Yes | Yes |
| Theme Studio & Custom Accents | 16 presets + 5 fonts + `YTMTHEME` codes | 14 presets + custom accents |
| Encrypted Cookies, Google Login & Sync | Yes | Yes |
| Resumable Offline Downloads & Export | Yes (+ `.lrc` cache & bulk backfill) | Yes (+ sanitized export) |
| Multi-Provider Synced Lyrics | 6 providers (+ Lock Screen & Floating) | 4 providers |
| Playlist Export / Import | JSON / M3U / CSV / Text | JSON / M3U export; JSON / M3U / CSV import |
| Offline Search, Widget, QS Tile & Android Auto | Yes | — |

---

## Installation

### Android (7.0+ / API 24+)
1. Open the [**Latest Release**](https://github.com/reehalrohit/YTM-FLOSS/releases/latest) page.
2. Download the latest signed `ytm-floss-v*.apk` file.
3. Allow **Install from unknown sources** if prompted, then install.

### Desktop (PC — Windows, Linux & macOS)
Download the matching package directly:
- **Windows:** [Setup `.exe`](https://github.com/reehalrohit/YTM-FLOSS/releases/latest/download/ytm-floss-windows-setup.exe) · [Installer `.msi`](https://github.com/reehalrohit/YTM-FLOSS/releases/latest/download/ytm-floss-windows-setup.msi) · [Portable `.zip`](https://github.com/reehalrohit/YTM-FLOSS/releases/latest/download/ytm-floss-windows-portable.zip)
- **Linux:** [Debian/Ubuntu `.deb`](https://github.com/reehalrohit/YTM-FLOSS/releases/latest/download/ytm-floss-linux-amd64.deb) · [Portable `.jar`](https://github.com/reehalrohit/YTM-FLOSS/releases/latest/download/ytm-floss-linux-portable.jar)
- **macOS (Apple Silicon):** [`.dmg` (`v1.9.14`)](https://github.com/reehalrohit/YTM-FLOSS/releases/tag/v1.9.14) *(currently not attached to `v1.9.18` due to hosted macOS runner timeouts)*

> Community updates: [t.me/modzone01](https://t.me/modzone01)

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| **UI & Typography** | Jetpack Compose (`compose-bom:2025.06.01`), Material 3, Coil `2.7.0`, AndroidX Palette `1.1.0`, bundled SIL OFL 1.1 fonts; Compose for Desktop `1.8.1` on PC |
| **Audio, Video & Auto** | AndroidX Media3 `1.8.0` (ExoPlayer, `MediaLibraryService`, OkHttp DataSource, Cache); JavaFX Media `21.0.7` + loopback HTTP proxy on PC |
| **Extraction & Networking** | [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) (`v0.27.1`), OkHttp `4.12.0` |
| **Local Storage** | Room `2.7.2`, Keystore AES-256-GCM preferences, SAF JSON / M3U / CSV (`~/.ytm-floss/` on PC) |
| **Lyrics** | [LRCLIB](https://lrclib.net/) + SimpMusic, KuGou & lyrics.ovh (plus NetEase & LyricsPlus on Android) |

---

## Build from Source

### Requirements
- **JDK 17+** (**JDK 21** recommended for Desktop `jpackage` packaging)
- **Android SDK 36** (`compileSdk` / `targetSdk 36`, `minSdk 24`, Build Tools `35.0.0+`) for `:app`
- **Gradle Wrapper** (`./gradlew`, Gradle `8.14.9`; pinned for AGP `8.13.2` / Kotlin `2.1.21` / KSP `2.1.21-2.0.2` / `NewPipeExtractor:v0.27.1`)

### Clone & Build

```bash
git clone https://github.com/reehalrohit/YTM-FLOSS.git
cd YTM-FLOSS

# Android app
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease

# Desktop (PC) app
./gradlew :desktop:test :desktop:run
```

### CI Workflows & Signed Release Builds

- `.github/workflows/release.yml` — signed Android APK release on `v*` tags
- `.github/workflows/release-desktop.yml` — PC builds on `v*` / `desktop-v*` tags and PRs touching `desktop/`
- `.github/workflows/build-apk.yml` — rolling `nightly` pre-release APK on pushes to `main`
- `.github/workflows/auto-update-sources.yml` — checks music source endpoints & `NewPipeExtractor` weekly (Mondays at 03:00 UTC / 08:30 IST) via `scripts/update-sources.py` and auto-releases when updated

Run the interactive helper locally (never commit `.jks` files or passwords) to generate a release keystore and upload all 4 GitHub Actions secrets:

```bash
./scripts/setup-signing.sh
```

Or configure the secrets manually (both Android workflows fail fast if any secret is missing and verify the APK signature with `apksigner`):

| Variable / Secret | Description |
| :--- | :--- |
| `RELEASE_STORE_FILE` | Path to your `.jks`/`.keystore` file (use `RELEASE_KEYSTORE_BASE64` in CI) |
| `RELEASE_STORE_PASSWORD` | Keystore password |
| `RELEASE_KEY_ALIAS` | Signing key alias |
| `RELEASE_KEY_PASSWORD` | Signing key password |

For local signed builds, place a gitignored `keystore.properties` file at the repo root with `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`.

Default `applicationId` is `io.github.reehalrohit.ytmfloss`. Override at build time if desired:

```bash
./gradlew assembleRelease -PappId=io.github.you.ytmfloss
```

---

## Privacy & Disclaimer

All audio, video, metadata, and lyrics requests go directly from your device to YouTube, lyrics providers, and (when used) **Piped / Invidious / Audius Open** fallbacks. Optional **SponsorBlock**, **ListenBrainz / Last.fm** scrobbling, and YouTube Music account sync only run when explicitly enabled/configured. Session cookies and scrobbler tokens are encrypted locally and are never included in backups or crash reports.

This project is an independent, open-source client and is not affiliated with, endorsed by, or connected to Google LLC or YouTube.

---

## License

Licensed under the **GNU General Public License v3.0** — see [LICENSE](LICENSE) for details.
