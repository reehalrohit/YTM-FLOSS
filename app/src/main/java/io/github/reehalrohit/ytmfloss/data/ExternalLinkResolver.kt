package io.github.reehalrohit.ytmfloss.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Resolves public Spotify and Apple Music track/album links into clean YouTube Music search
 * queries by reading HTML OpenGraph `<meta property="og:title">` / `<title>` tags.
 * Requires zero API keys or user sign-in.
 */
object ExternalLinkResolver {
    private val OG_TITLE_REGEX = Regex(
        pattern = """<meta[^>]+(?:property|name)\s*=\s*["'](?:og:title|twitter:title)["'][^>]+content\s*=\s*["']([^"']+)["']""",
        option = RegexOption.IGNORE_CASE
    )
    private val OG_TITLE_REV_REGEX = Regex(
        pattern = """<meta[^>]+content\s*=\s*["']([^"']+)["'][^>]+(?:property|name)\s*=\s*["'](?:og:title|twitter:title)["']""",
        option = RegexOption.IGNORE_CASE
    )
    private val HTML_TITLE_REGEX = Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE)
    private val OG_DESC_REGEX = Regex(
        pattern = """<meta[^>]+(?:property|name)\s*=\s*["']og:description["'][^>]+content\s*=\s*["']([^"']+)["']""",
        option = RegexOption.IGNORE_CASE
    )

    private val client: OkHttpClient by lazy {
        OkHttpDownloader.getInstance().sharedClient.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    suspend fun resolveToSearchQuery(url: String, provider: String): String? =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36")
                .build()
            val html = runCatching {
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) null else res.body?.string()?.take(65_536)
                }
            }.getOrElse { err ->
                if (err is CancellationException) throw err
                null
            } ?: return@withContext null
            extractQueryFromHtml(html, provider)
        }

    internal fun extractQueryFromHtml(html: String, provider: String): String? {
        val rawTitle = OG_TITLE_REGEX.find(html)?.groupValues?.get(1)
            ?: OG_TITLE_REV_REGEX.find(html)?.groupValues?.get(1)
            ?: HTML_TITLE_REGEX.find(html)?.groupValues?.get(1)
            ?: return null
        val cleanTitle = decodeBasicEntities(rawTitle)
            .replace(Regex("""\s*\|\s*Spotify.*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*-\s*song(?:\s+and\s+lyrics)?\s+by\s+""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\s*-\s*Single\s+by\s+""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\s*-\s*Album\s+by\s+""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\s+on\s+Apple\s+Music.*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*-\s*Apple\s+Music.*$""", RegexOption.IGNORE_CASE), "")
            .trim()
        if (cleanTitle.isEmpty() || cleanTitle.equals(provider, ignoreCase = true)) return null

        // For Spotify og:title that only contains the track name, append artist from og:description
        if (provider == "Spotify" && !cleanTitle.contains(" - ")) {
            val desc = OG_DESC_REGEX.find(html)?.groupValues?.get(1)?.let(::decodeBasicEntities).orEmpty()
            val artistPart = desc.substringBefore(" ·").substringBefore(" •").trim()
            if (artistPart.isNotEmpty() && !cleanTitle.contains(artistPart, ignoreCase = true) && !artistPart.startsWith("Listen to", ignoreCase = true)) {
                return "$cleanTitle $artistPart".trim()
            }
        }
        return cleanTitle.replace(Regex("\\s+"), " ").trim()
    }

    private fun decodeBasicEntities(raw: String): String = raw
        .replace("&amp;", "&")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&quot;", "\"")
        .replace("&#x27;", "'")
        .replace("&nbsp;", " ")
}
