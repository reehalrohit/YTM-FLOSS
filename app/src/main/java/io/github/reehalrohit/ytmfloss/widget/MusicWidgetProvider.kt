package io.github.reehalrohit.ytmfloss.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.transform.RoundedCornersTransformation
import io.github.reehalrohit.ytmfloss.MainActivity
import io.github.reehalrohit.ytmfloss.R
import io.github.reehalrohit.ytmfloss.data.DownloadManager
import io.github.reehalrohit.ytmfloss.data.LyricsExtrasStore
import io.github.reehalrohit.ytmfloss.data.LyricsRepository
import io.github.reehalrohit.ytmfloss.data.SettingsStore
import io.github.reehalrohit.ytmfloss.player.MusicPlaybackService
import io.github.reehalrohit.ytmfloss.player.PlaybackStore
import io.github.reehalrohit.ytmfloss.ui.LockScreenLyricsSync
import io.github.reehalrohit.ytmfloss.ui.ThemePaletteEngine
import io.github.reehalrohit.ytmfloss.ui.findActiveLyricIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Theme-aware home screen playback widget backed by [PlaybackStore] and [MusicPlaybackService],
 * featuring rounded album artwork, active theme tinting, Like toggle, and offline lyric preview.
 */
class MusicWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateAll(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action == ACTION_PLAY_PAUSE || action == ACTION_NEXT || action == ACTION_PREV || action == ACTION_TOGGLE_LIKE) {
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
        const val ACTION_PLAY_PAUSE = "io.github.reehalrohit.ytmfloss.WIDGET_PLAY_PAUSE"
        const val ACTION_NEXT = "io.github.reehalrohit.ytmfloss.WIDGET_NEXT"
        const val ACTION_PREV = "io.github.reehalrohit.ytmfloss.WIDGET_PREV"
        const val ACTION_TOGGLE_LIKE = "io.github.reehalrohit.ytmfloss.WIDGET_TOGGLE_LIKE"

        private const val ARTWORK_SIZE_PX = 144
        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @Volatile
        private var cachedArtworkUrl: String? = null

        @Volatile
        private var cachedArtworkBitmap: Bitmap? = null

        @Volatile
        private var inflightArtworkUrl: String? = null

        @Volatile
        private var cachedBgKey: String = ""

        @Volatile
        private var cachedBgBitmap: Bitmap? = null

        fun updateAll(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, MusicWidgetProvider::class.java))
            if (ids.isEmpty()) return

            val state = PlaybackStore.state.value
            val artUrl = state.currentDetails?.thumbnailUrl ?: state.currentTrack?.thumbnailUrl
            val readyBitmap = if (!artUrl.isNullOrBlank() && artUrl == cachedArtworkUrl) {
                cachedArtworkBitmap
            } else {
                null
            }

            pushViews(appContext, manager, ids, readyBitmap)

            if (!artUrl.isNullOrBlank() && artUrl != cachedArtworkUrl && artUrl != inflightArtworkUrl) {
                inflightArtworkUrl = artUrl
                widgetScope.launch {
                    val bitmap = loadRoundedArtwork(appContext, artUrl)
                    if (inflightArtworkUrl == artUrl) inflightArtworkUrl = null
                    if (bitmap != null) {
                        cachedArtworkUrl = artUrl
                        cachedArtworkBitmap = bitmap
                        val currentIds = manager.getAppWidgetIds(
                            ComponentName(appContext, MusicWidgetProvider::class.java)
                        )
                        val currentArt = PlaybackStore.state.value.let {
                            it.currentDetails?.thumbnailUrl ?: it.currentTrack?.thumbnailUrl
                        }
                        if (currentIds.isNotEmpty() && currentArt == artUrl) {
                            pushViews(appContext, manager, currentIds, bitmap)
                        }
                    }
                }
            }
        }

        private suspend fun loadRoundedArtwork(context: Context, url: String): Bitmap? = runCatching {
            val request = ImageRequest.Builder(context)
                .data(url)
                .size(ARTWORK_SIZE_PX, ARTWORK_SIZE_PX)
                .allowHardware(false)
                .transformations(RoundedCornersTransformation(18f))
                .build()
            val result = context.imageLoader.execute(request)
            if (result is SuccessResult) {
                (result.drawable as? BitmapDrawable)?.bitmap
            } else {
                null
            }
        }.getOrNull()

        private fun getOrCreateThemeBg(bgHex: Long, accentHex: Long): Bitmap {
            val key = "$bgHex:$accentHex"
            cachedBgBitmap?.let { if (key == cachedBgKey) return it }
            val w = 360
            val h = 110
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val rect = RectF(2f, 2f, w - 2f, h - 2f)
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (bgHex or 0xF0000000L).toInt()
                style = Paint.Style.FILL
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (((accentHex and 0x00FFFFFFL) or 0x55000000L)).toInt()
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            canvas.drawRoundRect(rect, 32f, 32f, fillPaint)
            canvas.drawRoundRect(rect, 32f, 32f, borderPaint)
            cachedBgKey = key
            cachedBgBitmap = bmp
            return bmp
        }

        private fun readActiveLyricPreview(context: Context): String? {
            val state = PlaybackStore.state.value
            val track = state.currentTrack ?: return null
            if (!state.isPlaying) return null
            val raw = DownloadManager.getInstance(context).readOfflineLyrics(track.url) ?: return null
            val lines = LyricsRepository.parseLrc(raw)
            if (lines.isEmpty()) return null
            val posSnap = PlaybackStore.position.value
            val durMs = if (posSnap.durationMs > 0L) posSnap.durationMs
            else (state.currentDetails?.durationSeconds ?: 0L) * 1000L
            if (LockScreenLyricsSync.isLikelyMismatched(lines, durMs, track.title)) return null
            val offset = LyricsExtrasStore.getInstance(context).getOffsetMs(track.url)
            val effectivePos = LockScreenLyricsSync.effectivePositionMs(posSnap.positionMs, offset)
            if (LockScreenLyricsSync.isPastFinalLyric(lines, effectivePos)) return "♪ Instrumental outro"
            val idx = findActiveLyricIndex(lines, effectivePos, lookaheadMs = 200L)
            return if (idx >= 0) "♪ ${lines[idx].text}" else null
        }

        private fun pushViews(
            context: Context,
            manager: AppWidgetManager,
            ids: IntArray,
            artwork: Bitmap?
        ) {
            val views = buildRemoteViews(context, artwork)
            for (id in ids) {
                manager.updateAppWidget(id, views)
            }
        }

        private fun buildRemoteViews(context: Context, artwork: Bitmap?): RemoteViews {
            val state = PlaybackStore.state.value
            val track = state.currentTrack
            val settings = SettingsStore.getInstance(context).settings.value
            val palette = ThemePaletteEngine.resolve(
                preset = settings.effectiveThemePreset(),
                amoledOverlay = settings.amoledTheme,
                customAccentHex = settings.customAccentHex
            )
            val views = RemoteViews(context.packageName, R.layout.widget_music_player)

            views.setImageViewBitmap(
                R.id.widget_bg_art,
                getOrCreateThemeBg(palette.bgHex, palette.accentHex)
            )
            views.setTextColor(R.id.widget_title, palette.onBgHex.toInt())
            views.setTextColor(R.id.widget_artist, palette.subtextHex.toInt())
            views.setInt(R.id.widget_prev, "setColorFilter", palette.onBgHex.toInt())
            views.setInt(R.id.widget_next, "setColorFilter", palette.onBgHex.toInt())
            views.setInt(R.id.widget_play_pause, "setColorFilter", palette.accentHex.toInt())
            views.setInt(R.id.widget_like, "setColorFilter", palette.accentHex.toInt())

            val subtitle = readActiveLyricPreview(context)
                ?: track?.artist
                ?: context.getString(R.string.widget_idle_subtitle)
            views.setTextViewText(
                R.id.widget_title,
                track?.title ?: context.getString(R.string.app_name)
            )
            views.setTextViewText(R.id.widget_artist, subtitle)

            if (artwork != null) {
                views.setImageViewBitmap(R.id.widget_icon, artwork)
                views.setInt(R.id.widget_icon, "setPadding", 0)
            } else {
                val padPx = (6 * context.resources.displayMetrics.density).toInt()
                views.setImageViewResource(R.id.widget_icon, R.drawable.ic_widget_note)
                views.setInt(R.id.widget_icon, "setColorFilter", palette.accentHex.toInt())
                views.setInt(R.id.widget_icon, "setPadding", padPx)
            }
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
            views.setOnClickPendingIntent(R.id.widget_like, actionBroadcast(context, ACTION_TOGGLE_LIKE, 104))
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
