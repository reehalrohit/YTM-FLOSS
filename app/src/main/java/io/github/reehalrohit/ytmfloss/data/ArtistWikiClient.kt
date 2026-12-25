package io.github.reehalrohit.ytmfloss.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Lightweight Wikipedia REST summary fetcher for Artist Info pages (inspired by Yigder/Prism).
 * Uses an in-memory TTL cache so repeated opens are instant and offline failures stay silent.
 */
object ArtistWikiClient {
    private val cache = TtlLruCache<String, String>(
        maxEntries = 32,
        ttlMs = 30 * 60 * 1000L
    )

    private val client: OkHttpClient by lazy {
        OkHttpDownloader.getInstance().sharedClient.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    fun parseSummaryExtract(jsonBody: String): String? {
        val obj = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return null
        val type = obj.optString("type", "")
        if (type.equals("disambiguation", ignoreCase = true)) return null
        val extract = obj.optString("extract", "").trim()
        return extract.takeIf { it.length >= 40 }
    }

    suspend fun fetchBio(artistName: String): String? = withContext(Dispatchers.IO) {
        val clean = artistName.trim().removeSuffix(" - Topic").trim()
        if (clean.length < 2) return@withContext null
        cache.get(clean.lowercase())?.let { return@withContext it }

        val encoded = URLEncoder.encode(clean.replace(' ', '_'), "UTF-8")
        val url = "https://en.wikipedia.org/api/rest_v1/page/summary/$encoded"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "YTM-Floss/1.8 (https://github.com/reehalrohit/YTM-FLOSS)")
            .build()

        val bio = runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                parseSummaryExtract(resp.body?.string().orEmpty())
            }
        }.getOrNull()

        if (bio != null) {
            cache.put(clean.lowercase(), bio)
        }
        bio
    }
}
