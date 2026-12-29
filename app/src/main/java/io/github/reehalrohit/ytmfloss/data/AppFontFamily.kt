package io.github.reehalrohit.ytmfloss.data

/**
 * Curated open-source (SIL OFL 1.1) typography options bundled offline in `res/font/`.
 * Zero dependency on Google Play Services so fonts work identically on de-Googled devices.
 */
enum class AppFontFamily(
    val label: String,
    val subtitle: String,
    val samplePhrase: String
) {
    PLUS_JAKARTA(
        label = "Plus Jakarta",
        subtitle = "Modern geometric luxury (Default)",
        samplePhrase = "Midnight Groove"
    ),
    INTER(
        label = "Inter",
        subtitle = "Clean Swiss precision & crisp legibility",
        samplePhrase = "Crystal Clarity"
    ),
    OUTFIT(
        label = "Outfit",
        subtitle = "Soft rounded warmth & modern poise",
        samplePhrase = "Velvet Echoes"
    ),
    SPACE_GROTESK(
        label = "Space Grotesk",
        subtitle = "Bold editorial tech character",
        samplePhrase = "Neon Frequencies"
    ),
    SYSTEM(
        label = "System",
        subtitle = "Device native sans-serif font",
        samplePhrase = "Native Sans"
    );

    companion object {
        fun fromStored(raw: String?): AppFontFamily =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PLUS_JAKARTA
    }
}
