package io.github.reehalrohit.ytmfloss.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopThemeHelperTest {

    @Test
    fun allDesktopPresetsHaveUniqueLabelsAndReadableOnAccent() {
        val labels = DesktopThemePreset.entries.map { it.label }.toSet()
        assertEquals(DesktopThemePreset.entries.size, labels.size)

        DesktopThemePreset.entries.forEach { preset ->
            val resolved = DesktopThemeHelper.resolve(preset)
            val ratio = DesktopThemeHelper.contrastRatio(resolved.onAccentHex, resolved.accentHex)
            assertTrue(
                "${preset.name} onAccent contrast was $ratio (expected >= 4.5)",
                ratio >= 4.5
            )
            assertTrue(preset.category in DesktopThemeHelper.CATEGORIES)
        }
    }

    @Test
    fun amoledOverlayAndCustomAccentWorkTogether() {
        val resolved = DesktopThemeHelper.resolve(
            preset = DesktopThemePreset.ROYAL_GOLD,
            amoledOverlay = true,
            customAccentHex = 0xFF06B6D4L
        )
        assertEquals(0xFF000000L, resolved.bgHex)
        assertEquals(DesktopThemeHelper.AMOLED_SIDEBAR_HEX, resolved.sidebarHex)
        assertEquals(0xFF06B6D4L, resolved.accentHex)
        assertNotEquals(DesktopThemePreset.ROYAL_GOLD.secondaryHex, resolved.secondaryHex)
    }

    @Test
    fun hexColorParsingAndFormatting() {
        assertEquals(0xFFF59E0BL, DesktopThemeHelper.parseHexColor("#f59e0b"))
        assertEquals(0xFFF59E0BL, DesktopThemeHelper.parseHexColor("F59E0B"))
        assertEquals(0xFFF59E0BL, DesktopThemeHelper.parseHexColor("0xFFF59E0B"))
        assertNull(DesktopThemeHelper.parseHexColor("zzzzzz"))
        assertEquals("#F59E0B", DesktopThemeHelper.formatHexColor(0xFFF59E0BL))
    }
}
