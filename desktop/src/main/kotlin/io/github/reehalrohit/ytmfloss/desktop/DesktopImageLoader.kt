package io.github.reehalrohit.ytmfloss.desktop

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.jetbrains.skia.Image
import java.io.ByteArrayInputStream
import java.util.Collections
import javax.imageio.ImageIO

data class LoadedArtwork(val bitmap: ImageBitmap, val accentRgb: Int)

object DesktopImageLoader {
    private const val MAX_CACHE_ENTRIES = 120
    private val cache: MutableMap<String, LoadedArtwork> = Collections.synchronizedMap(
        object : LinkedHashMap<String, LoadedArtwork>(MAX_CACHE_ENTRIES, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LoadedArtwork>?): Boolean =
                size > MAX_CACHE_ENTRIES
        }
    )

    suspend fun load(url: String?): ImageBitmap? = loadWithAccent(url)?.bitmap

    suspend fun loadWithAccent(url: String?): LoadedArtwork? {
        if (url.isNullOrBlank()) return null
        cache[url]?.let { return it }
        return withContext(Dispatchers.IO) {
            val candidates = buildList {
                add(url)
                if (url.contains("maxresdefault")) add(url.replace("maxresdefault", "hqdefault"))
                if (url.contains("sddefault")) add(url.replace("sddefault", "hqdefault"))
            }
            for (candidate in candidates) {
                val loaded = runCatching {
                    val req = Request.Builder().url(candidate).header("User-Agent", DesktopHttpClient.DESKTOP_UA).build()
                    DesktopHttpClient.sharedClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val bytes = resp.body?.bytes() ?: return@use null
                        val bmp = Image.makeFromEncoded(bytes).toComposeImageBitmap()
                        val accent = extractAccentRgb(bytes)
                        LoadedArtwork(bmp, accent)
                    }
                }.getOrNull()
                if (loaded != null) {
                    cache[url] = loaded
                    return@withContext loaded
                }
            }
            null
        }
    }

    private fun extractAccentRgb(bytes: ByteArray): Int = runCatching {
        val img = ImageIO.read(ByteArrayInputStream(bytes)) ?: return@runCatching 0xFF0033
        var rSum = 0L; var gSum = 0L; var bSum = 0L; var count = 0L
        val stepX = maxOf(1, img.width / 16)
        val stepY = maxOf(1, img.height / 16)
        var y = 0
        while (y < img.height) {
            var x = 0
            while (x < img.width) {
                val rgb = img.getRGB(x, y)
                val r = (rgb shr 16) and 0xFF
                val g = (rgb shr 8) and 0xFF
                val b = rgb and 0xFF
                val maxC = maxOf(r, g, b)
                val minC = minOf(r, g, b)
                // Prefer colorful, non-black/non-white pixels
                if (maxC > 60 && minC < 210 && (maxC - minC) > 25) {
                    rSum += r; gSum += g; bSum += b; count++
                }
                x += stepX
            }
            y += stepY
        }
        if (count == 0L) return@runCatching 0xFF0033
        val r = (rSum / count).toInt().coerceIn(70, 255)
        val g = (gSum / count).toInt().coerceIn(40, 230)
        val b = (bSum / count).toInt().coerceIn(50, 240)
        (r shl 16) or (g shl 8) or b
    }.getOrDefault(0xFF0033)
}

fun rgbToComposeColor(rgb: Int): Color = Color(
    red = ((rgb shr 16) and 0xFF) / 255f,
    green = ((rgb shr 8) and 0xFF) / 255f,
    blue = (rgb and 0xFF) / 255f,
    alpha = 1f
)
