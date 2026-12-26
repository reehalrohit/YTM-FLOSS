package io.github.reehalrohit.ytmfloss.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiSourceResolverTest {

    @Test
    fun parsesPipedStreamsRespectingQuality() {
        val json = """
            {
              "title": "Test Song",
              "uploader": "Test Artist",
              "duration": 210,
              "audioStreams": [
                {"url": "https://p.example/low", "bitrate": 48000, "format": "WEBM"},
                {"url": "https://p.example/med", "bitrate": 128000, "format": "M4A"},
                {"url": "https://p.example/hi", "bitrate": 256000, "format": "M4A"}
              ]
            }
        """.trimIndent()

        val high = MultiSourceResolver.parsePipedStreams(json, AudioQuality.HIGH)
        assertNotNull(high)
        assertEquals("https://p.example/hi", high!!.streamUrl)
        assertEquals("Piped", high.sourceName)
        assertEquals(256, high.bitrateKbps)

        val low = MultiSourceResolver.parsePipedStreams(json, AudioQuality.LOW)
        assertEquals("https://p.example/low", low!!.streamUrl)

        val excluded = MultiSourceResolver.parsePipedStreams(json, AudioQuality.HIGH, setOf("https://p.example/hi"))
        assertEquals("https://p.example/med", excluded!!.streamUrl)
    }

    @Test
    fun parsesInvidiousAdaptiveAudioFormatsOnly() {
        val json = """
            {
              "title": "Inv Song",
              "author": "Inv Artist",
              "lengthSeconds": 195,
              "adaptiveFormats": [
                {"type": "video/mp4; codecs=\"avc1\"", "url": "https://i.example/video", "bitrate": "1200000"},
                {"type": "audio/webm; codecs=\"opus\"", "url": "https://i.example/opus", "bitrate": "160000"},
                {"type": "audio/mp4; codecs=\"mp4a.40.2\"", "url": "https://i.example/m4a", "bitrate": "128000"}
              ]
            }
        """.trimIndent()

        val high = MultiSourceResolver.parseInvidiousStreams(json, AudioQuality.HIGH)
        assertNotNull(high)
        assertEquals("https://i.example/opus", high!!.streamUrl)
        assertEquals("Invidious", high.sourceName)

        val med = MultiSourceResolver.parseInvidiousStreams(json, AudioQuality.MEDIUM)
        assertEquals("https://i.example/m4a", med!!.streamUrl)
    }

    @Test
    fun parsesAudiusTrackListAndIds() {
        val json = """
            {
              "data": [
                {
                  "id": "abc123",
                  "title": "Open Vibes",
                  "duration": 180,
                  "play_count": 4200,
                  "user": {"name": "Indie Creator"},
                  "artwork": {"480x480": "https://art.audius.co/480.jpg"}
                }
              ]
            }
        """.trimIndent()

        val list = MultiSourceResolver.parseAudiusTrackList(json)
        assertEquals(1, list.size)
        assertEquals("audius://abc123", list.first().url)
        assertTrue(MultiSourceResolver.isAudiusUrl(list.first().url))
        assertEquals("abc123", MultiSourceResolver.extractAudiusTrackId(list.first().url))
        assertTrue(MultiSourceResolver.audiusStreamUrl("abc123").contains("/tracks/abc123/stream"))
    }

    @Test
    fun isGoodMatchChecksTitleArtistAndDuration() {
        val target = TrackItem("Midnight City", "M83", "yt://1", null, durationSeconds = 244)
        val good = TrackItem("Midnight City (Radio Edit)", "M83", "audius://x", null, durationSeconds = 240)
        val badDuration = TrackItem("Midnight City", "M83", "audius://y", null, durationSeconds = 60)
        val badArtist = TrackItem("Midnight City", "Someone Else", "audius://z", null, durationSeconds = 244)

        assertTrue(MultiSourceResolver.isGoodMatch(target, good))
        assertFalse(MultiSourceResolver.isGoodMatch(target, badDuration))
        assertFalse(MultiSourceResolver.isGoodMatch(target, badArtist))
    }
}
