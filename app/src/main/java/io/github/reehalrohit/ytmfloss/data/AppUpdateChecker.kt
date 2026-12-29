package io.github.reehalrohit.ytmfloss.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val version: String,
    val releaseUrl: String,
    val apkUrl: String?,
    val apkSha256: String? = null,
    val apkSizeBytes: Long = 0L,
    val notes: String = ""
)

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(val progress: Float) : UpdateDownloadState
    data class Ready(val file: File) : UpdateDownloadState
    data class Failed(val message: String) : UpdateDownloadState
}

/**
 * Pure-Kotlin version comparison & GitHub release parser for [AppUpdateChecker].
 */
object UpdateVersionCodec {
    fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").substringBefore("-")

    fun isNewer(remoteTag: String, currentVersion: String): Boolean {
        val r = parseParts(normalizeVersion(remoteTag))
        val c = parseParts(normalizeVersion(currentVersion))
        val maxLen = maxOf(r.size, c.size)
        for (i in 0 until maxLen) {
            val rv = r.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }

    private fun parseParts(clean: String): List<Int> =
        clean.split(".").map { part -> part.filter { it.isDigit() }.toIntOrNull() ?: 0 }

    fun parseLatestRelease(jsonBody: String, currentVersion: String): UpdateInfo? {
        val root = JSONObject(jsonBody)
        if (root.optBoolean("draft", false) || root.optBoolean("prerelease", false)) return null
        val tag = root.optString("tag_name", "").trim()
        if (tag.isEmpty() || !isNewer(tag, currentVersion)) return null
        val releaseUrl = root.optString("html_url", "").ifBlank {
            "https://github.com/reehalrohit/YTM-FLOSS/releases/tag/$tag"
        }
        val notes = root.optString("body", "").trim()
        val assets = root.optJSONArray("assets")
        var apkUrl: String? = null
        var apkSha256: String? = null
        var apkSize = 0L
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val obj = assets.optJSONObject(i) ?: continue
                val name = obj.optString("name", "")
                if (!name.endsWith(".apk", ignoreCase = true)) continue
                // Prefer signed release APK over unsigned or debug assets
                val isUnsigned = name.contains("unsigned", ignoreCase = true)
                val url = obj.optString("browser_download_url", "").takeIf { it.isNotBlank() } ?: continue
                if (apkUrl == null || !isUnsigned) {
                    apkUrl = url
                    apkSize = obj.optLong("size", 0L).coerceAtLeast(0L)
                    apkSha256 = obj.optString("digest", "")
                        .takeIf { it.startsWith("sha256:", ignoreCase = true) }
                        ?.substringAfter(":")
                        ?.trim()
                        ?.lowercase()
                    if (!isUnsigned) break
                }
            }
        }
        if (apkUrl.isNullOrBlank()) return null
        return UpdateInfo(
            version = normalizeVersion(tag),
            releaseUrl = releaseUrl,
            apkUrl = apkUrl,
            apkSha256 = apkSha256,
            apkSizeBytes = apkSize,
            notes = notes
        )
    }

    fun encodeRequiredUpdate(info: UpdateInfo): String = JSONObject().apply {
        put("version", normalizeVersion(info.version))
        put("releaseUrl", info.releaseUrl)
        if (!info.apkUrl.isNullOrBlank()) put("apkUrl", info.apkUrl)
        if (!info.apkSha256.isNullOrBlank()) put("apkSha256", info.apkSha256)
        put("apkSizeBytes", info.apkSizeBytes)
        put("notes", info.notes)
    }.toString()

    fun decodeRequiredUpdate(rawJson: String?, currentVersion: String): UpdateInfo? {
        if (rawJson.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(rawJson)
            val version = normalizeVersion(obj.optString("version", ""))
            val apkUrl = obj.optString("apkUrl", "").takeIf { it.isNotBlank() }
            if (version.isEmpty() || !isNewer(version, currentVersion) || apkUrl == null) return@runCatching null
            UpdateInfo(
                version = version,
                releaseUrl = obj.optString("releaseUrl", "")
                    .ifBlank { "https://github.com/reehalrohit/YTM-FLOSS/releases/tag/v$version" },
                apkUrl = apkUrl,
                apkSha256 = obj.optString("apkSha256", "").takeIf { it.isNotBlank() },
                apkSizeBytes = obj.optLong("apkSizeBytes", 0L).coerceAtLeast(0L),
                notes = obj.optString("notes", "")
            )
        }.getOrNull()
    }

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

/**
 * Pure-Kotlin policy helpers for throttling background update checks and avoiding repeated
 * pop-ups or notifications for skipped/already-notified versions.
 */
object UpdateNoticePolicy {
    const val AUTO_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L // 6 hours

    fun shouldAutoCheck(lastCheckedMs: Long, nowMs: Long, intervalMs: Long = AUTO_CHECK_INTERVAL_MS): Boolean =
        lastCheckedMs <= 0L || (nowMs - lastCheckedMs) >= intervalMs

    fun shouldShowPopup(remoteVersion: String, skippedVersion: String?, manual: Boolean): Boolean {
        if (manual) return true
        if (skippedVersion.isNullOrBlank()) return true
        return !UpdateVersionCodec.normalizeVersion(remoteVersion)
            .equals(UpdateVersionCodec.normalizeVersion(skippedVersion), ignoreCase = true)
    }

    fun shouldNotify(remoteVersion: String, skippedVersion: String?, lastNotifiedVersion: String?): Boolean {
        val norm = UpdateVersionCodec.normalizeVersion(remoteVersion)
        if (!skippedVersion.isNullOrBlank() && norm.equals(UpdateVersionCodec.normalizeVersion(skippedVersion), ignoreCase = true)) {
            return false
        }
        if (!lastNotifiedVersion.isNullOrBlank() && norm.equals(UpdateVersionCodec.normalizeVersion(lastNotifiedVersion), ignoreCase = true)) {
            return false
        }
        return true
    }
}

/**
 * Checks GitHub Releases for newer YTM Floss builds, verifies optional SHA-256 digests,
 * tracks skipped/notified versions, and hands downloaded APKs to Android's package installer via [FileProvider].
 */
object AppUpdateChecker {
    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/reehalrohit/YTM-FLOSS/releases/latest"
    private const val UPDATES_SUBDIR = "updates"
    private const val PREFS_NAME = "ytm_floss_updates"
    private const val KEY_LAST_CHECKED_MS = "last_checked_ms"
    private const val KEY_SKIPPED_VERSION = "skipped_version"
    private const val KEY_LAST_NOTIFIED_VERSION = "last_notified_version"
    private const val KEY_REQUIRED_UPDATE_JSON = "required_update_json"

    private val client: OkHttpClient by lazy {
        OkHttpDownloader.getInstance().sharedClient.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null

    private val _availableUpdate = MutableStateFlow<UpdateInfo?>(null)
    val availableUpdate: StateFlow<UpdateInfo?> = _availableUpdate.asStateFlow()

    private val _downloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val downloadState: StateFlow<UpdateDownloadState> = _downloadState.asStateFlow()

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getCurrentVersionName(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }.getOrDefault("0.0.0").ifBlank { "0.0.0" }

    fun hydratePersistedUpdate(context: Context): UpdateInfo? {
        val p = prefs(context)
        val raw = p.getString(KEY_REQUIRED_UPDATE_JSON, null)
        val currentVersion = getCurrentVersionName(context)
        val persisted = UpdateVersionCodec.decodeRequiredUpdate(raw, currentVersion)
        if (persisted == null && raw != null) {
            p.edit().remove(KEY_REQUIRED_UPDATE_JSON).apply()
        } else if (persisted != null) {
            val active = _availableUpdate.value
            if (active == null || UpdateVersionCodec.isNewer(persisted.version, active.version)) {
                _availableUpdate.value = persisted
            }
        }
        return _availableUpdate.value
    }

    fun shouldAutoCheckNow(context: Context): Boolean =
        UpdateNoticePolicy.shouldAutoCheck(
            lastCheckedMs = prefs(context).getLong(KEY_LAST_CHECKED_MS, 0L),
            nowMs = System.currentTimeMillis()
        )

    fun shouldNotifyForVersion(context: Context, version: String): Boolean {
        val p = prefs(context)
        return UpdateNoticePolicy.shouldNotify(
            remoteVersion = version,
            skippedVersion = p.getString(KEY_SKIPPED_VERSION, null),
            lastNotifiedVersion = p.getString(KEY_LAST_NOTIFIED_VERSION, null)
        )
    }

    fun markNotified(context: Context, version: String) {
        prefs(context).edit().putString(KEY_LAST_NOTIFIED_VERSION, UpdateVersionCodec.normalizeVersion(version)).apply()
    }

    fun skipVersion(context: Context, version: String) {
        prefs(context).edit().putString(KEY_SKIPPED_VERSION, UpdateVersionCodec.normalizeVersion(version)).apply()
        dismissUpdate()
    }

    suspend fun checkForUpdate(context: Context, manual: Boolean = false): Result<UpdateInfo?> = withContext(Dispatchers.IO) {
        hydratePersistedUpdate(context)
        if (_isChecking.value) return@withContext Result.success(_availableUpdate.value)
        _isChecking.value = true
        try {
            val request = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "YTM-FLOSS-Android")
                .build()
            val body = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException("GitHub API returned HTTP ${response.code}"))
                }
                response.body?.string().orEmpty()
            }
            val p = prefs(context)
            p.edit().putLong(KEY_LAST_CHECKED_MS, System.currentTimeMillis()).apply()
            val currentVersion = getCurrentVersionName(context)
            val parsed = UpdateVersionCodec.parseLatestRelease(body, currentVersion)
            // Updates are mandatory once detected: persist across offline restarts until installed
            if (parsed != null) {
                p.edit().putString(KEY_REQUIRED_UPDATE_JSON, UpdateVersionCodec.encodeRequiredUpdate(parsed)).apply()
                _availableUpdate.value = parsed
            } else {
                p.edit().remove(KEY_REQUIRED_UPDATE_JSON).apply()
                _availableUpdate.value = null
                _downloadState.value = UpdateDownloadState.Idle
            }
            Result.success(parsed)
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Throwable) {
            Result.failure(err)
        } finally {
            _isChecking.value = false
        }
    }

    fun dismissUpdate() {
        cancelDownload()
        _availableUpdate.value = null
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _downloadState.value = UpdateDownloadState.Idle
    }

    fun startDownload(context: Context, info: UpdateInfo) {
        val url = info.apkUrl ?: run {
            _downloadState.value = UpdateDownloadState.Failed("No APK asset found in this release.")
            return
        }
        downloadJob?.cancel()
        val appContext = context.applicationContext
        downloadJob = downloadScope.launch {
            _downloadState.value = UpdateDownloadState.Downloading(0f)
            val dir = File(appContext.cacheDir, UPDATES_SUBDIR).apply { mkdirs() }
            // Remove stale APKs from prior checks
            dir.listFiles()?.forEach { it.delete() }
            val tempFile = File(dir, "ytm-floss-${info.version}.apk.part")
            val finalFile = File(dir, "ytm-floss-${info.version}.apk")
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "YTM-FLOSS-Android")
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Download failed (HTTP ${response.code})")
                    }
                    val body = response.body ?: throw IOException("Empty download response")
                    val total = body.contentLength().takeIf { it > 0L } ?: info.apkSizeBytes
                    var downloaded = 0L
                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                output.write(buf, 0, read)
                                downloaded += read
                                if (total > 0L) {
                                    _downloadState.value = UpdateDownloadState.Downloading(
                                        (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                    )
                                }
                            }
                        }
                    }
                }
                if (!info.apkSha256.isNullOrBlank()) {
                    val actualHash = UpdateVersionCodec.sha256Hex(tempFile)
                    if (!actualHash.equals(info.apkSha256, ignoreCase = true)) {
                        tempFile.delete()
                        throw IOException("Checksum verification failed.")
                    }
                }
                if (finalFile.exists()) finalFile.delete()
                if (!tempFile.renameTo(finalFile)) {
                    tempFile.copyTo(finalFile, overwrite = true)
                    tempFile.delete()
                }
                _downloadState.value = UpdateDownloadState.Ready(finalFile)
            } catch (ce: CancellationException) {
                tempFile.delete()
                throw ce
            } catch (err: Throwable) {
                tempFile.delete()
                _downloadState.value = UpdateDownloadState.Failed(err.message ?: "Download failed")
            }
        }
    }

    fun installApk(context: Context, file: File): Boolean {
        if (!file.exists()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            return false
        }
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
