package io.github.reehalrohit.ytmfloss.desktop

import java.util.Locale
import kotlin.math.pow

data class DesktopResolvedPalette(
    val bgHex: Long,
    val sidebarHex: Long,
    val surfaceHex: Long,
    val elevatedHex: Long,
    val accentHex: Long,
    val secondaryHex: Long,
    val onAccentHex: Long
)

object DesktopThemeHelper {
    const val AMOLED_BG_HEX = 0xFF000000L
    const val AMOLED_SIDEBAR_HEX = 0xFF050507L
    const val AMOLED_SURFACE_HEX = 0xFF0C0C10L
    const val AMOLED_ELEVATED_HEX = 0xFF16161CL
    private const val INK_DARK_HEX = 0xFF0A0A0EL
    private const val INK_LIGHT_HEX = 0xFFFFFFFFL

    val CATEGORIES: List<String> = listOf("All", "Dark", "Vibrant", "Soft")

    val CURATED_ACCENTS: List<Long> = listOf(
        0xFFFF0033L, // Crimson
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
        preset: DesktopThemePreset,
        amoledOverlay: Boolean = false,
        customAccentHex: Long = 0L
    ): DesktopResolvedPalette {
        val useAmoled = amoledOverlay || preset == DesktopThemePreset.AMOLED
        val bgHex = if (useAmoled) AMOLED_BG_HEX else preset.bgHex
        val sidebarHex = if (useAmoled) AMOLED_SIDEBAR_HEX else preset.sidebarHex
        val surfaceHex = if (useAmoled) AMOLED_SURFACE_HEX else preset.surfaceHex
        val elevatedHex = if (useAmoled) AMOLED_ELEVATED_HEX else preset.elevatedHex
        val hasCustomAccent = (customAccentHex and 0x00FFFFFFL) != 0L
        val accentHex = if (hasCustomAccent) customAccentHex or 0xFF000000L else preset.accentHex
        val secondaryHex = if (hasCustomAccent) blendTowardWhite(accentHex, 0.36f) else preset.secondaryHex
        return DesktopResolvedPalette(
            bgHex = bgHex,
            sidebarHex = sidebarHex,
            surfaceHex = surfaceHex,
            elevatedHex = elevatedHex,
            accentHex = accentHex,
            secondaryHex = secondaryHex,
            onAccentHex = onColorHex(accentHex)
        )
    }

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
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    fun onColorHex(bgArgb: Long): Long {
        val darkRatio = contrastRatio(INK_DARK_HEX, bgArgb)
        val lightRatio = contrastRatio(INK_LIGHT_HEX, bgArgb)
        return if (darkRatio >= lightRatio) INK_DARK_HEX else INK_LIGHT_HEX
    }

    private fun blendTowardWhite(argb: Long, fraction: Float): Long {
        val f = fraction.coerceIn(0f, 1f)
        fun mix(ch: Long): Long {
            val c = (ch and 0xFFL).toFloat()
            return (c + (255f - c) * f).toLong().coerceIn(0L, 255L)
        }
        return 0xFF000000L or (mix(argb shr 16) shl 16) or (mix(argb shr 8) shl 8) or mix(argb)
    }
}
