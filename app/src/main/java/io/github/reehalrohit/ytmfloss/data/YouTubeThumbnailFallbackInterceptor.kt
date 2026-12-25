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

    fun resolveFallback(url: String): String? {
        val match = HIGH_RES_PATTERN.matchEntire(url.trim()) ?: return null
        val prefix = match.groupValues[1]
        val ext = match.groupValues[3]
        return "${prefix}hqdefault.$ext"
    }
}

/**
 * Coil [Interceptor] that falls back to `hqdefault` when YouTube returns 404 for larger
 * thumbnail variants, remembering missing URLs in memory for the current process.
 */
class YouTubeThumbnailFallbackInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val url = request.data as? String ?: return chain.proceed(request)
        val fallback = YouTubeThumbnailFallback.resolveFallback(url) ?: return chain.proceed(request)
        if (url !in missingUrls) {
            val result = chain.proceed(request)
            if (result !is ErrorResult) return result
            val code = (result.throwable as? HttpException)?.response?.code
            if (code == 404) {
                missingUrls.add(url)
            }
        }
        return chain.proceed(request.newBuilder().data(fallback).build())
    }

    private companion object {
        val missingUrls: MutableSet<String> = ConcurrentHashMap.newKeySet()
    }
}
