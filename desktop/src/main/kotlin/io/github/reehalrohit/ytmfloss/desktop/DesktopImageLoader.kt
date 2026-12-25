package io.github.reehalrohit.ytmfloss.desktop

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.jetbrains.skia.Image
import java.util.Collections

/**
 * Tiny LRU-cached OkHttp + Skia image loader for desktop album artwork and artist avatars.
 */
object DesktopImageLoader {
    private const val MAX_CACHE_ENTRIES = 120
    private val cache: MutableMap<String, ImageBitmap> = Collections.synchronizedMap(
        object : LinkedHashMap<String, ImageBitmap>(MAX_CACHE_ENTRIES, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean =
                size > MAX_CACHE_ENTRIES
        }
    )

    suspend fun load(url: String?): ImageBitmap? {
        if (url.isNullOrBlank()) return null
        cache[url]?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", DesktopHttpClient.DESKTOP_UA)
                    .build()
                DesktopHttpClient.sharedClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val bytes = resp.body?.bytes() ?: return@use null
                    val bitmap = Image.makeFromEncoded(bytes).toComposeImageBitmap()
                    cache[url] = bitmap
                    bitmap
                }
            }.getOrNull()
        }
    }
}
