package com.musicplayer.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.musicplayer.app.MainActivity
import com.musicplayer.app.R
import com.musicplayer.app.player.MusicPlaybackService
import com.musicplayer.app.player.PlaybackStore

/**
 * Lightweight home screen playback widget backed by [PlaybackStore] and [MusicPlaybackService].
 */
class MusicWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            appWidgetManager.updateAppWidget(appWidgetId, buildRemoteViews(context))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action == ACTION_PLAY_PAUSE || action == ACTION_NEXT || action == ACTION_PREV) {
            if (PlaybackStore.state.value.currentTrack == null) {
                val launch = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                context.startActivity(launch)
                return
            }
            val serviceIntent = Intent(context, MusicPlaybackService::class.java).apply {
                this.action = action
            }
            runCatching {
                ContextCompat.startForegroundService(context, serviceIntent)
            }
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.musicplayer.app.WIDGET_PLAY_PAUSE"
        const val ACTION_NEXT = "com.musicplayer.app.WIDGET_NEXT"
        const val ACTION_PREV = "com.musicplayer.app.WIDGET_PREV"

        fun updateAll(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, MusicWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val views = buildRemoteViews(appContext)
            for (id in ids) {
                manager.updateAppWidget(id, views)
            }
        }

        private fun buildRemoteViews(context: Context): RemoteViews {
            val state = PlaybackStore.state.value
            val track = state.currentTrack
            val views = RemoteViews(context.packageName, R.layout.widget_music_player)

            views.setTextViewText(
                R.id.widget_title,
                track?.title ?: context.getString(R.string.app_name)
            )
            views.setTextViewText(
                R.id.widget_artist,
                track?.artist ?: context.getString(R.string.widget_idle_subtitle)
            )
            views.setImageViewResource(
                R.id.widget_play_pause,
                if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )

            val openAppIntent = PendingIntent.getActivity(
                context,
                100,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openAppIntent)
            views.setOnClickPendingIntent(R.id.widget_play_pause, actionBroadcast(context, ACTION_PLAY_PAUSE, 101))
            views.setOnClickPendingIntent(R.id.widget_next, actionBroadcast(context, ACTION_NEXT, 102))
            views.setOnClickPendingIntent(R.id.widget_prev, actionBroadcast(context, ACTION_PREV, 103))
            return views
        }

        private fun actionBroadcast(context: Context, action: String, requestCode: Int): PendingIntent {
            val intent = Intent(context, MusicWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
