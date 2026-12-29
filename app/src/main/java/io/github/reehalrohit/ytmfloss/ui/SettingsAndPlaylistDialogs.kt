package io.github.reehalrohit.ytmfloss.ui

import android.content.Intent
import android.media.audiofx.AudioEffect
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import io.github.reehalrohit.ytmfloss.R
import io.github.reehalrohit.ytmfloss.data.AppSettings
import io.github.reehalrohit.ytmfloss.data.AppThemePreset
import io.github.reehalrohit.ytmfloss.data.AudioCacheProvider
import io.github.reehalrohit.ytmfloss.data.AudioQuality
import io.github.reehalrohit.ytmfloss.data.DownloadEvictionPolicy
import io.github.reehalrohit.ytmfloss.data.DownloadManager
import io.github.reehalrohit.ytmfloss.data.PlaybackMode
import io.github.reehalrohit.ytmfloss.data.PlaylistSummary
import io.github.reehalrohit.ytmfloss.data.TrackItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalCoilApi::class)
@Composable
fun SettingsSheet(
    settings: AppSettings,
    audioSessionId: Int = 0,
    crashReportCount: Int = 0,
    onSelectRegion: (String) -> Unit,
    onSelectAudioQuality: (AudioQuality) -> Unit,
    onSelectMobileAudioQuality: (AudioQuality) -> Unit,
    onSelectDownloadQuality: (AudioQuality) -> Unit = {},
    onSelectPlaybackMode: (PlaybackMode) -> Unit = {},
    onToggleAutomix: (Boolean) -> Unit = {},
    onChangeCrossfadeSeconds: (Int) -> Unit,
    onToggleAutoplay: (Boolean) -> Unit,
    onToggleDynamicColors: (Boolean) -> Unit,
    onToggleSkipSilence: (Boolean) -> Unit,
    onToggleAmoledTheme: (Boolean) -> Unit,
    onSelectThemePreset: (AppThemePreset) -> Unit = {},
    onToggleSponsorBlock: (Boolean) -> Unit,
    onToggleWifiOnlyDownloads: (Boolean) -> Unit,
    onToggleAudioOffload: (Boolean) -> Unit,
    onToggleHideExplicit: (Boolean) -> Unit,
    onToggleSkipAiSongs: (Boolean) -> Unit = {},
    onToggleFloatingLyrics: (Boolean) -> Unit = {},
    onToggleLockScreenPlayer: (Boolean) -> Unit = {},
    onOpenLockScreenPlayer: () -> Unit = {},
    onToggleRomanizeLyrics: (Boolean) -> Unit,
    onOpenEqualizer: () -> Unit = {},
    onToggleStopOnTaskRemoved: (Boolean) -> Unit = {},
    onToggleResumeOnBluetooth: (Boolean) -> Unit = {},
    onToggleAutoDownloadLiked: (Boolean) -> Unit = {},
    onSelectMaxDownloadStorageMb: (Int) -> Unit = {},
    onOpenAppIconPicker: () -> Unit,
    onToggleAutoCheckUpdates: (Boolean) -> Unit,
    onOpenScrobbling: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onClearHistory: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onOpenCrashReports: () -> Unit,
    onOpenChangelog: () -> Unit,
    onOpenAbout: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showRegionPicker by remember { mutableStateOf(false) }
    var showQualityPicker by remember { mutableStateOf(false) }
    var showMobileQualityPicker by remember { mutableStateOf(false) }
    var showDownloadQualityPicker by remember { mutableStateOf(false) }
    var showPlaybackModePicker by remember { mutableStateOf(false) }
    var showStorageLimitPicker by remember { mutableStateOf(false) }
    var showThemePicker by remember { mutableStateOf(false) }
    var cacheBytes by remember { mutableLongStateOf(0L) }
    val versionInfo = rememberAppVersionInfo()

    LaunchedEffect(Unit) {
        cacheBytes = withContext(Dispatchers.IO) {
            val audio = AudioCacheProvider.getCacheSizeBytes(context)
            val images = runCatching { context.imageLoader.diskCache?.size ?: 0L }.getOrDefault(0L)
            audio + images
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = YtmSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(bottom = 4.dp)
            )

            SettingsRow(
                icon = Icons.Rounded.Public,
                title = stringResource(R.string.settings_region_title),
                subtitle = settings.region.label,
                onClick = { showRegionPicker = true }
            )
            SettingsRow(
                icon = Icons.Rounded.Wifi,
                title = "Wi-Fi Audio Quality",
                subtitle = settings.audioQuality.label,
                onClick = { showQualityPicker = true }
            )
            SettingsRow(
                icon = Icons.Rounded.SignalCellularAlt,
                title = "Mobile Data Audio Quality",
                subtitle = settings.mobileAudioQuality.label,
                onClick = { showMobileQualityPicker = true }
            )
            SettingsRow(
                icon = Icons.Rounded.Download,
                title = "Download Audio Quality",
                subtitle = "${settings.downloadQuality.label} • Used for offline saves",
                onClick = { showDownloadQualityPicker = true }
            )
            SettingsRow(
                icon = if (settings.playbackMode == PlaybackMode.VIDEO) Icons.Rounded.OndemandVideo else Icons.Rounded.MusicNote,
                title = "Playback Mode",
                subtitle = "${settings.playbackMode.label} • ${settings.playbackMode.subtitle}",
                onClick = { showPlaybackModePicker = true }
            )
            SettingsSwitchRow(
                icon = Icons.Rounded.GraphicEq,
                title = "Automix (Smart DJ Transitions)",
                subtitle = "Auto-tuned 4–9s S-curve blends, outro lead-in & seamless queue flow",
                checked = settings.automixEnabled,
                onCheckedChange = onToggleAutomix
            )
            if (!settings.automixEnabled) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Crossfade", style = MaterialTheme.typography.bodyLarge, color = Color.White)
                        Text(
                            text = if (settings.crossfadeSeconds > 0) "${settings.crossfadeSeconds}s" else "Off",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (settings.crossfadeSeconds > 0) YtmAccent else YtmSubtext
                        )
                    }
                    Slider(
                        value = settings.crossfadeSeconds.toFloat(),
                        onValueChange = { onChangeCrossfadeSeconds(it.toInt().coerceIn(0, 12)) },
                        valueRange = 0f..12f,
                        steps = 11,
                        colors = SliderDefaults.colors(thumbColor = YtmAccent, activeTrackColor = YtmAccent)
                    )
                }
            }
            SettingsSwitchRow(
                icon = Icons.Rounded.Lock,
                title = "Lock Screen Player",
                subtitle = "Show full-screen player with clock & live lyrics when screen turns off",
                checked = settings.lockScreenPlayerEnabled,
                onCheckedChange = onToggleLockScreenPlayer
            )
            SettingsRow(
                icon = Icons.Rounded.PhoneAndroid,
                title = "Preview Lock Screen Player",
                subtitle = "Open full-screen lock-screen view now",
                onClick = {
                    onDismiss()
                    onOpenLockScreenPlayer()
                }
            )
            SettingsSwitchRow(
                icon = Icons.Rounded.FastForward,
                title = stringResource(R.string.settings_skip_silence_title),
                subtitle = stringResource(R.string.settings_skip_silence_subtitle),
                checked = settings.skipSilence,
                onCheckedChange = onToggleSkipSilence
            )
            SettingsRow(
                icon = Icons.Rounded.Tune,
                title = stringResource(R.string.settings_equalizer_title),
                subtitle = "In-app 10-band EQ, Bass Boost & Volume Normalization",
                onClick = {
                    onDismiss()
                    onOpenEqualizer()
                }
            )
            SettingsSwitchRow(
                icon = Icons.Rounded.StopCircle,
                title = "Stop Playback on Swipe-Away",
                subtitle = "Pause and dismiss notification when closing from Recents",
                checked = settings.stopOnTaskRemoved,
                onCheckedChange = onToggleStopOnTaskRemoved
            )
            SettingsSwitchRow(
                icon = Icons.Rounded.BluetoothAudio,
                title = "Bluetooth Auto-Resume",
                subtitle = "Resume paused music when headphones or car audio reconnect",
                checked = settings.resumeOnBluetooth,
                onCheckedChange = onToggleResumeOnBluetooth
            )

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 4.dp))

            SettingsSwitchRow(
                icon = Icons.Rounded.AutoAwesome,
                title = stringResource(R.string.settings_autoplay_title),
                subtitle = stringResource(R.string.settings_autoplay_subtitle),
                checked = settings.autoplayRelated,
                onCheckedChange = onToggleAutoplay
            )
            SettingsRow(
                icon = Icons.Rounded.ColorLens,
                title = "App Theme",
                subtitle = "${settings.effectiveThemePreset().label} • ${settings.effectiveThemePreset().subtitle}",
                onClick = { showThemePicker = true }
            )
            SettingsSwitchRow(
                icon = Icons.Rounded.Palette,
                title = stringResource(R.string.settings_dynamic_colors_title),
                subtitle = stringResource(R.string.settings_dynamic_colors_subtitle),
                checked = settings.dynamicColors,
                onCheckedChange = onToggleDynamicColors
            )
            SettingsSwitchRow(
                icon = Icons.Rounded.DarkMode,
                title = stringResource(R.string.settings_amoled_title),
                subtitle = stringResource(R.string.settings_amoled_subtitle),
                checked = settings.amoledTheme,
                onCheckedChange = onToggleAmoledTheme
            )
            SettingsSwitchRow(
                icon = Icons.Rounded.SkipNext,
                title = stringResource(R.string.settings_sponsorblock_title),
                subtitle = stringResource(R.string.settings_sponsorblock_subtitle),
                checked = settings.sponsorBlockEnabled,
                onCheckedChange = onToggleSponsorBlock
            )
            SettingsSwitchRow(
                icon = Icons.Rounded.Wifi,
                title = stringResource(R.string.settings_wifi_only_title),
                subtitle = stringResource(R.string.settings_wifi_only_subtitle),
                checked = settings.wifiOnlyDownloads,
                onCheckedChange = onToggleWifiOnlyDownloads
            )
            SettingsSwitchRow(
                icon = Icons.Rounded.Favorite,
                title = "Auto-Download Liked Songs",
                subtitle = "Automatically save liked tracks offline (honors Wi-Fi only)",
                checked = settings.autoDownloadLiked,
                onCheckedChange = onToggleAutoDownloadLiked
            )
            SettingsRow(
                icon = Icons.Rounded.Storage,
                title = "Offline Storage Limit",
                subtitle = DownloadEvictionPolicy.formatLimitLabel(settings.maxDownloadStorageMb),
                onClick = { showStorageLimitPicker = true }
            )
            SettingsSwitchRow(
                icon = Icons.Rounded.BatterySaver,
                title = "Audio Offload (Battery Saver)",
                subtitle = "Use hardware decoding during screen-off listening",
                checked = settings.audioOffloadEnabled,
                onCheckedChange = onToggleAudioOffload
            )
            SettingsSwitchRow(
                icon = Icons.Rounded.Explicit,
                title = "Hide Explicit Tracks",
                subtitle = "Filter explicit-labeled songs from search and autoplay",
                checked = settings.hideExplicit,
                onCheckedChange = onToggleHideExplicit
            )
            SettingsSwitchRow(
                icon = Icons.Rounded.AutoAwesome,
                title = "Skip AI-Made Songs",
                subtitle = "Filter AI-generated / Suno / Udio labeled tracks from search & autoplay",
                checked = settings.skipAiSongs,
                onCheckedChange = onToggleSkipAiSongs
            )
            SettingsSwitchRow(
                icon = Icons.Rounded.PictureInPictureAlt,
                title = "Floating Lyrics Bubble",
                subtitle = "Show synced lyrics over other apps (opt-in overlay)",
                checked = settings.floatingLyricsEnabled,
                onCheckedChange = onToggleFloatingLyrics
            )
            SettingsSwitchRow(
                icon = Icons.Rounded.Translate,
                title = "Romanize Lyrics",
                subtitle = "Show Latin transliteration for Hindi, Punjabi & Korean",
                checked = settings.romanizeLyrics,
                onCheckedChange = onToggleRomanizeLyrics
            )
            SettingsRow(
                icon = Icons.Rounded.Apps,
                title = "App Icon",
                subtitle = "Switch between Classic, AMOLED, and Minimal icons",
                onClick = {
                    onDismiss()
                    onOpenAppIconPicker()
                }
            )
            SettingsRow(
                icon = Icons.Rounded.Sync,
                title = "Scrobbling",
                subtitle = "ListenBrainz & Last.fm (encrypted on-device)",
                onClick = {
                    onDismiss()
                    onOpenScrobbling()
                }
            )

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 4.dp))

            SettingsRow(
                icon = Icons.Rounded.Upload,
                title = stringResource(R.string.settings_backup_export_title),
                subtitle = stringResource(R.string.settings_backup_export_subtitle),
                onClick = {
                    onDismiss()
                    onExportBackup()
                }
            )
            SettingsRow(
                icon = Icons.Rounded.Download,
                title = stringResource(R.string.settings_backup_import_title),
                subtitle = stringResource(R.string.settings_backup_import_subtitle),
                onClick = {
                    onDismiss()
                    onImportBackup()
                }
            )

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 4.dp))

            SettingsRow(
                icon = Icons.Rounded.CleaningServices,
                title = stringResource(R.string.settings_clear_cache_title),
                subtitle = stringResource(R.string.settings_clear_cache_fmt, DownloadManager.formatBytes(cacheBytes)),
                onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            AudioCacheProvider.clearCache(context)
                            runCatching {
                                context.imageLoader.memoryCache?.clear()
                                context.imageLoader.diskCache?.clear()
                            }
                        }
                        cacheBytes = 0L
                        Toast.makeText(
                            context,
                            context.getString(R.string.settings_cache_cleared),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            )
            SettingsRow(
                icon = Icons.Rounded.DeleteSweep,
                title = stringResource(R.string.settings_clear_history_title),
                subtitle = stringResource(R.string.settings_clear_history_subtitle),
                onClick = {
                    onClearHistory()
                    onDismiss()
                }
            )
            SettingsRow(
                icon = Icons.Rounded.BugReport,
                title = stringResource(R.string.settings_crash_reports_title),
                subtitle = if (crashReportCount > 0) {
                    pluralStringResource(R.plurals.settings_crash_reports_count, crashReportCount, crashReportCount)
                } else {
                    stringResource(R.string.settings_crash_reports_none)
                },
                onClick = {
                    onDismiss()
                    onOpenCrashReports()
                }
            )
            SettingsSwitchRow(
                icon = Icons.Rounded.NotificationsActive,
                title = "Background Update Checks",
                subtitle = "Check every 12h & notify when a new release is out",
                checked = settings.autoCheckUpdates,
                onCheckedChange = onToggleAutoCheckUpdates
            )
            SettingsRow(
                icon = Icons.Rounded.SystemUpdate,
                title = "Check for Updates",
                subtitle = "Current version: v${versionInfo.versionName}",
                onClick = {
                    onDismiss()
                    onCheckForUpdates()
                }
            )
            SettingsRow(
                icon = Icons.Rounded.NewReleases,
                title = stringResource(R.string.settings_changelog_title),
                subtitle = stringResource(R.string.settings_changelog_subtitle),
                onClick = {
                    onDismiss()
                    onOpenChangelog()
                }
            )
            SettingsRow(
                icon = Icons.Rounded.Info,
                title = stringResource(R.string.settings_about_title),
                subtitle = stringResource(R.string.settings_about_subtitle),
                onClick = {
                    onDismiss()
                    onOpenAbout()
                }
            )

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.settings_version_footer, versionInfo.versionName),
                style = MaterialTheme.typography.labelSmall,
                color = YtmSubtext,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clickable(role = Role.Button) {
                        onDismiss()
                        onOpenAbout()
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }

    if (showThemePicker) {
        val currentPreset = settings.effectiveThemePreset()
        AlertDialog(
            onDismissRequest = { showThemePicker = false },
            containerColor = YtmSurfaceElevated,
            title = { Text("App Theme", fontWeight = FontWeight.Bold, color = Color.White) },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(AppThemePreset.entries, key = { it.name }) { preset ->
                        val selected = preset == currentPreset
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) Color(preset.accentHex).copy(alpha = 0.22f)
                                    else Color(preset.surfaceHex)
                                )
                                .clickable {
                                    onSelectThemePreset(preset)
                                    showThemePicker = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(Color(preset.bgHex))
                                )
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(Color(preset.accentHex))
                                )
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(Color(preset.secondaryHex))
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = preset.label,
                                    color = Color.White,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = preset.subtitle,
                                    color = Color(preset.subtextHex),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(preset.accentHex)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemePicker = false }) {
                    Text(stringResource(R.string.action_close), color = YtmAccent)
                }
            }
        )
    }

    if (showRegionPicker) {
        AlertDialog(
            onDismissRequest = { showRegionPicker = false },
            containerColor = YtmSurfaceElevated,
            title = { Text(stringResource(R.string.settings_region_title), fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(AppSettings.SUPPORTED_REGIONS, key = { it.code }) { region ->
                        val selected = region.code == settings.regionCode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) YtmAccent.copy(alpha = 0.25f) else YtmSurface)
                                .clickable(role = Role.Button) {
                                    onSelectRegion(region.code)
                                    showRegionPicker = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = region.label,
                                color = if (selected) YtmAccent else Color.White,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) {
                                Icon(Icons.Rounded.Check, null, tint = YtmAccent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRegionPicker = false }) {
                    Text(stringResource(R.string.action_close), color = YtmSubtext)
                }
            }
        )
    }

    if (showPlaybackModePicker) {
        AlertDialog(
            onDismissRequest = { showPlaybackModePicker = false },
            containerColor = YtmSurfaceElevated,
            title = { Text("Playback Mode", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Choose default streaming mode. You can also switch between Audio and Video directly on the player.",
                        style = MaterialTheme.typography.bodySmall,
                        color = YtmSubtext
                    )
                    PlaybackMode.entries.forEach { mode ->
                        val selected = mode == settings.playbackMode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) YtmAccent.copy(alpha = 0.25f) else YtmSurface)
                                .clickable(role = Role.Button) {
                                    onSelectPlaybackMode(mode)
                                    showPlaybackModePicker = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (mode == PlaybackMode.VIDEO) Icons.Rounded.OndemandVideo else Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = if (selected) YtmAccent else YtmSubtext,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.label,
                                    color = if (selected) YtmAccent else Color.White,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                                Text(
                                    text = mode.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = YtmSubtext
                                )
                            }
                            if (selected) {
                                Icon(Icons.Rounded.Check, null, tint = YtmAccent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlaybackModePicker = false }) {
                    Text(stringResource(R.string.action_close), color = YtmSubtext)
                }
            }
        )
    }

    if (showStorageLimitPicker) {
        AlertDialog(
            onDismissRequest = { showStorageLimitPicker = false },
            containerColor = YtmSurfaceElevated,
            title = { Text("Offline Storage Limit", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "When exceeded, the oldest unused downloads are removed automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = YtmSubtext
                    )
                    DownloadEvictionPolicy.STORAGE_LIMIT_OPTIONS_MB.forEach { limitMb ->
                        val selected = limitMb == settings.maxDownloadStorageMb
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) YtmAccent.copy(alpha = 0.25f) else YtmSurface)
                                .clickable(role = Role.Button) {
                                    onSelectMaxDownloadStorageMb(limitMb)
                                    showStorageLimitPicker = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = DownloadEvictionPolicy.formatLimitLabel(limitMb),
                                color = if (selected) YtmAccent else Color.White,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) {
                                Icon(Icons.Rounded.Check, null, tint = YtmAccent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStorageLimitPicker = false }) {
                    Text(stringResource(R.string.action_close), color = YtmSubtext)
                }
            }
        )
    }

    if (showQualityPicker) {
        AlertDialog(
            onDismissRequest = { showQualityPicker = false },
            containerColor = YtmSurfaceElevated,
            title = { Text(stringResource(R.string.settings_audio_quality_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AudioQuality.entries.forEach { quality ->
                        val selected = quality == settings.audioQuality
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) YtmAccent.copy(alpha = 0.25f) else YtmSurface)
                                .clickable(role = Role.Button) {
                                    onSelectAudioQuality(quality)
                                    showQualityPicker = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = quality.label,
                                color = if (selected) YtmAccent else Color.White,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) {
                                Icon(Icons.Rounded.Check, null, tint = YtmAccent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQualityPicker = false }) {
                    Text(stringResource(R.string.action_close), color = YtmSubtext)
                }
            }
        )
    }

    if (showMobileQualityPicker) {
        AlertDialog(
            onDismissRequest = { showMobileQualityPicker = false },
            containerColor = YtmSurfaceElevated,
            title = { Text("Mobile Data Audio Quality", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AudioQuality.entries.forEach { quality ->
                        val selected = quality == settings.mobileAudioQuality
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) YtmAccent.copy(alpha = 0.25f) else YtmSurface)
                                .clickable(role = Role.Button) {
                                    onSelectMobileAudioQuality(quality)
                                    showMobileQualityPicker = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = quality.label,
                                color = if (selected) YtmAccent else Color.White,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) {
                                Icon(Icons.Rounded.Check, null, tint = YtmAccent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMobileQualityPicker = false }) {
                    Text(stringResource(R.string.action_close), color = YtmSubtext)
                }
            }
        )
    }

    if (showDownloadQualityPicker) {
        AlertDialog(
            onDismissRequest = { showDownloadQualityPicker = false },
            containerColor = YtmSurfaceElevated,
            title = { Text("Download Audio Quality", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AudioQuality.entries.forEach { quality ->
                        val selected = quality == settings.downloadQuality
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) YtmAccent.copy(alpha = 0.25f) else YtmSurface)
                                .clickable(role = Role.Button) {
                                    onSelectDownloadQuality(quality)
                                    showDownloadQualityPicker = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = quality.label,
                                color = if (selected) YtmAccent else Color.White,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) {
                                Icon(Icons.Rounded.Check, null, tint = YtmAccent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDownloadQualityPicker = false }) {
                    Text(stringResource(R.string.action_close), color = YtmSubtext)
                }
            }
        )
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = YtmSubtext, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = YtmSubtext)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = YtmSubtext)
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = YtmSubtext, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = YtmSubtext)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = YtmAccent)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackActionsSheet(
    track: TrackItem,
    isLiked: Boolean,
    isDownloaded: Boolean,
    downloadProgress: Int?,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleLike: () -> Unit,
    onDownloadAction: () -> Unit,
    onViewArtist: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = YtmSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = YtmSubtext,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            Spacer(modifier = Modifier.height(6.dp))

            SheetActionItem(Icons.AutoMirrored.Rounded.PlaylistPlay, stringResource(R.string.action_play_next)) {
                onPlayNext()
                onDismiss()
            }
            SheetActionItem(Icons.AutoMirrored.Rounded.QueueMusic, stringResource(R.string.action_add_to_queue)) {
                onAddToQueue()
                onDismiss()
            }
            SheetActionItem(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.action_add_to_playlist)) {
                onAddToPlaylist()
                onDismiss()
            }
            SheetActionItem(
                icon = when {
                    isDownloaded -> Icons.Rounded.DeleteOutline
                    downloadProgress != null -> Icons.Rounded.Cancel
                    else -> Icons.Rounded.Download
                },
                label = when {
                    isDownloaded -> stringResource(R.string.action_download_remove)
                    downloadProgress != null -> stringResource(R.string.action_download_cancel)
                    else -> stringResource(R.string.action_download)
                }
            ) {
                onDownloadAction()
                onDismiss()
            }
            SheetActionItem(Icons.Rounded.Person, stringResource(R.string.action_view_artist)) {
                onViewArtist()
                onDismiss()
            }
            SheetActionItem(
                icon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                label = stringResource(if (isLiked) R.string.action_like_remove else R.string.action_like_add)
            ) {
                onToggleLike()
                onDismiss()
            }
            SheetActionItem(Icons.Rounded.Share, stringResource(R.string.action_share)) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "${track.title} - ${track.artist}\n${track.url}")
                }
                context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.share_song_title)))
                onDismiss()
            }
        }
    }
}

@Composable
private fun SheetActionItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Color.White)
    }
}

@Composable
fun AddToPlaylistDialog(
    playlists: List<PlaylistSummary>,
    onSelectPlaylist: (PlaylistSummary) -> Unit,
    onCreateNew: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var showCreate by remember { mutableStateOf(playlists.isEmpty()) }
    var newName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = YtmSurfaceElevated,
        title = {
            Text(
                text = stringResource(
                    if (showCreate) R.string.playlist_create_title else R.string.action_add_to_playlist
                ),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            if (showCreate) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.playlist_name_hint)) },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(YtmAccent.copy(alpha = 0.2f))
                            .clickable(role = Role.Button) { showCreate = true }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = YtmAccent, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            stringResource(R.string.playlist_new_button),
                            color = YtmAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(playlists, key = { it.id }) { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(YtmSurface)
                                    .clickable(role = Role.Button) {
                                        onSelectPlaylist(pl)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = YtmSubtext, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(pl.name, color = Color.White, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${pl.trackCount}", color = YtmSubtext, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (showCreate) {
                TextButton(
                    enabled = newName.trim().isNotEmpty(),
                    onClick = {
                        onCreateNew(newName.trim())
                        onDismiss()
                    }
                ) {
                    Text(stringResource(R.string.action_create), color = YtmAccent)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close), color = YtmSubtext)
            }
        }
    )
}

@Composable
fun PlaylistNameDialog(
    title: String,
    initialValue: String = "",
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initialValue) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = YtmSurfaceElevated,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.playlist_name_hint)) },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                enabled = name.trim().isNotEmpty(),
                onClick = {
                    onConfirm(name.trim())
                    onDismiss()
                }
            ) {
                Text(confirmLabel, color = YtmAccent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close), color = YtmSubtext)
            }
        }
    )
}

@Composable
fun ExportPlaylistFormatDialog(
    playlistName: String,
    onExportJson: () -> Unit,
    onExportM3u: () -> Unit,
    onShareText: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = YtmSurfaceElevated,
        title = {
            Column {
                Text(stringResource(R.string.export_format_title), fontWeight = FontWeight.Bold)
                Text(
                    text = playlistName,
                    style = MaterialTheme.typography.bodySmall,
                    color = YtmSubtext,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExportFormatOption(
                    icon = Icons.Rounded.DataObject,
                    title = stringResource(R.string.export_format_json),
                    subtitle = stringResource(R.string.export_format_json_desc),
                    onClick = {
                        onDismiss()
                        onExportJson()
                    }
                )
                ExportFormatOption(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    title = stringResource(R.string.export_format_m3u),
                    subtitle = stringResource(R.string.export_format_m3u_desc),
                    onClick = {
                        onDismiss()
                        onExportM3u()
                    }
                )
                ExportFormatOption(
                    icon = Icons.Rounded.Share,
                    title = stringResource(R.string.export_format_text),
                    subtitle = stringResource(R.string.export_format_text_desc),
                    onClick = {
                        onDismiss()
                        onShareText()
                    }
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close), color = YtmSubtext)
            }
        }
    )
}

@Composable
private fun ExportFormatOption(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(YtmSurface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = YtmAccent, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = YtmSubtext)
        }
    }
}
