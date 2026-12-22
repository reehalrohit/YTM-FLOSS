package com.musicplayer.app.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale

class DownloadManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val repository by lazy { YtMusicRepository() }
    private val libraryStore by lazy { LibraryStore(appContext) }
    private val downloadsDir: File = File(appContext.filesDir, "downloads").apply {
        mkdirs()
    }

    init {
        scope.launch {
            runCatching {
                downloadsDir.listFiles { f -> f.name.endsWith(".part") }?.forEach { it.delete() }
            }
        }
    }

    private val activeJobs = mutableMapOf<String, Job>()
    private val _progress = MutableStateFlow<Map<String, Int>>(emptyMap())
    /** Map of trackUrl -> percentage (0..100), or -1 while resolving stream URL. */
    val progress: StateFlow<Map<String, Int>> = _progress.asStateFlow()

    fun downloadTrack(
        track: TrackItem,
        quality: AudioQuality,
        onComplete: (Result<DownloadedTrackEntity>) -> Unit = {}
    ) {
        synchronized(activeJobs) {
            if (activeJobs.containsKey(track.url)) return
        }
        _progress.update { it + (track.url to -1) }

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
                    val reqBuilder = Request.Builder()
                        .url(candidate.url)
                        .header("User-Agent", headers.userAgent)
                    headers.origin?.let { reqBuilder.header("Origin", it) }
                    headers.referer?.let { reqBuilder.header("Referer", it) }

                    val attempt = runCatching {
                        val bytesWritten = client.newCall(reqBuilder.build()).execute().use { response ->
                            if (!response.isSuccessful) {
                                throw IllegalStateException("Download failed (HTTP ${response.code})")
                            }
                            val body = response.body ?: throw IllegalStateException("Empty download response")
                            val total = body.contentLength()
                            var downloaded = 0L
                            var lastPct = -1
                            var lastEmitMs = 0L

                            FileOutputStream(tempFile).use { out ->
                                body.byteStream().use { input ->
                                    val buffer = ByteArray(16 * 1024)
                                    while (true) {
                                        val read = input.read(buffer)
                                        if (read == -1) break
                                        out.write(buffer, 0, read)
                                        downloaded += read
                                        if (total > 0L) {
                                            val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                                            val nowMs = System.currentTimeMillis()
                                            if (pct == 100 || (pct != lastPct && (pct - lastPct >= 2 || nowMs - lastEmitMs >= 120L))) {
                                                lastPct = pct
                                                lastEmitMs = nowMs
                                                _progress.update { it + (track.url to pct) }
                                            }
                                        }
                                    }
                                    out.flush()
                                }
                            }
                            downloaded
                        }

                        if (bytesWritten <= 0L) {
                            tempFile.delete()
                            throw IllegalStateException("Downloaded file was empty")
                        }
                        if (finalFile.exists()) finalFile.delete()
                        if (!tempFile.renameTo(finalFile)) {
                            tempFile.copyTo(finalFile, overwrite = true)
                            tempFile.delete()
                        }
                        finalFile
                    }
                    attempt.getOrNull()?.let { file ->
                        savedFile = file
                        savedCandidate = candidate
                    }
                    if (savedFile != null) break
                    tempFile.delete()
                    val err = attempt.exceptionOrNull()
                    if (err is CancellationException) throw err
                    lastError = err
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
                withContext(Dispatchers.Main) {
                    onComplete(Result.success(entity))
                }
            } catch (ce: CancellationException) {
                val baseName = sha256Hex(track.url).take(24)
                downloadsDir.listFiles { f -> f.name.startsWith(baseName) && f.name.endsWith(".part") }
                    ?.forEach { it.delete() }
                throw ce
            } catch (err: Throwable) {
                val baseName = sha256Hex(track.url).take(24)
                downloadsDir.listFiles { f -> f.name.startsWith(baseName) && f.name.endsWith(".part") }
                    ?.forEach { it.delete() }
                withContext(Dispatchers.Main) {
                    onComplete(Result.failure(err))
                }
            } finally {
                synchronized(activeJobs) { activeJobs.remove(track.url) }
                _progress.update { it - track.url }
            }
        }

        synchronized(activeJobs) { activeJobs[track.url] = job }
    }

    fun cancelDownload(url: String) {
        val job = synchronized(activeJobs) { activeJobs.remove(url) }
        job?.cancel()
        _progress.update { it - url }
    }

    suspend fun removeDownload(url: String) = withContext(Dispatchers.IO) {
        cancelDownload(url)
        val existing = libraryStore.getDownloadByUrl(url)
        if (existing != null) {
            runCatching { File(existing.localPath).delete() }
        }
        libraryStore.deleteDownload(url)
    }

    suspend fun getPlayableLocalEntity(url: String): DownloadedTrackEntity? =
        withContext(Dispatchers.IO) {
            val entity = libraryStore.getDownloadByUrl(url) ?: return@withContext null
            val file = File(entity.localPath)
            if (file.exists() && file.length() > 0L) {
                entity
            } else {
                // Clean up stale DB row if file was deleted externally
                libraryStore.deleteDownload(url)
                null
            }
        }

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
