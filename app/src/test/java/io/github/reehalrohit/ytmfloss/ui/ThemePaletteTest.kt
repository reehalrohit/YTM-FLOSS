package io.github.reehalrohit.ytmfloss.ui

import io.github.reehalrohit.ytmfloss.data.AppThemePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePaletteTest {

    @Test
    fun allPresetsPassSubtextContrastAndHaveUniqueLabels() {
        val labels = AppThemePreset.entries.map { it.label }.toSet()
        assertEquals(AppThemePreset.entries.size, labels.size)

        AppThemePreset.entries.forEach { preset ->
            val ratio = ThemePaletteEngine.contrastRatio(preset.subtextHex, preset.bgHex)
            assertTrue(
                "${preset.name} subtext contrast was $ratio (expected >= 4.5)",
                ratio >= 4.5
            )
            val resolved = ThemePaletteEngine.resolve(preset)
            val accentTextRatio = ThemePaletteEngine.contrastRatio(resolved.onAccentHex, resolved.accentHex)
            assertTrue(
                "${preset.name} onAccent contrast was $accentTextRatio (expected >= 4.5)",
                accentTextRatio >= 4.5
            )
        }
    }

    @Test
    fun amoledOverlayPreservesPresetAndCustomAccentColors() {
        val resolved = ThemePaletteEngine.resolve(
            preset = AppThemePreset.MIDNIGHT_OCEAN,
            amoledOverlay = true,
            customAccentHex = 0xFF10B981L
        )
        assertEquals(0xFF000000L, resolved.bgHex)
        assertEquals(ThemePaletteEngine.AMOLED_SURFACE_HEX, resolved.surfaceHex)
        assertEquals(0xFF10B981L, resolved.accentHex)
        assertNotEquals(AppThemePreset.MIDNIGHT_OCEAN.secondaryHex, resolved.secondaryHex)
    }

    @Test
    fun parsesAndFormatsHexColorsSafely() {
        assertEquals(0xFF38BDF8L, ThemePaletteEngine.parseHexColor("#38bdf8"))
        assertEquals(0xFF38BDF8L, ThemePaletteEngine.parseHexColor("38BDF8"))
        assertEquals(0xFF38BDF8L, ThemePaletteEngine.parseHexColor("0xFF38BDF8"))
        assertNull(ThemePaletteEngine.parseHexColor("#12345"))
        assertNull(ThemePaletteEngine.parseHexColor("not-a-color"))
        assertEquals("#38BDF8", ThemePaletteEngine.formatHexColor(0xFF38BDF8L))
    }

    @Test
    fun choosesHighContrastInkOnBrightAndDarkAccents() {
        // Bright gold & cyan should use dark ink
        assertEquals(0xFF0A0A0EL, ThemePaletteEngine.onColorHex(0xFFEAB308L))
        assertEquals(0xFF0A0A0EL, ThemePaletteEngine.onColorHex(0xFF38BDF8L))
        // Deep indigo / dark crimson should use white ink
        assertEquals(0xFFFFFFFFL, ThemePaletteEngine.onColorHex(0xFF4F46E5L))
        assertEquals(0xFFFFFFFFL, ThemePaletteEngine.onColorHex(0xFF9F1239L))
    }
}
