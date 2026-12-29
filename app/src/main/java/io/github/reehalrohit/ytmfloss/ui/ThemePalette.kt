package io.github.reehalrohit.ytmfloss.ui

import io.github.reehalrohit.ytmfloss.data.AppThemePreset
import java.util.Locale
import kotlin.math.pow

/**
 * Resolved color palette after applying optional AMOLED true-black overlay
 * and optional user-selected custom accent color.
 */
data class ResolvedThemePalette(
    val bgHex: Long,
    val surfaceHex: Long,
    val elevatedHex: Long,
    val accentHex: Long,
    val secondaryHex: Long,
    val subtextHex: Long,
    val onAccentHex: Long,
    val onBgHex: Long = 0xFFFFFFFFL,
    val onSurfaceHex: Long = 0xFFFFFFFFL,
    val isLight: Boolean = false
)

data class DecodedThemeCode(
    val preset: AppThemePreset,
    val amoledOverlay: Boolean,
    val customAccentHex: Long
)

/**
 * Pure-Kotlin theme palette resolver, WCAG 2.1 contrast helper, and shareable theme code codec.
 */
object ThemePaletteEngine {
    const val AMOLED_BG_HEX = 0xFF000000L
    const val AMOLED_SURFACE_HEX = 0xFF09090BL
    const val AMOLED_ELEVATED_HEX = 0xFF141418L
    private const val INK_DARK_HEX = 0xFF0A0A0EL
    private const val INK_LIGHT_HEX = 0xFFFFFFFFL
    private const val CODE_PREFIX = "YTMTHEME"

    val CURATED_ACCENTS: List<Long> = listOf(
        0xFFFF2E55L, // Crimson
        0xFF38BDF8L, // Sky Blue
        0xFF10B981L, // Emerald
        0xFF06B6D4L, // Cyan
        0xFF818CF8L, // Indigo
        0xFFC084FCL, // Lavender
        0xFFF472B6L, // Rose
        0xFFFF5CC8L, // Magenta
        0xFFF59E0BL, // Amber
        0xFFEAB308L, // Gold
        0xFFFB7185L, // Coral
        0xFF88C0D0L  // Glacier
    )

    fun resolve(
        preset: AppThemePreset,
        amoledOverlay: Boolean = false,
        customAccentHex: Long = 0L
    ): ResolvedThemePalette {
        val useAmoled = amoledOverlay || preset == AppThemePreset.AMOLED
        val effectiveIsLight = preset.isLight && !useAmoled
        val bgHex = if (useAmoled) AMOLED_BG_HEX else preset.bgHex
        val surfaceHex = if (useAmoled) AMOLED_SURFACE_HEX else preset.surfaceHex
        val elevatedHex = if (useAmoled) AMOLED_ELEVATED_HEX else preset.elevatedHex
        val hasCustomAccent = (customAccentHex and 0x00FFFFFFL) != 0L
        val accentHex = if (hasCustomAccent) {
            customAccentHex or 0xFF000000L
        } else {
            preset.accentHex
        }
        val secondaryHex = if (hasCustomAccent) {
            blendToward(accentHex, if (effectiveIsLight) 0xFF000000L else 0xFFFFFFFFL, 0.30f)
        } else {
            preset.secondaryHex
        }
        val subtextHex = if (useAmoled && preset.isLight) 0xFFA2A2B5L else preset.subtextHex
        return ResolvedThemePalette(
            bgHex = bgHex,
            surfaceHex = surfaceHex,
            elevatedHex = elevatedHex,
            accentHex = accentHex,
            secondaryHex = secondaryHex,
            subtextHex = subtextHex,
            onAccentHex = onColorHex(accentHex),
            onBgHex = onColorHex(bgHex),
            onSurfaceHex = onColorHex(surfaceHex),
            isLight = effectiveIsLight
        )
    }

    /**
     * Encodes current theme settings into a compact copy/pasteable string, e.g.
     * `YTMTHEME:MIDNIGHT_OCEAN:1:#38BDF8` or `YTMTHEME:PAPER_LIGHT:0:NONE`.
     */
    fun encodeThemeCode(
        preset: AppThemePreset,
        amoledOverlay: Boolean,
        customAccentHex: Long
    ): String {
        val amoledFlag = if (amoledOverlay) "1" else "0"
        val accentPart = if ((customAccentHex and 0x00FFFFFFL) != 0L) {
            formatHexColor(customAccentHex)
        } else {
            "NONE"
        }
        return "$CODE_PREFIX:${preset.name}:$amoledFlag:$accentPart"
    }

    fun decodeThemeCode(raw: String): DecodedThemeCode? {
        val parts = raw.trim().split(':')
        if (parts.size != 4 || !parts[0].equals(CODE_PREFIX, ignoreCase = true)) return null
        val preset = AppThemePreset.entries.firstOrNull {
            it.name.equals(parts[1].trim(), ignoreCase = true)
        } ?: return null
        val amoled = when (parts[2].trim()) {
            "1", "true" -> true
            "0", "false" -> false
            else -> return null
        }
        val accentRaw = parts[3].trim()
        val customAccent = if (accentRaw.equals("NONE", ignoreCase = true) || accentRaw.isEmpty()) {
            0L
        } else {
            parseHexColor(accentRaw) ?: return null
        }
        return DecodedThemeCode(
            preset = preset,
            amoledOverlay = amoled || preset == AppThemePreset.AMOLED,
            customAccentHex = customAccent
        )
    }

    /**
     * Parses `#RRGGBB`, `RRGGBB`, or `0xFFRRGGBB` into an opaque `0xFFRRGGBB` ARGB Long.
     */
    fun parseHexColor(raw: String): Long? {
        val cleaned = raw.trim()
            .removePrefix("#")
            .removePrefix("0x")
            .removePrefix("0X")
        val rgb = when (cleaned.length) {
            6 -> cleaned
            8 -> cleaned.substring(2)
            else -> return null
        }
        val parsed = rgb.toLongOrNull(16) ?: return null
        return (parsed and 0x00FFFFFFL) or 0xFF000000L
    }

    fun formatHexColor(argb: Long): String =
        String.format(Locale.US, "#%06X", argb and 0x00FFFFFFL)

    /**
     * Computes WCAG 2.1 relative luminance for an ARGB color (0.0 black .. 1.0 white).
     */
    fun relativeLuminance(argb: Long): Double {
        fun linear(channel: Long): Double {
            val s = (channel and 0xFFL).toDouble() / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        val r = linear(argb shr 16)
        val g = linear(argb shr 8)
        val b = linear(argb)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun contrastRatio(fgArgb: Long, bgArgb: Long): Double {
        val l1 = relativeLuminance(fgArgb)
        val l2 = relativeLuminance(bgArgb)
        val bright = maxOf(l1, l2)
        val dark = minOf(l1, l2)
        return (bright + 0.05) / (dark + 0.05)
    }

    /**
     * Picks dark ink or white ink depending on which achieves higher WCAG contrast on [bgArgb].
     */
    fun onColorHex(bgArgb: Long): Long {
        val darkRatio = contrastRatio(INK_DARK_HEX, bgArgb)
        val lightRatio = contrastRatio(INK_LIGHT_HEX, bgArgb)
        return if (darkRatio >= lightRatio) INK_DARK_HEX else INK_LIGHT_HEX
    }

    private fun blendToward(argb: Long, targetArgb: Long, fraction: Float): Long {
        val f = fraction.coerceIn(0f, 1f)
        fun mix(shift: Int): Long {
            val a = ((argb shr shift) and 0xFFL).toFloat()
            val b = ((targetArgb shr shift) and 0xFFL).toFloat()
            return (a + (b - a) * f).toLong().coerceIn(0L, 255L)
        }
        return 0xFF000000L or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }
}
