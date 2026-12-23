package com.musicplayer.app.data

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
            versionLabel = "v1.2.0 • Latest",
            tagLabel = "Current",
            changes = listOf(
                "Home screen widget now displays cached rounded album artwork.",
                "Queue & resume position persist automatically across app restarts.",
                "Added AMOLED Pure Black (#000000) theme toggle in Settings.",
                "Added playlist export format picker: JSON backup, M3U (.m3u), and Plain Text share.",
                "Added live debounced search autocomplete suggestions.",
                "Added this What's New changelog popup (reopen anytime from Settings or About)."
            )
        ),
        ChangelogRelease(
            versionLabel = "v1.2.0",
            changes = listOf(
                "Added SAF JSON backup/restore and single-playlist export/import (no cookies exported).",
                "Added home screen playback widget with play/pause, previous, and next controls.",
                "Added Android Auto browsing (MediaLibraryService) and MEDIA_PLAY_FROM_SEARCH voice search."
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
