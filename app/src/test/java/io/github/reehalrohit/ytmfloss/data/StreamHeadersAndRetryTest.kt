package io.github.reehalrohit.ytmfloss.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class StreamHeadersAndRetryTest {

    @Test
    fun resolveStreamHeaders_alignsUserAgentAndOriginWithClientParam() {
        val android = InnerTubeStreamFallback.resolveStreamHeaders(
            "https://rr1---sn.googlevideo.com/videoplayback?itag=140&c=ANDROID"
        )
        assertEquals(InnerTubeStreamFallback.ANDROID_USER_AGENT, android.userAgent)
        assertNull(android.origin)

        val ios = InnerTubeStreamFallback.resolveStreamHeaders(
            "https://rr1---sn.googlevideo.com/videoplayback?itag=140&c=IOS"
        )
        assertEquals(InnerTubeStreamFallback.IOS_USER_AGENT, ios.userAgent)

        val music = InnerTubeStreamFallback.resolveStreamHeaders(
            "https://rr1---sn.googlevideo.com/videoplayback?itag=251&c=ANDROID_MUSIC"
        )
        assertEquals(InnerTubeStreamFallback.ANDROID_MUSIC_USER_AGENT, music.userAgent)

        val vr = InnerTubeStreamFallback.resolveStreamHeaders(
            "https://rr1---sn.googlevideo.com/videoplayback?itag=251&c=ANDROID_VR"
        )
        assertEquals(InnerTubeStreamFallback.ANDROID_VR_USER_AGENT, vr.userAgent)

        val vision = InnerTubeStreamFallback.resolveStreamHeaders(
            "https://rr1---sn.googlevideo.com/videoplayback?itag=251&c=VISIONOS"
        )
        assertTrue(
            "Expected native visionOS UA, got: ${vision.userAgent}",
            vision.userAgent.contains("com.google.visionos.youtube", ignoreCase = true)
        )
        assertNull(vision.origin)

        val webRemix = InnerTubeStreamFallback.resolveStreamHeaders(
            "https://rr1---sn.googlevideo.com/videoplayback?itag=251&c=WEB_REMIX"
        )
        assertEquals("https://music.youtube.com", webRemix.origin)
        assertEquals("https://music.youtube.com/", webRemix.referer)

        val unknown = InnerTubeStreamFallback.resolveStreamHeaders(
            "https://rr1---sn.googlevideo.com/videoplayback?itag=251"
        )
        assertEquals(OkHttpDownloader.USER_AGENT, unknown.userAgent)
    }

    @Test
    fun ensureCpnParam_appendsOnlyWhenNeeded() {
        val fixedRandom = Random(42)
        val visionUrl = "https://rr1---sn.googlevideo.com/videoplayback?itag=251&c=VISIONOS"
        val decorated = InnerTubeStreamFallback.ensureCpnParam(visionUrl, fixedRandom)
        val cpn = InnerTubeStreamFallback.extractQueryParam(decorated, "cpn")
        assertNotNull(cpn)
        assertEquals(16, cpn!!.length)

        // Existing cpn is preserved
        val existing = "$visionUrl&cpn=ALREADY_SET_1234"
        assertEquals(existing, InnerTubeStreamFallback.ensureCpnParam(existing, fixedRandom))

        // ANDROID URLs are untouched
        val androidUrl = "https://rr1---sn.googlevideo.com/videoplayback?itag=140&c=ANDROID"
        assertEquals(androidUrl, InnerTubeStreamFallback.ensureCpnParam(androidUrl, fixedRandom))

        // Non-googlevideo URLs are untouched
        val otherUrl = "https://example.com/audio.mp3?c=IOS"
        assertEquals(otherUrl, InnerTubeStreamFallback.ensureCpnParam(otherUrl, fixedRandom))
    }

    @Test
    fun orderAudioCandidates_putsDistinctFormatSecondAndSkipsExcluded() {
        val candidates = listOf(
            AudioStreamCandidate("https://s/opus160", 160, "WEB_OPUS"),
            AudioStreamCandidate("https://s/opus128", 128, "WEB_OPUS"),
            AudioStreamCandidate("https://s/m4a128", 128, "M4A"),
            AudioStreamCandidate("https://s/m4a48", 48, "M4A")
        )

        val ordered = YtMusicRepository.orderAudioCandidates(candidates, AudioQuality.HIGH)
        assertEquals("https://s/opus160", ordered[0].url)
        assertEquals("https://s/m4a128", ordered[1].url) // Distinct format prioritized for 403 retry
        assertEquals("https://s/m4a48", ordered[2].url)
        assertEquals("https://s/opus128", ordered[3].url)

        val afterExcludingOpus = YtMusicRepository.orderAudioCandidates(
            candidates,
            AudioQuality.HIGH,
            excludeUrls = setOf("https://s/opus160")
        )
        assertEquals("https://s/opus128", afterExcludingOpus[0].url)
        assertEquals("https://s/m4a128", afterExcludingOpus[1].url)
    }

    @Test
    fun fallbackClients_prioritizeAndroidAndIosWith2AmbParams() {
        val labels = InnerTubeStreamFallback.FALLBACK_CLIENTS.map { it.label }
        assertTrue(labels.indexOf("ANDROID") < labels.indexOf("ANDROID_VR"))
        assertTrue(labels.indexOf("IOS") < labels.indexOf("ANDROID_VR"))

        val androidSpec = InnerTubeStreamFallback.FALLBACK_CLIENTS.first { it.label == "ANDROID" }
        val payload = InnerTubeStreamFallback.buildPlayerPayload("vid1", androidSpec, "en", "IN")
        assertTrue(payload.contains("\"params\":\"2AMB\""))
        assertTrue(labels.contains("VISIONOS"))
        assertTrue(!labels.contains("TVHTML5_SIMPLY_EMBEDDED_PLAYER"))
    }

    @Test
    fun resolveStreamHeaders_handlesTvEmbeddedClient() {
        val tv = InnerTubeStreamFallback.resolveStreamHeaders(
            "https://rr1---sn.googlevideo.com/videoplayback?itag=140&c=TVHTML5_SIMPLY_EMBEDDED_PLAYER"
        )
        assertEquals(InnerTubeStreamFallback.TV_EMBEDDED_USER_AGENT, tv.userAgent)
        assertEquals("https://www.youtube.com", tv.origin)
        assertEquals("https://www.youtube.com/", tv.referer)
    }

    @Test
    fun isStreamUrlExpiringSoon_detectsExpiredAndNearExpiryUrls() {
        val now = 1_700_000_000L
        val expired = "https://rr1---sn.googlevideo.com/videoplayback?expire=${now - 10}"
        val soon = "https://rr1---sn.googlevideo.com/videoplayback?expire=${now + 60}"
        val fresh = "https://rr1---sn.googlevideo.com/videoplayback?expire=${now + 3600}"
        val missing = "https://rr1---sn.googlevideo.com/videoplayback?itag=140"
        val other = "https://api.audius.co/v1/tracks/1/stream?expire=${now - 10}"

        assertTrue(InnerTubeStreamFallback.isStreamUrlExpiringSoon(expired, nowEpochSec = now))
        assertTrue(InnerTubeStreamFallback.isStreamUrlExpiringSoon(soon, nowEpochSec = now))
        assertTrue(!InnerTubeStreamFallback.isStreamUrlExpiringSoon(fresh, nowEpochSec = now))
        assertTrue(!InnerTubeStreamFallback.isStreamUrlExpiringSoon(missing, nowEpochSec = now))
        assertTrue(!InnerTubeStreamFallback.isStreamUrlExpiringSoon(other, nowEpochSec = now))
    }
}
