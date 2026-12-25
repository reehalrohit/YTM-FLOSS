package io.github.reehalrohit.ytmfloss.desktop

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.coroutines.resume

object DesktopEvictionPolicy {
    val STORAGE_OPTIONS_MB = listOf(0, 500, 1024, 2048, 5120)

    fun formatLimit(limitMb: Int): String = when {
        limitMb <= 0 -> "Unlimited"
        limitMb >= 1024 -> "${limitMb / 1024} GB"
        else -> "$limitMb MB"
    }

    fun selectUrlsToEvict(
        downloads: List<DesktopDownloadedTrack>,
        maxStorageMb: Int,
        protectedUrl: String? = null
    ): List<String> {
        if (maxStorageMb <= 0 || downloads.isEmpty()) return emptyList()
        val maxBytes = maxStorageMb.toLong() * 1024L * 1024L
        var total = downloads.sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
        if (total <= maxBytes) return emptyList()
        val evicted = mutableListOf<String>()
        for (dl in downloads.filter { it.track.url != protectedUrl }.sortedBy { it.downloadedAtMs }) {
            if (total <= maxBytes) break
            evicted.add(dl.track.url)
            total -= dl.fileSizeBytes.coerceAtLeast(0L)
        }
        return evicted
    }
}

class DesktopDownloadManager(
    private val downloadsDir: File = File(System.getProperty("user.home"), ".ytm-floss/downloads")
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = mutableMapOf<String, Job>()
    private val _progress = MutableStateFlow<Map<String, Int>>(emptyMap())
    val progress: StateFlow<Map<String, Int>> = _progress.asStateFlow()

    init {
        downloadsDir.mkdirs()
        runCatching {
            downloadsDir.listFiles { f -> f.name.endsWith(".part") }?.forEach { it.delete() }
        }
    }

    fun downloadTrack(
        track: DesktopTrack,
        quality: DesktopAudioQuality,
        onComplete: (Result<DesktopDownloadedTrack>) -> Unit = {}
    ) {
        synchronized(activeJobs) {
            if (activeJobs.containsKey(track.url)) return
        }
        _progress.update { it + (track.url to -1) }
        val job = scope.launch {
            try {
                val resolved = DesktopYtmRepository.resolveStream(track, quality)
                val candidates = listOf(resolved.streamUrl) + resolved.fallbackUrls
                val baseName = sha256Hex(track.url).take(24)
                val ext = resolved.extension.ifBlank { "m4a" }
                var savedFile: File? = null
                var lastErr: Throwable? = null

                for (candidateUrl in candidates) {
                    val tempFile = File(downloadsDir, "$baseName.$ext.part")
                    val finalFile = File(downloadsDir, "$baseName.$ext")
                    val headers = DesktopHttpClient.resolveStreamHeaders(candidateUrl)
                    val req = Request.Builder()
                        .url(candidateUrl)
                        .header("User-Agent", headers.userAgent)
                        .apply {
                            headers.origin?.let { header("Origin", it) }
                            headers.referer?.let { header("Referer", it) }
                        }
                        .build()

                    val ok = runCatching {
                        DesktopHttpClient.sharedClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) error("HTTP ${resp.code}")
                            val body = resp.body ?: error("Empty response")
                            val total = body.contentLength()
                            var readTotal = 0L
                            var lastPct = -1
                            FileOutputStream(tempFile).use { out ->
                                body.byteStream().use { input ->
                                    val buf = ByteArray(64 * 1024)
                                    while (true) {
                                        val r = input.read(buf)
                                        if (r == -1) break
                                        out.write(buf, 0, r)
                                        readTotal += r
                                        if (total > 0L) {
                                            val pct = ((readTotal * 100L) / total).toInt().coerceIn(0, 100)
                                            if (pct != lastPct && (pct == 100 || pct - lastPct >= 2)) {
                                                lastPct = pct
                                                _progress.update { it + (track.url to pct) }
                                            }
                                        }
                                    }
                                    out.flush()
                                }
                            }
                            if (readTotal <= 0L) error("Downloaded file was empty")
                        }
                        if (finalFile.exists()) finalFile.delete()
                        if (!tempFile.renameTo(finalFile)) {
                            tempFile.copyTo(finalFile, overwrite = true)
                            tempFile.delete()
                        }
                        finalFile
                    }
                    ok.getOrNull()?.let { savedFile = it }
                    if (savedFile != null) break
                    tempFile.delete()
                    val err = ok.exceptionOrNull()
                    if (err is CancellationException) throw err
                    lastErr = err
                }

                val file = savedFile ?: throw (lastErr ?: IllegalStateException("Download failed"))
                val entry = DesktopDownloadedTrack(
                    track = track.copy(durationSeconds = resolved.durationSeconds.coerceAtLeast(track.durationSeconds)),
                    localPath = file.absolutePath,
                    fileSizeBytes = file.length(),
                    bitrateKbps = resolved.bitrateKbps,
                    formatLabel = resolved.formatLabel,
                    downloadedAtMs = System.currentTimeMillis()
                )
                onComplete(Result.success(entry))
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                onComplete(Result.failure(err))
            } finally {
                synchronized(activeJobs) { activeJobs.remove(track.url) }
                _progress.update { it - track.url }
            }
        }
        synchronized(activeJobs) { activeJobs[track.url] = job }
    }

    fun downloadBatch(
        tracks: List<DesktopTrack>,
        quality: DesktopAudioQuality,
        existingUrls: Set<String>,
        maxConcurrency: Int = 2,
        onEachSaved: (DesktopDownloadedTrack) -> Unit,
        onDone: (succeeded: Int, failed: Int) -> Unit
    ) {
        val pending = tracks.distinctBy { it.url }.filter {
            !DesktopLocalAudio.isLocalUri(it.url) && it.url !in existingUrls
        }
        if (pending.isEmpty()) {
            onDone(0, 0)
            return
        }
        val semaphore = Semaphore(maxConcurrency.coerceIn(1, 3))
        var okCount = 0
        var failCount = 0
        scope.launch {
            val jobs = pending.map { track ->
                launch {
                    semaphore.withPermit {
                        val res = suspendCancellableCoroutine<Result<DesktopDownloadedTrack>> { cont ->
                            downloadTrack(track, quality) { r -> if (cont.isActive) cont.resume(r) }
                        }
                        res.onSuccess {
                            synchronized(this@DesktopDownloadManager) { okCount++ }
                            onEachSaved(it)
                        }.onFailure {
                            synchronized(this@DesktopDownloadManager) { failCount++ }
                        }
                    }
                }
            }
            jobs.joinAll()
            onDone(okCount, failCount)
        }
    }

    fun deleteFile(localPath: String) {
        runCatching { File(localPath).delete() }
    }

    fun cancel(url: String) {
        synchronized(activeJobs) { activeJobs.remove(url) }?.cancel()
        _progress.update { it - url }
    }

    private fun sha256Hex(input: String): String =
        MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
