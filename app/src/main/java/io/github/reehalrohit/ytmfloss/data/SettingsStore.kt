package io.github.reehalrohit.ytmfloss.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class AudioQuality(val label: String, val targetBitrateKbps: Int) {
    HIGH("High (Best)", Int.MAX_VALUE),
    MEDIUM("Balanced (~128 kbps)", 128),
    LOW("Data Saver (Lowest)", 0)
}

enum class PlaybackMode(val label: String, val subtitle: String) {
    AUDIO("Audio", "Audio-only streaming (saves data & battery)"),
    VIDEO("Video", "Play music video when available");

    companion object {
        fun fromStored(raw: String?): PlaybackMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AUDIO
    }
}

enum class ThemeCategory(val label: String) {
    ALL("All"),
    DARK("Dark"),
    VIBRANT("Vibrant"),
    SOFT("Soft"),
    LIGHT("Light")
}

enum class AppThemePreset(
    val label: String,
    val subtitle: String,
    val bgHex: Long,
    val surfaceHex: Long,
    val elevatedHex: Long,
    val accentHex: Long,
    val secondaryHex: Long,
    val subtextHex: Long,
    val category: ThemeCategory = ThemeCategory.DARK,
    val isLight: Boolean = false
) {
    OBSIDIAN(
        label = "Obsidian Glass",
        subtitle = "Classic deep slate & crimson",
        bgHex = 0xFF0A0A0E,
        surfaceHex = 0xFF15151E,
        elevatedHex = 0xFF21212E,
        accentHex = 0xFFFF2E55,
        secondaryHex = 0xFFFF6B8A,
        subtextHex = 0xFFA2A2B5,
        category = ThemeCategory.DARK
    ),
    AMOLED(
        label = "AMOLED Black",
        subtitle = "True black power-saving theme",
        bgHex = 0xFF000000,
        surfaceHex = 0xFF0A0A0C,
        elevatedHex = 0xFF16161A,
        accentHex = 0xFFFF2E55,
        secondaryHex = 0xFFFF6B8A,
        subtextHex = 0xFFA2A2B5,
        category = ThemeCategory.DARK
    ),
    MIDNIGHT_OCEAN(
        label = "Midnight Ocean",
        subtitle = "Deep navy & electric sky blue",
        bgHex = 0xFF070D18,
        surfaceHex = 0xFF0E1A2B,
        elevatedHex = 0xFF16263E,
        accentHex = 0xFF38BDF8,
        secondaryHex = 0xFF7DD3FC,
        subtextHex = 0xFFA8BDD6,
        category = ThemeCategory.DARK
    ),
    EMERALD_FOREST(
        label = "Emerald Forest",
        subtitle = "Deep pine & crisp emerald mint",
        bgHex = 0xFF07120E,
        surfaceHex = 0xFF0E2119,
        elevatedHex = 0xFF153126,
        accentHex = 0xFF10B981,
        secondaryHex = 0xFF6EE7B7,
        subtextHex = 0xFFA7C9BC,
        category = ThemeCategory.DARK
    ),
    NORD_SLATE(
        label = "Nord Slate",
        subtitle = "Arctic blue-grey & glacier ice",
        bgHex = 0xFF0D1117,
        surfaceHex = 0xFF161D27,
        elevatedHex = 0xFF212B3A,
        accentHex = 0xFF88C0D0,
        secondaryHex = 0xFFB4D9E4,
        subtextHex = 0xFFB0BDCC,
        category = ThemeCategory.DARK
    ),
    SUNSET_AMBER(
        label = "Sunset Amber",
        subtitle = "Warm charcoal & golden amber",
        bgHex = 0xFF150E08,
        surfaceHex = 0xFF22170D,
        elevatedHex = 0xFF322214,
        accentHex = 0xFFF59E0B,
        secondaryHex = 0xFFFCD34D,
        subtextHex = 0xFFD7C2AA,
        category = ThemeCategory.VIBRANT
    ),
    CYBER_CYAN(
        label = "Cyber Cyan",
        subtitle = "Obsidian teal & electric cyan",
        bgHex = 0xFF061014,
        surfaceHex = 0xFF0C1E26,
        elevatedHex = 0xFF142E3A,
        accentHex = 0xFF06B6D4,
        secondaryHex = 0xFF67E8F9,
        subtextHex = 0xFFA2C6D2,
        category = ThemeCategory.VIBRANT
    ),
    ROYAL_GOLD(
        label = "Royal Gold",
        subtitle = "Rich ebony & champagne gold",
        bgHex = 0xFF12100A,
        surfaceHex = 0xFF1E1A10,
        elevatedHex = 0xFF2C2618,
        accentHex = 0xFFEAB308,
        secondaryHex = 0xFFFDE047,
        subtextHex = 0xFFD2C8AE,
        category = ThemeCategory.VIBRANT
    ),
    SAKURA_BLOSSOM(
        label = "Sakura Blossom",
        subtitle = "Soft cherry-blossom pink",
        bgHex = 0xFF170C14,
        surfaceHex = 0xFF241320,
        elevatedHex = 0xFF331B2D,
        accentHex = 0xFFFF85B3,
        secondaryHex = 0xFFFFB7D5,
        subtextHex = 0xFFD7B4C4,
        category = ThemeCategory.SOFT
    ),
    ROSE_VELVET(
        label = "Rose Velvet",
        subtitle = "Warm dusty rose & blush",
        bgHex = 0xFF190D12,
        surfaceHex = 0xFF28151C,
        elevatedHex = 0xFF381F28,
        accentHex = 0xFFF472B6,
        secondaryHex = 0xFFFBCFE8,
        subtextHex = 0xFFDFBBC8,
        category = ThemeCategory.SOFT
    ),
    LAVENDER_DREAM(
        label = "Lavender Dream",
        subtitle = "Soft lilac & pastel violet",
        bgHex = 0xFF120D1B,
        surfaceHex = 0xFF1D152B,
        elevatedHex = 0xFF2B1F3F,
        accentHex = 0xFFC084FC,
        secondaryHex = 0xFFE9D5FF,
        subtextHex = 0xFFCABCE0,
        category = ThemeCategory.SOFT
    ),
    COTTON_CANDY(
        label = "Cotton Candy",
        subtitle = "Cotton-candy pink & baby blue",
        bgHex = 0xFF120D1C,
        surfaceHex = 0xFF1D152B,
        elevatedHex = 0xFF2B2040,
        accentHex = 0xFFFF7EC8,
        secondaryHex = 0xFF67D2FF,
        subtextHex = 0xFFD8C3DF,
        category = ThemeCategory.VIBRANT
    ),
    SATIN_MAGENTA(
        label = "Satin Magenta",
        subtitle = "Glossy satin pink & magenta",
        bgHex = 0xFF1B0917,
        surfaceHex = 0xFF2B1125,
        elevatedHex = 0xFF3E1A35,
        accentHex = 0xFFFF5CC8,
        secondaryHex = 0xFFFFA8DF,
        subtextHex = 0xFFE5B8D8,
        category = ThemeCategory.VIBRANT
    ),
    PLUM_ORCHID(
        label = "Plum Orchid",
        subtitle = "Plum, orchid & champagne rose",
        bgHex = 0xFF140B16,
        surfaceHex = 0xFF221325,
        elevatedHex = 0xFF311C36,
        accentHex = 0xFFE879F9,
        secondaryHex = 0xFFF9A8D4,
        subtextHex = 0xFFD8BFD9,
        category = ThemeCategory.SOFT
    ),
    PAPER_LIGHT(
        label = "Paper Light",
        subtitle = "Crisp daylight canvas & cobalt blue",
        bgHex = 0xFFF3F5F9,
        surfaceHex = 0xFFFFFFFF,
        elevatedHex = 0xFFE8ECF3,
        accentHex = 0xFF2563EB,
        secondaryHex = 0xFF3B82F6,
        subtextHex = 0xFF475569,
        category = ThemeCategory.LIGHT,
        isLight = true
    ),
    WARM_CREAM(
        label = "Warm Cream",
        subtitle = "Warm ivory canvas & terracotta amber",
        bgHex = 0xFFF5EFE6,
        surfaceHex = 0xFFFFFFFF,
        elevatedHex = 0xFFEBE2D5,
        accentHex = 0xFFC2410C,
        secondaryHex = 0xFFEA580C,
        subtextHex = 0xFF57534E,
        category = ThemeCategory.LIGHT,
        isLight = true
    );

    companion object {
        fun fromStored(raw: String?, fallbackAmoled: Boolean = false): AppThemePreset {
            val match = entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
            return match ?: if (fallbackAmoled) AMOLED else OBSIDIAN
        }
    }
}

data class ChartRegion(
    val code: String,
    val label: String,
    val chartTitle: String,
    val playlistUrl: String?,
    val fallbackQuery: String,
    val quickPicksQuery: String
)

data class AppSettings(
    val regionCode: String = DEFAULT_REGION_CODE,
    val audioQuality: AudioQuality = AudioQuality.HIGH,
    val mobileAudioQuality: AudioQuality = AudioQuality.MEDIUM,
    val crossfadeSeconds: Int = 0,
    val autoplayRelated: Boolean = true,
    val dynamicColors: Boolean = true,
    val skipSilence: Boolean = false,
    val amoledTheme: Boolean = false,
    val themePreset: AppThemePreset = AppThemePreset.OBSIDIAN,
    val sponsorBlockEnabled: Boolean = false,
    val wifiOnlyDownloads: Boolean = false,
    val audioOffloadEnabled: Boolean = false,
    val hideExplicit: Boolean = false,
    val romanizeLyrics: Boolean = false,
    val autoCheckUpdates: Boolean = true,
    val stopOnTaskRemoved: Boolean = false,
    val resumeOnBluetooth: Boolean = false,
    val autoDownloadLiked: Boolean = false,
    val maxDownloadStorageMb: Int = 0,
    val skipAiSongs: Boolean = false,
    val floatingLyricsEnabled: Boolean = false,
    val playbackMode: PlaybackMode = PlaybackMode.AUDIO,
    val automixEnabled: Boolean = false,
    val lockScreenPlayerEnabled: Boolean = false,
    val downloadQuality: AudioQuality = AudioQuality.HIGH,
    val customAccentHex: Long = 0L,
    val fontFamily: AppFontFamily = AppFontFamily.PLUS_JAKARTA
) {
    val region: ChartRegion
        get() = SUPPORTED_REGIONS.firstOrNull { it.code == regionCode } ?: SUPPORTED_REGIONS.first()

    fun effectiveThemePreset(): AppThemePreset =
        if (amoledTheme && themePreset == AppThemePreset.OBSIDIAN) AppThemePreset.AMOLED else themePreset

    fun effectiveAudioQuality(isUnmetered: Boolean): AudioQuality =
        if (isUnmetered) audioQuality else mobileAudioQuality

    companion object {
        val SUPPORTED_REGIONS = listOf(
            ChartRegion(
                code = "IN",
                label = "India",
                chartTitle = "Top Charts • India",
                playlistUrl = "https://www.youtube.com/playlist?list=PL4fGSI1pDJn40WjZ6utkIuj2rNg-7iGsq",
                fallbackQuery = "Top Punjabi Hindi Trending Songs India",
                quickPicksQuery = "Latest Punjabi and Bollywood Hit Songs"
            ),
            ChartRegion(
                code = "US",
                label = "United States",
                chartTitle = "Top Charts • US",
                playlistUrl = null,
                fallbackQuery = "Top US Billboard Hit Songs Official Audio",
                quickPicksQuery = "Trending Pop Hip Hop Songs US"
            ),
            ChartRegion(
                code = "GB",
                label = "United Kingdom",
                chartTitle = "Top Charts • UK",
                playlistUrl = null,
                fallbackQuery = "Top UK Singles Chart Hit Songs Official Audio",
                quickPicksQuery = "Trending UK Pop and Rap Songs"
            ),
            ChartRegion(
                code = "CA",
                label = "Canada",
                chartTitle = "Top Charts • Canada",
                playlistUrl = null,
                fallbackQuery = "Top Canada Trending Songs Official Audio",
                quickPicksQuery = "Latest Canadian Pop and Hip Hop Hits"
            ),
            ChartRegion(
                code = "AU",
                label = "Australia",
                chartTitle = "Top Charts • Australia",
                playlistUrl = null,
                fallbackQuery = "Top Australia ARIA Hit Songs Official Audio",
                quickPicksQuery = "Trending Songs Australia"
            ),
            ChartRegion(
                code = "DE",
                label = "Germany",
                chartTitle = "Top Charts • Germany",
                playlistUrl = null,
                fallbackQuery = "Top Germany Charts Hit Songs Official Audio",
                quickPicksQuery = "Trending German and Pop Songs"
            ),
            ChartRegion(
                code = "JP",
                label = "Japan",
                chartTitle = "Top Charts • Japan",
                playlistUrl = null,
                fallbackQuery = "Top J-Pop Trending Songs Japan Official Audio",
                quickPicksQuery = "Latest Japanese Hit Songs"
            ),
            ChartRegion(
                code = "KR",
                label = "South Korea",
                chartTitle = "Top Charts • South Korea",
                playlistUrl = null,
                fallbackQuery = "Top K-Pop Hit Songs Official Audio",
                quickPicksQuery = "Trending K-Pop Songs"
            ),
            ChartRegion(
                code = "BR",
                label = "Brazil",
                chartTitle = "Top Charts • Brazil",
                playlistUrl = null,
                fallbackQuery = "Top Brazil Hit Songs Official Audio",
                quickPicksQuery = "Trending Brazilian Music Hits"
            )
        )

        val DEFAULT_REGION_CODE: String
            get() {
                val country = Locale.getDefault().country.uppercase(Locale.US)
                return if (SUPPORTED_REGIONS.any { it.code == country }) country else "IN"
            }

        const val GLOBAL_CHART_URL =
            "https://www.youtube.com/playlist?list=PL4fGSI1pDJn6puJdseH2Rt9sMvt9E2M4i"
        const val GLOBAL_CHART_FALLBACK = "Top Global Hit Songs Official Audio"
    }
}

class SettingsStore private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun readSettings(): AppSettings {
        val defaultRegion = AppSettings.DEFAULT_REGION_CODE
        val regionCode = prefs.getString(KEY_REGION, defaultRegion)
            ?.takeIf { code -> AppSettings.SUPPORTED_REGIONS.any { it.code == code } }
            ?: defaultRegion
        val qualityName = prefs.getString(KEY_AUDIO_QUALITY, AudioQuality.HIGH.name)
        val audioQuality = AudioQuality.entries.firstOrNull { it.name == qualityName }
            ?: AudioQuality.HIGH
        val mobileQualityName = prefs.getString(KEY_MOBILE_AUDIO_QUALITY, AudioQuality.MEDIUM.name)
        val mobileAudioQuality = AudioQuality.entries.firstOrNull { it.name == mobileQualityName }
            ?: AudioQuality.MEDIUM
        val crossfadeSeconds = prefs.getInt(KEY_CROSSFADE_SECONDS, 0).coerceIn(0, 12)
        val autoplay = prefs.getBoolean(KEY_AUTOPLAY, true)
        val dynamicColors = prefs.getBoolean(KEY_DYNAMIC_COLORS, true)
        val skipSilence = prefs.getBoolean(KEY_SKIP_SILENCE, false)
        val amoledTheme = prefs.getBoolean(KEY_AMOLED_THEME, false)
        val sponsorBlock = prefs.getBoolean(KEY_SPONSOR_BLOCK, false)
        val wifiOnly = prefs.getBoolean(KEY_WIFI_ONLY_DOWNLOADS, false)
        val audioOffload = prefs.getBoolean(KEY_AUDIO_OFFLOAD, false)
        val hideExplicit = prefs.getBoolean(KEY_HIDE_EXPLICIT, false)
        val romanizeLyrics = prefs.getBoolean(KEY_ROMANIZE_LYRICS, false)
        val autoCheckUpdates = prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true)
        val stopOnTaskRemoved = prefs.getBoolean(KEY_STOP_ON_TASK_REMOVED, false)
        val resumeOnBluetooth = prefs.getBoolean(KEY_RESUME_ON_BLUETOOTH, false)
        val autoDownloadLiked = prefs.getBoolean(KEY_AUTO_DOWNLOAD_LIKED, false)
        val maxDownloadStorageMb = prefs.getInt(KEY_MAX_DOWNLOAD_MB, 0).coerceAtLeast(0)
        val skipAiSongs = prefs.getBoolean(KEY_SKIP_AI_SONGS, false)
        val floatingLyrics = prefs.getBoolean(KEY_FLOATING_LYRICS, false)
        val playbackMode = PlaybackMode.fromStored(prefs.getString(KEY_PLAYBACK_MODE, null))
        val automixEnabled = prefs.getBoolean(KEY_AUTOMIX_ENABLED, false)
        val lockScreenPlayerEnabled = prefs.getBoolean(KEY_LOCK_SCREEN_PLAYER, false)
        val downloadQuality = AudioQuality.entries.firstOrNull {
            it.name == prefs.getString(KEY_DOWNLOAD_QUALITY, AudioQuality.HIGH.name)
        } ?: AudioQuality.HIGH
        val themePreset = AppThemePreset.fromStored(
            raw = prefs.getString(KEY_THEME_PRESET, null),
            fallbackAmoled = amoledTheme
        )
        val customAccentHex = prefs.getLong(KEY_CUSTOM_ACCENT_HEX, 0L)
        val fontFamily = AppFontFamily.fromStored(prefs.getString(KEY_FONT_FAMILY, null))
        return AppSettings(
            regionCode = regionCode,
            audioQuality = audioQuality,
            mobileAudioQuality = mobileAudioQuality,
            crossfadeSeconds = crossfadeSeconds,
            autoplayRelated = autoplay,
            dynamicColors = dynamicColors,
            skipSilence = skipSilence,
            amoledTheme = amoledTheme || themePreset == AppThemePreset.AMOLED,
            themePreset = themePreset,
            sponsorBlockEnabled = sponsorBlock,
            wifiOnlyDownloads = wifiOnly,
            audioOffloadEnabled = audioOffload,
            hideExplicit = hideExplicit,
            romanizeLyrics = romanizeLyrics,
            autoCheckUpdates = autoCheckUpdates,
            stopOnTaskRemoved = stopOnTaskRemoved,
            resumeOnBluetooth = resumeOnBluetooth,
            autoDownloadLiked = autoDownloadLiked,
            maxDownloadStorageMb = maxDownloadStorageMb,
            skipAiSongs = skipAiSongs,
            floatingLyricsEnabled = floatingLyrics,
            playbackMode = playbackMode,
            automixEnabled = automixEnabled,
            lockScreenPlayerEnabled = lockScreenPlayerEnabled,
            downloadQuality = downloadQuality,
            customAccentHex = customAccentHex,
            fontFamily = fontFamily
        )
    }

    private fun persistAndEmit(updated: AppSettings) {
        prefs.edit {
            putString(KEY_REGION, updated.regionCode)
            putString(KEY_AUDIO_QUALITY, updated.audioQuality.name)
            putString(KEY_MOBILE_AUDIO_QUALITY, updated.mobileAudioQuality.name)
            putInt(KEY_CROSSFADE_SECONDS, updated.crossfadeSeconds.coerceIn(0, 12))
            putBoolean(KEY_AUTOPLAY, updated.autoplayRelated)
            putBoolean(KEY_DYNAMIC_COLORS, updated.dynamicColors)
            putBoolean(KEY_SKIP_SILENCE, updated.skipSilence)
            putBoolean(KEY_AMOLED_THEME, updated.amoledTheme)
            putString(KEY_THEME_PRESET, updated.themePreset.name)
            putBoolean(KEY_SPONSOR_BLOCK, updated.sponsorBlockEnabled)
            putBoolean(KEY_WIFI_ONLY_DOWNLOADS, updated.wifiOnlyDownloads)
            putBoolean(KEY_AUDIO_OFFLOAD, updated.audioOffloadEnabled)
            putBoolean(KEY_HIDE_EXPLICIT, updated.hideExplicit)
            putBoolean(KEY_ROMANIZE_LYRICS, updated.romanizeLyrics)
            putBoolean(KEY_AUTO_CHECK_UPDATES, updated.autoCheckUpdates)
            putBoolean(KEY_STOP_ON_TASK_REMOVED, updated.stopOnTaskRemoved)
            putBoolean(KEY_RESUME_ON_BLUETOOTH, updated.resumeOnBluetooth)
            putBoolean(KEY_AUTO_DOWNLOAD_LIKED, updated.autoDownloadLiked)
            putInt(KEY_MAX_DOWNLOAD_MB, updated.maxDownloadStorageMb.coerceAtLeast(0))
            putBoolean(KEY_SKIP_AI_SONGS, updated.skipAiSongs)
            putBoolean(KEY_FLOATING_LYRICS, updated.floatingLyricsEnabled)
            putString(KEY_PLAYBACK_MODE, updated.playbackMode.name)
            putBoolean(KEY_AUTOMIX_ENABLED, updated.automixEnabled)
            putBoolean(KEY_LOCK_SCREEN_PLAYER, updated.lockScreenPlayerEnabled)
            putString(KEY_DOWNLOAD_QUALITY, updated.downloadQuality.name)
            putLong(KEY_CUSTOM_ACCENT_HEX, updated.customAccentHex)
            putString(KEY_FONT_FAMILY, updated.fontFamily.name)
        }
        _settings.value = updated
    }

    fun setRegion(regionCode: String) {
        if (AppSettings.SUPPORTED_REGIONS.none { it.code == regionCode }) return
        persistAndEmit(_settings.value.copy(regionCode = regionCode))
    }

    fun setAudioQuality(quality: AudioQuality) {
        persistAndEmit(_settings.value.copy(audioQuality = quality))
    }

    fun setMobileAudioQuality(quality: AudioQuality) {
        persistAndEmit(_settings.value.copy(mobileAudioQuality = quality))
    }

    fun setCrossfadeSeconds(seconds: Int) {
        persistAndEmit(_settings.value.copy(crossfadeSeconds = seconds.coerceIn(0, 12)))
    }

    fun setAutoplayRelated(enabled: Boolean) {
        persistAndEmit(_settings.value.copy(autoplayRelated = enabled))
    }

    fun setDynamicColors(enabled: Boolean) {
        persistAndEmit(_settings.value.copy(dynamicColors = enabled))
    }

    fun setSkipSilence(enabled: Boolean) {
        persistAndEmit(_settings.value.copy(skipSilence = enabled))
    }

    fun setAmoledTheme(enabled: Boolean) {
        val current = _settings.value
        // Preserve the user's chosen accent preset when toggling pure-black AMOLED overlay.
        val nextPreset = if (!enabled && current.themePreset == AppThemePreset.AMOLED) {
            AppThemePreset.OBSIDIAN
        } else {
            current.themePreset
        }
        persistAndEmit(current.copy(amoledTheme = enabled, themePreset = nextPreset))
    }

    fun setThemePreset(preset: AppThemePreset) {
        val current = _settings.value
        val nextAmoled = when {
            preset == AppThemePreset.AMOLED -> true
            current.themePreset == AppThemePreset.AMOLED -> false
            else -> current.amoledTheme
        }
        persistAndEmit(current.copy(themePreset = preset, amoledTheme = nextAmoled))
    }

    fun setCustomAccentHex(argbHex: Long) {
        val normalized = if ((argbHex and 0x00FFFFFFL) == 0L) 0L else (argbHex or 0xFF000000L)
        persistAndEmit(_settings.value.copy(customAccentHex = normalized))
    }

    fun setFontFamily(fontFamily: AppFontFamily) {
        persistAndEmit(_settings.value.copy(fontFamily = fontFamily))
    }

    fun setSponsorBlockEnabled(enabled: Boolean) {
        persistAndEmit(_settings.value.copy(sponsorBlockEnabled = enabled))
    }

    fun setWifiOnlyDownloads(enabled: Boolean) {
        persistAndEmit(_settings.value.copy(wifiOnlyDownloads = enabled))
    }

    fun setAudioOffloadEnabled(enabled: Boolean) {
        persistAndEmit(_settings.value.copy(audioOffloadEnabled = enabled))
    }

    fun setHideExplicit(enabled: Boolean) {
        persistAndEmit(_settings.value.copy(hideExplicit = enabled))
    }

    fun setRomanizeLyrics(enabled: Boolean) {
        persistAndEmit(_settings.value.copy(romanizeLyrics = enabled))
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        persistAndEmit(_settings.value.copy(autoCheckUpdates = enabled))
    }

    fun setStopOnTaskRemoved(enabled: Boolean) {
        persistAndEmit(_settings.value.copy(stopOnTaskRemoved = enabled))
    }

    fun setResumeOnBluetooth(enabled: Boolean) {
        persistAndEmit(_settings.value.copy(resumeOnBluetooth = enabled))
    }

    fun setAutoDownloadLiked(enabled: Boolean) {
        persistAndEmit(_settings.value.copy(autoDownloadLiked = enabled))
    }

    fun setMaxDownloadStorageMb(limitMb: Int) {
        persistAndEmit(_settings.value.copy(maxDownloadStorageMb = limitMb.coerceAtLeast(0)))
    }

    fun setSkipAiSongs(enabled: Boolean) {
        persistAndEmit(_settings.value.copy(skipAiSongs = enabled))
    }

    fun setFloatingLyricsEnabled(enabled: Boolean) {
        persistAndEmit(_settings.value.copy(floatingLyricsEnabled = enabled))
    }

    fun setPlaybackMode(mode: PlaybackMode) {
        persistAndEmit(_settings.value.copy(playbackMode = mode))
    }

    fun setAutomixEnabled(enabled: Boolean) {
        persistAndEmit(_settings.value.copy(automixEnabled = enabled))
    }

    fun setLockScreenPlayerEnabled(enabled: Boolean) {
        persistAndEmit(_settings.value.copy(lockScreenPlayerEnabled = enabled))
    }

    fun setDownloadQuality(quality: AudioQuality) {
        persistAndEmit(_settings.value.copy(downloadQuality = quality))
    }

    companion object {
        private const val PREFS_NAME = "ytm_floss_settings"
        private const val KEY_REGION = "region_code"
        private const val KEY_AUDIO_QUALITY = "audio_quality"
        private const val KEY_MOBILE_AUDIO_QUALITY = "mobile_audio_quality"
        private const val KEY_CROSSFADE_SECONDS = "crossfade_seconds"
        private const val KEY_AUTOPLAY = "autoplay_related"
        private const val KEY_DYNAMIC_COLORS = "dynamic_colors"
        private const val KEY_SKIP_SILENCE = "skip_silence"
        private const val KEY_AMOLED_THEME = "amoled_theme"
        private const val KEY_THEME_PRESET = "theme_preset"
        private const val KEY_CUSTOM_ACCENT_HEX = "custom_accent_hex"
        private const val KEY_FONT_FAMILY = "font_family"
        private const val KEY_SPONSOR_BLOCK = "sponsor_block_enabled"
        private const val KEY_WIFI_ONLY_DOWNLOADS = "wifi_only_downloads"
        private const val KEY_AUDIO_OFFLOAD = "audio_offload_enabled"
        private const val KEY_HIDE_EXPLICIT = "hide_explicit"
        private const val KEY_ROMANIZE_LYRICS = "romanize_lyrics"
        private const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
        private const val KEY_STOP_ON_TASK_REMOVED = "stop_on_task_removed"
        private const val KEY_RESUME_ON_BLUETOOTH = "resume_on_bluetooth"
        private const val KEY_AUTO_DOWNLOAD_LIKED = "auto_download_liked"
        private const val KEY_MAX_DOWNLOAD_MB = "max_download_storage_mb"
        private const val KEY_SKIP_AI_SONGS = "skip_ai_songs"
        private const val KEY_FLOATING_LYRICS = "floating_lyrics_enabled"
        private const val KEY_PLAYBACK_MODE = "playback_mode"
        private const val KEY_AUTOMIX_ENABLED = "automix_enabled"
        private const val KEY_LOCK_SCREEN_PLAYER = "lock_screen_player_enabled"
        private const val KEY_DOWNLOAD_QUALITY = "download_quality"

        @Volatile
        private var instance: SettingsStore? = null

        fun getInstance(context: Context): SettingsStore =
            instance ?: synchronized(this) {
                instance ?: SettingsStore(context).also { instance = it }
            }
    }
}
