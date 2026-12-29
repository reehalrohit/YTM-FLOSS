package io.github.reehalrohit.ytmfloss.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException

class StreamFallbackTest {

    @Test
    fun parsePlayerResponse_picksDirectAudioByQualityAndSkipsCiphered() {
        val json = """
            {
              "playabilityStatus": {"status": "OK"},
              "videoDetails": {
                "videoId": "abc123",
                "title": "Louie V",
                "author": "Cheema Y",
                "lengthSeconds": "195",
                "viewCount": "4500000",
                "thumbnail": {
                  "thumbnails": [
                    {"url": "https://img/small.jpg", "width": 120},
                    {"url": "https://img/large.jpg", "width": 640}
                  ]
                }
              },
              "streamingData": {
                "adaptiveFormats": [
                  {"mimeType": "video/mp4; codecs=\"avc1\"", "bitrate": 800000, "url": "https://stream/video"},
                  {"mimeType": "audio/webm; codecs=\"opus\"", "averageBitrate": 160000, "signatureCipher": "s=xyz"},
                  {"mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "averageBitrate": 128000, "url": "https://stream/m4a128"},
                  {"mimeType": "audio/webm; codecs=\"opus\"", "averageBitrate": 64000, "url": "https://stream/opus64"}
                ]
              }
            }
        """.trimIndent()

        val high = InnerTubeStreamFallback.parsePlayerResponse(json, "abc123", AudioQuality.HIGH, "ANDROID_VR")
            as InnerTubePlayerOutcome.StreamFound
        assertEquals("https://stream/m4a128", high.streamUrl)
        assertEquals(128, high.bitrateKbps)
        assertEquals("M4A", high.audioFormat)
        assertEquals("https://img/large.jpg", high.thumbnailUrl)
        assertEquals(195L, high.durationSeconds)

        val low = InnerTubeStreamFallback.parsePlayerResponse(json, "abc123", AudioQuality.LOW, "ANDROID_VR")
            as InnerTubePlayerOutcome.StreamFound
        assertEquals("https://stream/opus64", low.streamUrl)
        assertEquals("OPUS", low.audioFormat)
        assertEquals(1, high.fallbackStreams.size)
        assertEquals("https://stream/opus64", high.fallbackStreams.first().url)
    }

    @Test
    fun parsePlayerResponse_detectsRedirectedVideoId() {
        val json = """
            {
              "playabilityStatus": {"status": "UNPLAYABLE"},
              "videoDetails": {"videoId": "newId999"}
            }
        """.trimIndent()
        val outcome = InnerTubeStreamFallback.parsePlayerResponse(json, "oldId111", AudioQuality.HIGH, "ANDROID_MUSIC")
        assertEquals(InnerTubePlayerOutcome.Redirected("newId999"), outcome)
    }

    @Test
    fun parsePlayerResponse_returnsNullWhenUnplayableWithoutRedirect() {
        val json = """
            {
              "playabilityStatus": {"status": "UNPLAYABLE", "reason": "This video is not available"},
              "videoDetails": {"videoId": "sameId"}
            }
        """.trimIndent()
        assertNull(InnerTubeStreamFallback.parsePlayerResponse(json, "sameId", AudioQuality.HIGH, "IOS"))
    }

    @Test
    fun scoreFallbackCandidate_favorsMatchingSongAndRejectsMismatch() {
        val target = TrackItem(
            title = "Louie V (feat. Gurlez Akhtar)",
            artist = "Cheema Y",
            url = "https://www.youtube.com/watch?v=orig",
            thumbnailUrl = null,
            durationSeconds = 195L
        )
        val goodMatch = TrackItem(
            title = "Louie V | Cheema Y (Official Audio)",
            artist = "Cheema Y - Topic",
            url = "https://www.youtube.com/watch?v=alt1",
            thumbnailUrl = null,
            durationSeconds = 197L
        )
        val wrongSong = TrackItem(
            title = "Completely Different Track",
            artist = "Someone Else",
            url = "https://www.youtube.com/watch?v=other",
            thumbnailUrl = null,
            durationSeconds = 210L
        )

        val goodScore = YtMusicRepository.scoreFallbackCandidate(target, goodMatch)
        val wrongScore = YtMusicRepository.scoreFallbackCandidate(target, wrongSong)
        val selfScore = YtMusicRepository.scoreFallbackCandidate(target, target)

        assertTrue("Expected good match score >= threshold, got $goodScore", goodScore >= YtMusicRepository.MIN_FALLBACK_SCORE)
        assertTrue("Expected wrong song disqualified, got $wrongScore", wrongScore < 0.0)
        assertTrue("Expected self URL disqualified, got $selfScore", selfScore < 0.0)
    }

    @Test
    fun mapReadableError_cleansUpUnplayableException() {
        val mapped = YtMusicRepository.mapReadableError(
            ContentNotAvailableException("Got error UNPLAYABLE: \"This video is not available\"")
        )
        assertTrue(mapped.message!!.contains("unavailable", ignoreCase = true))
        assertTrue(!mapped.message!!.contains("Got error UNPLAYABLE"))
    }
}
