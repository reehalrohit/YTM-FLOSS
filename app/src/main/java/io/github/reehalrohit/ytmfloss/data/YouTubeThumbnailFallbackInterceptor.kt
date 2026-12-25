package io.github.reehalrohit.ytmfloss.data

import coil.intercept.Interceptor
import coil.network.HttpException
import coil.request.ErrorResult
import coil.request.ImageResult
import java.util.concurrent.ConcurrentHashMap

/**
 * Pure-Kotlin URL fallback resolver for YouTube thumbnails.
 * High-resolution variants (`maxresdefault`, `sddefault`, `hq720`) return HTTP 404 on older or
 * low-resolution uploads; falling back to `hqdefault.jpg` prevents blank covers in the player,
 * artist pages, and widget.
 */
object YouTubeThumbnailFallback {
    private val HIGH_RES_PATTERN = Regex(
        pattern = "^(https?://(?:i|i[0-9]|img)\\.ytimg\\.com/vi(?:_webp)?/[A-Za-z0-9_-]{6,}/)(maxresdefault|sddefault|hq720)\\.(jpg|webp)(\\?.*)?$",
        option = RegexOption.IGNORE_CASE
    )
    private val HQ_PATTERN = Regex(
        pattern = "^(https?://(?:i|i[0-9]|img)\\.ytimg\\.com/vi(?:_webp)?/[A-Za-z0-9_-]{6,}/)hqdefault\\.(jpg|webp)(\\?.*)?$",
        option = RegexOption.IGNORE_CASE
    )

    fun resolveFallback(url: String): String? {
        val trimmed = url.trim()
        HIGH_RES_PATTERN.matchEntire(trimmed)?.let { match ->
            return "${match.groupValues[1]}hqdefault.${match.groupValues[3]}"
        }
        HQ_PATTERN.matchEntire(trimmed)?.let { match ->
            return "${match.groupValues[1]}mqdefault.${match.groupValues[2]}"
        }
        return null
    }
}

/**
 * Coil [Interceptor] that chains fallback variants (`hqdefault` -> `mqdefault`) when YouTube
 * returns 404 for larger thumbnail sizes, caching missing URLs in a bounded set.
 */
class YouTubeThumbnailFallbackInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val url = request.data as? String ?: return chain.proceed(request)
        var currentUrl = url
        var lastResult: ImageResult? = null
        var depth = 0
        while (depth < 3) {
            val fallback = YouTubeThumbnailFallback.resolveFallback(currentUrl)
            if (currentUrl !in missingUrls) {
                val result = chain.proceed(
                    if (currentUrl == url) request else request.newBuilder().data(currentUrl).build()
                )
                if (result !is ErrorResult) return result
                lastResult = result
                val code = (result.throwable as? HttpException)?.response?.code
                if (code == 404) {
                    rememberMissing(currentUrl)
                } else {
                    return result
                }
            }
            if (fallback == null) {
                return lastResult ?: chain.proceed(
                    if (currentUrl == url) request else request.newBuilder().data(currentUrl).build()
                )
            }
            currentUrl = fallback
            depth++
        }
        return lastResult ?: chain.proceed(request.newBuilder().data(currentUrl).build())
    }

    private companion object {
        private const val MAX_MISSING_CACHE = 256
        val missingUrls: MutableSet<String> = ConcurrentHashMap.newKeySet()

        fun rememberMissing(url: String) {
            if (missingUrls.size >= MAX_MISSING_CACHE) {
                missingUrls.clear()
            }
            missingUrls.add(url)
        }
    }
}
