package io.github.reehalrohit.ytmfloss.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackModeAndVideoTest {

    @Test
    fun playbackMode_parsesStoredValuesWithAudioFallback() {
        assertEquals(PlaybackMode.AUDIO, PlaybackMode.fromStored("AUDIO"))
        assertEquals(PlaybackMode.VIDEO, PlaybackMode.fromStored("video"))
        assertEquals(PlaybackMode.AUDIO, PlaybackMode.fromStored("unknown"))
        assertEquals(PlaybackMode.AUDIO, PlaybackMode.fromStored(null))
    }

    @Test
    fun playbackMode_roundTripsInBackupCodec() {
        val settings = AppSettings(playbackMode = PlaybackMode.VIDEO)
        val encoded = BackupCodec.encodeFullBackup(emptyList(), emptyList(), emptyList(), settings)
        val decoded = BackupCodec.decode(encoded)
        assertEquals(PlaybackMode.VIDEO, decoded.settings?.playbackMode)
    }

    @Test
    fun pickBestVideoStream_prefersMuxedMp4AndHonorsQualityCap() {
        val candidates = listOf(
            VideoStreamCandidate("https://v/muxed360", 360, "360p", isMuxed = true, isMp4 = true),
            VideoStreamCandidate("https://v/muxed720", 720, "720p", isMuxed = true, isMp4 = true),
            VideoStreamCandidate("https://v/only1080", 1080, "1080p", isMuxed = false, isMp4 = true),
            VideoStreamCandidate("https://v/only480", 480, "480p", isMuxed = false, isMp4 = true)
        )

        assertEquals(
            "https://v/muxed720",
            YtMusicRepository.pickBestVideoStream(candidates, AudioQuality.HIGH)?.url
        )
        assertEquals(
            "https://v/muxed360",
            YtMusicRepository.pickBestVideoStream(candidates, AudioQuality.MEDIUM)?.url
        )
        assertEquals(
            "https://v/muxed360",
            YtMusicRepository.pickBestVideoStream(candidates, AudioQuality.LOW)?.url
        )
        // Falls back to video-only adaptive MP4 when muxed streams are excluded
        val fallback = YtMusicRepository.pickBestVideoStream(
            candidates,
            AudioQuality.MEDIUM,
            excludeUrls = setOf("https://v/muxed360", "https://v/muxed720")
        )
        assertNotNull(fallback)
        assertEquals("https://v/only480", fallback!!.url)
        assertFalse(fallback.isMuxed)
        assertNull(YtMusicRepository.pickBestVideoStream(emptyList(), AudioQuality.HIGH))
    }

    @Test
    fun parsePlayerResponse_extractsMuxedVideoStream() {
        val json = """
            {
              "playabilityStatus": {"status": "OK"},
              "videoDetails": {"videoId": "vid1", "title": "Song", "author": "Artist", "lengthSeconds": "180"},
              "streamingData": {
                "formats": [
                  {"mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"", "height": 360, "qualityLabel": "360p", "url": "https://stream/v360"}
                ],
                "adaptiveFormats": [
                  {"mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "averageBitrate": 128000, "url": "https://stream/a128"},
                  {"mimeType": "video/mp4; codecs=\"avc1.4d401f\"", "height": 720, "qualityLabel": "720p", "url": "https://stream/v720"}
                ]
              }
            }
        """.trimIndent()
        val outcome = InnerTubeStreamFallback.parsePlayerResponse(json, "vid1", AudioQuality.HIGH, "ANDROID")
            as InnerTubePlayerOutcome.StreamFound
        assertEquals("https://stream/v360", outcome.videoStreamUrl)
        assertEquals("360p", outcome.videoQualityLabel)
        assertTrue(outcome.videoIsMuxed)
    }
}
