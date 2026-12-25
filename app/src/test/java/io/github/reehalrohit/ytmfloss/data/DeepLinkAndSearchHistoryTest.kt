package io.github.reehalrohit.ytmfloss.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeepLinkAndSearchHistoryTest {

    @Test
    fun deepLinkParser_parsesTracksPlaylistsAndArtists() {
        assertEquals(
            DeepLinkTarget.Track("https://www.youtube.com/watch?v=dQw4w9WgXcQ"),
            DeepLinkParser.parseUrl("https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=RDAMVM")
        )
        assertEquals(
            DeepLinkTarget.Track("https://www.youtube.com/watch?v=dQw4w9WgXcQ"),
            DeepLinkParser.parseUrl("https://youtu.be/dQw4w9WgXcQ?si=abc")
        )
        assertEquals(
            DeepLinkTarget.Track("https://www.youtube.com/watch?v=dQw4w9WgXcQ"),
            DeepLinkParser.parseUrl("https://www.youtube.com/shorts/dQw4w9WgXcQ")
        )
        assertEquals(
            DeepLinkTarget.Playlist("https://www.youtube.com/playlist?list=PL4fGSI1pDJn6puJdseH2Rt9sMvt9E2M4i"),
            DeepLinkParser.parseUrl("https://music.youtube.com/playlist?list=PL4fGSI1pDJn6puJdseH2Rt9sMvt9E2M4i")
        )
        assertEquals(
            DeepLinkTarget.Artist("https://www.youtube.com/channel/UC_x5XG1OV2P6uZZ5FSM9Ttw"),
            DeepLinkParser.parseUrl("https://music.youtube.com/channel/UC_x5XG1OV2P6uZZ5FSM9Ttw/")
        )
        assertEquals(
            DeepLinkTarget.Artist("https://www.youtube.com/@cheemay"),
            DeepLinkParser.parseUrl("https://www.youtube.com/@cheemay")
        )
    }

    @Test
    fun deepLinkParser_extractsUrlFromSharedTextAndRejectsNonYouTube() {
        assertEquals(
            DeepLinkTarget.Track("https://www.youtube.com/watch?v=dQw4w9WgXcQ"),
            DeepLinkParser.parseFromText("Check out this track! https://youtu.be/dQw4w9WgXcQ.")
        )
        assertNull(DeepLinkParser.parseUrl("https://example.com/watch?v=dQw4w9WgXcQ"))
        assertNull(DeepLinkParser.parseFromText("just some plain text"))
        assertNull(DeepLinkParser.parseUrl("https://www.youtube.com/watch?v=short"))
    }

    @Test
    fun searchHistory_deduplicatesCapsAndRoundTrips() {
        var list = emptyList<String>()
        list = SearchHistoryStore.addQuery(list, "a") // too short (<2)
        assertEquals(emptyList<String>(), list)

        list = SearchHistoryStore.addQuery(list, "Cheema Y", maxItems = 3)
        list = SearchHistoryStore.addQuery(list, "AP Dhillon", maxItems = 3)
        list = SearchHistoryStore.addQuery(list, "cheema y", maxItems = 3)
        assertEquals(listOf("cheema y", "AP Dhillon"), list)

        list = SearchHistoryStore.addQuery(list, "Sidhu", maxItems = 3)
        list = SearchHistoryStore.addQuery(list, "Karan Aujla", maxItems = 3)
        assertEquals(listOf("Karan Aujla", "Sidhu", "cheema y"), list)

        val restored = SearchHistoryStore.deserialize(SearchHistoryStore.serialize(list))
        assertEquals(list, restored)

        val removed = SearchHistoryStore.removeQuery(restored, "sidhu")
        assertEquals(listOf("Karan Aujla", "cheema y"), removed)
    }
}
