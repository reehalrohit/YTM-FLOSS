package io.github.reehalrohit.ytmfloss.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsRepositoryTest {

    @Test
    fun parseLrc_handlesMultipleTagsAndFractionalMillis() {
        val lrc = """
            [00:10.5]First line
            [01:02.25][01:30.125]Repeated chorus
            [00:05]Intro line
            [00:20.00]
            not a lyric timestamp
        """.trimIndent()

        val parsed = LyricsRepository.parseLrc(lrc)
        assertEquals(4, parsed.size)
        assertEquals(LyricLine(5_000L, "Intro line"), parsed[0])
        assertEquals(LyricLine(10_500L, "First line"), parsed[1])
        assertEquals(LyricLine(62_250L, "Repeated chorus"), parsed[2])
        assertEquals(LyricLine(90_125L, "Repeated chorus"), parsed[3])
    }

    @Test
    fun cleanQueryText_stripsNoiseBracketsPipesAndFeat() {
        assertEquals(
            "Midnight City Drake",
            LyricsRepository.cleanQueryText("Midnight City (Official Video) [4K] feat. Drake | Full Song")
        )
        assertEquals(
            "Kesariya Arijit",
            LyricsRepository.cleanQueryText("Kesariya ft. Arijit (Lyrics)")
        )
    }

    @Test
    fun cleanArtistText_preservesMusicInsideName() {
        assertEquals("Music Travel Love", LyricsRepository.cleanArtistText("Music Travel Love - Topic"))
        assertEquals("Coldplay", LyricsRepository.cleanArtistText("ColdplayVEVO"))
        assertEquals("Coldplay", LyricsRepository.cleanArtistText("Coldplay Official Music"))
    }

    @Test
    fun selectBestLrclibCandidate_prefersMatchingVersionQualifiers() {
        val arr = org.json.JSONArray(
            """
            [
              {"trackName": "Blinding Lights", "syncedLyrics": "[00:05.00]Studio version"},
              {"trackName": "Blinding Lights (Remix)", "syncedLyrics": "[00:05.00]Remix version"},
              {"trackName": "Blinding Lights (Live)", "syncedLyrics": "[00:05.00]Live version"}
            ]
            """.trimIndent()
        )
        val remix = LyricsRepository.selectBestLrclibCandidate(arr, "Blinding Lights (Remix)")
        assertEquals("Remix version", remix?.syncedLines?.firstOrNull()?.text)

        val studio = LyricsRepository.selectBestLrclibCandidate(arr, "Blinding Lights")
        assertEquals("Studio version", studio?.syncedLines?.firstOrNull()?.text)

        val live = LyricsRepository.selectBestLrclibCandidate(arr, "Blinding Lights Live at Wembley")
        assertEquals("Live version", live?.syncedLines?.firstOrNull()?.text)
    }
}
