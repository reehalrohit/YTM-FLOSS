package io.github.reehalrohit.ytmfloss.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DesktopCoreTest {

    @Test
    fun parseLrcAndFindActiveLine() {
        val raw = """
            [00:05.00]First line
            [00:12.50]Second line
            [01:02.100]Chorus line
        """.trimIndent()
        val lines = DesktopLyricsRepo.parseLrc(raw)
        assertEquals(3, lines.size)
        assertEquals(5_000L, lines[0].timeMs)
        assertEquals(12_500L, lines[1].timeMs)
        assertEquals(62_100L, lines[2].timeMs)
        assertEquals(0, DesktopLyricsRepo.findActiveIndex(lines, 6_000L))
        assertEquals(1, DesktopLyricsRepo.findActiveIndex(lines, 15_000L))
        assertEquals(2, DesktopLyricsRepo.findActiveIndex(lines, 70_000L))
    }

    @Test
    fun parseLrcOrPlainAndOffsetFormatting() {
        val plain = DesktopLyricsRepo.parseLrcOrPlain("Line one\nLine two", source = "Custom")
        assertTrue(plain.syncedLines.isEmpty())
        assertEquals("Line one\nLine two", plain.plainLyrics)
        assertEquals("0.0s", DesktopLyricsRepo.formatOffset(0L))
        assertEquals("+1.5s", DesktopLyricsRepo.formatOffset(1500L))
        assertEquals("-0.5s", DesktopLyricsRepo.formatOffset(-500L))
    }

    @Test
    fun libraryCodecRoundTrip() {
        val t = DesktopTrack("Song", "Artist", "https://music.youtube.com/watch?v=abc12345678", null, 200L)
        val dl = DesktopDownloadedTrack(t, "/tmp/song.m4a", 3_500_000L, 128, "M4A", 1_700_000_000L)
        val stat = DesktopTrackStat(t.url, t.title, t.artist, 4, 800_000L, 1_700_000_000L)
        val data = DesktopLibraryData(
            likedTracks = listOf(t),
            recentTracks = listOf(t),
            playlists = listOf(DesktopPlaylist("p1", "Favorites", listOf(t))),
            downloads = listOf(dl),
            searchHistory = listOf("lofi", "punjabi"),
            stats = mapOf(t.url to stat),
            lyricsOffsetsMs = mapOf(t.url to -500L),
            customLyrics = mapOf(t.url to "[00:01.00]Hello"),
            lastQueue = DesktopQueueSnapshot(listOf(t), 0, 12_000L),
            lastSeenVersion = "1.8.0",
            settings = DesktopSettings(
                regionCode = "US",
                audioQuality = DesktopAudioQuality.MEDIUM,
                autoplayRelated = false,
                dynamicColors = false,
                amoledTheme = true,
                sponsorBlockEnabled = true,
                hideExplicit = true,
                romanizeLyrics = true,
                autoDownloadLiked = true,
                maxDownloadStorageMb = 1024,
                autoCheckUpdates = false,
                skippedUpdateVersion = "1.9.0",
                localMusicFolder = "/tmp/music",
                volume = 0.6f,
                eqSettings = DesktopEqSettings(true, DesktopEqPreset.BASS, DesktopEqPreset.BASS.gainsDb),
                playbackMode = DesktopPlaybackMode.VIDEO,
                automixEnabled = true,
                crossfadeSeconds = 7
            )
        )
        val decoded = DesktopLibraryCodec.decode(DesktopLibraryCodec.encode(data))
        assertEquals(1, decoded.likedTracks.size)
        assertEquals(1, decoded.downloads.size)
        assertEquals(listOf("lofi", "punjabi"), decoded.searchHistory)
        assertEquals(4, decoded.stats[t.url]?.playCount)
        assertEquals(-500L, decoded.lyricsOffsetsMs[t.url])
        assertEquals("[00:01.00]Hello", decoded.customLyrics[t.url])
        assertEquals(0, decoded.lastQueue.currentIndex)
        assertEquals("1.8.0", decoded.lastSeenVersion)
        assertEquals("US", decoded.settings.regionCode)
        assertEquals(DesktopAudioQuality.MEDIUM, decoded.settings.audioQuality)
        assertEquals(false, decoded.settings.autoplayRelated)
        assertEquals(false, decoded.settings.dynamicColors)
        assertEquals(true, decoded.settings.amoledTheme)
        assertEquals(true, decoded.settings.sponsorBlockEnabled)
        assertEquals(true, decoded.settings.hideExplicit)
        assertEquals(true, decoded.settings.romanizeLyrics)
        assertEquals(true, decoded.settings.autoDownloadLiked)
        assertEquals(1024, decoded.settings.maxDownloadStorageMb)
        assertEquals(false, decoded.settings.autoCheckUpdates)
        assertEquals("1.9.0", decoded.settings.skippedUpdateVersion)
        assertEquals("/tmp/music", decoded.settings.localMusicFolder)
        assertEquals(0.6f, decoded.settings.volume, 0.01f)
        assertTrue(decoded.settings.eqSettings.enabled)
        assertEquals(DesktopEqPreset.BASS, decoded.settings.eqSettings.preset)
        assertEquals(DesktopPlaybackMode.VIDEO, decoded.settings.playbackMode)
        assertEquals(true, decoded.settings.automixEnabled)
        assertEquals(7, decoded.settings.crossfadeSeconds)
        assertEquals(9, DesktopAutomixMath.computeCrossfadeSeconds("Club Remix", 220_000L, "Dance Mix", 220_000L, 0, true))
        assertEquals(7, DesktopAutomixMath.computeCrossfadeSeconds("Track A", 220_000L, "Track B", 220_000L, 7, false))
        assertEquals("Diljit - Lover.m4a", DesktopDownloadPolicy.sanitizeFileName("Diljit", "Lover", "m4a"))
        assertTrue(DesktopDownloadPolicy.isRetryableHttpCode(503))
        assertFalse(DesktopDownloadPolicy.isTransferComplete(50L, 200L))
        assertTrue(DesktopDownloadPolicy.isTransferComplete(200L, 200L))
    }

    @Test
    fun streamHeadersMatchClientParam() {
        val ios = DesktopHttpClient.resolveStreamHeaders("https://rr1.googlevideo.com/videoplayback?c=IOS&itag=140")
        assertTrue(ios.userAgent.contains("ios"))
        val android = DesktopHttpClient.resolveStreamHeaders("https://rr1.googlevideo.com/videoplayback?c=ANDROID_MUSIC&itag=140")
        assertTrue(android.userAgent.contains("Android"))
        val web = DesktopHttpClient.resolveStreamHeaders("https://rr1.googlevideo.com/videoplayback?c=WEB_REMIX&itag=140")
        assertEquals("https://music.youtube.com", web.origin)
    }

    @Test
    fun repeatModeAndFormatters() {
        assertEquals(DesktopRepeatMode.ALL, DesktopRepeatMode.OFF.next())
        assertEquals(DesktopRepeatMode.ONE, DesktopRepeatMode.ALL.next())
        assertEquals(DesktopRepeatMode.OFF, DesktopRepeatMode.ONE.next())
        assertEquals("3:05", DesktopFormat.time(185_000L))
        assertEquals("1.5M", DesktopFormat.count(1_500_000L))
        assertEquals("1.5 MB", DesktopFormat.bytes(1_572_864L))
        assertEquals("1.25x", DesktopFormat.speed(1.25f))
        assertEquals("1x", DesktopFormat.speed(1.0f))
        assertEquals("1h 5m", DesktopFormat.durationSummary(65 * 60_000L))
    }

    @Test
    fun eqMathAndSleepTimerFadeOut() {
        val clamped = DesktopEqMath.clampGains(listOf(-20.0, 5.0, 20.0))
        assertEquals(DesktopEqMath.BAND_COUNT, clamped.size)
        assertEquals(-12.0, clamped[0], 0.01)
        assertEquals(5.0, clamped[1], 0.01)
        assertEquals(12.0, clamped[2], 0.01)
        assertEquals(0.0, clamped[9], 0.01)

        assertEquals(1f, DesktopSleepTimerMath.volumeFactor(15), 0.001f)
        assertEquals(0.5f, DesktopSleepTimerMath.volumeFactor(5), 0.001f)
        assertEquals(0f, DesktopSleepTimerMath.volumeFactor(0), 0.001f)
    }

    @Test
    fun sponsorBlockParsesAndMatches() {
        val json = """[{"segment":[12.0, 20.0]}, {"segment":[2.0, 5.0]}]"""
        val segs = DesktopSponsorBlock.parseSegments(json)
        assertEquals(2, segs.size)
        assertEquals(2_000L, segs[0].startMs)
        assertNotNull(DesktopSponsorBlock.activeSegmentAt(segs, 3_000L))
        assertNull(DesktopSponsorBlock.activeSegmentAt(segs, 8_000L))
        assertNotNull(DesktopSponsorBlock.activeSegmentAt(segs, 15_000L))
    }

    @Test
    fun evictionPolicyProtectsActiveTrack() {
        val mb = 1024L * 1024L
        val a = DesktopDownloadedTrack(DesktopTrack("A", "X", "u1"), "/a", 300 * mb, 128, "M4A", 1L)
        val b = DesktopDownloadedTrack(DesktopTrack("B", "X", "u2"), "/b", 300 * mb, 128, "M4A", 2L)
        val c = DesktopDownloadedTrack(DesktopTrack("C", "X", "u3"), "/c", 300 * mb, 128, "M4A", 3L)
        val evicted = DesktopEvictionPolicy.selectUrlsToEvict(listOf(a, b, c), maxStorageMb = 600, protectedUrl = "u1")
        assertEquals(listOf("u2"), evicted)
        assertEquals("1 GB", DesktopEvictionPolicy.formatLimit(1024))
        assertEquals("Unlimited", DesktopEvictionPolicy.formatLimit(0))
    }

    @Test
    fun romanizerHandlesDevanagariGurmukhiHangul() {
        assertTrue(DesktopLyricsRomanizer.hasNonLatinScript("दिल"))
        assertFalse(DesktopLyricsRomanizer.hasNonLatinScript("Hello World"))
        assertTrue(DesktopLyricsRomanizer.romanize("दिल").isNotBlank())
        assertTrue(DesktopLyricsRomanizer.romanize("ਦਿਲ").isNotBlank())
        assertTrue(DesktopLyricsRomanizer.romanize("사랑").contains("sa"))
    }

    @Test
    fun contentFilterAndPlaylistTools() {
        val clean = DesktopTrack("Morning Light", "Artist A", "https://music.youtube.com/watch?v=11111111111", durationSeconds = 180)
        val dirty = DesktopTrack("Night (Explicit)", "Artist B", "https://music.youtube.com/watch?v=22222222222", durationSeconds = 120)
        val dupe = DesktopTrack("Morning Light", "Artist A", "https://youtu.be/11111111111", durationSeconds = 180)

        assertEquals(listOf(clean), DesktopContentFilter.filter(listOf(clean, dirty), hideExplicit = true))
        assertEquals(1, DesktopPlaylistTools.countDuplicates(listOf(clean, dirty, dupe)))
        assertEquals(2, DesktopPlaylistTools.deduplicate(listOf(clean, dirty, dupe)).size)
        assertEquals(listOf(dirty, clean), DesktopPlaylistTools.sort(listOf(clean, dirty), DesktopPlaylistSort.DURATION_ASC))
        assertEquals(listOf(dirty, clean), DesktopPlaylistTools.moveItem(listOf(clean, dirty), 0, 1))
    }

    @Test
    fun smartPlaylistsAndStatsSummary() {
        val t1 = DesktopTrack("One", "A1", "u1", durationSeconds = 200)
        val t2 = DesktopTrack("Two", "A2", "u2", durationSeconds = 180)
        var stats = emptyMap<String, DesktopTrackStat>()
        stats = DesktopStatsMath.recordPlay(stats, t1, nowMs = 1_000L)
        stats = DesktopStatsMath.recordPlay(stats, t1, nowMs = 2_000L)
        stats = DesktopStatsMath.recordPlay(stats, t2, nowMs = 10_000_000_000L)

        val summary = DesktopStatsMath.summarize(stats)
        assertEquals(3, summary.totalPlays)
        assertEquals("u1", summary.topTracks.first().url)
        assertEquals("A1", summary.topArtists.first().artist)

        val smart = DesktopSmartPlaylists.build(stats, listOf(t1), listOf(t2), emptyList(), nowMs = 10_000_000_000L)
        assertTrue(smart.any { it.id == "smart_most" })
        assertTrue(smart.any { it.id == "smart_forgotten" })
        assertTrue(smart.any { it.id == "smart_liked" })
    }

    @Test
    fun backupCodecJsonM3uAndCsv() {
        val t = DesktopTrack("Title One", "Artist One", "https://music.youtube.com/watch?v=abc12345678", durationSeconds = 210)
        val pl = DesktopPlaylist("id1", "Road Trip", listOf(t))
        val json = DesktopBackupCodec.exportFullJson(DesktopLibraryData(likedTracks = listOf(t), playlists = listOf(pl)))
        val (liked, pls) = DesktopBackupCodec.parseImport(json)
        assertEquals(1, liked.size)
        assertEquals("Road Trip", pls.first().name)

        val m3u = DesktopBackupCodec.exportPlaylistM3u("Road Trip", listOf(t))
        val (_, m3uPls) = DesktopBackupCodec.parseImport(m3u, "Imported")
        assertEquals(1, m3uPls.first().tracks.size)
        assertEquals("Title One", m3uPls.first().tracks.first().title)

        val csv = "title,artist,url\n\"Song, A\",Artist,https://music.youtube.com/watch?v=xyz12345678"
        val (_, csvPls) = DesktopBackupCodec.parseImport(csv, "CSV")
        assertEquals("Song, A", csvPls.first().tracks.first().title)
    }

    @Test
    fun linksUpdateCheckerAndCrashRedaction() {
        assertEquals("abc12345678", DesktopLinks.extractVideoId("https://music.youtube.com/watch?v=abc12345678"))
        assertEquals("abc12345678", DesktopLinks.extractVideoId("https://youtu.be/abc12345678"))
        assertTrue(DesktopLinks.parse("https://open.spotify.com/track/123") is DesktopLinkTarget.ExternalSearch)
        assertTrue(DesktopLinks.parse("https://www.youtube.com/@artist") is DesktopLinkTarget.Artist)
        assertTrue(DesktopLinks.parse("https://music.youtube.com/watch?v=abc12345678") is DesktopLinkTarget.Track)

        assertTrue(DesktopUpdateChecker.isNewer("desktop-v1.9.0", "1.8.0"))
        assertTrue(DesktopUpdateChecker.isNewer("v2.0.0", "1.8.0"))
        assertFalse(DesktopUpdateChecker.isNewer("desktop-v1.8.0", "1.8.0"))
        assertFalse(DesktopUpdateChecker.isNewer("v1.7.0", "1.8.0"))

        val reqUpdate = DesktopUpdateInfo(
            version = "1.9.5",
            tagName = "v1.9.5",
            releaseUrl = "https://github.com/reehalrohit/YTM-FLOSS/releases/tag/v1.9.5",
            notes = "Mandatory update",
            windowsInstallerUrl = "https://example.com/setup.exe"
        )
        val encodedReq = DesktopUpdateChecker.encodeRequiredUpdate(reqUpdate)
        val decodedReq = DesktopUpdateChecker.decodeRequiredUpdate(encodedReq, "1.9.4")
        assertNotNull(decodedReq)
        assertEquals("1.9.5", decodedReq!!.version)
        assertEquals("https://example.com/setup.exe", decodedReq.windowsInstallerUrl)
        assertNull(DesktopUpdateChecker.decodeRequiredUpdate(encodedReq, "1.9.5"))
        assertNull(DesktopUpdateChecker.decodeRequiredUpdate(encodedReq, "1.9.6"))
        assertNull(DesktopUpdateChecker.decodeRequiredUpdate("{bad", "1.9.4"))

        val redacted = DesktopCrashStore.redact("err SAPISID=secret123; token=abcxyz password=mySecret99")
        assertFalse(redacted.contains("secret123"))
        assertFalse(redacted.contains("abcxyz"))
        assertFalse(redacted.contains("mySecret99"))
    }

    @Test
    fun shareCardsRenderValidPngs() {
        val tempDir = java.nio.file.Files.createTempDirectory("ytm-floss-cards-").toFile()
        try {
            val stats = DesktopStatsSummary(
                totalPlays = 10,
                totalListenMs = 2_400_000L,
                topTracks = listOf(DesktopTrackStat("u1", "Track", "Artist", 5, 1_000_000L)),
                topArtists = listOf(DesktopArtistStat("Artist", 5, 1_000_000L))
            )
            val statsFile = File(tempDir, "stats.png")
            assertTrue(DesktopShareCards.saveStatsCard(stats, 0xFF0033, statsFile))
            assertTrue(statsFile.length() > 1000L)

            val lyricFile = File(tempDir, "lyric.png")
            val track = DesktopTrack("Song", "Artist", "u1")
            assertTrue(DesktopShareCards.saveLyricCard(track, listOf("Line 1", "Line 2"), 0x2255AA, lyricFile))
            assertTrue(lyricFile.length() > 1000L)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun batterySaverAndPowerParsing() {
        val winBat = DesktopPowerManager.parseWindowsBattery("1,64\r\n")
        assertTrue(winBat.isDetected)
        assertTrue(winBat.onBattery)
        assertEquals(64, winBat.batteryPercent)

        val winAc = DesktopPowerManager.parseWindowsBattery("2,100\n")
        assertFalse(winAc.onBattery)
        assertEquals(100, winAc.batteryPercent)

        val macBat = DesktopPowerManager.parseMacPmset("Now drawing from 'Battery Power'\n -InternalBattery-0\t42%; discharging;")
        assertTrue(macBat.isDetected)
        assertTrue(macBat.onBattery)
        assertEquals(42, macBat.batteryPercent)

        val macAc = DesktopPowerManager.parseMacPmset("Now drawing from 'AC Power'\n -InternalBattery-0\t98%; charging;")
        assertFalse(macAc.onBattery)
        assertEquals(98, macAc.batteryPercent)

        assertFalse(DesktopPowerManager.isBatterySaverActive(DesktopBatterySaverMode.OFF, winBat))
        assertTrue(DesktopPowerManager.isBatterySaverActive(DesktopBatterySaverMode.ON, macAc))
        assertTrue(DesktopPowerManager.isBatterySaverActive(DesktopBatterySaverMode.AUTO, winBat))
        assertFalse(DesktopPowerManager.isBatterySaverActive(DesktopBatterySaverMode.AUTO, macAc))
        assertTrue(DesktopPowerManager.isBatterySaverActive(DesktopBatterySaverMode.AUTO, DesktopPowerStatus(onBattery = false, batteryPercent = 18, isDetected = true)))

        val ecoData = DesktopLibraryData(
            settings = DesktopSettings(
                batterySaverMode = DesktopBatterySaverMode.ON,
                ecoLowerAudioQuality = false,
                ecoPauseDecorations = false
            )
        )
        val decoded = DesktopLibraryCodec.decode(DesktopLibraryCodec.encode(ecoData))
        assertEquals(DesktopBatterySaverMode.ON, decoded.settings.batterySaverMode)
        assertFalse(decoded.settings.ecoLowerAudioQuality)
        assertFalse(decoded.settings.ecoPauseDecorations)
    }

    @Test
    fun supportPromptPolicyAndPersistence() {
        assertEquals("reehalrohit-1@oksbi", DesktopSupportPolicy.UPI_ID)
        val hourMs = 60L * 60L * 1000L
        assertEquals(24L * hourMs, DesktopSupportPolicy.SNOOZE_MS)
        assertTrue(DesktopSupportPolicy.shouldShow(0L, 100 * hourMs))
        assertFalse(DesktopSupportPolicy.shouldShow(50 * hourMs, 62 * hourMs))
        assertTrue(DesktopSupportPolicy.shouldShow(50 * hourMs, 74 * hourMs))

        val data = DesktopLibraryData(
            supportPromptLastShownMs = 123_456_789L
        )
        val decoded = DesktopLibraryCodec.decode(DesktopLibraryCodec.encode(data))
        assertEquals(123_456_789L, decoded.supportPromptLastShownMs)
    }
}
