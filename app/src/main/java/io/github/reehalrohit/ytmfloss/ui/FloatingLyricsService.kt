package io.github.reehalrohit.ytmfloss.ui

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import io.github.reehalrohit.ytmfloss.MainActivity
import io.github.reehalrohit.ytmfloss.data.DownloadManager
import io.github.reehalrohit.ytmfloss.data.LyricsExtrasStore
import io.github.reehalrohit.ytmfloss.data.LyricsRepository
import io.github.reehalrohit.ytmfloss.data.LyricsResult
import io.github.reehalrohit.ytmfloss.data.SettingsStore
import io.github.reehalrohit.ytmfloss.player.PlaybackStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Opt-in floating lyrics overlay bubble inspired by Yigder/Prism.
 * Strictly off by default; only runs while enabled and overlay permission is granted.
 */
class FloatingLyricsService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lyricsRepo = LyricsRepository()
    private var windowManager: WindowManager? = null
    private var rootView: View? = null
    private var lyricText: TextView? = null
    private var trackTitleText: TextView? = null
    private var currentLyrics: LyricsResult = LyricsResult()
    private var currentTrackUrl: String = ""
    private var currentTrackTitle: String = ""
    private var currentOffsetMs: Long = 0L
    private var fetchJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        setupOverlay()
        observePlayback()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupOverlay() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 180
        }

        val settings = SettingsStore.getInstance(this).settings.value
        val palette = ThemePaletteEngine.resolve(
            preset = settings.effectiveThemePreset(),
            amoledOverlay = settings.amoledTheme,
            customAccentHex = settings.customAccentHex
        )
        val accentRgb = (palette.accentHex and 0x00FFFFFFL).toInt()
        val strokeColor = Color.argb(135, (accentRgb shr 16) and 0xFF, (accentRgb shr 8) and 0xFF, accentRgb and 0xFF)

        val density = resources.displayMetrics.density
        val padH = (16 * density).toInt()
        val padV = (10 * density).toInt()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padH, padV, (12 * density).toInt(), padV)
            background = GradientDrawable().apply {
                setColor(Color.argb(232, 16, 16, 24))
                cornerRadius = 28 * density
                setStroke((1.2f * density).toInt().coerceAtLeast(1), strokeColor)
            }
        }

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = (10 * density).toInt()
            }
        }

        val lineView = TextView(this).apply {
            text = "♪ Waiting for playback…"
            setTextColor(Color.WHITE)
            textSize = 13.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            maxLines = 2
            maxWidth = (250 * density).toInt()
            ellipsize = TextUtils.TruncateAt.END
        }
        val titleView = TextView(this).apply {
            text = "YTM Floss"
            setTextColor(Color.argb(180, 185, 185, 210))
            textSize = 10.5f
            maxLines = 1
            maxWidth = (240 * density).toInt()
            ellipsize = TextUtils.TruncateAt.END
        }
        textCol.addView(lineView)
        textCol.addView(titleView)

        val closeBtn = TextView(this).apply {
            text = "×"
            setTextColor(Color.argb(200, 220, 220, 235))
            textSize = 18f
            setPadding((6 * density).toInt(), 0, (4 * density).toInt(), 0)
            setOnClickListener { stopSelf() }
        }

        container.addView(textCol)
        container.addView(closeBtn)

        // Allow dragging the bubble around the screen & tapping to open the app
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false
        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (kotlin.math.abs(dx) > 6 || kotlin.math.abs(dy) > 6) moved = true
                    params.x = initialX + dx
                    params.y = initialY + dy
                    runCatching { wm.updateViewLayout(container, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val open = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        runCatching { startActivity(open) }
                    }
                    true
                }
                else -> false
            }
        }

        lyricText = lineView
        trackTitleText = titleView
        rootView = container
        runCatching { wm.addView(container, params) }
    }

    private fun observePlayback() {
        scope.launch {
            PlaybackStore.state
                .map { it.currentTrack }
                .distinctUntilChanged()
                .collect { track ->
                    if (track == null) {
                        currentTrackUrl = ""
                        currentTrackTitle = ""
                        currentOffsetMs = 0L
                        currentLyrics = LyricsResult()
                        lyricText?.text = "♪ Waiting for playback…"
                        trackTitleText?.text = "YTM Floss"
                        return@collect
                    }
                    if (track.url != currentTrackUrl) {
                        currentTrackUrl = track.url
                        currentTrackTitle = track.title
                        trackTitleText?.text = "${track.title} • ${track.artist}"
                        lyricText?.text = "Loading lyrics…"
                        fetchJob?.cancel()
                        fetchJob = scope.launch {
                            val extras = LyricsExtrasStore.getInstance(this@FloatingLyricsService)
                            val savedOffset = withContext(Dispatchers.IO) { extras.getOffsetMs(track.url) }
                            val fetched = withContext(Dispatchers.IO) {
                                val custom = extras.getCustomLyrics(track.url)
                                if (custom != null && !custom.isEmpty) return@withContext custom

                                val offlineRaw = runCatching {
                                    DownloadManager.getInstance(this@FloatingLyricsService).readOfflineLyrics(track.url)
                                }.getOrNull()
                                val offlineParsed = offlineRaw?.takeIf { it.isNotBlank() }?.let { raw ->
                                    val synced = LyricsRepository.parseLrc(raw)
                                    if (synced.isNotEmpty()) LyricsResult(syncedLines = synced, source = "Offline")
                                    else LyricsResult(plainLyrics = raw.trim(), source = "Offline")
                                }
                                if (offlineParsed != null && offlineParsed.syncedLines.isNotEmpty()) {
                                    return@withContext offlineParsed
                                }

                                val remote = runCatching {
                                    lyricsRepo.fetchLyrics(track.title, track.artist)
                                }.getOrDefault(LyricsResult())
                                if (!remote.isEmpty) remote else (offlineParsed ?: LyricsResult())
                            }
                            if (track.url == currentTrackUrl) {
                                currentOffsetMs = savedOffset
                                currentLyrics = fetched
                                if (fetched.syncedLines.isEmpty()) {
                                    lyricText?.text = "♪ ${track.title}"
                                }
                            }
                        }
                    }
                }
        }
        scope.launch {
            var lastOffsetCheckMs = 0L
            while (true) {
                val lines = currentLyrics.syncedLines
                if (lines.isNotEmpty() && currentTrackUrl.isNotBlank()) {
                    val now = System.currentTimeMillis()
                    if (now - lastOffsetCheckMs > 1_500L) {
                        lastOffsetCheckMs = now
                        currentOffsetMs = LyricsExtrasStore.getInstance(this@FloatingLyricsService)
                            .getOffsetMs(currentTrackUrl)
                    }
                    val posSnap = PlaybackStore.position.value
                    val durMs = if (posSnap.durationMs > 0L) posSnap.durationMs
                    else (PlaybackStore.state.value.currentDetails?.durationSeconds ?: 0L) * 1000L
                    val effectivePos = LockScreenLyricsSync.effectivePositionMs(posSnap.positionMs, currentOffsetMs)
                    val display = when {
                        LockScreenLyricsSync.isLikelyMismatched(lines, durMs, currentTrackTitle) ->
                            "♪ $currentTrackTitle"
                        LockScreenLyricsSync.isPastFinalLyric(lines, effectivePos) ->
                            "♪ Instrumental outro"
                        else -> {
                            val idx = findActiveLyricIndex(lines, effectivePos, lookaheadMs = 200L)
                            if (idx >= 0) lines[idx].text else "♪"
                        }
                    }
                    if (lyricText?.text?.toString() != display) {
                        lyricText?.text = display
                    }
                }
                delay(150L)
            }
        }
    }

    override fun onDestroy() {
        fetchJob?.cancel()
        scope.cancel()
        rootView?.let { v -> runCatching { windowManager?.removeView(v) } }
        rootView = null
        super.onDestroy()
    }

    companion object {
        fun start(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            return runCatching {
                context.startService(Intent(context, FloatingLyricsService::class.java))
                true
            }.getOrDefault(false)
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, FloatingLyricsService::class.java))
            }
        }
    }
}
