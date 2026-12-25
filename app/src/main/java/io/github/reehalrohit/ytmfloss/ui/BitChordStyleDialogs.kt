package io.github.reehalrohit.ytmfloss.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.github.reehalrohit.ytmfloss.data.AppUpdateChecker
import io.github.reehalrohit.ytmfloss.data.DownloadManager
import io.github.reehalrohit.ytmfloss.data.ScrobbleStatusState
import io.github.reehalrohit.ytmfloss.data.UpdateDownloadState
import io.github.reehalrohit.ytmfloss.data.UpdateInfo
import io.github.reehalrohit.ytmfloss.player.AudioPipelineStats

@Composable
fun LibraryFilterBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String = "Filter tracks or artists...",
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder, color = YtmSubtext) },
        leadingIcon = {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = YtmSubtext)
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Clear filter", tint = YtmSubtext)
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = YtmAccent,
            unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedContainerColor = YtmSurfaceElevated,
            unfocusedContainerColor = YtmSurface
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun UpdateAvailableDialog(
    info: UpdateInfo,
    downloadState: UpdateDownloadState,
    isChecking: Boolean = false,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: () -> Unit,
    onRetryCheck: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val currentVersion = remember(context) { AppUpdateChecker.getCurrentVersionName(context) }

    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        ),
        containerColor = YtmSurfaceElevated,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(YtmAccent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = YtmAccent,
                    modifier = Modifier.size(28.dp)
                )
            }
        },
        title = {
            Text(
                text = "Time for a quick update!",
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Please update YTM Floss to the latest version (v${info.version}) to keep using the app. Updating keeps your music running smoothly with the latest fixes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.90f)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.30f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Current: v$currentVersion",
                        style = MaterialTheme.typography.labelMedium,
                        color = YtmSubtext
                    )
                    Text(
                        text = "Required: v${info.version}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = YtmAccent
                    )
                }
                if (info.apkSizeBytes > 0L) {
                    Text(
                        text = "APK size: ${DownloadManager.formatBytes(info.apkSizeBytes)}" +
                            if (!info.apkSha256.isNullOrBlank()) " • SHA-256 verified" else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = YtmSubtext
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.24f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "WHAT'S NEW",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = YtmAccent
                    )
                    Text(
                        text = info.notes.ifBlank { "Stability improvements and minor bug fixes." },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                }
                when (downloadState) {
                    is UpdateDownloadState.Downloading -> {
                        LinearProgressIndicator(
                            progress = { downloadState.progress },
                            color = YtmAccent,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Downloading… ${(downloadState.progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = YtmSubtext
                        )
                    }
                    is UpdateDownloadState.Ready -> {
                        Text(
                            text = "Ready to install! Tap Install APK below.",
                            style = MaterialTheme.typography.labelMedium,
                            color = YtmAccent
                        )
                    }
                    is UpdateDownloadState.Failed -> {
                        Text(
                            text = downloadState.message,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFFF6B6B)
                        )
                    }
                    UpdateDownloadState.Idle -> Unit
                }
            }
        },
        confirmButton = {
            when (downloadState) {
                is UpdateDownloadState.Downloading -> {
                    TextButton(onClick = onCancelDownload) {
                        Text("Cancel", color = YtmSubtext)
                    }
                }
                is UpdateDownloadState.Ready -> {
                    Button(
                        onClick = onInstall,
                        colors = ButtonDefaults.buttonColors(containerColor = YtmAccent)
                    ) {
                        Text("Install APK")
                    }
                }
                else -> {
                    if (info.apkUrl != null) {
                        Button(
                            onClick = onDownload,
                            colors = ButtonDefaults.buttonColors(containerColor = YtmAccent)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (downloadState is UpdateDownloadState.Failed) "Retry" else "Update Now")
                        }
                    } else {
                        Button(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.releaseUrl)))
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = YtmAccent)
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Release")
                        }
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                TextButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.releaseUrl)))
                        }
                    }
                ) {
                    Text("Browser", color = YtmSubtext)
                }
                if (onRetryCheck != null && downloadState !is UpdateDownloadState.Downloading) {
                    TextButton(onClick = onRetryCheck, enabled = !isChecking) {
                        Text(if (isChecking) "Checking…" else "Check again", color = YtmSubtext)
                    }
                }
            }
        }
    )
}

@Composable
fun StatsForNerdsDialog(
    stats: AudioPipelineStats,
    trackTitle: String?,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = YtmSurfaceElevated,
        title = {
            Column {
                Text("Stats for Nerds", fontWeight = FontWeight.Bold, color = Color.White)
                if (!trackTitle.isNullOrBlank()) {
                    Text(
                        text = trackTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = YtmSubtext,
                        maxLines = 1
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(YtmSurface)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatLine("Source", stats.sourceType)
                StatLine("Format", stats.audioFormatLabel)
                StatLine("Codec", stats.codec)
                StatLine("MIME Type", stats.mimeType)
                StatLine("Bitrate", if (stats.bitrateKbps > 0) "${stats.bitrateKbps} kbps" else "—")
                StatLine("Sample Rate", if (stats.sampleRateHz > 0) "${stats.sampleRateHz} Hz" else "—")
                StatLine(
                    "Channels",
                    when (stats.channelCount) {
                        1 -> "Mono (1)"
                        2 -> "Stereo (2)"
                        in 3..16 -> "${stats.channelCount} ch"
                        else -> "—"
                    }
                )
                StatLine("Buffered Ahead", "${(stats.bufferedMs / 1000.0).let { "%.1f".format(it) }} s")
                StatLine("Quality Profile", stats.qualityProfile)
                StatLine("Crossfade", if (stats.crossfadeSeconds > 0) "${stats.crossfadeSeconds} s" else "Off")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = YtmAccent)
            }
        }
    )
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = YtmSubtext)
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun ScrobblingDialog(
    status: ScrobbleStatusState,
    onSaveListenBrainz: (token: String, enabled: Boolean) -> Unit,
    onToggleListenBrainz: (Boolean) -> Unit,
    onSaveLastFm: (apiKey: String, apiSecret: String, sessionKey: String, username: String, enabled: Boolean) -> Unit,
    onToggleLastFm: (Boolean) -> Unit,
    onFlushQueue: () -> Unit,
    onClearQueue: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var lbToken by remember { mutableStateOf("") }
    var lfmKey by remember { mutableStateOf("") }
    var lfmSecret by remember { mutableStateOf("") }
    var lfmSession by remember { mutableStateOf("") }
    var lfmUser by remember { mutableStateOf(status.lastFmUsername) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = YtmSurfaceElevated,
        title = { Text("Scrobbling", fontWeight = FontWeight.Bold, color = Color.White) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Tokens are encrypted on-device with Android Keystore and never included in backups.",
                    style = MaterialTheme.typography.labelSmall,
                    color = YtmSubtext
                )

                // ListenBrainz section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ListenBrainz", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (status.hasListenBrainzToken) "Token saved" else "No token set",
                            style = MaterialTheme.typography.labelSmall,
                            color = YtmSubtext
                        )
                    }
                    Switch(
                        checked = status.listenBrainzEnabled,
                        onCheckedChange = onToggleListenBrainz,
                        enabled = status.hasListenBrainzToken
                    )
                }
                OutlinedTextField(
                    value = lbToken,
                    onValueChange = { lbToken = it },
                    label = { Text("User Token") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (lbToken.isBlank()) {
                                Toast.makeText(context, "Paste a ListenBrainz token first", Toast.LENGTH_SHORT).show()
                            } else {
                                onSaveListenBrainz(lbToken, true)
                                lbToken = ""
                            }
                        }
                    ) { Text("Save Token") }
                    if (status.hasListenBrainzToken) {
                        TextButton(onClick = { onSaveListenBrainz("", false) }) {
                            Text("Clear", color = Color(0xFFFF6B6B))
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                // Last.fm section (user-supplied credentials)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Last.fm", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (status.hasLastFmSession) {
                                status.lastFmUsername.ifBlank { "Session connected" }
                            } else "Provide API key, secret & session key",
                            style = MaterialTheme.typography.labelSmall,
                            color = YtmSubtext
                        )
                    }
                    Switch(
                        checked = status.lastFmEnabled,
                        onCheckedChange = onToggleLastFm,
                        enabled = status.hasLastFmSession
                    )
                }
                OutlinedTextField(
                    value = lfmUser,
                    onValueChange = { lfmUser = it },
                    label = { Text("Username (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = lfmKey,
                    onValueChange = { lfmKey = it },
                    label = { Text("API Key") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = lfmSecret,
                    onValueChange = { lfmSecret = it },
                    label = { Text("API Secret") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = lfmSession,
                    onValueChange = { lfmSession = it },
                    label = { Text("Session Key (sk)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (lfmKey.isBlank() || lfmSecret.isBlank() || lfmSession.isBlank()) {
                                Toast.makeText(context, "Enter API Key, Secret, and Session Key", Toast.LENGTH_SHORT).show()
                            } else {
                                onSaveLastFm(lfmKey, lfmSecret, lfmSession, lfmUser, true)
                                lfmKey = ""
                                lfmSecret = ""
                                lfmSession = ""
                            }
                        }
                    ) { Text("Save Last.fm") }
                    if (status.hasLastFmSession) {
                        TextButton(onClick = { onSaveLastFm("", "", "", "", false) }) {
                            Text("Clear", color = Color(0xFFFF6B6B))
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                // Outbox status
                Text(
                    text = "Pending retry queue: ${status.pendingCount}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )
                if (status.lastStatus.isNotBlank()) {
                    Text(
                        text = status.lastStatus,
                        style = MaterialTheme.typography.labelSmall,
                        color = YtmSubtext
                    )
                }
                if (status.pendingCount > 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onFlushQueue) { Text("Retry Now", color = YtmAccent) }
                        TextButton(onClick = onClearQueue) { Text("Clear Queue", color = Color(0xFFFF6B6B)) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = YtmAccent)
            }
        }
    )
}
