package io.github.reehalrohit.ytmfloss.desktop

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import okhttp3.Request
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Lightweight loopback HTTP proxy on `127.0.0.1:0` so JavaFX MediaPlayer can play authenticated /
 * header-sensitive `googlevideo.com` audio streams with full HTTP `Range` seeking and zero 403s.
 */
class DesktopStreamProxy {
    private data class Entry(val targetUrl: String, val contentType: String)

    private val entries = ConcurrentHashMap<String, Entry>()
    private val executor = Executors.newCachedThreadPool { r ->
        Thread(r, "ytm-stream-proxy").apply { isDaemon = true }
    }
    private var server: HttpServer? = null
    private var port: Int = 0

    @Synchronized
    fun ensureStarted(): Int {
        if (server != null) return port
        val http = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        http.executor = executor
        http.createContext("/stream/") { exchange -> handle(exchange) }
        http.start()
        server = http
        port = http.address.port
        return port
    }

    fun register(targetUrl: String, extension: String = "m4a", contentType: String = "audio/mp4"): String {
        val localPort = ensureStarted()
        if (entries.size > 12) {
            entries.clear()
        }
        val token = UUID.randomUUID().toString().replace("-", "")
        entries[token] = Entry(targetUrl = targetUrl, contentType = contentType)
        val safeExt = extension.filter { it.isLetterOrDigit() }.ifBlank { "m4a" }
        return "http://127.0.0.1:$localPort/stream/$token.$safeExt"
    }

    private fun handle(exchange: HttpExchange) {
        try {
            val path = exchange.requestURI.path.substringAfter("/stream/", "")
            val token = path.substringBefore(".")
            val entry = entries[token]
            if (entry == null) {
                exchange.sendResponseHeaders(404, -1)
                return
            }

            val headers = DesktopHttpClient.resolveStreamHeaders(entry.targetUrl)
            val rangeHeader = exchange.requestHeaders.getFirst("Range")
            val isHead = exchange.requestMethod.equals("HEAD", ignoreCase = true)

            val reqBuilder = Request.Builder()
                .url(entry.targetUrl)
                .header("User-Agent", headers.userAgent)
            headers.origin?.let { reqBuilder.header("Origin", it) }
            headers.referer?.let { reqBuilder.header("Referer", it) }
            if (!rangeHeader.isNullOrBlank()) {
                reqBuilder.header("Range", rangeHeader)
            }
            if (isHead) {
                reqBuilder.head()
            }

            DesktopHttpClient.sharedClient.newCall(reqBuilder.build()).execute().use { upstream ->
                val status = upstream.code
                val respHeaders = exchange.responseHeaders
                respHeaders.set("Accept-Ranges", "bytes")
                respHeaders.set(
                    "Content-Type",
                    upstream.header("Content-Type")?.takeIf { it.isNotBlank() } ?: entry.contentType
                )
                upstream.header("Content-Range")?.let { respHeaders.set("Content-Range", it) }
                val contentLength = upstream.header("Content-Length")?.toLongOrNull() ?: -1L

                if (isHead) {
                    if (contentLength >= 0L) respHeaders.set("Content-Length", contentLength.toString())
                    exchange.sendResponseHeaders(if (status in 200..299) 200 else status, -1)
                    return
                }

                val responseLength = if (contentLength > 0L) contentLength else 0L
                exchange.sendResponseHeaders(status, responseLength)
                val body = upstream.body ?: return
                exchange.responseBody.use { out ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                        }
                        out.flush()
                    }
                }
            }
        } catch (_: IOException) {
            // Expected when JavaFX cancels/closes an in-flight Range connection during seek or skip
        } catch (_: Throwable) {
            runCatching { exchange.sendResponseHeaders(502, -1) }
        } finally {
            runCatching { exchange.close() }
        }
    }

    @Synchronized
    fun stop() {
        runCatching { server?.stop(0) }
        server = null
        entries.clear()
        executor.shutdownNow()
    }
}
