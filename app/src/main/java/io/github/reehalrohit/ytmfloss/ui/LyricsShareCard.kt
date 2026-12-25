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
import android.graphics.drawable.BitmapDrawable
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import io.github.reehalrohit.ytmfloss.data.TrackItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Renders a crisp, Apple-Music-inspired lyric quote card PNG with rounded album artwork,
 * dynamic gradient backdrop, selected lyric lines, and subtle YTM Floss attribution, then
 * shares it via Android's share sheet using [FileProvider].
 */
object LyricsShareCard {
    private const val CARD_WIDTH = 1080
    private const val HORIZONTAL_PAD = 84
    private const val SHARED_SUBDIR = "shared_lyrics"

    suspend fun shareLyricQuote(
        context: Context,
        track: TrackItem,
        lines: List<String>,
        accentColorArgb: Int
    ): Boolean = withContext(Dispatchers.IO) {
        val cleanLines = lines.map { it.trim() }.filter { it.isNotEmpty() }.take(5)
        if (cleanLines.isEmpty()) return@withContext false

        val artwork = loadArtworkBitmap(context, track.thumbnailUrl)
        val bitmap = renderCardBitmap(track, cleanLines, artwork, accentColorArgb)

        val dir = File(context.cacheDir, SHARED_SUBDIR).apply { mkdirs() }
        val file = File(dir, "lyric_card.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        bitmap.recycle()

        withContext(Dispatchers.Main) {
            runCatching {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(
                        Intent.EXTRA_TEXT,
                        "\"${cleanLines.joinToString(" / ")}\" — ${track.title} by ${track.artist}"
                    )
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(shareIntent, "Share Lyric Card")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(chooser)
                true
            }.getOrDefault(false)
        }
    }

    private suspend fun loadArtworkBitmap(context: Context, url: String?): Bitmap? {
        if (url.isNullOrBlank()) return null
        return runCatching {
            val req = ImageRequest.Builder(context)
                .data(url)
                .size(256, 256)
                .allowHardware(false)
                .build()
            val result = context.imageLoader.execute(req)
            if (result is SuccessResult) (result.drawable as? BitmapDrawable)?.bitmap else null
        }.getOrNull()
    }

    private fun renderCardBitmap(
        track: TrackItem,
        lines: List<String>,
        artwork: Bitmap?,
        accentColorArgb: Int
    ): Bitmap {
        val textWidth = CARD_WIDTH - HORIZONTAL_PAD * 2
        val quotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val quoteText = lines.joinToString("\n")
        val quoteLayout = StaticLayout.Builder.obtain(quoteText, 0, quoteText.length, quotePaint, textWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(14f, 1.05f)
            .build()

        val headerHeight = 160
        val topPad = 88
        val midGap = 64
        val footerGap = 64
        val footerHeight = 56
        val bottomPad = 76
        val cardHeight = (topPad + headerHeight + midGap + quoteLayout.height + footerGap + footerHeight + bottomPad)
            .coerceIn(720, 1920)

        val bitmap = Bitmap.createBitmap(CARD_WIDTH, cardHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Rich darkened accent gradient backdrop
        val topColor = darkenColor(accentColorArgb, 0.58f)
        val bottomColor = 0xFF0A0A0D.toInt()
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, CARD_WIDTH.toFloat() * 0.4f, cardHeight.toFloat(),
                topColor, bottomColor, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(
            RectF(0f, 0f, CARD_WIDTH.toFloat(), cardHeight.toFloat()),
            48f, 48f, bgPaint
        )

        // Header: album art + title/artist
        val artSize = 128f
        val artTop = topPad.toFloat()
        val artLeft = HORIZONTAL_PAD.toFloat()
        val artRect = RectF(artLeft, artTop, artLeft + artSize, artTop + artSize)
        if (artwork != null) {
            val save = canvas.save()
            val clipPath = android.graphics.Path().apply {
                addRoundRect(artRect, 22f, 22f, android.graphics.Path.Direction.CW)
            }
            canvas.clipPath(clipPath)
            canvas.drawBitmap(artwork, null, artRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.restoreToCount(save)
        } else {
            val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }
            canvas.drawRoundRect(artRect, 22f, 22f, placeholderPaint)
        }

        val metaLeft = artLeft + artSize + 36f
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 40f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCCFFFFFF.toInt()
            textSize = 32f
        }
        val maxMetaWidth = (CARD_WIDTH - HORIZONTAL_PAD - metaLeft).coerceAtLeast(100f)
        canvas.drawText(
            truncateText(track.title, titlePaint, maxMetaWidth),
            metaLeft,
            artTop + 56f,
            titlePaint
        )
        canvas.drawText(
            truncateText(track.artist, artistPaint, maxMetaWidth),
            metaLeft,
            artTop + 104f,
            artistPaint
        )

        // Lyrics body
        canvas.save()
        canvas.translate(HORIZONTAL_PAD.toFloat(), (topPad + headerHeight + midGap).toFloat())
        quoteLayout.draw(canvas)
        canvas.restore()

        // Footer branding
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x88FFFFFF.toInt()
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(
            "YTM Floss",
            HORIZONTAL_PAD.toFloat(),
            (cardHeight - bottomPad).toFloat(),
            footerPaint
        )

        return bitmap
    }

    private fun darkenColor(color: Int, factor: Float): Int {
        val r = (((color shr 16) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val g = (((color shr 8) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val b = ((color and 0xFF) * factor).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun truncateText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }
}
