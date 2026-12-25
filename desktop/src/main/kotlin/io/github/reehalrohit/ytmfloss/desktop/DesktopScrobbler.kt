package io.github.reehalrohit.ytmfloss.desktop

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class DesktopScrobbleConfig(
    val listenBrainzEnabled: Boolean = false,
    val listenBrainzToken: String = "",
    val lastFmEnabled: Boolean = false,
    val lastFmApiKey: String = "",
    val lastFmApiSecret: String = "",
    val lastFmSessionKey: String = "",
    val pendingCount: Int = 0
)

/**
 * Local-only scrobbling manager (ListenBrainz & Last.fm) with offline retry outbox.
 * Stored separately in `~/.ytm-floss/scrobble.json` so tokens are NEVER exported in backups.
 */
class DesktopScrobbler(
    private val file: File = File(System.getProperty("user.home"), ".ytm-floss/scrobble.json")
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var config: DesktopScrobbleConfig = loadConfig()
    private val outbox: MutableList<Pair<DesktopTrack, Long>> = loadOutbox().toMutableList()

    fun currentConfig(): DesktopScrobbleConfig = config.copy(pendingCount = outbox.size)

    fun saveConfig(updated: DesktopScrobbleConfig) {
        config = updated.copy(pendingCount = outbox.size)
        persist()
    }

    fun scrobble(track: DesktopTrack) {
        if (!config.listenBrainzEnabled && !config.lastFmEnabled) return
        val ts = System.currentTimeMillis() / 1000L
        scope.launch {
            val ok = sendListen(track, ts)
            if (!ok) {
                synchronized(outbox) {
                    outbox.add(track to ts)
                    while (outbox.size > 100) outbox.removeAt(0)
                }
                persist()
            }
        }
    }

    fun flushOutbox(onDone: (sent: Int, remaining: Int) -> Unit) {
        scope.launch {
            val snapshot = synchronized(outbox) { outbox.toList() }
            var sent = 0
            val failed = mutableListOf<Pair<DesktopTrack, Long>>()
            for ((track, ts) in snapshot) {
                if (sendListen(track, ts)) sent++ else failed.add(track to ts)
            }
            synchronized(outbox) {
                outbox.clear()
                outbox.addAll(failed)
            }
            persist()
            onDone(sent, failed.size)
        }
    }

    private fun sendListen(track: DesktopTrack, epochSec: Long): Boolean {
        var anyAttempted = false
        var allOk = true
        if (config.listenBrainzEnabled && config.listenBrainzToken.isNotBlank()) {
            anyAttempted = true
            val ok = runCatching {
                val payload = JSONObject().apply {
                    put("listen_type", "single")
                    put("payload", JSONArray().put(JSONObject().apply {
                        put("listened_at", epochSec)
                        put("track_metadata", JSONObject().apply {
                            put("artist_name", track.artist)
                            put("track_name", track.title)
                        })
                    }))
                }.toString()
                val req = Request.Builder()
                    .url("https://api.listenbrainz.org/1/submit-listens")
                    .header("Authorization", "Token ${config.listenBrainzToken.trim()}")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                DesktopHttpClient.sharedClient.newCall(req).execute().use { it.isSuccessful }
            }.getOrDefault(false)
            if (!ok) allOk = false
        }
        if (config.lastFmEnabled && config.lastFmApiKey.isNotBlank() && config.lastFmApiSecret.isNotBlank() && config.lastFmSessionKey.isNotBlank()) {
            anyAttempted = true
            val ok = runCatching {
                val params = sortedMapOf(
                    "api_key" to config.lastFmApiKey.trim(),
                    "artist" to track.artist,
                    "method" to "track.scrobble",
                    "sk" to config.lastFmSessionKey.trim(),
                    "timestamp" to epochSec.toString(),
                    "track" to track.title
                )
                val sigBase = params.entries.joinToString("") { "${it.key}${it.value}" } + config.lastFmApiSecret.trim()
                val sig = MessageDigest.getInstance("MD5").digest(sigBase.toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it) }
                val form = (params + ("api_sig" to sig) + ("format" to "json"))
                    .entries.joinToString("&") { "${java.net.URLEncoder.encode(it.key, "UTF-8")}=${java.net.URLEncoder.encode(it.value, "UTF-8")}" }
                val req = Request.Builder()
                    .url("https://ws.audioscrobbler.com/2.0/")
                    .post(form.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
                    .build()
                DesktopHttpClient.sharedClient.newCall(req).execute().use { it.isSuccessful }
            }.getOrDefault(false)
            if (!ok) allOk = false
        }
        return !anyAttempted || allOk
    }

    private fun loadConfig(): DesktopScrobbleConfig = runCatching {
        if (!file.isFile) return@runCatching DesktopScrobbleConfig()
        val o = JSONObject(file.readText(Charsets.UTF_8))
        DesktopScrobbleConfig(
            listenBrainzEnabled = o.optBoolean("lbEnabled", false),
            listenBrainzToken = o.optString("lbToken", ""),
            lastFmEnabled = o.optBoolean("lfEnabled", false),
            lastFmApiKey = o.optString("lfKey", ""),
            lastFmApiSecret = o.optString("lfSecret", ""),
            lastFmSessionKey = o.optString("lfSk", "")
        )
    }.getOrDefault(DesktopScrobbleConfig())

    private fun loadOutbox(): List<Pair<DesktopTrack, Long>> = runCatching {
        if (!file.isFile) return@runCatching emptyList()
        val arr = JSONObject(file.readText(Charsets.UTF_8)).optJSONArray("outbox") ?: return@runCatching emptyList()
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(DesktopTrack(o.optString("title"), o.optString("artist"), o.optString("url")) to o.optLong("ts"))
            }
        }
    }.getOrDefault(emptyList())

    private fun persist() {
        runCatching {
            file.parentFile?.mkdirs()
            val obj = JSONObject().apply {
                put("lbEnabled", config.listenBrainzEnabled)
                put("lbToken", config.listenBrainzToken)
                put("lfEnabled", config.lastFmEnabled)
                put("lfKey", config.lastFmApiKey)
                put("lfSecret", config.lastFmApiSecret)
                put("lfSk", config.lastFmSessionKey)
                put("outbox", JSONArray().apply {
                    synchronized(outbox) {
                        outbox.forEach { (t, ts) ->
                            put(JSONObject().apply {
                                put("title", t.title)
                                put("artist", t.artist)
                                put("url", t.url)
                                put("ts", ts)
                            })
                        }
                    }
                })
            }
            file.writeText(obj.toString(2), Charsets.UTF_8)
        }
    }
}
