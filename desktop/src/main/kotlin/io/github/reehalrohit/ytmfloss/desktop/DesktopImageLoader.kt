package io.github.reehalrohit.ytmfloss.desktop

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.jetbrains.skia.Image
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.util.Collections
import javax.imageio.ImageIO

data class LoadedArtwork(val bitmap: ImageBitmap, val accentRgb: Int?)

/**
 * Memory + disk cached artwork loader (~/.ytm-floss/art-cache, 25 MB max).
 * Skips slow ImageIO accent pixel scanning unless explicitly requested (e.g. dynamic colors enabled & not in Battery Saver).
 */
object DesktopImageLoader {
    private const val DEFAULT_MAX_MEMORY_ENTRIES = 96
    private const val MAX_DISK_BYTES = 25L * 1024L * 1024L
    private val diskCacheDir = File(System.getProperty("user.home"), ".ytm-floss/art-cache")

    @Volatile
    private var maxMemoryEntries = DEFAULT_MAX_MEMORY_ENTRIES

    private val cache: MutableMap<String, LoadedArtwork> = Collections.synchronizedMap(
        object : LinkedHashMap<String, LoadedArtwork>(DEFAULT_MAX_MEMORY_ENTRIES, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LoadedArtwork>?): Boolean =
                size > maxMemoryEntries
        }
    )

    fun setMemoryLimit(maxEntries: Int) {
        maxMemoryEntries = maxEntries.coerceIn(16, 160)
        synchronized(cache) {
            val it = cache.entries.iterator()
            while (cache.size > maxMemoryEntries && it.hasNext()) {
                it.next()
                it.remove()
            }
        }
    }

    fun clearMemoryCache() {
        cache.clear()
    }

    fun diskCacheSizeBytes(): Long = runCatching {
        diskCacheDir.listFiles()?.sumOf { if (it.isFile) it.length() else 0L } ?: 0L
    }.getOrDefault(0L)

    fun clearDiskCache() {
        runCatching {
            diskCacheDir.listFiles()?.forEach { it.delete() }
        }
    }

    suspend fun load(url: String?): ImageBitmap? = loadInternal(url, needAccent = false)?.bitmap

    suspend fun loadWithAccent(url: String?): LoadedArtwork? = loadInternal(url, needAccent = true)

    private suspend fun loadInternal(url: String?, needAccent: Boolean): LoadedArtwork? {
        if (url.isNullOrBlank()) return null
        val cached = cache[url]
        if (cached != null && (!needAccent || cached.accentRgb != null)) {
            return cached
        }
        return withContext(Dispatchers.IO) {
            val diskFile = diskFileFor(url)
            if (diskFile.isFile && diskFile.length() > 0L) {
                val fromDisk = runCatching {
                    val bytes = diskFile.readBytes()
                    diskFile.setLastModified(System.currentTimeMillis())
                    val bmp = Image.makeFromEncoded(bytes).toComposeImageBitmap()
                    val accent = if (needAccent) extractAccentRgb(bytes) else cached?.accentRgb
                    LoadedArtwork(bmp, accent)
                }.getOrNull()
                if (fromDisk != null) {
                    cache[url] = fromDisk
                    return@withContext fromDisk
                } else {
                    diskFile.delete()
                }
            }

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
                        val accent = if (needAccent) extractAccentRgb(bytes) else null
                        runCatching {
                            diskCacheDir.mkdirs()
                            diskFile.writeBytes(bytes)
                            pruneDiskCacheIfNeeded()
                        }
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

    private fun diskFileFor(url: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }.take(28)
        return File(diskCacheDir, "$hash.img")
    }

    private fun pruneDiskCacheIfNeeded() {
        val files = diskCacheDir.listFiles()?.filter { it.isFile } ?: return
        var total = files.sumOf { it.length() }
        if (total <= MAX_DISK_BYTES) return
        val target = (MAX_DISK_BYTES * 0.75).toLong()
        for (f in files.sortedBy { it.lastModified() }) {
            if (total <= target) break
            val len = f.length()
            if (f.delete()) total -= len
        }
    }

    private fun extractAccentRgb(bytes: ByteArray): Int = runCatching {
        val img = ImageIO.read(ByteArrayInputStream(bytes)) ?: return@runCatching 0xFF0033
        var rSum = 0L; var gSum = 0L; var bSum = 0L; var count = 0L
        val stepX = maxOf(1, img.width / 12)
        val stepY = maxOf(1, img.height / 12)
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
