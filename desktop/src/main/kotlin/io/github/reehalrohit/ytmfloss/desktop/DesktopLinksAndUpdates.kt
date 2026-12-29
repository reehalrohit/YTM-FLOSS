package io.github.reehalrohit.ytmfloss.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.util.UUID

sealed class DesktopLinkTarget {
    data class Track(val url: String) : DesktopLinkTarget()
    data class Artist(val url: String) : DesktopLinkTarget()
    data class ExternalSearch(val url: String) : DesktopLinkTarget()
}

object DesktopLinks {
    private val videoIdRegex = Regex("[?&]v=([A-Za-z0-9_-]{11})")
    private val shortIdRegex = Regex("youtu\\.be/([A-Za-z0-9_-]{11})")
    private val ogTitleRegex = Regex("<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val ogDescRegex = Regex("<meta[^>]+property=[\"']og:description[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)

    fun extractVideoId(url: String): String? =
        videoIdRegex.find(url)?.groupValues?.get(1) ?: shortIdRegex.find(url)?.groupValues?.get(1)

    fun parse(raw: String): DesktopLinkTarget? {
        val trimmed = raw.trim()
        val host = runCatching { URI(trimmed).host?.lowercase().orEmpty() }.getOrDefault("")
        return when {
            host.contains("open.spotify.com") || host.contains("music.apple.com") ->
                DesktopLinkTarget.ExternalSearch(trimmed)
            host.contains("youtube.com") || host.contains("youtu.be") -> when {
                trimmed.contains("/channel/") || trimmed.contains("/@") -> DesktopLinkTarget.Artist(trimmed)
                extractVideoId(trimmed) != null -> DesktopLinkTarget.Track(trimmed)
                else -> null
            }
            else -> null
        }
    }

    suspend fun resolveExternalQuery(url: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", DesktopHttpClient.DESKTOP_UA)
                .build()
            DesktopHttpClient.sharedClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val html = resp.body?.string()?.take(200_000) ?: return@use null
                val title = ogTitleRegex.find(html)?.groupValues?.get(1)?.replace("&amp;", "&")?.trim().orEmpty()
                val desc = ogDescRegex.find(html)?.groupValues?.get(1)?.replace("&amp;", "&")?.trim().orEmpty()
                when {
                    title.isNotBlank() && desc.contains("·") -> "$title ${desc.substringBefore("·").trim()}"
                    title.isNotBlank() -> title
                    else -> null
                }
            }
        }.getOrNull()
    }
}

object DesktopUpdateChecker {
    const val CURRENT_VERSION = "1.9.16"
    private val requiredUpdateFile = File(System.getProperty("user.home"), ".ytm-floss/required-update.json")

    fun isNewer(remoteVersion: String, currentVersion: String): Boolean {
        val r = remoteVersion.removePrefix("desktop-v").removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
        val c = currentVersion.removePrefix("desktop-v").removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
        val len = maxOf(r.size, c.size)
        for (i in 0 until len) {
            val rv = r.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }

    fun encodeRequiredUpdate(info: DesktopUpdateInfo): String = JSONObject().apply {
        put("version", info.version.removePrefix("desktop-v").removePrefix("v"))
        put("tagName", info.tagName)
        put("releaseUrl", info.releaseUrl)
        put("notes", info.notes)
        if (!info.windowsInstallerUrl.isNullOrBlank()) {
            put("windowsInstallerUrl", info.windowsInstallerUrl)
        }
    }.toString(2)

    fun decodeRequiredUpdate(rawJson: String?, currentVersion: String): DesktopUpdateInfo? {
        if (rawJson.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(rawJson)
            val version = obj.optString("version", "").removePrefix("desktop-v").removePrefix("v").trim()
            if (version.isEmpty() || !isNewer(version, currentVersion)) return@runCatching null
            DesktopUpdateInfo(
                version = version,
                tagName = obj.optString("tagName", "v$version").ifBlank { "v$version" },
                releaseUrl = obj.optString("releaseUrl", "https://github.com/reehalrohit/YTM-FLOSS/releases/tag/v$version")
                    .ifBlank { "https://github.com/reehalrohit/YTM-FLOSS/releases/tag/v$version" },
                notes = obj.optString("notes", ""),
                windowsInstallerUrl = obj.optString("windowsInstallerUrl", "").takeIf { it.isNotBlank() }
            )
        }.getOrNull()
    }

    fun loadPersistedRequiredUpdate(currentVersion: String = CURRENT_VERSION): DesktopUpdateInfo? = runCatching {
        if (!requiredUpdateFile.isFile) return@runCatching null
        val decoded = decodeRequiredUpdate(requiredUpdateFile.readText(Charsets.UTF_8), currentVersion)
        if (decoded == null) {
            runCatching { requiredUpdateFile.delete() }
        }
        decoded
    }.getOrNull()

    private fun savePersistedRequiredUpdate(info: DesktopUpdateInfo) {
        runCatching {
            requiredUpdateFile.parentFile?.mkdirs()
            requiredUpdateFile.writeText(encodeRequiredUpdate(info), Charsets.UTF_8)
        }
    }

    private fun clearPersistedRequiredUpdate() {
        runCatching { if (requiredUpdateFile.exists()) requiredUpdateFile.delete() }
    }

    suspend fun checkLatestResult(currentVersion: String = CURRENT_VERSION): Result<DesktopUpdateInfo?> =
        withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url("https://api.github.com/repos/reehalrohit/YTM-FLOSS/releases?per_page=10")
                    .header("User-Agent", "YTM-Floss-Desktop/$currentVersion")
                    .header("Accept", "application/vnd.github+json")
                    .build()
                DesktopHttpClient.sharedClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(java.io.IOException("GitHub API returned HTTP ${resp.code}"))
                    }
                    val arr = JSONArray(resp.body?.string() ?: return@withContext Result.failure(java.io.IOException("Empty response")))
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) continue
                        val tag = obj.optString("tag_name", "")
                        if (!isNewer(tag, currentVersion)) continue
                        val assets = obj.optJSONArray("assets")
                        var winUrl: String? = null
                        if (assets != null) {
                            for (j in 0 until assets.length()) {
                                val a = assets.optJSONObject(j) ?: continue
                                if (a.optString("name", "").endsWith(".exe", ignoreCase = true)) {
                                    winUrl = a.optString("browser_download_url", "").takeIf { it.isNotBlank() }
                                    break
                                }
                            }
                        }
                        if (winUrl != null || tag.startsWith("desktop-v")) {
                            val info = DesktopUpdateInfo(
                                version = tag.removePrefix("desktop-v").removePrefix("v"),
                                tagName = tag,
                                releaseUrl = obj.optString("html_url", "https://github.com/reehalrohit/YTM-FLOSS/releases"),
                                notes = obj.optString("body", ""),
                                windowsInstallerUrl = winUrl
                            )
                            savePersistedRequiredUpdate(info)
                            return@withContext Result.success(info)
                        }
                    }
                    clearPersistedRequiredUpdate()
                    Result.success(null)
                }
            } catch (err: Throwable) {
                Result.failure(err)
            }
        }

    suspend fun checkLatest(currentVersion: String = CURRENT_VERSION): DesktopUpdateInfo? =
        checkLatestResult(currentVersion).getOrElse { loadPersistedRequiredUpdate(currentVersion) }
}

object DesktopCrashStore {
    private val file = File(System.getProperty("user.home"), ".ytm-floss/crashes.json")
    private val redactRegex = Regex("(SAPISID|SID|COOKIE|token|password|apikey)=[^;&\\s]+", RegexOption.IGNORE_CASE)

    fun redact(text: String): String = redactRegex.replace(text) { "${it.groupValues[1]}=[REDACTED]" }

    fun installHandler() {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { record(thread.name, throwable) }
            prev?.uncaughtException(thread, throwable)
        }
    }

    fun record(threadName: String, throwable: Throwable) {
        val list = load().toMutableList()
        val entry = DesktopCrashReport(
            id = UUID.randomUUID().toString(),
            timestampMs = System.currentTimeMillis(),
            threadName = threadName,
            summary = redact("${throwable::class.simpleName}: ${throwable.message.orEmpty()}"),
            stackTrace = redact(throwable.stackTraceToString().take(8000))
        )
        list.add(0, entry)
        save(list.take(20))
    }

    fun load(): List<DesktopCrashReport> = runCatching {
        if (!file.isFile) return@runCatching emptyList()
        val arr = JSONArray(file.readText(Charsets.UTF_8))
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    DesktopCrashReport(
                        id = o.optString("id", ""),
                        timestampMs = o.optLong("timestampMs", 0L),
                        threadName = o.optString("threadName", "main"),
                        summary = o.optString("summary", ""),
                        stackTrace = o.optString("stackTrace", "")
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun clear() {
        runCatching { if (file.exists()) file.delete() }
    }

    private fun save(list: List<DesktopCrashReport>) {
        file.parentFile?.mkdirs()
        val arr = JSONArray().apply {
            list.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id)
                    put("timestampMs", r.timestampMs)
                    put("threadName", r.threadName)
                    put("summary", r.summary)
                    put("stackTrace", r.stackTrace)
                })
            }
        }
        file.writeText(arr.toString(2), Charsets.UTF_8)
    }
}
