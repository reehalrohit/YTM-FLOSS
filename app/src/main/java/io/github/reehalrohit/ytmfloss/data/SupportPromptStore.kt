package io.github.reehalrohit.ytmfloss.data

import android.content.Context
import androidx.core.content.edit

/**
 * Pure-Kotlin constants and daily reminder policy for the Support Development (UPI) pop-up.
 */
object SupportPromptPolicy {
    const val UPI_ID = "reehalrohit-1@oksbi"
    const val PAYEE_NAME = "YTM Floss"
    const val SNOOZE_MS = 24L * 60L * 60L * 1000L

    fun buildUpiUri(
        upiId: String = UPI_ID,
        payeeName: String = PAYEE_NAME,
        note: String = "Support YTM Floss Development"
    ): String {
        val encName = java.net.URLEncoder.encode(payeeName, "UTF-8").replace("+", "%20")
        val encNote = java.net.URLEncoder.encode(note, "UTF-8").replace("+", "%20")
        return "upi://pay?pa=$upiId&pn=$encName&cu=INR&tn=$encNote"
    }

    fun shouldShow(
        lastShownMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (lastShownMs <= 0L) return true
        return (nowMs - lastShownMs) >= SNOOZE_MS
    }
}

object SupportPromptStore {
    private const val PREFS_NAME = "ytm_floss_support_prompt"
    private const val KEY_LAST_SHOWN_MS = "last_shown_ms"

    fun shouldShow(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastShown = prefs.getLong(KEY_LAST_SHOWN_MS, 0L)
        return SupportPromptPolicy.shouldShow(lastShown)
    }

    fun markSnoozed(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit { putLong(KEY_LAST_SHOWN_MS, nowMs) }
    }
}
