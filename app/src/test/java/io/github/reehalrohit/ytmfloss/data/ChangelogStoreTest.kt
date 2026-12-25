package io.github.reehalrohit.ytmfloss.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangelogStoreTest {

    @Test
    fun shouldShowOnFreshInstallAndUpgradeOnly() {
        assertTrue(ChangelogData.shouldShowChangelog(lastSeenVersionCode = -1L, currentVersionCode = 3L))
        assertTrue(ChangelogData.shouldShowChangelog(lastSeenVersionCode = 2L, currentVersionCode = 3L))
        assertFalse(ChangelogData.shouldShowChangelog(lastSeenVersionCode = 3L, currentVersionCode = 3L))
        assertFalse(ChangelogData.shouldShowChangelog(lastSeenVersionCode = 4L, currentVersionCode = 3L))
        assertFalse(ChangelogData.shouldShowChangelog(lastSeenVersionCode = -1L, currentVersionCode = 0L))
    }

    @Test
    fun changelogEntriesArePopulatedAndUnique() {
        val releases = ChangelogData.releases
        assertTrue(releases.isNotEmpty())
        assertEquals(releases.size, releases.map { it.versionLabel }.distinct().size)
        releases.forEach { release ->
            assertTrue(release.versionLabel.isNotBlank())
            assertTrue(release.changes.isNotEmpty())
            assertTrue(release.changes.all { it.isNotBlank() })
        }
    }
}
