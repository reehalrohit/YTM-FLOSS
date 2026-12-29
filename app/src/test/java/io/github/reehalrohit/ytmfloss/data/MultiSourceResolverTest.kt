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

        val proxiedJson = """
            {
              "title": "Inv Song",
              "author": "Inv Artist",
              "lengthSeconds": 195,
              "adaptiveFormats": [
                {"type": "audio/mp4; codecs=\"mp4a.40.2\"", "itag": "139", "url": "https://rr1---sn.googlevideo.com/videoplayback?itag=139", "bitrate": "50000"},
                {"type": "audio/mp4; codecs=\"mp4a.40.2\"", "itag": "140", "url": "https://rr1---sn.googlevideo.com/videoplayback?itag=140", "bitrate": "128000"}
              ]
            }
        """.trimIndent()
        val proxied = MultiSourceResolver.parseInvidiousStreams(
            jsonBody = proxiedJson,
            quality = AudioQuality.MEDIUM,
            instanceBase = "https://inv.example",
            videoId = "abc123"
        )
        assertNotNull(proxied)
        assertEquals("https://inv.example/latest_version?id=abc123&itag=140&local=true", proxied!!.streamUrl)
        assertTrue(MultiSourceResolver.isInvidiousLocalProxyUrl(proxied.streamUrl))
        assertFalse(MultiSourceResolver.isInvidiousLocalProxyUrl("https://rr1---sn.googlevideo.com/videoplayback?itag=140"))
        assertEquals("Invidious", MultiSourceResolver.detectSourceTag(proxied.formatLabel))
        assertEquals("Piped", MultiSourceResolver.detectSourceTag("M4A • Piped"))
        assertEquals("Audius", MultiSourceResolver.detectSourceTag("MP3 • Audius Open"))
        assertEquals(null, MultiSourceResolver.detectSourceTag("M4A"))

        val proxyExcluded = MultiSourceResolver.parseInvidiousStreams(
            jsonBody = proxiedJson,
            quality = AudioQuality.MEDIUM,
            excludeStreamUrls = setOf(
                "https://inv.example/latest_version?id=abc123&itag=140&local=true",
                "https://inv.example/latest_version?id=abc123&itag=139&local=true"
            ),
            instanceBase = "https://inv.example",
            videoId = "abc123"
        )
        assertNotNull(proxyExcluded)
        assertEquals("https://rr1---sn.googlevideo.com/videoplayback?itag=140", proxyExcluded!!.streamUrl)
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

    @Test
    fun parsesRemoteSourcesConfigAndFiltersInvalidUrls() {
        val json = """
            {
              "schemaVersion": 1,
              "pipedInstances": [
                "https://api.piped.private.coffee/",
                "http://insecure.example.com",
                "https://api.piped.private.coffee"
              ],
              "invidiousInstances": [
                "https://yt.chocolatemoo53.com",
                "not-a-url"
              ],
              "audiusApiBase": "https://api.audius.co/v1/"
            }
        """.trimIndent()

        val parsed = MultiSourceResolver.parseRemoteSourcesConfig(json)
        assertNotNull(parsed)
        assertEquals(listOf("https://api.piped.private.coffee"), parsed!!.pipedInstances)
        assertEquals(listOf("https://yt.chocolatemoo53.com"), parsed.invidiousInstances)
        assertEquals("https://api.audius.co/v1", parsed.audiusApiBase)
    }

    @Test
    fun rejectsEmptyOrInvalidRemoteSourcesConfig() {
        assertEquals(null, MultiSourceResolver.parseRemoteSourcesConfig("{}"))
        assertEquals(
            null,
            MultiSourceResolver.parseRemoteSourcesConfig("""{"pipedInstances":["http://bad"],"audiusApiBase":""}""")
        )
    }
}
