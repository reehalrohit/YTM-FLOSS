package io.github.reehalrohit.ytmfloss.data

import android.content.Context
import androidx.core.content.edit

data class ChangelogRelease(
    val versionLabel: String,
    val tagLabel: String? = null,
    val changes: List<String>
)

/**
 * Pure-Kotlin changelog data and version-check logic for the "What's New" popup.
 */
object ChangelogData {

    val releases: List<ChangelogRelease> = listOf(
        ChangelogRelease(
            versionLabel = "v1.9.20",
            tagLabel = "Latest",
            changes = listOf(
                "Updated NewPipeExtractor to v0.27.3 for improved YouTube Music playback reliability."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.9.19",
            changes = listOf(
                "Smooth density-independent gestures: upgraded MiniPlayerBar, FullScreenPlayer, and FullScreenPlayerSheet with dp-based thresholds, VelocityTracker flick detection, elastic rubber-band damping, and tactile haptic ticks.",
                "Added swipe-up-to-expand and live GPU-accelerated horizontal slide feedback on the Mini Player bar.",
                "Upgraded track swipe rows with cached gradient brushes, light-theme-safe reveal colors, live threshold-crossing haptics, and tactile ticks during queue drag-reordering.",
                "Optimized scrolling & memory: capped list thumbnail decode size (160px / 144px), added LazyColumn contentType recycling across Home & Library, skipped gradient allocations on non-current rows, tuned Coil for low-RAM devices, and added onTrimMemory cache cleanup."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.9.18",
            changes = listOf(
                "Bundled 4 offline SIL OFL font families (Plus Jakarta Sans as new default, Inter, Outfit, Space Grotesk) plus System font — 100% offline, zero Play Services needed.",
                "Added tuned Material 3 Typography scale with tight editorial headline tracking and balanced optical hierarchy across the app and Lock Screen Player.",
                "Added live Typography picker cards inside Theme & Font Studio with real sample previews and backup/restore persistence.",
                "Fixed Light theme contrast & polish across Home, Search, Library, Artist, Album, Settings, Dialogs, and Bottom Navigation (replaced hardcoded white text, chips, and hairlines with adaptive theme tokens).",
                "Refined Paper Light and Warm Cream canvas-to-card separation so white cards and borders look crisp and layered."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.9.17",
            changes = listOf(
                "Theme Studio Wave 2: added Paper Light & Warm Cream light themes with automatic dark/light status bar icons, smooth animated theme transitions, and shareable YTMTHEME codes.",
                "Lyrics Sync Parity: upgraded Floating Lyrics overlay and full-screen Lyrics pane with offline .lrc fallback, full-album mismatch guard, instrumental outro indicator, and dynamic accent border.",
                "Widget & Playback Upgrades: theme-tinted home screen widget with Like toggle & live offline lyric preview, per-track speed/pitch & long-track resume memory, and bulk Fetch Lyrics backfill in Downloads.",
                "Library & Search Upgrades: added Offline instant search mode in Search, improved title+artist duplicate detection across different URLs, and CSV spreadsheet playlist export/import."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.9.16",
            changes = listOf(
                "Redesigned Theme Studio (Android & Desktop) with category filters (All / Dark / Vibrant / Soft), mini-UI swatch preview cards, and live preview without closing the picker.",
                "Added 6 new balanced theme presets: Midnight Ocean, Emerald Forest, Nord Slate, Sunset Amber, Cyber Cyan, and Royal Gold (14 themes total).",
                "Made AMOLED True Black an independent overlay that keeps your selected theme or custom accent color instead of forcing crimson.",
                "Added Custom Accent Color picker with 12 curated swatches, validated #RRGGBB hex input, and backup/restore support.",
                "Added automatic WCAG 2.1 contrast calculation so text and icons stay sharp on both bright and dark accents."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.9.15",
            changes = listOf(
                "Upgraded Lock Screen Player lyrics sync with direct 120ms MediaController polling so lines and seek bar stay responsive while the screen is locked.",
                "Applied saved per-track lyrics timing offset with inline −0.5s / reset / +0.5s nudge controls.",
                "Added automatic offline .lrc fallback when offline or when remote providers return no lyrics.",
                "Added mismatch detection for full-album and long-mix uploads (with Show anyway toggle) plus instrumental outro state.",
                "Redesigned lock-screen lyrics as a 3-line animated preview with romanization and tap-to-expand scrollable synced lyrics (tap any line to seek).",
                "Fixed dark status/navigation bar icon contrast on the lock screen, real-time clock updates, and animated Like heart feedback."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.9.14",
            changes = listOf(
                "Upgraded offline downloads (Android & Desktop) with HTTP Range resume, Content-Length completeness checks, and automatic retry with backoff.",
                "Added live download speed, bytes progress, Active Downloads & Failed Downloads cards with Retry / Retry All / Cancel All in Library.",
                "Added automatic offline lyrics (.lrc) caching when downloading tracks so synced lyrics work offline.",
                "Added dedicated Download Audio Quality setting (independent from streaming quality) and saved in backups.",
                "Added Export to Music/YTM-Floss folder with clean 'Artist - Title.ext' filenames (MediaStore on Android 10+).",
                "Adaptive batch concurrency (3 parallel on Wi-Fi, 1 on mobile data) and duplicate-download race fixes on Desktop."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.9.13",
            changes = listOf(
                "Fixed API 24 compatibility in Lock Screen Player (fixes missing v1.9.12 APK release so direct in-app updates work again).",
                "Hardened the in-app updater to ignore partial releases without an APK asset instead of blocking Android users with Open Release."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.9.12",
            changes = listOf(
                "Added Smart Automix (Android & Desktop): auto-tuned 3–9s DJ S-curve and equal-power blends with outro lead-in and automatic queue mixing.",
                "Upgraded Android lock-screen & notification media controls with live Like, Shuffle, and Repeat custom action buttons.",
                "Added opt-in full-screen Lock Screen Player with live clock, blurred artwork, synced lyric line preview, buffered seek bar, and quick unlock/open app.",
                "Added Automix toggle in the Up Next queue header, Settings, and Desktop Settings (with manual Crossfade fallback slider).",
                "Updated Settings EQ subtitle to reflect 10-band EQ parity and persisted new preferences in backups."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.9.11",
            changes = listOf(
                "Redesigned Android full-screen player with unified Audio/Video top bar, larger dynamic artwork with crossfade, and double-tap heart burst animation.",
                "Added expandable lower sheet (Up Next, Lyrics, Details) with compact mini-header, icon-backed action pills (Speed, EQ, Timer, Download, Floating Lyrics), compact error card, live buffered seek bar with tabular numerals, and active Shuffle/Repeat indicators.",
                "Added true fullscreen landscape video overlay with auto-hiding controls and -10s/+10s seek.",
                "Added queue upgrades: playing equalizer bars on active queue row, Save queue as playlist, and Clear upcoming.",
                "Upgraded Android Equalizer to 10 canonical bands (32Hz–16kHz) matching Desktop with automatic migration from legacy 5-band settings.",
                "Added Audio/Video playback toggle and embedded video playback on Desktop v1.9.11."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.9.10",
            changes = listOf(
                "Refreshed Invidious fallback instances (1 configured)."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.9.9",
            changes = listOf(
                "Aligned version with YTM Floss Desktop v1.9.9 (added Google Login, Cookies import/paste, and YouTube Music Sync on Desktop)."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.9.8",
            changes = listOf(
                "Added Audio & Video playback toggle directly on the full-screen player.",
                "Added default Playback Mode (Audio / Video) option in Settings (saved in backups).",
                "Supports muxed MP4 and adaptive video+audio playback via TextureView with seamless position-preserving switching, automatic audio fallback on video error, and uninterrupted background audio."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.9.7",
            changes = listOf(
                "Fixed HTTP 403 playback errors on Invidious fallback streams by preferring proxied local=true stream URLs over IP-locked direct URLs.",
                "Fixed retry loop so HTTP 403 failures on Piped/Invidious/Audius skip the failing source and advance to alternate uploads.",
                "Replaced dead TVHTML5_SIMPLY_EMBEDDED_PLAYER InnerTube fallback with VISIONOS and preserved backup audio formats for instant Stage 1 recovery.",
                "Invalidated cached stream URLs on manual Retry after playback errors."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.9.6",
            changes = listOf(
                "Stability improvements and minor bug fixes."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.9.5",
            changes = listOf(
                "Mandatory update: app access requires v1.9.5 or newer.",
                "Hardened mandatory update gate to persist required updates across offline restarts and block playback/shortcuts while outdated."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.9.4",
            changes = listOf(
                "Stability improvements and minor bug fixes."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.9.3",
            changes = listOf(
                "Upgraded InnerTube fallback clients (ANDROID 21.26.364, ANDROID_MUSIC 7.27.52) and added TVHTML5_SIMPLY_EMBEDDED_PLAYER fallback for better playback reliability.",
                "Expiry-aware playback cache: automatically refreshes expiring googlevideo.com URLs before playback hits HTTP 403.",
                "Fixed sleep timer so it pauses when playback is paused (no more early stop or muted volume on resume).",
                "Lyrics accuracy & speed: added remix/live/acoustic version-matching scoring and tightened failover timeouts (4s/5s/6s).",
                "Upgraded FullScreenPlayer with a slowly drifting dual-orb mesh backdrop (auto-paused when stopped or in AMOLED mode).",
                "Refreshed Invidious fallback instances (4 healthy HTTPS endpoints from api.invidious.io)."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.9.2",
            changes = listOf(
                "Live music source auto-refresh: app fetches healthy Piped, Invidious, and Audius endpoints from sources/sources.json with 6-hour caching and safe offline fallbacks.",
                "Updated bundled Invidious fallback instances (added yt.chocolatemoo53.com and invidious.tiekoetter.com; removed stale privacyredirect entry).",
                "Added daily automated source-updater & safe NewPipeExtractor compatibility checker that publishes signed releases automatically when needed."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.9.1",
            changes = listOf(
                "Multi-source fallback chain (Piped, Invidious, Audius Open) and direct Audius discovery & playback.",
                "Home UI upgrade: time-of-day greeting header, 2-column Speed Dial quick-play grid, and Open Music (Audius Trending) carousel.",
                "FullScreenPlayer & MiniPlayer upgrade: layered radial glow, source/bitrate pill, frosted transport controls, and halo play button.",
                "Swipe gestures & haptics across MiniPlayer, swipeable tilted artwork (with double-tap like), player tab bar, and track rows."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.9.0",
            changes = listOf(
                "DJ Mode: one-tap smart queue blending that avoids back-to-back same artist tracks.",
                "On-device Daily Mixes carousel on Home (Daily Mix 1, Daily Mix 2, Fresh Blend).",
                "Optional Skip AI-Made Songs filter (off by default) for search and autoplay.",
                "Enhanced Lyrics: added NetEase & LyricsPlus sources plus one-tap Translate toggle.",
                "Replay & Rewind upgrade: 7D / 30D / All filters, top 5 tracks & artists, and December Rewind card.",
                "Artist Wikipedia Bio fallback on Artist Info pages.",
                "Opt-in draggable Floating Lyrics Bubble overlay (off by default).",
                "Spotify History Import: bring legacy & extended Spotify JSON exports into local stats."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.8.4",
            changes = listOf(
                "Faster album artwork loading with right-sized thumbnails, higher connection concurrency, and chained fallbacks.",
                "Lower RAM & battery usage with RGB_565 decoding and paused equalizer animations when playback stops.",
                "Smoother scrolling across Home, Search, and Library plus faster playback startup.",
                "Stability improvements and minor bug fixes."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.8.3",
            changes = listOf(
                "Stability improvements and minor bug fixes."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.8.2",
            changes = listOf(
                "Stability improvements and minor bug fixes."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.8.1",
            changes = listOf(
                "Obsidian Glass UI redesign across Home, Search, Navigation, Track rows, and Mini/Full players.",
                "Added ambient accent glow backdrop, gradient brand badge, and translucent glass circle header buttons on Home.",
                "Added animated 3-bar playing equalizer indicator on active track rows.",
                "Upgraded MiniPlayer into a floating glass dock with accent hairline border and circular play button.",
                "Upgraded FullScreenPlayer with glowing 24dp artwork frame and hairline-bordered action pills & section tabs.",
                "Added #1–#3 podium rank badges and play indicator overlay on chart cards, plus vertical accent-bar section headers.",
                "Aligned version with YTM Floss Desktop v1.8.1 (full feature parity, optimizations, and Battery Saver)."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.7.0",
            changes = listOf(
                "Launched YTM Floss Desktop (PC) for Windows (.exe/.msi/portable .zip), Linux (.deb/portable .jar), and macOS (.dmg).",
                "Desktop includes regional charts, mood filters, Song/Artist search, artist pages, playlists/likes/history, synced LRCLIB lyrics, queue, AMOLED theme, and embedded JavaFX M4A playback via loopback proxy."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.6.0",
            changes = listOf(
                "First officially signed release APK (verified with apksigner; all future releases and nightlies are now signed).",
                "Added built-in 5-band Equalizer, Bass Boost, Volume Normalization, and presets (Flat, Bass, Vocal, Rock, Pop, Night).",
                "Added Sleep Timer 'End of current track' mode and 10-second gentle fade-out.",
                "Added full 3-state Repeat modes (Off -> All -> One), Stop on Swipe-Away toggle, and Bluetooth auto-resume.",
                "Added dedicated Album Detail page with Play, Shuffle, Save as Playlist, and Download All.",
                "Added Smart Playlists (Most Played, Forgotten Favorites, Recently Liked, Offline Ready), playlist sorting, duplicate cleaner, and Shuffle Play.",
                "Added Auto-Download Liked Songs and configurable Offline Storage Limit with oldest-first eviction.",
                "Added drag-and-drop queue reordering, swipe-to-queue track gestures, long-press launcher shortcuts, and shareable Mini Wrapped listening stats cards."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.5.1",
            changes = listOf(
                "Completed full internal package and namespace migration to io.github.reehalrohit.ytmfloss (sources, tests, manifest actions, icon aliases, and Media3 commands).",
                "Upgrades cleanly in place from v1.5.0 with all local data, playlists, and settings preserved."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.5.0",
            changes = listOf(
                "Changed default package ID (applicationId) to io.github.reehalrohit.ytmfloss (installs side-by-side with older com.musicplayer.app builds; export a JSON backup first).",
                "Added periodic 12h background update checks, update notifications, throttled launch/resume pop-up, Skip version option, and Settings toggle.",
                "Added independent Tempo (0.5x-2.0x) and Pitch (0.5x-1.5x) sliders with semitone readout and Reset.",
                "Added opt-in Audio Offload (battery saver) and Hide Explicit Tracks filter for search and autoplay.",
                "Added per-track lyrics timing offset (-0.5s/+0.5s), custom lyrics editor & .lrc import, KuGou fallback, and on-device romanization (Devanagari, Gurmukhi, Hangul).",
                "Added Spotify & Apple Music link resolution into YouTube Music search and M3U/M3U8/CSV playlist import.",
                "Added Quick Settings tile and alternate Classic, AMOLED, and Minimal app icons."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.4.0",
            changes = listOf(
                "Added in-app GitHub Releases update checker with SHA-256 verification and installer.",
                "Added YouTube thumbnail 404 fallback (maxresdefault/sddefault -> hqdefault).",
                "Added separate Wi-Fi & Mobile Data audio quality settings.",
                "Added Stats for Nerds dialog in Now Playing Details.",
                "Added instant search/filter bar across Liked Songs, Playlists, History, Downloads, and Local Audio.",
                "Added encrypted ListenBrainz & Last.fm scrobbling with offline retry outbox.",
                "Added SimpMusic & Lyrics.ovh lyrics fallbacks plus shareable lyric quote cards.",
                "Added true dual-player equal-power crossfade (0-12s)."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.3.0",
            changes = listOf(
                "Added opt-in SponsorBlock (music_offtopic) skipping for non-music intros and outros.",
                "Added Local Audio tab in Library to play MP3/FLAC/M4A files stored on your device.",
                "Added on-device Listening Stats card in Library History (top tracks, artists, minutes).",
                "Added Download All for playlists & Liked Songs (2 concurrent) plus Wi-Fi-only guard.",
                "Modularized home, search, and library screens and hardened signed release builds."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.2.0",
            changes = listOf(
                "Added SAF JSON backup/restore, M3U/plain-text playlist export, and rolling nightly pre-releases.",
                "Added home screen playback widget with cached rounded album artwork.",
                "Added queue & resume position persistence across app restarts.",
                "Added Android Auto browsing (MediaLibraryService) and MEDIA_PLAY_FROM_SEARCH voice search.",
                "Added AMOLED Pure Black theme toggle, live search autocomplete, and What's New popup."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.1.x",
            changes = listOf(
                "YouTube & YTM deep links, share-sheet handling, recent search history, Skip Silence, equalizer shortcut, and cache clear.",
                "On-device Crash Reports section in Settings with secret redaction and one-tap sharing.",
                "Multi-stage HTTP 403 / UNPLAYABLE playback recovery with client-matched headers.",
                "Account login & sync (Keystore-encrypted), offline downloads, and Artist/Channel info pages.",
                "About section with GitHub, Telegram, GPL-3.0 license, and open-source notices."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.0.0",
            changes = listOf(
                "Initial release with charts, search, background Media3 playback, Room playlists, queue editing, LRCLIB synced lyrics, and dynamic artwork colors."
            )
        )
    )

    fun shouldShowChangelog(lastSeenVersionCode: Long, currentVersionCode: Long): Boolean =
        currentVersionCode > 0L && lastSeenVersionCode < currentVersionCode
}

object ChangelogStore {
    private const val PREFS_NAME = "ytm_floss_changelog"
    private const val KEY_LAST_SEEN_VERSION_CODE = "last_seen_version_code"

    fun shouldShow(context: Context, currentVersionCode: Long): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastSeen = prefs.getLong(KEY_LAST_SEEN_VERSION_CODE, -1L)
        return ChangelogData.shouldShowChangelog(lastSeen, currentVersionCode)
    }

    fun markSeen(context: Context, currentVersionCode: Long) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit { putLong(KEY_LAST_SEEN_VERSION_CODE, currentVersionCode) }
    }
}
