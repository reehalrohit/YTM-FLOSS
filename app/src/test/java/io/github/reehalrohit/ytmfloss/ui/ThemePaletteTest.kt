package io.github.reehalrohit.ytmfloss.ui

import io.github.reehalrohit.ytmfloss.data.AppThemePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePaletteTest {

    @Test
    fun allPresetsPassContrastAndHaveUniqueLabels() {
        val labels = AppThemePreset.entries.map { it.label }.toSet()
        assertEquals(AppThemePreset.entries.size, labels.size)

        AppThemePreset.entries.forEach { preset ->
            val subtextRatio = ThemePaletteEngine.contrastRatio(preset.subtextHex, preset.bgHex)
            assertTrue(
                "${preset.name} subtext contrast was $subtextRatio (expected >= 4.5)",
                subtextRatio >= 4.5
            )
            val resolved = ThemePaletteEngine.resolve(preset)
            val accentTextRatio = ThemePaletteEngine.contrastRatio(resolved.onAccentHex, resolved.accentHex)
            assertTrue(
                "${preset.name} onAccent contrast was $accentTextRatio (expected >= 4.5)",
                accentTextRatio >= 4.5
            )
            val bgTextRatio = ThemePaletteEngine.contrastRatio(resolved.onBgHex, resolved.bgHex)
            assertTrue(
                "${preset.name} onBg contrast was $bgTextRatio (expected >= 4.5)",
                bgTextRatio >= 4.5
            )
        }
    }

    @Test
    fun lightThemesUseDarkTextAndAmoledOverridesToDark() {
        val paper = ThemePaletteEngine.resolve(AppThemePreset.PAPER_LIGHT)
        assertTrue(paper.isLight)
        assertEquals(0xFF0A0A0EL, paper.onBgHex)

        val paperAmoled = ThemePaletteEngine.resolve(AppThemePreset.PAPER_LIGHT, amoledOverlay = true)
        assertFalse(paperAmoled.isLight)
        assertEquals(0xFF000000L, paperAmoled.bgHex)
        assertEquals(0xFFFFFFFFL, paperAmoled.onBgHex)
        assertEquals(AppThemePreset.PAPER_LIGHT.accentHex, paperAmoled.accentHex)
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
    fun themeCodeRoundTripsAndRejectsInvalidInput() {
        val encoded = ThemePaletteEngine.encodeThemeCode(
            preset = AppThemePreset.MIDNIGHT_OCEAN,
            amoledOverlay = true,
            customAccentHex = 0xFF38BDF8L
        )
        assertEquals("YTMTHEME:MIDNIGHT_OCEAN:1:#38BDF8", encoded)
        val decoded = ThemePaletteEngine.decodeThemeCode(encoded)
        assertNotNull(decoded)
        assertEquals(AppThemePreset.MIDNIGHT_OCEAN, decoded!!.preset)
        assertTrue(decoded.amoledOverlay)
        assertEquals(0xFF38BDF8L, decoded.customAccentHex)

        val noAccent = ThemePaletteEngine.encodeThemeCode(AppThemePreset.WARM_CREAM, false, 0L)
        assertEquals("YTMTHEME:WARM_CREAM:0:NONE", noAccent)
        assertEquals(0L, ThemePaletteEngine.decodeThemeCode(noAccent)?.customAccentHex)

        assertNull(ThemePaletteEngine.decodeThemeCode("BAD:FORMAT"))
        assertNull(ThemePaletteEngine.decodeThemeCode("YTMTHEME:UNKNOWN:0:NONE"))
        assertNull(ThemePaletteEngine.decodeThemeCode("YTMTHEME:OBSIDIAN:2:NONE"))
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
    fun fontFamilyEnumHasUniqueLabelsAndSafeFallback() {
        val entries = io.github.reehalrohit.ytmfloss.data.AppFontFamily.entries
        assertEquals(5, entries.size)
        assertEquals(entries.size, entries.map { it.label }.toSet().size)
        assertEquals(
            io.github.reehalrohit.ytmfloss.data.AppFontFamily.INTER,
            io.github.reehalrohit.ytmfloss.data.AppFontFamily.fromStored("inter")
        )
        assertEquals(
            io.github.reehalrohit.ytmfloss.data.AppFontFamily.PLUS_JAKARTA,
            io.github.reehalrohit.ytmfloss.data.AppFontFamily.fromStored("UNKNOWN_FONT")
        )
        assertEquals(
            io.github.reehalrohit.ytmfloss.data.AppFontFamily.PLUS_JAKARTA,
            io.github.reehalrohit.ytmfloss.data.AppFontFamily.fromStored(null)
        )
    }

    @Test
    fun choosesHighContrastInkOnBrightAndDarkAccents() {
        assertEquals(0xFF0A0A0EL, ThemePaletteEngine.onColorHex(0xFFEAB308L))
        assertEquals(0xFF0A0A0EL, ThemePaletteEngine.onColorHex(0xFF38BDF8L))
        assertEquals(0xFFFFFFFFL, ThemePaletteEngine.onColorHex(0xFF4F46E5L))
        assertEquals(0xFFFFFFFFL, ThemePaletteEngine.onColorHex(0xFF9F1239L))
    }
}
