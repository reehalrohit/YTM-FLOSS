package io.github.reehalrohit.ytmfloss.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import io.github.reehalrohit.ytmfloss.data.ListeningStatsCodec
import io.github.reehalrohit.ytmfloss.data.ListeningStatsSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Renders a shareable "Mini Wrapped" PNG summary card of on-device listening stats
 * (total plays, total listening time, top tracks, top artists) and opens Android's share sheet.
 */
object StatsShareCard {
    private const val CARD_WIDTH = 1080
    private const val CARD_HEIGHT = 1350
    private const val PAD = 84
    private const val SHARED_SUBDIR = "shared_lyrics"

    suspend fun shareStatsSummary(
        context: Context,
        stats: ListeningStatsSummary,
        accentColorArgb: Int
    ): Boolean = withContext(Dispatchers.IO) {
        if (stats.isEmpty) return@withContext false

        val bitmap = renderStatsBitmap(stats, accentColorArgb)
        val dir = File(context.cacheDir, SHARED_SUBDIR).apply { mkdirs() }
        val file = File(dir, "listening_stats.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        bitmap.recycle()

        withContext(Dispatchers.Main) {
            runCatching {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val summaryText = "My YTM Floss Listening Stats: ${stats.totalPlays} plays • " +
                    ListeningStatsCodec.formatDurationSummary(stats.totalListenMs)
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, summaryText)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(shareIntent, "Share Listening Stats")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(chooser)
                true
            }.getOrDefault(false)
        }
    }

    private fun renderStatsBitmap(stats: ListeningStatsSummary, accentColorArgb: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(),
                darken(accentColorArgb, 0.55f),
                0xFF09090D.toInt(),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(
            RectF(0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat()),
            52f, 52f, bgPaint
        )

        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x26FFFFFF }
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val cal = java.util.Calendar.getInstance()
        val badgeText = when {
            stats.range == io.github.reehalrohit.ytmfloss.data.StatsTimeRange.ALL_TIME &&
                cal.get(java.util.Calendar.MONTH) == java.util.Calendar.DECEMBER ->
                "${cal.get(java.util.Calendar.YEAR)} REWIND"
            stats.range == io.github.reehalrohit.ytmfloss.data.StatsTimeRange.LAST_7_DAYS -> "7-DAY REPLAY"
            stats.range == io.github.reehalrohit.ytmfloss.data.StatsTimeRange.LAST_30_DAYS -> "30-DAY REPLAY"
            else -> "MY LISTENING REPLAY"
        }
        canvas.drawRoundRect(RectF(PAD.toFloat(), 84f, PAD + 340f, 136f), 26f, 26f, pillPaint)
        canvas.drawText(badgeText, PAD + 26f, 119f, badgePaint)

        val headlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 72f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCCFFFFFF.toInt()
            textSize = 36f
        }
        val durationText = ListeningStatsCodec.formatDurationSummary(stats.totalListenMs)
        canvas.drawText(durationText, PAD.toFloat(), 256f, headlinePaint)
        canvas.drawText("listened across ${stats.totalPlays} plays", PAD.toFloat(), 312f, subPaint)

        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = brighten(accentColorArgb)
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val rankPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x99FFFFFF.toInt()
            textSize = 38f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rowTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 38f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rowSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xB3FFFFFF.toInt()
            textSize = 29f
        }
        val maxTextWidth = (CARD_WIDTH - PAD * 2 - 70).toFloat()

        var y = 415f
        if (stats.topTracks.isNotEmpty()) {
            canvas.drawText("TOP TRACKS", PAD.toFloat(), y, sectionPaint)
            y += 62f
            stats.topTracks.take(3).forEachIndexed { idx, track ->
                canvas.drawRoundRect(
                    RectF(PAD.toFloat(), y - 42f, (CARD_WIDTH - PAD).toFloat(), y + 54f),
                    24f, 24f, pillPaint
                )
                canvas.drawText("${idx + 1}", (PAD + 28).toFloat(), y + 12f, rankPaint)
                canvas.drawText(truncate(track.title, rowTitlePaint, maxTextWidth - 20f), (PAD + 78).toFloat(), y, rowTitlePaint)
                canvas.drawText(
                    truncate("${track.artist} • ${track.playCount} plays", rowSubPaint, maxTextWidth - 20f),
                    (PAD + 78).toFloat(),
                    y + 38f,
                    rowSubPaint
                )
                y += 120f
            }
        }

        y += 34f
        if (stats.topArtists.isNotEmpty()) {
            canvas.drawText("TOP ARTISTS", PAD.toFloat(), y, sectionPaint)
            y += 62f
            stats.topArtists.take(3).forEachIndexed { idx, artist ->
                canvas.drawRoundRect(
                    RectF(PAD.toFloat(), y - 42f, (CARD_WIDTH - PAD).toFloat(), y + 40f),
                    24f, 24f, pillPaint
                )
                canvas.drawText("${idx + 1}", (PAD + 28).toFloat(), y + 10f, rankPaint)
                canvas.drawText(truncate(artist.artist, rowTitlePaint, maxTextWidth - 180f), (PAD + 78).toFloat(), y + 4f, rowTitlePaint)
                val countStr = "${artist.playCount}×"
                val cw = rowSubPaint.measureText(countStr)
                canvas.drawText(countStr, (CARD_WIDTH - PAD - 28 - cw), y + 4f, rowSubPaint)
                y += 106f
            }
        }

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x99FFFFFF.toInt()
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("YTM Floss • On-device stats", PAD.toFloat(), (CARD_HEIGHT - 74).toFloat(), footerPaint)
        return bitmap
    }

    private fun darken(color: Int, factor: Float): Int {
        val r = (((color shr 16) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val g = (((color shr 8) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val b = ((color and 0xFF) * factor).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun brighten(color: Int): Int {
        val r = (((color shr 16) and 0xFF) + 90).coerceIn(140, 255)
        val g = (((color shr 8) and 0xFF) + 90).coerceIn(140, 255)
        val b = ((color and 0xFF) + 90).coerceIn(140, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun truncate(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }
}
