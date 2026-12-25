package io.github.reehalrohit.ytmfloss.desktop

import java.awt.Color
import java.awt.Font
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * Pure-JVM Java2D PNG renderers for shareable Lyric Quote cards and Listening Stats ("Mini Wrapped")
 * cards on Windows, Linux, and macOS.
 */
object DesktopShareCards {
    fun saveStatsCard(stats: DesktopStatsSummary, accentRgb: Int, outputFile: File): Boolean = runCatching {
        val w = 1080
        val h = 1280
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

        val top = darken(Color(accentRgb), 0.55f)
        val bot = Color(0x09, 0x09, 0x0D)
        g.paint = GradientPaint(0f, 0f, top, w.toFloat(), h.toFloat(), bot)
        g.fill(RoundRectangle2D.Float(0f, 0f, w.toFloat(), h.toFloat(), 52f, 52f))

        g.color = Color(255, 255, 255, 42)
        g.fill(RoundRectangle2D.Float(84f, 84f, 310f, 50f, 25f, 25f))
        g.color = Color.WHITE
        g.font = Font("SansSerif", Font.BOLD, 22)
        g.drawString("MY LISTENING RECAP", 112, 117)

        g.font = Font("SansSerif", Font.BOLD, 68)
        g.drawString(DesktopFormat.durationSummary(stats.totalListenMs), 84, 240)
        g.color = Color(255, 255, 255, 200)
        g.font = Font("SansSerif", Font.PLAIN, 32)
        g.drawString("listened across ${stats.totalPlays} plays", 84, 294)

        var y = 390
        if (stats.topTracks.isNotEmpty()) {
            g.color = Color(255, 110, 130)
            g.font = Font("SansSerif", Font.BOLD, 24)
            g.drawString("TOP TRACKS", 84, y)
            y += 42
            stats.topTracks.take(4).forEachIndexed { idx, t ->
                g.color = Color(255, 255, 255, 28)
                g.fill(RoundRectangle2D.Float(84f, y.toFloat(), (w - 168).toFloat(), 88f, 22f, 22f))
                g.color = Color(255, 255, 255, 170)
                g.font = Font("SansSerif", Font.BOLD, 30)
                g.drawString("${idx + 1}", 112, y + 54)
                g.color = Color.WHITE
                g.font = Font("SansSerif", Font.BOLD, 28)
                g.drawString(t.title.take(38), 160, y + 40)
                g.color = Color(255, 255, 255, 175)
                g.font = Font("SansSerif", Font.PLAIN, 22)
                g.drawString("${t.artist.take(32)} • ${t.playCount} plays", 160, y + 70)
                y += 104
            }
        }
        y += 28
        if (stats.topArtists.isNotEmpty()) {
            g.color = Color(255, 110, 130)
            g.font = Font("SansSerif", Font.BOLD, 24)
            g.drawString("TOP ARTISTS", 84, y)
            y += 42
            stats.topArtists.take(4).forEachIndexed { idx, a ->
                g.color = Color(255, 255, 255, 28)
                g.fill(RoundRectangle2D.Float(84f, y.toFloat(), (w - 168).toFloat(), 72f, 20f, 20f))
                g.color = Color.WHITE
                g.font = Font("SansSerif", Font.BOLD, 26)
                g.drawString("${idx + 1}.  ${a.artist.take(34)}", 112, y + 45)
                g.color = Color(255, 255, 255, 175)
                g.font = Font("SansSerif", Font.PLAIN, 24)
                val label = "${a.playCount}x"
                val lw = g.fontMetrics.stringWidth(label)
                g.drawString(label, w - 112 - lw, y + 45)
                y += 88
            }
        }
        g.color = Color(255, 255, 255, 150)
        g.font = Font("SansSerif", Font.BOLD, 24)
        g.drawString("YTM Floss Desktop • On-device stats", 84, h - 68)
        g.dispose()
        outputFile.parentFile?.mkdirs()
        ImageIO.write(img, "png", outputFile)
    }.getOrDefault(false)

    fun saveLyricCard(track: DesktopTrack, lines: List<String>, accentRgb: Int, outputFile: File): Boolean = runCatching {
        val clean = lines.map { it.trim() }.filter { it.isNotEmpty() }.take(5)
        if (clean.isEmpty()) return@runCatching false
        val w = 1080
        val h = (420 + clean.size * 78).coerceIn(680, 1400)
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.paint = GradientPaint(0f, 0f, darken(Color(accentRgb), 0.58f), w.toFloat(), h.toFloat(), Color(10, 10, 13))
        g.fill(RoundRectangle2D.Float(0f, 0f, w.toFloat(), h.toFloat(), 48f, 48f))

        g.color = Color.WHITE
        g.font = Font("SansSerif", Font.BOLD, 34)
        g.drawString(track.title.take(36), 84, 128)
        g.color = Color(255, 255, 255, 190)
        g.font = Font("SansSerif", Font.PLAIN, 26)
        g.drawString(track.artist.take(40), 84, 170)

        g.color = Color.WHITE
        g.font = Font("SansSerif", Font.BOLD, 42)
        var y = 278
        clean.forEach { line ->
            g.drawString(line.take(44), 84, y)
            y += 74
        }

        g.color = Color(255, 255, 255, 145)
        g.font = Font("SansSerif", Font.BOLD, 24)
        g.drawString("YTM Floss Desktop", 84, h - 68)
        g.dispose()
        outputFile.parentFile?.mkdirs()
        ImageIO.write(img, "png", outputFile)
    }.getOrDefault(false)

    private fun darken(c: Color, factor: Float): Color = Color(
        (c.red * factor).toInt().coerceIn(0, 255),
        (c.green * factor).toInt().coerceIn(0, 255),
        (c.blue * factor).toInt().coerceIn(0, 255)
    )
}
