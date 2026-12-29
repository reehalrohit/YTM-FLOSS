package io.github.reehalrohit.ytmfloss.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ThemePresetTest {

    @Test
    fun fromStored_resolvesKnownPresetsAndFallbacks() {
        assertEquals(AppThemePreset.SAKURA_BLOSSOM, AppThemePreset.fromStored("SAKURA_BLOSSOM"))
        assertEquals(AppThemePreset.COTTON_CANDY, AppThemePreset.fromStored("cotton_candy"))
        assertEquals(AppThemePreset.SATIN_MAGENTA, AppThemePreset.fromStored("SATIN_MAGENTA"))
        assertEquals(AppThemePreset.PLUM_ORCHID, AppThemePreset.fromStored("PLUM_ORCHID"))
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
