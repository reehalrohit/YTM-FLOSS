package io.github.reehalrohit.ytmfloss.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ThemePresetTest {

    @Test
    fun fromStored_resolvesKnownPresetsAndFallbacks() {
        assertEquals(AppThemePreset.SAKURA_BLOSSOM, AppThemePreset.fromStored("SAKURA_BLOSSOM"))
        assertEquals(AppThemePreset.FEMBOY_PASTEL, AppThemePreset.fromStored("femboy_pastel"))
        assertEquals(AppThemePreset.SISSY_GLAM, AppThemePreset.fromStored("SISSY_GLAM"))
        assertEquals(AppThemePreset.CROSSDRESSER_CHIC, AppThemePreset.fromStored("CROSSDRESSER_CHIC"))
        assertEquals(AppThemePreset.AMOLED, AppThemePreset.fromStored(null, fallbackAmoled = true))
        assertEquals(AppThemePreset.OBSIDIAN, AppThemePreset.fromStored("unknown", fallbackAmoled = false))
    }

    @Test
    fun effectiveThemePreset_respectsLegacyAmoledFlag() {
        assertEquals(AppThemePreset.AMOLED, AppSettings(amoledTheme = true).effectiveThemePreset())
        assertEquals(
            AppThemePreset.ROSE_VELVET,
            AppSettings(amoledTheme = false, themePreset = AppThemePreset.ROSE_VELVET).effectiveThemePreset()
        )
    }
}
