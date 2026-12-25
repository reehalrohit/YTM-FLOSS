package io.github.reehalrohit.ytmfloss.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * On-demand lyrics translator inspired by Yigder/Prism.
 * Only sends text when the user explicitly taps Translate; never runs automatically.
 */
object LyricsTranslator {
    private val client: OkHttpClient by lazy {
        OkHttpDownloader.getInstance().sharedClient.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private val cache = TtlLruCache<String, String>(
        maxEntries = 32,
        ttlMs = 30 * 60 * 1000L
    )

    fun parseTranslateResponse(rawJson: String): String? = runCatching {
        val outer = JSONArray(rawJson)
        val segments = outer.optJSONArray(0) ?: return@runCatching null
        buildString {
            for (i in 0 until segments.length()) {
                val seg = segments.optJSONArray(i) ?: continue
                append(seg.optString(0, ""))
            }
        }.trim().takeIf { it.isNotEmpty() }
    }.getOrNull()

    suspend fun translateLines(
        lines: List<String>,
        targetLang: String = Locale.getDefault().language.ifBlank { "en" }
    ): List<String>? = withContext(Dispatchers.IO) {
        if (lines.isEmpty()) return@withContext emptyList()
        val joined = lines.joinToString("\n")
        val cacheKey = "$targetLang:${joined.hashCode()}:${joined.length}"
        val cached = cache.get(cacheKey)
        if (cached != null) {
            return@withContext cached.split("\n")
        }

        val url = "https://translate.googleapis.com/translate_a/single".toHttpUrl().newBuilder()
            .addQueryParameter("client", "gtx")
            .addQueryParameter("sl", "auto")
            .addQueryParameter("tl", targetLang)
            .addQueryParameter("dt", "t")
            .addQueryParameter("q", joined)
            .build()

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "YTM-Floss/1.8")
            .build()

        val translated = runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                parseTranslateResponse(resp.body?.string().orEmpty())
            }
        }.getOrNull() ?: return@withContext null

        cache.put(cacheKey, translated)
        val split = translated.split("\n")
        if (split.size == lines.size) split else lines.indices.map { split.getOrElse(it) { "" } }
    }
}
