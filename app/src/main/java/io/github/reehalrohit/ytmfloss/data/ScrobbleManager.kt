package io.github.reehalrohit.ytmfloss.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.security.MessageDigest
import java.util.TreeMap
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class ScrobbleTarget {
    LISTENBRAINZ,
    LASTFM
}

data class PendingScrobble(
    val id: String,
    val target: ScrobbleTarget,
    val artist: String,
    val title: String,
    val durationSeconds: Int,
    val listenedAtSec: Long,
    val attempts: Int = 0,
    val nextRetryAtMs: Long = 0L
)

data class ScrobbleStatusState(
    val listenBrainzEnabled: Boolean = false,
    val hasListenBrainzToken: Boolean = false,
    val lastFmEnabled: Boolean = false,
    val hasLastFmSession: Boolean = false,
    val lastFmUsername: String = "",
    val pendingCount: Int = 0,
    val lastStatus: String = ""
)

/**
 * Pure-Kotlin JSON outbox codec, retry classifier, and Last.fm signature helper.
 */
object ScrobbleCodec {
    const val HTTP_TRANSPORT_FAILURE = -1
    const val MAX_OUTBOX_ITEMS = 100
    const val MAX_ATTEMPTS = 8

    fun isRetryableStatus(httpCode: Int): Boolean =
        httpCode == HTTP_TRANSPORT_FAILURE || httpCode == 429 || httpCode >= 500

    fun isPermanentAuthError(httpCode: Int): Boolean =
        httpCode == 401 || httpCode == 403

    fun nextBackoffMs(attempts: Int): Long {
        val capped = attempts.coerceIn(0, 6)
        return (30_000L shl capped).coerceAtMost(30 * 60_000L)
    }

    fun buildListenBrainzPayload(
        listenType: String,
        artist: String,
        title: String,
        durationSeconds: Int,
        listenedAtSec: Long? = null
    ): String {
        val meta = JSONObject().apply {
            put("artist_name", artist.trim().ifBlank { "Unknown Artist" })
            put("track_name", title.trim().ifBlank { "Unknown Title" })
            if (durationSeconds > 0) {
                put("additional_info", JSONObject().apply {
                    put("duration", durationSeconds)
                    put("submission_client", "YTM Floss")
                })
            }
        }
        val entry = JSONObject().apply {
            if (listenedAtSec != null) put("listened_at", listenedAtSec)
            put("track_metadata", meta)
        }
        return JSONObject().apply {
            put("listen_type", listenType)
            put("payload", JSONArray().put(entry))
        }.toString()
    }

    fun buildLastFmSignature(params: Map<String, String>, apiSecret: String): String {
        val sorted = TreeMap<String, String>()
        params.forEach { (k, v) ->
            if (k != "format" && k != "callback") sorted[k] = v
        }
        val raw = buildString {
            sorted.forEach { (k, v) -> append(k).append(v) }
            append(apiSecret)
        }
        val md5 = MessageDigest.getInstance("MD5").digest(raw.toByteArray(Charsets.UTF_8))
        return md5.joinToString("") { "%02x".format(it) }
    }

    fun encodeOutbox(items: List<PendingScrobble>): String {
        val arr = JSONArray()
        items.takeLast(MAX_OUTBOX_ITEMS).forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("target", s.target.name)
                    put("artist", s.artist)
                    put("title", s.title)
                    put("durationSeconds", s.durationSeconds)
                    put("listenedAtSec", s.listenedAtSec)
                    put("attempts", s.attempts)
                    put("nextRetryAtMs", s.nextRetryAtMs)
                }
            )
        }
        return arr.toString()
    }

    fun decodeOutbox(raw: String): List<PendingScrobble> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val targetName = obj.optString("target", "")
                    val target = ScrobbleTarget.entries.firstOrNull { it.name == targetName } ?: continue
                    val artist = obj.optString("artist", "").trim()
                    val title = obj.optString("title", "").trim()
                    if (title.isEmpty()) continue
                    add(
                        PendingScrobble(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            target = target,
                            artist = artist.ifBlank { "Unknown Artist" },
                            title = title,
                            durationSeconds = obj.optInt("durationSeconds", 0).coerceAtLeast(0),
                            listenedAtSec = obj.optLong("listenedAtSec", 0L),
                            attempts = obj.optInt("attempts", 0).coerceAtLeast(0),
                            nextRetryAtMs = obj.optLong("nextRetryAtMs", 0L)
                        )
                    )
                }
            }.takeLast(MAX_OUTBOX_ITEMS)
        }.getOrDefault(emptyList())
    }
}

/**
 * On-device encrypted scrobbler supporting ListenBrainz (user token) and Last.fm (user-supplied
 * API key/secret + session key). Tokens are stored with Android Keystore AES-256-GCM and are never
 * exported in backups or logged. Failed listens persist in a durable retry outbox.
 */
class ScrobbleManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client: OkHttpClient by lazy {
        OkHttpDownloader.getInstance().sharedClient.newBuilder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private val _status = MutableStateFlow(readStatus())
    val status: StateFlow<ScrobbleStatusState> = _status.asStateFlow()

    @Volatile
    private var lastTrackUrl: String? = null
    @Volatile
    private var lastTrackStartedSec: Long = 0L
    @Volatile
    private var lastTrackScrobbled: Boolean = false

    private fun readOutbox(): List<PendingScrobble> =
        ScrobbleCodec.decodeOutbox(prefs.getString(KEY_OUTBOX, "").orEmpty())

    private fun writeOutbox(items: List<PendingScrobble>) {
        prefs.edit { putString(KEY_OUTBOX, ScrobbleCodec.encodeOutbox(items)) }
        refreshStatus()
    }

    private fun readStatus(): ScrobbleStatusState = ScrobbleStatusState(
        listenBrainzEnabled = prefs.getBoolean(KEY_LB_ENABLED, false),
        hasListenBrainzToken = !getListenBrainzToken().isNullOrBlank(),
        lastFmEnabled = prefs.getBoolean(KEY_LFM_ENABLED, false),
        hasLastFmSession = !getLastFmSessionKey().isNullOrBlank() &&
            !getLastFmApiKey().isNullOrBlank() &&
            !getLastFmApiSecret().isNullOrBlank(),
        lastFmUsername = prefs.getString(KEY_LFM_USER, "").orEmpty(),
        pendingCount = readOutbox().size,
        lastStatus = prefs.getString(KEY_LAST_STATUS, "").orEmpty()
    )

    private fun refreshStatus(note: String? = null) {
        if (note != null) prefs.edit { putString(KEY_LAST_STATUS, note) }
        _status.value = readStatus()
    }

    private fun getListenBrainzToken(): String? = decryptPref(KEY_LB_TOKEN_ENC)
    private fun getLastFmApiKey(): String? = decryptPref(KEY_LFM_API_KEY_ENC)
    private fun getLastFmApiSecret(): String? = decryptPref(KEY_LFM_API_SECRET_ENC)
    private fun getLastFmSessionKey(): String? = decryptPref(KEY_LFM_SESSION_ENC)

    fun configureListenBrainz(token: String, enabled: Boolean) {
        val clean = token.trim()
        prefs.edit {
            putBoolean(KEY_LB_ENABLED, enabled && clean.isNotEmpty())
            if (clean.isNotEmpty()) putString(KEY_LB_TOKEN_ENC, encrypt(clean))
            else remove(KEY_LB_TOKEN_ENC)
        }
        refreshStatus(if (enabled && clean.isNotEmpty()) "ListenBrainz saved" else "ListenBrainz cleared")
    }

    fun setListenBrainzEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_LB_ENABLED, enabled && !getListenBrainzToken().isNullOrBlank()) }
        refreshStatus()
    }

    fun configureLastFmSession(
        apiKey: String,
        apiSecret: String,
        sessionKey: String,
        username: String,
        enabled: Boolean
    ) {
        val k = apiKey.trim()
        val s = apiSecret.trim()
        val sk = sessionKey.trim()
        val ok = k.isNotEmpty() && s.isNotEmpty() && sk.isNotEmpty()
        prefs.edit {
            putBoolean(KEY_LFM_ENABLED, enabled && ok)
            putString(KEY_LFM_USER, username.trim())
            if (k.isNotEmpty()) putString(KEY_LFM_API_KEY_ENC, encrypt(k)) else remove(KEY_LFM_API_KEY_ENC)
            if (s.isNotEmpty()) putString(KEY_LFM_API_SECRET_ENC, encrypt(s)) else remove(KEY_LFM_API_SECRET_ENC)
            if (sk.isNotEmpty()) putString(KEY_LFM_SESSION_ENC, encrypt(sk)) else remove(KEY_LFM_SESSION_ENC)
        }
        refreshStatus(if (enabled && ok) "Last.fm connected" else "Last.fm cleared")
    }

    fun setLastFmEnabled(enabled: Boolean) {
        val hasCreds = !getLastFmSessionKey().isNullOrBlank() &&
            !getLastFmApiKey().isNullOrBlank() &&
            !getLastFmApiSecret().isNullOrBlank()
        prefs.edit { putBoolean(KEY_LFM_ENABLED, enabled && hasCreds) }
        refreshStatus()
    }

    fun clearOutbox() {
        writeOutbox(emptyList())
        refreshStatus("Pending scrobble queue cleared")
    }

    fun onTrackPlaying(track: TrackItem) {
        if (LocalAudioScanner.isLocalContentUri(track.url)) return
        val s = _status.value
        val lbActive = s.listenBrainzEnabled && s.hasListenBrainzToken
        val lfmActive = s.lastFmEnabled && s.hasLastFmSession
        if (!lbActive && !lfmActive) return

        if (lastTrackUrl != track.url) {
            lastTrackUrl = track.url
            lastTrackStartedSec = System.currentTimeMillis() / 1000L
            lastTrackScrobbled = false
            val durationSec = track.durationSeconds.toInt().coerceAtLeast(0)
            scope.launch {
                if (lbActive) {
                    getListenBrainzToken()?.let { token ->
                        postListenBrainz(token, "playing_now", track.artist, track.title, durationSec, null)
                    }
                }
                if (lfmActive) {
                    postLastFmNowPlaying(track.artist, track.title, durationSec)
                }
                flushOutboxInternal()
            }
        }
    }

    fun onPlaybackProgress(track: TrackItem, positionMs: Long, durationMs: Long) {
        if (LocalAudioScanner.isLocalContentUri(track.url)) return
        if (lastTrackUrl != track.url || lastTrackScrobbled) return
        val effectiveDurMs = durationMs.takeIf { it > 0L } ?: (track.durationSeconds * 1000L)
        // Standard scrobble rule: track >= 30s and played >= 50% or 4 minutes
        if (effectiveDurMs < 30_000L) return
        val thresholdMs = minOf(effectiveDurMs / 2L, 240_000L)
        if (positionMs < thresholdMs) return

        val s = _status.value
        val lbActive = s.listenBrainzEnabled && s.hasListenBrainzToken
        val lfmActive = s.lastFmEnabled && s.hasLastFmSession
        if (!lbActive && !lfmActive) return

        lastTrackScrobbled = true
        val listenedAt = lastTrackStartedSec.takeIf { it > 0L } ?: (System.currentTimeMillis() / 1000L)
        val durationSec = (effectiveDurMs / 1000L).toInt()
        val toEnqueue = buildList {
            if (lbActive) {
                add(
                    PendingScrobble(
                        id = UUID.randomUUID().toString(),
                        target = ScrobbleTarget.LISTENBRAINZ,
                        artist = track.artist,
                        title = track.title,
                        durationSeconds = durationSec,
                        listenedAtSec = listenedAt
                    )
                )
            }
            if (lfmActive) {
                add(
                    PendingScrobble(
                        id = UUID.randomUUID().toString(),
                        target = ScrobbleTarget.LASTFM,
                        artist = track.artist,
                        title = track.title,
                        durationSeconds = durationSec,
                        listenedAtSec = listenedAt
                    )
                )
            }
        }
        scope.launch {
            enqueueAndFlush(toEnqueue)
        }
    }

    fun flushOutbox() {
        scope.launch { flushOutboxInternal() }
    }

    private suspend fun enqueueAndFlush(newItems: List<PendingScrobble>) = withContext(Dispatchers.IO) {
        val merged = (readOutbox() + newItems).takeLast(ScrobbleCodec.MAX_OUTBOX_ITEMS)
        writeOutbox(merged)
        flushOutboxInternal()
    }

    private suspend fun flushOutboxInternal() = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val queue = readOutbox()
        if (queue.isEmpty()) return@withContext
        val remaining = mutableListOf<PendingScrobble>()
        var sentCount = 0
        var lastErr: String? = null
        for (item in queue) {
            if (item.nextRetryAtMs > now) {
                remaining.add(item)
                continue
            }
            val code = when (item.target) {
                ScrobbleTarget.LISTENBRAINZ -> {
                    val token = getListenBrainzToken()
                    if (token.isNullOrBlank()) 401
                    else postListenBrainz(token, "single", item.artist, item.title, item.durationSeconds, item.listenedAtSec)
                }
                ScrobbleTarget.LASTFM -> postLastFmScrobble(item)
            }
            when {
                code in 200..299 -> sentCount++
                ScrobbleCodec.isPermanentAuthError(code) -> {
                    lastErr = "${item.target.name}: HTTP $code (check token/key)"
                }
                ScrobbleCodec.isRetryableStatus(code) && item.attempts < ScrobbleCodec.MAX_ATTEMPTS -> {
                    val nextAttempts = item.attempts + 1
                    remaining.add(
                        item.copy(
                            attempts = nextAttempts,
                            nextRetryAtMs = now + ScrobbleCodec.nextBackoffMs(nextAttempts)
                        )
                    )
                    lastErr = "${item.target.name}: queued for retry (HTTP $code)"
                }
                else -> lastErr = "${item.target.name}: dropped (HTTP $code)"
            }
        }
        writeOutbox(remaining)
        when {
            sentCount > 0 -> refreshStatus("Scrobbled $sentCount track(s)")
            lastErr != null -> refreshStatus(lastErr)
        }
    }

    private fun postListenBrainz(
        token: String,
        listenType: String,
        artist: String,
        title: String,
        durationSec: Int,
        listenedAtSec: Long?
    ): Int {
        val json = ScrobbleCodec.buildListenBrainzPayload(listenType, artist, title, durationSec, listenedAtSec)
        val req = Request.Builder()
            .url(LISTENBRAINZ_URL)
            .header("Authorization", "Token $token")
            .header("User-Agent", "YTM-FLOSS-Android")
            .post(json.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        return runCatching {
            client.newCall(req).execute().use { it.code }
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            ScrobbleCodec.HTTP_TRANSPORT_FAILURE
        }
    }

    private fun postLastFmNowPlaying(artist: String, title: String, durationSec: Int): Int {
        val apiKey = getLastFmApiKey() ?: return 401
        val secret = getLastFmApiSecret() ?: return 401
        val sk = getLastFmSessionKey() ?: return 401
        val params = linkedMapOf(
            "method" to "track.updateNowPlaying",
            "api_key" to apiKey,
            "sk" to sk,
            "artist" to artist,
            "track" to title
        )
        if (durationSec > 0) params["duration"] = durationSec.toString()
        return postLastFm(params, secret)
    }

    private fun postLastFmScrobble(item: PendingScrobble): Int {
        val apiKey = getLastFmApiKey() ?: return 401
        val secret = getLastFmApiSecret() ?: return 401
        val sk = getLastFmSessionKey() ?: return 401
        val params = linkedMapOf(
            "method" to "track.scrobble",
            "api_key" to apiKey,
            "sk" to sk,
            "artist" to item.artist,
            "track" to item.title,
            "timestamp" to item.listenedAtSec.toString()
        )
        if (item.durationSeconds > 0) params["duration"] = item.durationSeconds.toString()
        return postLastFm(params, secret)
    }

    private fun postLastFm(params: Map<String, String>, secret: String): Int {
        val sig = ScrobbleCodec.buildLastFmSignature(params, secret)
        val form = FormBody.Builder().apply {
            params.forEach { (k, v) -> add(k, v) }
            add("api_sig", sig)
            add("format", "json")
        }.build()
        val req = Request.Builder()
            .url(LASTFM_URL)
            .header("User-Agent", "YTM-FLOSS-Android")
            .post(form)
            .build()
        return runCatching {
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) return@use res.code
                val obj = runCatching { JSONObject(body) }.getOrNull()
                val errCode = obj?.optInt("error", 0) ?: 0
                if (errCode == 9 || errCode == 4 || errCode == 10) 401
                else if (errCode != 0) 500
                else res.code
            }
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            ScrobbleCodec.HTTP_TRANSPORT_FAILURE
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val out = ByteArray(1 + iv.size + ct.size)
        out[0] = iv.size.toByte()
        System.arraycopy(iv, 0, out, 1, iv.size)
        System.arraycopy(ct, 0, out, 1 + iv.size, ct.size)
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    private fun decryptPref(key: String): String? {
        val encoded = prefs.getString(key, null) ?: return null
        return runCatching {
            val raw = Base64.decode(encoded, Base64.NO_WRAP)
            val ivLen = raw[0].toInt() and 0xFF
            val iv = raw.copyOfRange(1, 1 + ivLen)
            val ct = raw.copyOfRange(1 + ivLen, raw.size)
            val cipher = Cipher.getInstance(AES_GCM)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrNull()
    }

    companion object {
        private const val PREFS_NAME = "ytm_floss_scrobble"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "ytm_floss_scrobble_aes_key"
        private const val AES_GCM = "AES/GCM/NoPadding"
        private const val LISTENBRAINZ_URL = "https://api.listenbrainz.org/1/submit-listens"
        private const val LASTFM_URL = "https://ws.audioscrobbler.com/2.0/"

        private const val KEY_LB_ENABLED = "lb_enabled"
        private const val KEY_LB_TOKEN_ENC = "lb_token_enc"
        private const val KEY_LFM_ENABLED = "lfm_enabled"
        private const val KEY_LFM_API_KEY_ENC = "lfm_api_key_enc"
        private const val KEY_LFM_API_SECRET_ENC = "lfm_api_secret_enc"
        private const val KEY_LFM_SESSION_ENC = "lfm_session_enc"
        private const val KEY_LFM_USER = "lfm_user"
        private const val KEY_OUTBOX = "scrobble_outbox_json"
        private const val KEY_LAST_STATUS = "last_status"

        @Volatile
        private var instance: ScrobbleManager? = null

        fun getInstance(context: Context): ScrobbleManager =
            instance ?: synchronized(this) {
                instance ?: ScrobbleManager(context).also { instance = it }
            }
    }
}
