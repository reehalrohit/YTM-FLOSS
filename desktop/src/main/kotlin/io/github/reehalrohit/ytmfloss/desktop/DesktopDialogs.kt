package io.github.reehalrohit.ytmfloss.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

internal fun openExternal(url: String) {
    runCatching {
        if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().browse(URI(url))
        }
    }
}

internal fun copyToClipboard(text: String) {
    runCatching {
        val sel = StringSelection(text)
        Toolkit.getDefaultToolkit().systemClipboard.setContents(sel, null)
    }
}

internal fun chooseOpenFile(title: String, description: String, vararg extensions: String): File? = runCatching {
    val chooser = JFileChooser().apply {
        dialogTitle = title
        fileSelectionMode = JFileChooser.FILES_ONLY
        if (extensions.isNotEmpty()) {
            fileFilter = FileNameExtensionFilter(description, *extensions)
        }
    }
    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
}.getOrNull()

internal fun chooseSaveFile(title: String, defaultName: String, description: String, ext: String): File? = runCatching {
    val chooser = JFileChooser().apply {
        dialogTitle = title
        selectedFile = File(defaultName)
        fileFilter = FileNameExtensionFilter(description, ext)
    }
    if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
        val f = chooser.selectedFile
        if (f.extension.equals(ext, ignoreCase = true)) f else File(f.parentFile, "${f.name}.$ext")
    } else null
}.getOrNull()

internal fun chooseDirectory(title: String, initialPath: String = ""): File? = runCatching {
    val chooser = JFileChooser().apply {
        dialogTitle = title
        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
        val start = if (initialPath.isNotBlank()) File(initialPath) else DesktopLocalAudio.defaultFolder()
        if (start.isDirectory) currentDirectory = start
    }
    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
}.getOrNull()

@Composable
fun DesktopEqualizerDialog(
    current: DesktopEqSettings,
    accent: Color,
    surface: Color,
    onApply: (DesktopEqSettings) -> Unit,
    onDismiss: () -> Unit
) {
    var enabled by remember { mutableStateOf(current.enabled) }
    var preset by remember { mutableStateOf(current.preset) }
    var gains by remember { mutableStateOf(DesktopEqMath.clampGains(current.gainsDb)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = surface,
        title = {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("10-Band Equalizer", color = Color.White, fontWeight = FontWeight.Bold)
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
        },
        text = {
            Column(Modifier.widthIn(min = 480.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(DesktopEqPreset.entries.filter { it != DesktopEqPreset.CUSTOM }) { p ->
                        FilterChip(
                            selected = preset == p,
                            onClick = {
                                preset = p
                                gains = DesktopEqMath.clampGains(p.gainsDb)
                            },
                            label = { Text(p.label, fontSize = 12.sp) }
                        )
                    }
                }
                HorizontalDivider(color = Color(0xFF2B2B36))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    DesktopEqMath.BAND_LABELS.forEachIndexed { idx, label ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                label,
                                color = Color(0xFFBBBBBB),
                                fontSize = 11.sp,
                                modifier = Modifier.width(48.dp)
                            )
                            Slider(
                                value = gains[idx].toFloat(),
                                onValueChange = { v ->
                                    val updated = gains.toMutableList()
                                    updated[idx] = v.toDouble().coerceIn(DesktopEqMath.MIN_DB, DesktopEqMath.MAX_DB)
                                    gains = updated
                                    preset = DesktopEqPreset.CUSTOM
                                },
                                valueRange = -12f..12f,
                                enabled = enabled,
                                modifier = Modifier.weight(1f).height(26.dp),
                                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                            )
                            val dbStr = String.format(Locale.US, "%+.1f", gains[idx])
                            Text(
                                "$dbStr dB",
                                color = if (enabled) Color.White else Color.Gray,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.width(56.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApply(DesktopEqSettings(enabled = enabled, preset = preset, gainsDb = gains))
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent)
            ) { Text("Apply") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    preset = DesktopEqPreset.FLAT
                    gains = DesktopEqPreset.FLAT.gainsDb
                }) { Text("Reset") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
fun DesktopSpeedDialog(
    currentSpeed: Float,
    accent: Color,
    surface: Color,
    onSelect: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    var speed by remember { mutableStateOf(currentSpeed.coerceIn(0.5f, 2.0f)) }
    val presets = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = surface,
        title = { Text("Playback Speed", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    DesktopFormat.speed(speed),
                    color = accent,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
                Slider(
                    value = speed,
                    onValueChange = { speed = (Math.round(it * 20f) / 20f).coerceIn(0.5f, 2.0f) },
                    valueRange = 0.5f..2.0f,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(presets) { p ->
                        FilterChip(
                            selected = kotlin.math.abs(speed - p) < 0.01f,
                            onClick = { speed = p },
                            label = { Text(DesktopFormat.speed(p), fontSize = 12.sp) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSelect(speed)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent)
            ) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun DesktopSleepTimerDialog(
    remainingSec: Int,
    stopAfterTrack: Boolean,
    accent: Color,
    surface: Color,
    onSetMinutes: (Int) -> Unit,
    onSetEndOfTrack: () -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = surface,
        title = { Text("Sleep Timer", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val activeLabel = when {
                    stopAfterTrack -> "Active: pausing after current track"
                    remainingSec > 0 -> "Active: ${DesktopFormat.time(remainingSec * 1000L)} remaining (10s fade-out)"
                    else -> "Automatically pause playback after a timer finishes."
                }
                Text(activeLabel, color = if (stopAfterTrack || remainingSec > 0) accent else Color(0xFFAAAAAA), fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                val minutesList = listOf(10, 15, 30, 45, 60)
                minutesList.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { m ->
                            OutlinedButton(
                                onClick = {
                                    onSetMinutes(m)
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("${m} min", fontSize = 12.sp) }
                        }
                    }
                }
                Button(
                    onClick = {
                        onSetEndOfTrack()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) { Text("End of current track") }
                if (stopAfterTrack || remainingSec > 0) {
                    TextButton(
                        onClick = {
                            onCancelTimer()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Turn off sleep timer", color = Color(0xFFFF7A8A)) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun DesktopCustomLyricsDialog(
    track: DesktopTrack,
    initialText: String,
    accent: Color,
    surface: Color,
    onSave: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(initialText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = surface,
        title = { Text("Custom / Local Lyrics", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.widthIn(min = 460.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${track.title} — ${track.artist}", color = Color(0xFFAAAAAA), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("[00:12.00] Paste synced .lrc or plain lyrics...") },
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                )
                OutlinedButton(
                    onClick = {
                        val file = chooseOpenFile("Import LRC / Text Lyrics", "Lyrics (*.lrc, *.txt)", "lrc", "txt")
                        if (file != null && file.isFile) {
                            runCatching { text = file.readText(Charsets.UTF_8) }
                        }
                    }
                ) { Text("Import .lrc / .txt file") }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(text)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent)
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    onReset()
                    onDismiss()
                }) { Text("Reset Online") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
fun DesktopOpenLinkDialog(
    accent: Color,
    surface: Color,
    onOpen: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var link by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = surface,
        title = { Text("Open Music Link", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.widthIn(min = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Paste a YouTube, YouTube Music, youtu.be, Spotify, or Apple Music URL.",
                    color = Color(0xFFAAAAAA),
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it },
                    placeholder = { Text("https://music.youtube.com/watch?v=...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = link.trim()
                    if (trimmed.isNotEmpty()) {
                        onOpen(trimmed)
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent)
            ) { Text("Open") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun DesktopStatsForNerdsDialog(
    track: DesktopTrack?,
    playback: DesktopPlaybackState,
    details: DesktopTrackDetails?,
    eqSettings: DesktopEqSettings,
    queueSize: Int,
    surface: Color,
    onDismiss: () -> Unit
) {
    val lines = buildList {
        add("Track" to (track?.title ?: "None"))
        add("Artist" to (track?.artist ?: "—"))
        add("Source" to playback.sourceLabel)
        add("Format" to playback.formatLabel.ifBlank { "—" })
        add("Bitrate" to if (playback.bitrateKbps > 0) "${playback.bitrateKbps} kbps" else "—")
        add("Speed" to DesktopFormat.speed(playback.speed))
        add("Volume" to "${(playback.volume * 100).toInt()}%")
        add("Equalizer" to if (eqSettings.enabled) "ON (${eqSettings.preset.label})" else "OFF")
        add("Local Proxy" to if (playback.proxyPort > 0) "127.0.0.1:${playback.proxyPort}" else "Direct")
        add("Queue Size" to "$queueSize tracks")
        details?.uploadDate?.takeIf { it.isNotBlank() }?.let { add("Upload Date" to it) }
        if (details != null && details.viewCount >= 0) add("Views" to DesktopFormat.count(details.viewCount))
        if (details != null && details.likeCount >= 0) add("Likes" to DesktopFormat.count(details.likeCount))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = surface,
        title = { Text("Stats for Nerds", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.widthIn(min = 380.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                lines.forEach { (k, v) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(k, color = Color(0xFFAAAAAA), fontSize = 12.sp)
                        Text(
                            v,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 16.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                copyToClipboard(lines.joinToString("\n") { "${it.first}: ${it.second}" })
            }) { Text("Copy") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun DesktopScrobblingDialog(
    initial: DesktopScrobbleConfig,
    accent: Color,
    surface: Color,
    onSave: (DesktopScrobbleConfig) -> Unit,
    onFlush: () -> Unit,
    onDismiss: () -> Unit
) {
    var lbEnabled by remember { mutableStateOf(initial.listenBrainzEnabled) }
    var lbToken by remember { mutableStateOf(initial.listenBrainzToken) }
    var lfEnabled by remember { mutableStateOf(initial.lastFmEnabled) }
    var lfKey by remember { mutableStateOf(initial.lastFmApiKey) }
    var lfSecret by remember { mutableStateOf(initial.lastFmApiSecret) }
    var lfSession by remember { mutableStateOf(initial.lastFmSessionKey) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = surface,
        title = { Text("Scrobbling (Local Only)", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.widthIn(min = 440.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Stored locally in ~/.ytm-floss/scrobble.json and never exported in backups.",
                    color = Color(0xFFAAAAAA),
                    fontSize = 11.sp
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("ListenBrainz", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Switch(checked = lbEnabled, onCheckedChange = { lbEnabled = it })
                }
                if (lbEnabled) {
                    OutlinedTextField(
                        value = lbToken,
                        onValueChange = { lbToken = it },
                        label = { Text("User Token") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                HorizontalDivider(color = Color(0xFF2B2B36))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Last.fm", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Switch(checked = lfEnabled, onCheckedChange = { lfEnabled = it })
                }
                if (lfEnabled) {
                    OutlinedTextField(value = lfKey, onValueChange = { lfKey = it }, label = { Text("API Key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = lfSecret, onValueChange = { lfSecret = it }, label = { Text("API Secret") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = lfSession, onValueChange = { lfSession = it }, label = { Text("Session Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                }
                if (initial.pendingCount > 0) {
                    OutlinedButton(onClick = onFlush, modifier = Modifier.fillMaxWidth()) {
                        Text("Retry ${initial.pendingCount} pending scrobble(s)")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        DesktopScrobbleConfig(
                            listenBrainzEnabled = lbEnabled,
                            listenBrainzToken = lbToken.trim(),
                            lastFmEnabled = lfEnabled,
                            lastFmApiKey = lfKey.trim(),
                            lastFmApiSecret = lfSecret.trim(),
                            lastFmSessionKey = lfSession.trim(),
                            pendingCount = initial.pendingCount
                        )
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent)
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun DesktopCrashReportsDialog(
    accent: Color,
    surface: Color,
    onDismiss: () -> Unit
) {
    var reports by remember { mutableStateOf(DesktopCrashStore.load()) }
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = surface,
        title = { Text("Crash Reports", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.widthIn(min = 480.dp).heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tokens and cookies are automatically redacted before saving.", color = Color(0xFFAAAAAA), fontSize = 11.sp)
                if (reports.isEmpty()) {
                    Text("No desktop crashes recorded.", color = Color(0xFFBBBBBB), modifier = Modifier.padding(vertical = 18.dp))
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(reports, key = { it.id }) { r ->
                            Column(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF14141A))
                                    .padding(10.dp)
                            ) {
                                Text(r.summary, color = Color(0xFFFF8A96), fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("${fmt.format(Date(r.timestampMs))} • thread: ${r.threadName}", color = Color(0xFF999999), fontSize = 11.sp)
                                Spacer(Modifier.height(4.dp))
                                SelectionContainer {
                                    Text(
                                        r.stackTrace.take(500),
                                        color = Color(0xFFCCCCCC),
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 6,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = {
                                        copyToClipboard("YTM Floss Desktop ${DesktopUpdateChecker.CURRENT_VERSION}\n${r.summary}\n${r.stackTrace}")
                                    }) { Text("Copy", fontSize = 12.sp) }
                                    TextButton(onClick = {
                                        openExternal("https://github.com/reehalrohit/YTM-FLOSS/issues/new")
                                    }) { Text("Report Issue", fontSize = 12.sp) }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = accent)
            ) { Text("Done") }
        },
        dismissButton = {
            if (reports.isNotEmpty()) {
                TextButton(onClick = {
                    DesktopCrashStore.clear()
                    reports = emptyList()
                }) { Text("Clear All", color = Color(0xFFFF7A8A)) }
            }
        }
    )
}

@Composable
fun DesktopUpdateDialog(
    update: DesktopUpdateInfo,
    accent: Color,
    surface: Color,
    isChecking: Boolean = false,
    statusMessage: String? = null,
    onCheckAgain: () -> Unit = {}
) {
    val isWindows = remember {
        System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT).contains("win")
    }
    val primaryUrl = if (isWindows && update.windowsInstallerUrl != null) {
        update.windowsInstallerUrl
    } else {
        update.releaseUrl
    }
    val primaryLabel = if (isWindows && update.windowsInstallerUrl != null) {
        "Download Update (.exe)"
    } else {
        "Download Latest Version"
    }

    // Full-window blocking overlay so the user cannot interact with the app until updated
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.90f))
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = surface,
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 12.dp,
            shadowElevation = 24.dp,
            modifier = Modifier
                .widthIn(min = 420.dp, max = 520.dp)
                .padding(24.dp)
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("↑", color = accent, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    "Mandatory Update Required",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    "App access is blocked until you update YTM Floss to v${update.version}. Updating is required to continue using the app.",
                    color = Color(0xFFCCCCDD),
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF14141C))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Current: v${DesktopUpdateChecker.CURRENT_VERSION}",
                        color = Color(0xFF9E9EB0),
                        fontSize = 12.sp
                    )
                    Text(
                        "Required: v${update.version}",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF121218))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "WHAT'S NEW",
                        color = accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    LazyColumn(Modifier.fillMaxWidth()) {
                        item {
                            Text(
                                update.notes.ifBlank { "Stability improvements and minor bug fixes." }.take(2000),
                                color = Color(0xFFDDDDDD),
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }
                if (!statusMessage.isNullOrBlank()) {
                    Text(
                        statusMessage,
                        color = Color(0xFFFFB74D),
                        fontSize = 12.sp
                    )
                }
                Button(
                    onClick = { openExternal(primaryUrl) },
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                ) {
                    Text(primaryLabel, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    TextButton(onClick = { openExternal(update.releaseUrl) }) {
                        Text("Open Release Page", color = Color(0xFFBBBBCC), fontSize = 12.sp)
                    }
                    TextButton(
                        onClick = onCheckAgain,
                        enabled = !isChecking
                    ) {
                        Text(
                            if (isChecking) "Checking..." else "Check Again",
                            color = Color(0xFFBBBBCC),
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DesktopChangelogDialog(
    accent: Color,
    surface: Color,
    onDismiss: () -> Unit
) {
    val notes = listOf(
        "Desktop v1.9.20" to listOf(
            "Automated source update aligned with YTM Floss v1.9.20."
        ),
        "Desktop v1.9.16" to listOf(
            "Redesigned Settings Theme Studio with category filters, mini Desktop preview swatch cards, 6 new themes (Midnight Ocean, Emerald Forest, Nord Slate, Sunset Amber, Cyber Cyan, Royal Gold), and Custom Accent hex picker.",
            "AMOLED True Black now works as an overlay on top of any theme preset while preserving your accent color, and fixed hardcoded crimson fallback in idle state and share cards.",
            "Added automatic WCAG 2.1 contrast ink selection on buttons, chips, and badges."
        ),
        "Desktop v1.9.15" to listOf(
            "Aligned version with Android v1.9.15 (Lock Screen Player live 120ms lyrics sync, saved offset nudge controls, offline .lrc fallback, full-album mismatch guard, 3-line animated & expandable synced lyrics, and status bar icon contrast fix)."
        ),
        "Desktop v1.9.14" to listOf(
            "Upgraded Desktop downloads with HTTP Range resume, Content-Length completeness verification, automatic retries, active-job deduplication, and sanitized 'Artist - Title.ext' export.",
            "Aligned version with Android v1.9.14 (live download queue/speed/retry UI, offline lyrics caching, Download Quality picker, and Music/YTM-Floss export)."
        ),
        "Desktop v1.9.13" to listOf(
            "Aligned version with Android v1.9.13 (Lock Screen Player API 24 lint fix & direct in-app update guard)."
        ),
        "Desktop v1.9.12" to listOf(
            "Added Smart Automix (auto-tuned 3–9s DJ S-curve transitions) and manual Crossfade slider (0–12s) in Settings.",
            "Aligned version with Android v1.9.12 (Smart Automix, rich MediaSession lock-screen controls, and opt-in full-screen Lock Screen Player)."
        ),
        "Desktop v1.9.11" to listOf(
            "Added Audio/Video playback toggle on the player bar and in Settings, with embedded MP4 video playback inside the Details panel.",
            "Aligned version with Android v1.9.11 (redesigned full-screen player, fullscreen landscape video, queue save/clear, and 10-band EQ parity).",
            "Cleaned up player bar architecture and deprecated icon warnings."
        ),
        "Desktop v1.9.10" to listOf(
            "Automated source update aligned with YTM Floss v1.9.10."
        ),
        "Desktop v1.9.9" to listOf(
            "Added Google Sign-In (via browser), Cookies import/paste (raw header, cookies.txt, Cookie-Editor JSON), and YouTube Music Sync (Liked Songs, History, Playlists, and live like sync).",
            "Session cookies are encrypted locally with AES-256-GCM in ~/.ytm-floss/account.json (never included in backups or sent to third parties)."
        ),
        "Desktop v1.9.8" to listOf(
            "Aligned version with Android v1.9.8 (Audio & Video playback toggle)."
        ),
        "Desktop v1.9.7" to listOf(
            "Aligned version with Android v1.9.7 HTTP 403 fallback and playback recovery fixes."
        ),
        "Desktop v1.9.6" to listOf(
            "Stability improvements and minor bug fixes."
        ),
        "Desktop v1.9.5" to listOf(
            "Mandatory update: app access requires v1.9.5 or newer.",
            "Hardened mandatory update gate to persist required updates across offline restarts and block playback/shortcuts while outdated."
        ),
        "Desktop v1.9.4" to listOf(
            "Stability improvements and minor bug fixes."
        ),
        "Desktop v1.9.3" to listOf(
            "Aligned version with YTM Floss v1.9.3 (playback, sources, and stability improvements)."
        ),
        "Desktop v1.9.2" to listOf(
            "Automated music source & NewPipeExtractor update pipeline aligned with YTM Floss v1.9.2."
        ),
        "Desktop v1.9.1" to listOf(
            "Aligned version with YTM Floss v1.9.1 (stability improvements and minor bug fixes)."
        ),
        "Desktop v1.9.0" to listOf(
            "Aligned version with YTM Floss v1.9.0 (stability improvements and minor bug fixes)."
        ),
        "Desktop v1.8.4" to listOf(
            "Aligned version with Android v1.8.4 optimizations, stability improvements, and minor bug fixes."
        ),
        "Desktop v1.8.3" to listOf(
            "Stability improvements and minor bug fixes."
        ),
        "Desktop v1.8.2" to listOf(
            "Stability improvements and minor bug fixes."
        ),
        "Desktop v1.8.1 — Obsidian Glass UI" to listOf(
            "Ambient workspace accent glow (auto-disabled in AMOLED and Battery Saver mode)",
            "Featured Pick Hero banner on Discover with Play Now & Shuffle plus podium rank badges (#1–#3) on Quick Picks",
            "Animated 3-bar playing equalizer indicator on active track rows (auto-paused in Battery Saver)",
            "Left accent pill sidebar indicators, green Battery Saver pill badge, hairline workspace dividers",
            "Segmented pill tabs (Queue / Lyrics / Details), accent-washed PlayerBar, and keycap shortcut badges in About"
        ),
        "Desktop v1.8.0 — Full Feature Parity" to listOf(
            "10-band JavaFX Equalizer with presets, playback speed (0.5x–2.0x), and Sleep Timer with 10s fade-out & End-of-Track",
            "Offline Downloads manager (~/.ytm-floss/downloads) with progress, Download All, auto-download liked, and storage cap",
            "Local Music folder scanner (~/Music or custom folder) for MP3/M4A/AAC/WAV",
            "Synced Lyrics upgraded: LRCLIB -> SimpMusic -> KuGou -> Lyrics.ovh, timing offset, romanization (Hindi/Punjabi/Korean), custom/.lrc import, and PNG Lyric Card",
            "Album Detail view, Artist Videos & Playlists tabs, Search autocomplete & history, Hide Explicit filter",
            "Smart Playlists (Most Played, Forgotten Favorites, Recently Liked, Offline Ready), playlist sorting, dedupe, reorder, shuffle, rename",
            "Android-compatible Backup/Restore (JSON) + M3U/CSV import & M3U/Text export",
            "Mini Wrapped listening stats summary & PNG card export",
            "SponsorBlock (music_offtopic), Dynamic Accent Colors, ListenBrainz/Last.fm scrobbling, Open Link resolver, Stats for Nerds, Crash Reports, Queue Persistence, Keyboard Shortcuts, Update Checker",
            "Performance & Battery Saver: G1GC low-RAM tuning, 25 MB artwork disk cache, 16 MB HTTP cache, 64 KB stream proxy buffers, TTL query caches, async atomic library saves, throttled UI/minimized idle mode, and Auto/On/Off Battery Saver"
        ),
        "Desktop v1.7.0 — Initial PC Release" to listOf(
            "Native Compose for Desktop player for Windows (.exe/.msi/.zip), Linux (.deb/.jar), and macOS (.dmg)",
            "Embedded JavaFX audio playback, Home charts & moods, Search, Artist Info, Library, Lyrics & Queue"
        )
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = surface,
        title = { Text("What's New in Desktop ${DesktopUpdateChecker.CURRENT_VERSION}", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(Modifier.widthIn(min = 480.dp).heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(notes) { (heading, bullets) ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(heading, color = accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        bullets.forEach { b ->
                            Text("• $b", color = Color(0xFFDDDDDD), fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = accent)
            ) { Text("Got it") }
        }
    )
}

@Composable
fun DesktopExportFormatDialog(
    playlistName: String,
    surface: Color,
    onExportJson: () -> Unit,
    onExportM3u: () -> Unit,
    onExportText: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = surface,
        title = { Text("Export \"$playlistName\"", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Choose an export format:", color = Color(0xFFAAAAAA), fontSize = 12.sp)
                OutlinedButton(onClick = { onExportJson(); onDismiss() }, modifier = Modifier.fillMaxWidth()) { Text("JSON (YTM Floss compatible)") }
                OutlinedButton(onClick = { onExportM3u(); onDismiss() }, modifier = Modifier.fillMaxWidth()) { Text("M3U Playlist (.m3u)") }
                OutlinedButton(onClick = { onExportText(); onDismiss() }, modifier = Modifier.fillMaxWidth()) { Text("Plain Text (.txt)") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun DesktopStorageLimitDialog(
    currentMb: Int,
    accent: Color,
    surface: Color,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = surface,
        title = { Text("Offline Storage Limit", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Oldest downloads are automatically evicted when this limit is exceeded (active track is protected).", color = Color(0xFFAAAAAA), fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                DesktopEvictionPolicy.STORAGE_OPTIONS_MB.forEach { limit ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                onSelect(limit)
                                onDismiss()
                            }
                            .padding(vertical = 8.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(DesktopEvictionPolicy.formatLimit(limit), color = if (limit == currentMb) accent else Color.White, fontWeight = if (limit == currentMb) FontWeight.Bold else FontWeight.Normal)
                        if (limit == currentMb) Text("Selected", color = accent, fontSize = 11.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun DesktopRenamePlaylistDialog(
    currentName: String,
    accent: Color,
    surface: Color,
    onRename: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = surface,
        title = { Text("Rename Playlist", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Playlist name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) {
                        onRename(trimmed)
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent)
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

object DesktopSupportPolicy {
    const val UPI_ID = "reehalrohit-1@oksbi"
    const val SNOOZE_MS = 24L * 60L * 60L * 1000L

    fun shouldShow(
        lastShownMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (lastShownMs <= 0L) return true
        return (nowMs - lastShownMs) >= SNOOZE_MS
    }
}

@Composable
fun DesktopSupportDialog(
    accent: Color,
    surface: Color,
    onCopy: () -> Unit,
    onLater: () -> Unit,
    isReminder: Boolean = false
) {
    AlertDialog(
        onDismissRequest = onLater,
        containerColor = surface,
        shape = RoundedCornerShape(20.dp),
        title = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Support Development",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 20.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.widthIn(min = 390.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "YTM Floss is free, open-source, and ad-free. If you enjoy it, consider supporting ongoing development via UPI.",
                    color = Color(0xFFB4B4C6),
                    fontSize = 13.sp
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF121218))
                        .clickable {
                            copyToClipboard(DesktopSupportPolicy.UPI_ID)
                            onCopy()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "DONATE VIA UPI",
                            color = accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                        SelectionContainer {
                            Text(
                                DesktopSupportPolicy.UPI_ID,
                                color = Color.White,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        }
                    }
                    Button(
                        onClick = {
                            copyToClipboard(DesktopSupportPolicy.UPI_ID)
                            onCopy()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) { Text("Copy UPI ID", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onLater) {
                Text(if (isReminder) "Maybe later" else "Close", color = Color.White)
            }
        }
    )
}

@Composable
fun DesktopAccountDialog(
    accountState: DesktopAccountState,
    isSyncing: Boolean,
    accent: Color,
    surface: Color,
    onOpenBrowserLogin: () -> Unit,
    onImportCookiesFile: () -> String?,
    onSaveCookies: (String) -> Boolean,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    var cookieInput by remember { mutableStateOf("") }
    var showCookieEditor by remember { mutableStateOf(!accountState.isSignedIn) }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = surface,
        title = {
            Text(
                if (accountState.isSignedIn) "Google Account & Sync" else "Sign in to YouTube Music",
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.widthIn(min = 460.dp, max = 540.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (accountState.isSignedIn) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF14141C))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(accent.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                (accountState.name?.firstOrNull() ?: 'Y').uppercase(),
                                color = accent,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                accountState.name ?: "YouTube Music Connected",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            accountState.handle?.let { h ->
                                Text(h, color = Color(0xFFBBBBCC), fontSize = 12.sp)
                            }
                            if (accountState.lastSyncedMs > 0L) {
                                val fmt = remember(accountState.lastSyncedMs) {
                                    java.text.DateFormat.getDateTimeInstance(
                                        java.text.DateFormat.SHORT,
                                        java.text.DateFormat.SHORT
                                    ).format(java.util.Date(accountState.lastSyncedMs))
                                }
                                Text("Last synced: $fmt", color = accent, fontSize = 11.sp)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onSyncNow,
                            enabled = !isSyncing,
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isSyncing) "Syncing..." else "Sync Now")
                        }
                        OutlinedButton(onClick = { showCookieEditor = !showCookieEditor }) {
                            Text(if (showCookieEditor) "Hide Cookies" else "Update Cookies")
                        }
                    }
                }

                if (showCookieEditor) {
                    Text(
                        "1. Click \"Sign in with Google\" to open music.youtube.com in your browser (supports 2FA & passkeys).\n" +
                            "2. Copy your Cookie header from DevTools (F12 → Network → request → Cookie), OR import a cookies.txt / Cookie-Editor JSON file.",
                        color = Color(0xFFCCCCDD),
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onOpenBrowserLogin,
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Sign in with Google (Browser)")
                        }
                        OutlinedButton(
                            onClick = {
                                val loaded = onImportCookiesFile()
                                if (!loaded.isNullOrBlank()) {
                                    cookieInput = loaded
                                    localError = null
                                }
                            }
                        ) {
                            Text("Import File")
                        }
                    }
                    OutlinedTextField(
                        value = cookieInput,
                        onValueChange = {
                            cookieInput = it
                            localError = null
                        },
                        label = { Text("Paste Cookie header, cookies.txt, or JSON") },
                        placeholder = { Text("SAPISID=...; __Secure-3PAPISID=...;") },
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                        maxLines = 6
                    )
                    localError?.let { err ->
                        Text(err, color = Color(0xFFFF6B6B), fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            val ok = onSaveCookies(cookieInput)
                            if (ok) {
                                cookieInput = ""
                                localError = null
                                showCookieEditor = false
                            } else {
                                localError = "No valid Google auth cookies found (need SAPISID or __Secure-3PAPISID)."
                            }
                        },
                        enabled = cookieInput.isNotBlank() && !isSyncing,
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (accountState.isSignedIn) "Save Updated Cookies & Sync" else "Save Cookies & Sync")
                    }
                }

                Text(
                    "Encrypted locally in ~/.ytm-floss/account.json (AES-256-GCM, owner-only permissions). Sent only to music.youtube.com for sync — never uploaded to third parties or included in backups.",
                    color = Color(0xFF9E9EB0),
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Color.White)
            }
        },
        dismissButton = {
            if (accountState.isSignedIn) {
                TextButton(
                    onClick = {
                        onSignOut()
                        onDismiss()
                    }
                ) {
                    Text("Sign Out", color = Color(0xFFFF6B6B))
                }
            }
        }
    )
}


