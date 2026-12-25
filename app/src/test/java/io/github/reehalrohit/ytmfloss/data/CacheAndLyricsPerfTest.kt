package io.github.reehalrohit.ytmfloss.data

import io.github.reehalrohit.ytmfloss.ui.findActiveLyricIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CacheAndLyricsPerfTest {

    @Test
    fun ttlLruCache_returnsValueBeforeExpiryAndExpiresAfter() {
        var now = 1_000L
        val cache = TtlLruCache<String, String>(maxEntries = 3, ttlMs = 500L, clockMs = { now })

        cache.put("a", "alpha")
        assertEquals("alpha", cache.get("a"))

        now = 1_499L
        assertEquals("alpha", cache.get("a"))

        now = 1_500L
        assertNull(cache.get("a"))
        assertEquals(0, cache.size())
    }

    @Test
    fun ttlLruCache_evictsLeastRecentlyUsedEntry() {
        val cache = TtlLruCache<String, Int>(maxEntries = 2, ttlMs = 10_000L, clockMs = { 0L })

        cache.put("a", 1)
        cache.put("b", 2)
        // Touch "a" so "b" becomes least recently used
        assertEquals(1, cache.get("a"))
        cache.put("c", 3)

        assertEquals(1, cache.get("a"))
        assertNull(cache.get("b"))
        assertEquals(3, cache.get("c"))
        assertEquals(2, cache.size())
    }

    @Test
    fun ttlLruCache_removeInvalidatesEntry() {
        val cache = TtlLruCache<String, String>(maxEntries = 4, ttlMs = 10_000L, clockMs = { 0L })
        cache.put("k", "v")
        cache.remove("k")
        assertNull(cache.get("k"))
    }

    @Test
    fun findActiveLyricIndex_handlesAllBoundaryCases() {
        assertEquals(-1, findActiveLyricIndex(emptyList(), 5_000L))

        val lines = listOf(
            LyricLine(1_000L, "Line 1"),
            LyricLine(5_000L, "Line 2"),
            LyricLine(5_000L, "Line 2 dup"),
            LyricLine(9_000L, "Line 3")
        )

        // Before first line even with 250ms lookahead
        assertEquals(-1, findActiveLyricIndex(lines, 0L))
        // Triggers first line within lookahead window
        assertEquals(0, findActiveLyricIndex(lines, 750L))
        // Between Line 1 and Line 2
        assertEquals(0, findActiveLyricIndex(lines, 4_000L))
        // Duplicate timestamp picks the last matching line
        assertEquals(2, findActiveLyricIndex(lines, 5_000L))
        // Past last line stays on last line
        assertEquals(3, findActiveLyricIndex(lines, 60_000L))
    }
}
