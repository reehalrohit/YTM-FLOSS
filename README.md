<div align="center">

# 🎵 YTM Floss

**A lightweight, ad-free, open-source Android music player powered by YouTube Music.**

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white)](https://github.com/reehalrohit/YTM-FLOSS/releases)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)](#tech-stack)
[![Latest Release](https://img.shields.io/github/v/release/reehalrohit/YTM-FLOSS?include_prereleases&label=Release)](https://github.com/reehalrohit/YTM-FLOSS/releases)

</div>

---

## ✨ Features

- **Home Feed & Pull-to-Refresh:** Browse Regional & Global YouTube Charts, Quick Picks, mood filters, Speed Dial history, and personalized track recommendations.
- **Fast Search:** Search YouTube Music songs via [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) with quick track overflow actions.
- **Seamless Background Playback:** Powered by `MediaSessionService` with lock-screen, notification, and Bluetooth controls, plus automatic one-shot stream refresh on expired HTTP `403`/`410` links.
- **Full Queue Management:** Reorder tracks (`Move Up` / `Move Down`), remove items, `Play Next`, and `Add to Queue`.
- **Local Library & Custom Playlists:** Stored locally in a Room database (with automatic migration from legacy `SharedPreferences`), supporting Liked Songs, Listening History, and full playlist CRUD with track reordering.
- **Synced & Plain Lyrics:** Powered by [LRCLIB](https://lrclib.net/) with tap-to-seek timing and manual scroll protection.
- **Dynamic Colors & Gestures:** Palette-based Material 3 accent tinting from album artwork, swipe-down to minimize the full player, and swipe left/right on the mini player to skip tracks.
- **Customizable Settings:** Charts region selector, audio quality tiers (`High`, `Balanced ~128 kbps`, `Data Saver`), autoplay related toggle, dynamic artwork colors toggle, and clear history.

---

## 📥 Installation

1. Visit the [**Releases**](https://github.com/reehalrohit/YTM-FLOSS/releases) page.
2. Download the latest `.apk` file to your Android device.
3. Enable **Install from unknown sources** if prompted, then install and enjoy.

---

## 🛠️ Tech Stack

| Layer | Technology |
| :--- | :--- |
| **UI & Design** | Jetpack Compose, Material 3, AndroidX Palette |
| **Audio Engine** | AndroidX Media3 (ExoPlayer & `MediaSessionService`) |
| **Extraction** | [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) |
| **Local Storage** | Room Database |
| **Lyrics** | [LRCLIB](https://lrclib.net/) |

---

## ⚙️ Build from Source

### Requirements

- **JDK 17+**
- **Android SDK 36** (Build Tools `35.0.0+`)
- **Gradle Wrapper** (`./gradlew`, Gradle `8.14.9`)

### Clone & Build

```bash
git clone [https://github.com/reehalrohit/YTM-FLOSS.git](https://github.com/reehalrohit/YTM-FLOSS.git)
cd YTM-FLOSS
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
```

### Signed Release Builds

Set the following environment variables locally, or configure matching GitHub Actions repository secrets for tag-triggered releases via `.github/workflows/release.yml`:

| Variable / Secret | Description |
| :--- | :--- |
| `RELEASE_STORE_FILE` | Path to your `.jks`/`.keystore` file (use `RELEASE_KEYSTORE_BASE64` in CI) |
| `RELEASE_STORE_PASSWORD` | Keystore password |
| `RELEASE_KEY_ALIAS` | Signing key alias |
| `RELEASE_KEY_PASSWORD` | Signing key password |

You can optionally override the `applicationId` at build time:

```bash
./gradlew assembleRelease -PappId=io.github.you.ytmfloss
```

---

## ⚠️ Disclaimer

This project is an independent, open-source client and is not affiliated with, endorsed by, or connected to Google LLC or YouTube. All content is streamed directly from publicly accessible sources.

---

## 📄 License

This project is licensed under the **GNU General Public License v3.0** — see the [LICENSE](LICENSE) file for full details.
