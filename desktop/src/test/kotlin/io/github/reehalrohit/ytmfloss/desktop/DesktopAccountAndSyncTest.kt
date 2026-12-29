package io.github.reehalrohit.ytmfloss.desktop

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DesktopAccountAndSyncTest {

    @Test
    fun normalizeCookieInput_handlesHeaderNetscapeAndJson() {
        val header = DesktopAccountStore.normalizeCookieInput("Cookie: SAPISID=abc123; __Secure-3PAPISID=xyz999\r\n")
        assertEquals("SAPISID=abc123; __Secure-3PAPISID=xyz999", header)
        assertTrue(DesktopAccountStore.hasAuthCookies(header))
        assertEquals("xyz999", DesktopAccountStore.extractSapiSid(header))

        val netscape = """
            # Netscape HTTP Cookie File
            .example.com	TRUE	/	TRUE	1900000000	OTHER	ignoreme
            .youtube.com	TRUE	/	TRUE	1900000000	SAPISID	net_sapi
            #HttpOnly_.google.com	TRUE	/	TRUE	1900000000	__Secure-3PAPISID	net_3p
        """.trimIndent()
        val parsedNetscape = DesktopAccountStore.normalizeCookieInput(netscape)
        assertTrue(parsedNetscape.contains("SAPISID=net_sapi"))
        assertTrue(parsedNetscape.contains("__Secure-3PAPISID=net_3p"))
        assertFalse(parsedNetscape.contains("ignoreme"))
        assertEquals("net_3p", DesktopAccountStore.extractSapiSid(parsedNetscape))

        val jsonArr = """
            [
              {"domain": ".other.com", "name": "SKIP", "value": "1"},
              {"domain": "music.youtube.com", "name": "SAPISID", "value": "json_sapi"},
              {"domain": ".youtube.com", "name": "SID", "value": "json_sid"}
            ]
        """.trimIndent()
        val parsedJson = DesktopAccountStore.normalizeCookieInput(jsonArr)
        assertTrue(parsedJson.contains("SAPISID=json_sapi"))
        assertTrue(parsedJson.contains("SID=json_sid"))
        assertFalse(parsedJson.contains("SKIP="))
        assertTrue(DesktopAccountStore.hasAuthCookies(parsedJson))
    }

    @Test
    fun sapiSidHashAndVideoIdExtraction() {
        val hash = DesktopAccountStore.buildSapiSidHash(
            sapisid = "secret",
            origin = "https://music.youtube.com",
            timestampSeconds = 1_700_000_000L
        )
        assertTrue(hash.startsWith("SAPISIDHASH 1700000000_"))
        assertEquals(40, hash.substringAfter("_").length)

        assertEquals("dQw4w9WgXcQ", DesktopAccountStore.extractVideoIdFromUrl("https://music.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", DesktopAccountStore.extractVideoIdFromUrl("https://youtu.be/dQw4w9WgXcQ"))
        assertNull(DesktopAccountStore.extractVideoIdFromUrl("https://example.com/no-id"))
    }

    @Test
    fun accountStore_encryptsCookiesAndWipesOnSignOut() {
        val tmpDir = Files.createTempDirectory("ytm-floss-account-").toFile()
        try {
            val dataFile = File(tmpDir, "account.json")
            val keyFile = File(tmpDir, ".account.key")
            val store = DesktopAccountStore(dataFile = dataFile, keyFile = keyFile)

            assertFalse(store.accountState.value.isSignedIn)
            assertFalse(store.saveCookies("FOO=bar"))
            assertTrue(store.saveCookies("SAPISID=mySuperSecret123; SID=sidValue"))
            assertTrue(store.accountState.value.isSignedIn)

            // Verify raw file does NOT store plaintext cookies
            val rawDiskText = dataFile.readText(Charsets.UTF_8)
            assertFalse(rawDiskText.contains("mySuperSecret123"))
            assertFalse(rawDiskText.contains("sidValue"))

            // Reload from disk with a fresh instance
            val reloaded = DesktopAccountStore(dataFile = dataFile, keyFile = keyFile)
            assertTrue(reloaded.accountState.value.isSignedIn)
            assertEquals("SAPISID=mySuperSecret123; SID=sidValue", reloaded.getCookieHeader())

            reloaded.updateProfile("Rohit", "@rohit", "https://img/avatar.png", 123456L)
            assertEquals("Rohit", reloaded.accountState.value.name)
            assertEquals("@rohit", reloaded.accountState.value.handle)
            assertEquals(123456L, reloaded.accountState.value.lastSyncedMs)

            reloaded.signOut()
            assertFalse(reloaded.accountState.value.isSignedIn)
            assertNull(reloaded.getCookieHeader())
            assertFalse(dataFile.exists())
            assertFalse(keyFile.exists())
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun syncClient_parsesItemsAndMergesLibraryWithoutDuplicates() {
        assertEquals(195L, DesktopYtMusicSyncClient.parseDurationToSeconds("3:15"))
        assertEquals(3725L, DesktopYtMusicSyncClient.parseDurationToSeconds("1:02:05"))

        val itemJson = JSONObject(
            """
            {
              "playlistItemData": {"videoId": "abc12345678"},
              "flexColumns": [
                {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Synced Song"}]}}},
                {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Song"}, {"text": " • "}, {"text": "Cool Artist"}, {"text": " • "}, {"text": "3:20"}]}}}
              ],
              "thumbnail": {"musicThumbnailRenderer": {"thumbnail": {"thumbnails": [{"url": "https://img/small.jpg", "width": 60}, {"url": "https://img/big.jpg", "width": 544}]}}}
            }
            """.trimIndent()
        )
        val parsed = DesktopYtMusicSyncClient.parseResponsiveListItem(itemJson)
        assertNotNull(parsed)
        assertEquals("Synced Song", parsed!!.title)
        assertEquals("Cool Artist", parsed.artist)
        assertEquals("https://www.youtube.com/watch?v=abc12345678", parsed.url)
        assertEquals(200L, parsed.durationSeconds)
        assertEquals("https://img/big.jpg", parsed.thumbnailUrl)

        val localOnly = DesktopTrack("Local Fav", "Local Artist", "https://www.youtube.com/watch?v=local123456")
        val current = DesktopLibraryData(
            likedTracks = listOf(localOnly, parsed),
            playlists = listOf(DesktopPlaylist("p1", "Favorites", listOf(localOnly)))
        )
        val summary = DesktopSyncSummary(
            accountName = "Rohit",
            likedTracks = listOf(parsed),
            historyTracks = listOf(parsed),
            playlists = listOf(
                "Favorites" to listOf(parsed),
                "Cloud Mix" to listOf(parsed)
            ),
            syncedAtMs = 999L
        )
        val merged = DesktopYtMusicSyncClient.mergeIntoLibrary(current, summary)
        assertEquals(2, merged.likedTracks.size)
        assertEquals(1, merged.recentTracks.size)
        assertEquals(2, merged.playlists.size)
        assertEquals(2, merged.playlists.first { it.name == "Favorites" }.tracks.size)
    }
}
