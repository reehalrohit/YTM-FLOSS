package io.github.reehalrohit.ytmfloss.player

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import androidx.core.service.quicksettings.PendingIntentActivityWrapper
import androidx.core.service.quicksettings.TileServiceCompat
import io.github.reehalrohit.ytmfloss.MainActivity
import io.github.reehalrohit.ytmfloss.widget.MusicWidgetProvider

/**
 * Quick Settings notification-shade tile inspired by Metrolist.
 * Shows the current track title when available and toggles play/pause in one tap
 * (or launches YTM Floss if no track is currently loaded).
 */
class PlaybackTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val snap = PlaybackStore.state.value
        if (snap.currentTrack == null) {
            val launch = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val wrapper = PendingIntentActivityWrapper(
                this,
                0,
                launch,
                PendingIntent.FLAG_UPDATE_CURRENT,
                false
            )
            TileServiceCompat.startActivityAndCollapse(this, wrapper)
            return
        }
        val intent = Intent(this, MusicPlaybackService::class.java).apply {
            action = MusicWidgetProvider.ACTION_PLAY_PAUSE
        }
        runCatching {
            ContextCompat.startForegroundService(this, intent)
        }.onFailure {
            runCatching { startService(intent) }
        }
        refreshTile(toggledPlaying = !snap.isPlaying)
    }

    private fun refreshTile(toggledPlaying: Boolean? = null) {
        val tile = qsTile ?: return
        val snap = PlaybackStore.state.value
        val isPlaying = toggledPlaying ?: snap.isPlaying
        val track = snap.currentTrack
        tile.label = track?.title?.take(28) ?: "YTM Floss"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                track == null -> "Tap to open"
                isPlaying -> "Playing"
                else -> "Paused"
            }
        }
        tile.state = when {
            track == null -> Tile.STATE_INACTIVE
            isPlaying -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.updateTile()
    }
}
