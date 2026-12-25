package io.github.reehalrohit.ytmfloss.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportPromptStoreTest {

    @Test
    fun upiUriContainsExactPayeeAndId() {
        val uri = SupportPromptPolicy.buildUpiUri()
        assertEquals("reehalrohit-1@oksbi", SupportPromptPolicy.UPI_ID)
        assertTrue(uri.startsWith("upi://pay?pa=reehalrohit-1@oksbi&"))
        assertTrue(uri.contains("cu=INR"))
        assertTrue(uri.contains("pn=YTM%20Floss"))
    }

    @Test
    fun shouldShowRespectsDailyReminderAndPermanentDismiss() {
        val hourMs = 60L * 60L * 1000L
        assertEquals(24L * hourMs, SupportPromptPolicy.SNOOZE_MS)
        assertTrue(SupportPromptPolicy.shouldShow(dismissedForever = false, lastShownMs = 0L, nowMs = 100 * hourMs))
        assertFalse(SupportPromptPolicy.shouldShow(dismissedForever = false, lastShownMs = 50 * hourMs, nowMs = 62 * hourMs))
        assertTrue(SupportPromptPolicy.shouldShow(dismissedForever = false, lastShownMs = 50 * hourMs, nowMs = 74 * hourMs))
        assertFalse(SupportPromptPolicy.shouldShow(dismissedForever = true, lastShownMs = 0L, nowMs = 200 * hourMs))
    }
}
