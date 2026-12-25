package io.github.reehalrohit.ytmfloss.desktop

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit

data class StreamClientHeaders(
    val userAgent: String,
    val origin: String? = null,
    val referer: String? = null
)

/**
 * Shared OkHttp client, NewPipeExtractor Downloader, and YouTube `c=`-matched stream header
 * resolver for YTM Floss Desktop.
 */
object DesktopHttpClient {
    const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"
    const val ANDROID_UA =
        "com.google.android.youtube/19.29.37 (Linux; U; Android 14) gzip"
    const val IOS_UA =
        "com.google.ios.youtube/19.29.1 (iPhone16,2; U; CPU iOS 17_5_1 like Mac OS X)"
    const val TV_UA =
        "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version"
    const val VISIONOS_UA =
        "com.google.visionos.youtube/1.0.0"

    private val httpCacheDir by lazy {
        java.io.File(System.getProperty("user.home"), ".ytm-floss/http-cache").apply { mkdirs() }
    }

    val sharedClient: OkHttpClient by lazy {
        val dispatcher = okhttp3.Dispatcher().apply {
            maxRequests = 24
            maxRequestsPerHost = 6
        }
        val pool = okhttp3.ConnectionPool(8, 2, TimeUnit.MINUTES)
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(pool)
            .cache(okhttp3.Cache(httpCacheDir, 16L * 1024L * 1024L))
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .build()
    }

    val newPipeDownloader: Downloader by lazy {
        object : Downloader() {
            override fun execute(request: Request): Response {
                val url = request.url()
                val reqBuilder = okhttp3.Request.Builder()
                    .url(url)
                    .header("User-Agent", DESKTOP_UA)

                request.headers().forEach { (key, values) ->
                    if (values.isNotEmpty()) {
                        reqBuilder.removeHeader(key)
                        values.forEach { v -> reqBuilder.addHeader(key, v) }
                    }
                }
                val body = request.dataToSend()?.toRequestBody("application/octet-stream".toMediaTypeOrNull())
                reqBuilder.method(request.httpMethod(), body)

                sharedClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.code == 429) {
                        throw ReCaptchaException("reCaptcha Challenge requested", url)
                    }
                    val respBody = resp.body?.string()
                    val latestUrl = resp.request.url.toString()
                    return Response(
                        resp.code,
                        resp.message,
                        resp.headers.toMultimap(),
                        respBody,
                        latestUrl
                    )
                }
            }
        }
    }

    fun resolveStreamHeaders(streamUrl: String): StreamClientHeaders {
        val clientParam = runCatching {
            val query = URI(streamUrl).rawQuery ?: return@runCatching null
            query.split("&")
                .firstOrNull { it.startsWith("c=") }
                ?.substringAfter("c=")
                ?.uppercase(Locale.US)
        }.getOrNull()

        return when (clientParam) {
            "ANDROID", "ANDROID_MUSIC", "ANDROID_VR", "ANDROID_TESTSUITE" ->
                StreamClientHeaders(userAgent = ANDROID_UA)
            "IOS", "IOS_MUSIC" ->
                StreamClientHeaders(userAgent = IOS_UA)
            "TVHTML5", "TVHTML5_SIMPLY_EMBEDDED_PLAYER" ->
                StreamClientHeaders(userAgent = TV_UA, origin = "https://www.youtube.com", referer = "https://www.youtube.com/")
            "VISIONOS" ->
                StreamClientHeaders(userAgent = VISIONOS_UA)
            "WEB_REMIX" ->
                StreamClientHeaders(userAgent = DESKTOP_UA, origin = "https://music.youtube.com", referer = "https://music.youtube.com/")
            else ->
                StreamClientHeaders(userAgent = DESKTOP_UA, origin = "https://www.youtube.com", referer = "https://www.youtube.com/")
        }
    }
}
