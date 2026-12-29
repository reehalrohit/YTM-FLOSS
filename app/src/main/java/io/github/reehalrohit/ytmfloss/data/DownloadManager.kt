package io.github.reehalrohit.ytmfloss.data

import android.content.ContentValues
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

class DownloadManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val repository by lazy { YtMusicRepository() }
    private val libraryStore by lazy { LibraryStore(appContext) }
    private val lyricsRepo by lazy { LyricsRepository() }
    private val downloadsDir: File = File(appContext.filesDir, "downloads").apply {
        mkdirs()
    }

    private val activeJobs = mutableMapOf<String, Job>()
    private val failedTrackItems = mutableMapOf<String, TrackItem>()

    private val _progress = MutableStateFlow<Map<String, Int>>(emptyMap())
    /** Map of trackUrl -> percentage (0..100), or -1 while resolving stream URL. */
    val progress: StateFlow<Map<String, Int>> = _progress.asStateFlow()

    private val _activeTransfers = MutableStateFlow<Map<String, DownloadTransferInfo>>(emptyMap())
    val activeTransfers: StateFlow<Map<String, DownloadTransferInfo>> = _activeTransfers.asStateFlow()

    private val _failedDownloads = MutableStateFlow<List<DownloadTransferInfo>>(emptyList())
    val failedDownloads: StateFlow<List<DownloadTransferInfo>> = _failedDownloads.asStateFlow()

    fun downloadTrack(
        track: TrackItem,
        quality: AudioQuality,
        onComplete: (Result<DownloadedTrackEntity>) -> Unit = {}
    ) {
        synchronized(activeJobs) {
            if (activeJobs.containsKey(track.url)) return
        }
        clearFailed(track.url)
        _progress.update { it + (track.url to -1) }
        _activeTransfers.update {
            it + (track.url to DownloadTransferInfo(url = track.url, title = track.title, artist = track.artist, progressPct = -1))
        }

        val job = scope.launch {
            try {
                val resolved = repository.resolvePlayback(track, audioQuality = quality)
                val candidates = buildList {
                    add(
                        AudioStreamCandidate(
                            url = resolved.streamUrl,
                            bitrateKbps = resolved.details.audioBitrateKbps,
                            formatName = resolved.details.audioFormat
                        )
                    )
                    addAll(resolved.fallbackStreams)
                }
                val baseName = sha256Hex(track.url).take(24)
                val client = OkHttpDownloader.getInstance().sharedClient

                var savedFile: File? = null
                var savedCandidate: AudioStreamCandidate? = null
                var lastError: Throwable? = null

                for (candidate in candidates) {
                    val ext = extensionForAudioFormat(candidate.formatName.substringBefore(" •"))
                    val tempFile = File(downloadsDir, "$baseName.$ext.part")
                    val finalFile = File(downloadsDir, "$baseName.$ext")
                    val headers = InnerTubeStreamFallback.resolveStreamHeaders(candidate.url)

                    var attemptIdx = 0
                    while (attemptIdx <= DownloadTransferPolicy.MAX_RETRY_ATTEMPTS) {
                        val attempt = runCatching {
                            val existingBytes = if (tempFile.exists()) tempFile.length() else 0L
                            val reqBuilder = Request.Builder()
                                .url(candidate.url)
                                .header("User-Agent", headers.userAgent)
                            headers.origin?.let { reqBuilder.header("Origin", it) }
                            headers.referer?.let { reqBuilder.header("Referer", it) }
                            DownloadTransferPolicy.rangeHeaderFor(existingBytes)?.let { range ->
                                reqBuilder.header("Range", range)
                            }

                            client.newCall(reqBuilder.build()).execute().use { response ->
                                if (response.code == 416) {
                                    // Requested range not satisfiable — restart cleanly
                                    tempFile.delete()
                                    throw RetryableDownloadException("Range reset (HTTP 416)")
                                }
                                if (!response.isSuccessful) {
                                    val msg = "Download failed (HTTP ${response.code})"
                                    if (DownloadTransferPolicy.isRetryableHttpCode(response.code)) {
                                        throw RetryableDownloadException(msg)
                                    }
                                    throw IllegalStateException(msg)
                                }
                                val body = response.body ?: throw IllegalStateException("Empty download response")
                                val isPartial = response.code == 206 && existingBytes > 0L
                                val contentLength = body.contentLength()
                                val expectedTotal = when {
                                    isPartial -> {
                                        val crTotal = DownloadTransferPolicy.parseContentRangeTotal(response.header("Content-Range"))
                                        if (crTotal > 0L) crTotal else if (contentLength > 0L) existingBytes + contentLength else -1L
                                    }
                                    else -> contentLength
                                }

                                var downloaded = if (isPartial) existingBytes else 0L
                                var lastPct = if (expectedTotal > 0L) ((downloaded * 100L) / expectedTotal).toInt().coerceIn(0, 100) else -1
                                var lastEmitMs = System.currentTimeMillis()
                                var bytesWindowStart = downloaded
                                var speedBps = 0L

                                FileOutputStream(tempFile, isPartial).use { out ->
                                    body.byteStream().use { input ->
                                        val buffer = ByteArray(32 * 1024)
                                        while (true) {
                                            val read = input.read(buffer)
                                            if (read == -1) break
                                            out.write(buffer, 0, read)
                                            downloaded += read
                                            val nowMs = System.currentTimeMillis()
                                            val elapsed = nowMs - lastEmitMs
                                            val pct = if (expectedTotal > 0L) {
                                                ((downloaded * 100L) / expectedTotal).toInt().coerceIn(0, 100)
                                            } else -1
                                            if (pct == 100 || elapsed >= 220L || (pct >= 0 && pct != lastPct && pct - lastPct >= 2)) {
                                                if (elapsed >= 220L) {
                                                    speedBps = (((downloaded - bytesWindowStart) * 1000L) / elapsed.coerceAtLeast(1L)).coerceAtLeast(0L)
                                                    bytesWindowStart = downloaded
                                                    lastEmitMs = nowMs
                                                }
                                                lastPct = pct
                                                if (pct >= 0) {
                                                    _progress.update { it + (track.url to pct) }
                                                }
                                                _activeTransfers.update {
                                                    it + (track.url to DownloadTransferInfo(
                                                        url = track.url,
                                                        title = track.title,
                                                        artist = track.artist,
                                                        progressPct = pct,
                                                        downloadedBytes = downloaded,
                                                        totalBytes = expectedTotal,
                                                        speedBytesPerSec = speedBps
                                                    ))
                                                }
                                            }
                                        }
                                        out.flush()
                                    }
                                }

                                if (!DownloadTransferPolicy.isTransferComplete(downloaded, expectedTotal)) {
                                    throw RetryableDownloadException("Incomplete download (${formatBytes(downloaded)} / ${formatBytes(expectedTotal)})")
                                }
                                if (finalFile.exists()) finalFile.delete()
                                if (!tempFile.renameTo(finalFile)) {
                                    tempFile.copyTo(finalFile, overwrite = true)
                                    tempFile.delete()
                                }
                                finalFile
                            }
                        }

                        attempt.getOrNull()?.let { file ->
                            savedFile = file
                            savedCandidate = candidate
                        }
                        if (savedFile != null) break

                        val err = attempt.exceptionOrNull()
                        if (err is CancellationException) throw err
                        lastError = err
                        val canRetry = err is RetryableDownloadException || err is java.io.IOException
                        if (canRetry && attemptIdx < DownloadTransferPolicy.MAX_RETRY_ATTEMPTS) {
                            delay(DownloadTransferPolicy.retryBackoffMs(attemptIdx))
                            attemptIdx++
                        } else {
                            break
                        }
                    }
                    if (savedFile != null) break
                    // Keep .part only if this candidate could resume on retry; drop before switching format
                    tempFile.delete()
                }

                val finalFile = savedFile ?: throw (lastError ?: IllegalStateException("Download failed"))
                val finalCandidate = savedCandidate!!

                val entity = DownloadedTrackEntity(
                    url = track.url,
                    title = resolved.details.title,
                    artist = resolved.details.artist,
                    thumbnailUrl = resolved.details.thumbnailUrl ?: track.thumbnailUrl,
                    durationSeconds = resolved.details.durationSeconds,
                    viewCount = resolved.details.viewCount,
                    localPath = finalFile.absolutePath,
                    fileSizeBytes = finalFile.length(),
                    bitrateKbps = finalCandidate.bitrateKbps,
                    audioFormat = finalCandidate.formatName,
                    downloadedAtMs = System.currentTimeMillis()
                )
                libraryStore.saveDownload(entity)

                // Best-effort offline lyrics caching alongside audio so synced lyrics work offline
                cacheOfflineLyrics(track.url, entity.title, entity.artist)

                val limitMb = SettingsStore.getInstance(appContext).settings.value.maxDownloadStorageMb
                if (limitMb > 0) {
                    enforceStorageCap(maxStorageMb = limitMb, protectedUrl = track.url)
                }
                withContext(Dispatchers.Main) {
                    onComplete(Result.success(entity))
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                synchronized(failedTrackItems) { failedTrackItems[track.url] = track }
                val failInfo = DownloadTransferInfo(
                    url = track.url,
                    title = track.title,
                    artist = track.artist,
                    errorMessage = err.message ?: "Download failed"
                )
                _failedDownloads.update { list -> list.filterNot { it.url == track.url } + failInfo }
                withContext(Dispatchers.Main) {
                    onComplete(Result.failure(err))
                }
            } finally {
                synchronized(activeJobs) { activeJobs.remove(track.url) }
                _progress.update { it - track.url }
                _activeTransfers.update { it - track.url }
            }
        }

        synchronized(activeJobs) { activeJobs[track.url] = job }
    }

    private suspend fun cacheOfflineLyrics(trackUrl: String, title: String, artist: String) {
        runCatching {
            val lrcFile = File(downloadsDir, "${sha256Hex(trackUrl).take(24)}.lrc")
            if (lrcFile.exists() && lrcFile.length() > 0L) return
            val fetched = lyricsRepo.fetchLyrics(title, artist)
            val content = when {
                fetched.syncedLines.isNotEmpty() -> fetched.syncedLines.joinToString("\n") { line ->
                    val totalSec = line.timeMs / 1000L
                    val min = totalSec / 60L
                    val sec = totalSec % 60L
                    val cs = (line.timeMs % 1000L) / 10L
                    String.format(Locale.US, "[%02d:%02d.%02d]%s", min, sec, cs, line.text)
                }
                !fetched.plainLyrics.isNullOrBlank() -> fetched.plainLyrics
                else -> ""
            }
            if (content.isNotBlank()) {
                lrcFile.writeText(content)
            }
        }
    }

    fun readOfflineLyrics(trackUrl: String): String? = runCatching {
        val lrcFile = File(downloadsDir, "${sha256Hex(trackUrl).take(24)}.lrc")
        if (lrcFile.exists() && lrcFile.length() > 0L) lrcFile.readText() else null
    }.getOrNull()

    fun hasOfflineLyrics(trackUrl: String): Boolean = runCatching {
        val lrcFile = File(downloadsDir, "${sha256Hex(trackUrl).take(24)}.lrc")
        lrcFile.exists() && lrcFile.length() > 0L
    }.getOrDefault(false)

    suspend fun backfillMissingLyrics(
        tracks: List<TrackItem>,
        onProgress: (done: Int, total: Int, cached: Int) -> Unit = { _, _, _ -> }
    ): Int {
        val missing = tracks.distinctBy { it.url }.filter { !hasOfflineLyrics(it.url) }
        if (missing.isEmpty()) return 0
        var cached = 0
        missing.forEachIndexed { idx, track ->
            cacheOfflineLyrics(track.url, track.title, track.artist)
            if (hasOfflineLyrics(track.url)) cached++
            onProgress(idx + 1, missing.size, cached)
        }
        return cached
    }

    fun isOnUnmeteredNetwork(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun downloadBatch(
        tracks: List<TrackItem>,
        quality: AudioQuality,
        alreadyDownloadedUrls: Set<String>,
        onBatchComplete: (succeeded: Int, failed: Int, total: Int) -> Unit
    ) {
        val pending = tracks
            .distinctBy { it.url }
            .filter { t ->
                !LocalAudioScanner.isLocalContentUri(t.url) &&
                    t.url !in alreadyDownloadedUrls &&
                    synchronized(activeJobs) { !activeJobs.containsKey(t.url) }
            }
        if (pending.isEmpty()) {
            onBatchComplete(0, 0, 0)
            return
        }

        val concurrency = DownloadTransferPolicy.batchConcurrency(isOnUnmeteredNetwork())
        val semaphore = Semaphore(concurrency)
        val okCount = AtomicInteger(0)
        val failCount = AtomicInteger(0)

        scope.launch {
            val jobs = pending.map { track ->
                launch {
                    semaphore.withPermit {
                        val succeeded = suspendCancellableCoroutine<Boolean> { cont ->
                            downloadTrack(track, quality) { res ->
                                if (cont.isActive) cont.resume(res.isSuccess)
                            }
                        }
                        if (succeeded) okCount.incrementAndGet() else failCount.incrementAndGet()
                    }
                }
            }
            jobs.joinAll()
            withContext(Dispatchers.Main) {
                onBatchComplete(okCount.get(), failCount.get(), pending.size)
            }
        }
    }

    fun retryFailed(url: String, quality: AudioQuality, onComplete: (Result<DownloadedTrackEntity>) -> Unit = {}) {
        val track = synchronized(failedTrackItems) { failedTrackItems[url] } ?: return
        clearFailed(url)
        downloadTrack(track, quality, onComplete)
    }

    fun retryAllFailed(quality: AudioQuality, onBatchComplete: (succeeded: Int, failed: Int, total: Int) -> Unit) {
        val tracks = synchronized(failedTrackItems) { failedTrackItems.values.toList() }
        if (tracks.isEmpty()) {
            onBatchComplete(0, 0, 0)
            return
        }
        clearAllFailed()
        downloadBatch(tracks, quality, emptySet(), onBatchComplete)
    }

    fun clearFailed(url: String) {
        synchronized(failedTrackItems) { failedTrackItems.remove(url) }
        _failedDownloads.update { list -> list.filterNot { it.url == url } }
    }

    fun clearAllFailed() {
        synchronized(failedTrackItems) { failedTrackItems.clear() }
        _failedDownloads.value = emptyList()
    }

    fun cancelDownload(url: String) {
        val job = synchronized(activeJobs) { activeJobs.remove(url) }
        job?.cancel()
        _progress.update { it - url }
        _activeTransfers.update { it - url }
    }

    fun cancelAllDownloads() {
        val jobs = synchronized(activeJobs) {
            val copy = activeJobs.values.toList()
            activeJobs.clear()
            copy
        }
        jobs.forEach { it.cancel() }
        _progress.value = emptyMap()
        _activeTransfers.value = emptyMap()
    }

    suspend fun removeDownload(url: String) = withContext(Dispatchers.IO) {
        cancelDownload(url)
        clearFailed(url)
        val existing = libraryStore.getDownloadByUrl(url)
        if (existing != null) {
            runCatching { File(existing.localPath).delete() }
        }
        val baseName = sha256Hex(url).take(24)
        downloadsDir.listFiles { f -> f.name.startsWith(baseName) }?.forEach { it.delete() }
        libraryStore.deleteDownload(url)
    }

    /**
     * Exports a downloaded track into the public Music/YTM-Floss folder with a clean filename
     * ("Artist - Title.ext") using MediaStore on API 29+ (no storage permission required).
     */
    suspend fun exportToPublicMusic(entity: DownloadedTrackEntity): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val source = File(entity.localPath)
            require(source.exists() && source.length() > 0L) { "Local file missing" }
            val ext = source.extension.ifBlank { extensionForAudioFormat(entity.audioFormat.substringBefore(" •")) }
            val displayName = DownloadTransferPolicy.sanitizeFileName(entity.artist, entity.title, ext)
            val mime = when (ext.lowercase(Locale.US)) {
                "mp3" -> "audio/mpeg"
                "webm" -> "audio/webm"
                "ogg" -> "audio/ogg"
                else -> "audio/mp4"
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Audio.Media.MIME_TYPE, mime)
                    put(MediaStore.Audio.Media.ARTIST, entity.artist)
                    put(MediaStore.Audio.Media.TITLE, entity.title)
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/YTM-Floss")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                val resolver = appContext.contentResolver
                val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Could not create MediaStore entry")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        source.inputStream().use { input -> input.copyTo(out) }
                    } ?: error("Could not open export stream")
                    values.clear()
                    values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (t: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw t
                }
                "Music/YTM-Floss/$displayName"
            } else {
                val targetDir = File(appContext.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "YTM-Floss").apply {
                    mkdirs()
                }
                val targetFile = File(targetDir, displayName)
                source.copyTo(targetFile, overwrite = true)
                targetFile.absolutePath
            }
        }
    }

    suspend fun getPlayableLocalEntity(url: String): DownloadedTrackEntity? =
        withContext(Dispatchers.IO) {
            val entity = libraryStore.getDownloadByUrl(url) ?: return@withContext null
            val file = File(entity.localPath)
            if (file.exists() && file.length() > 0L) {
                entity
            } else {
                libraryStore.deleteDownload(url)
                null
            }
        }

    suspend fun enforceStorageCap(maxStorageMb: Int, protectedUrl: String? = null): Int =
        withContext(Dispatchers.IO) {
            if (maxStorageMb <= 0) return@withContext 0
            val all = libraryStore.getAllDownloadsOldestFirst()
            val toEvict = DownloadEvictionPolicy.selectUrlsToEvict(all, maxStorageMb, protectedUrl)
            toEvict.forEach { url ->
                val existing = all.firstOrNull { it.url == url }
                if (existing != null) {
                    runCatching { File(existing.localPath).delete() }
                }
                val baseName = sha256Hex(url).take(24)
                runCatching { File(downloadsDir, "$baseName.lrc").delete() }
                libraryStore.deleteDownload(url)
            }
            toEvict.size
        }

    private class RetryableDownloadException(message: String) : IllegalStateException(message)

    companion object {
        @Volatile
        private var instance: DownloadManager? = null

        fun getInstance(context: Context): DownloadManager =
            instance ?: synchronized(this) {
                instance ?: DownloadManager(context).also { instance = it }
            }

        internal fun sha256Hex(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        internal fun extensionForAudioFormat(formatName: String): String =
            when (formatName.lowercase(Locale.US)) {
                "webm", "opus" -> "webm"
                "m4a", "mp4", "aac" -> "m4a"
                "mp3" -> "mp3"
                "ogg" -> "ogg"
                else -> "audio"
            }

        fun formatBytes(bytes: Long): String {
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
            return String.format(Locale.US, "%.2f GB", mb / 1024.0)
        }
    }
}
