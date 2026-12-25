package io.github.reehalrohit.ytmfloss.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashReportStoreTest {

    @Test
    fun formatCrashReport_includesMetadataAndRedactsSecrets() {
        val report = CrashReportStore.formatCrashReport(
            timestampMs = 1_766_400_000_000L,
            appVersionName = "1.1.0",
            appVersionCode = 2L,
            androidRelease = "15",
            sdkInt = 35,
            manufacturer = "Google",
            model = "Pixel 9",
            abis = "arm64-v8a",
            threadName = "main",
            exceptionClass = "java.lang.IllegalStateException",
            exceptionMessage = "Failed with Cookie=SAPISID=secret123&foo=bar https://x?sig=topsecret&a=1",
            stackTrace = "java.lang.IllegalStateException: boom\n\tat io.github.reehalrohit.ytmfloss.Foo.bar(Foo.kt:10)"
        )

        assertTrue(report.contains("App Version: 1.1.0 (2)"))
        assertTrue(report.contains("Android: 15 (API 35)"))
        assertTrue(report.contains("Device: Google Pixel 9"))
        assertTrue(report.contains("Thread: main"))
        assertFalse(report.contains("secret123"))
        assertFalse(report.contains("topsecret"))
        assertTrue(report.contains("[REDACTED]"))
    }

    @Test
    fun parseSummary_extractsTimestampAndException() {
        val raw = """
            YTM Floss Crash Report
            Timestamp: 2026-12-22T14:00:00Z
            App Version: 1.1.0 (2)
            Exception: java.lang.NullPointerException: missing track
        """.trimIndent()

        val parsed = CrashReportStore.parseSummary(raw, "crash_1.txt")
        assertEquals("2026-12-22T14:00:00Z", parsed.timestampIso)
        assertEquals("java.lang.NullPointerException: missing track", parsed.summary)

        val fallback = CrashReportStore.parseSummary("corrupt file", "crash_2.txt")
        assertEquals("crash_2.txt", fallback.timestampIso)
        assertEquals("Unexpected crash", fallback.summary)
    }

    @Test
    fun buildGitHubIssueUrl_encodesAndTruncatesLongReports() {
        val longTrace = "X".repeat(5_000)
        val url = CrashReportStore.buildGitHubIssueUrl(longTrace, "IllegalStateException: boom")

        assertTrue(url.startsWith("https://github.com/reehalrohit/YTM-FLOSS/issues/new?"))
        assertTrue(url.contains("title=Crash%3A+"))
        assertTrue(url.contains("truncated"))
        assertTrue(url.length < 4_200)
    }

    @Test
    fun selectFilesToPrune_keepsNewestWithinCap() {
        val files = listOf("crash_5.txt", "crash_4.txt", "crash_3.txt", "crash_2.txt", "crash_1.txt")
        assertEquals(listOf("crash_2.txt", "crash_1.txt"), CrashReportStore.selectFilesToPrune(files, 3))
        assertTrue(CrashReportStore.selectFilesToPrune(files, 10).isEmpty())
    }
}
