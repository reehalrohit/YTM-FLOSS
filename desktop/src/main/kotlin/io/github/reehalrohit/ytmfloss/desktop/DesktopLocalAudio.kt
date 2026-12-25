package io.github.reehalrohit.ytmfloss.desktop

import java.io.File
import java.util.Locale

/**
 * Scans a local music folder (defaults to ~/Music) for playable audio files (.mp3, .m4a, .aac, .wav).
 */
object DesktopLocalAudio {
    private val supportedExt = setOf("mp3", "m4a", "mp4", "aac", "wav")

    fun isLocalUri(url: String): Boolean = url.startsWith("file://", ignoreCase = true)

    fun defaultFolder(): File = File(System.getProperty("user.home"), "Music")

    fun scanFolder(customPath: String?): List<DesktopTrack> {
        val dir = if (customPath.isNullOrBlank()) defaultFolder() else File(customPath)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return runCatching {
            dir.walkTopDown()
                .maxDepth(4)
                .filter { it.isFile && it.extension.lowercase(Locale.US) in supportedExt }
                .take(500)
                .map { file ->
                    val rawName = file.nameWithoutExtension
                    val parts = rawName.split(" - ", limit = 2)
                    val artist = if (parts.size == 2) parts[0].trim() else file.parentFile?.name.orEmpty().ifBlank { "Local File" }
                    val title = if (parts.size == 2) parts[1].trim() else rawName
                    DesktopTrack(
                        title = title,
                        artist = artist,
                        url = file.toURI().toString(),
                        thumbnailUrl = null,
                        durationSeconds = 0L
                    )
                }
                .sortedBy { it.title.lowercase(Locale.US) }
                .toList()
        }.getOrDefault(emptyList())
    }
}
