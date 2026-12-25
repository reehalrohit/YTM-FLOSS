package io.github.reehalrohit.ytmfloss.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Scans local MP3/FLAC/M4A/OGG music files from Android's [MediaStore] so they can be
 * browsed and played seamlessly alongside online and downloaded tracks.
 */
object LocalAudioScanner {

    private val albumArtUri: Uri by lazy { Uri.parse("content://media/external/audio/albumart") }

    fun isLocalContentUri(url: String): Boolean = url.startsWith("content://")

    suspend fun scan(context: Context): List<TrackItem> = withContext(Dispatchers.IO) {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 5000"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        runCatching {
            buildList {
                context.applicationContext.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    null,
                    sortOrder
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                    val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                    val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "Unknown Title"
                        val rawArtist = cursor.getString(artistCol)?.takeIf {
                            it.isNotBlank() && it != "<unknown>"
                        } ?: "Local Audio"
                        val durationSec = (cursor.getLong(durCol) / 1000L).coerceAtLeast(0L)
                        val albumId = cursor.getLong(albumCol)
                        val contentUri = ContentUris.withAppendedId(
                            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                            id
                        ).toString()
                        val artUri = if (albumId > 0L) {
                            ContentUris.withAppendedId(albumArtUri, albumId).toString()
                        } else {
                            null
                        }
                        add(
                            TrackItem(
                                title = title,
                                artist = rawArtist,
                                url = contentUri,
                                thumbnailUrl = artUri,
                                durationSeconds = durationSec,
                                viewCount = -1L
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }
}
