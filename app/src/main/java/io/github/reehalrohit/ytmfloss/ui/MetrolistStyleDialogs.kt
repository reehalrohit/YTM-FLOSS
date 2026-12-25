package io.github.reehalrohit.ytmfloss.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.reehalrohit.ytmfloss.data.AppIconStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CustomLyricsDialog(
    trackTitle: String,
    initialText: String,
    onSave: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember(initialText) { mutableStateOf(initialText) }

    val lrcPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() } ?: error("Could not read file")
                }
            }.onSuccess { content ->
                text = content
            }.onFailure {
                Toast.makeText(context, "Could not open .lrc file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = YtmSurfaceElevated,
        title = {
            Column {
                Text("Edit / Import Lyrics", fontWeight = FontWeight.Bold, color = Color.White)
                Text(trackTitle, style = MaterialTheme.typography.labelSmall, color = YtmSubtext, maxLines = 1)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { lrcPicker.launch(arrayOf("text/*", "application/octet-stream")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = YtmAccent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import .lrc / .txt file", color = Color.White)
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("Paste synced [00:12.00] LRC or plain lyrics...", color = YtmSubtext) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 280.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(text)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = YtmAccent)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (initialText.isNotBlank()) {
                    TextButton(onClick = {
                        onReset()
                        onDismiss()
                    }) {
                        Text("Auto-fetch", color = Color(0xFFFF6B6B))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = YtmSubtext)
                }
            }
        }
    )
}

@Composable
fun AppIconPickerDialog(
    currentIcon: AppIconStyle,
    onSelectIcon: (AppIconStyle) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = YtmSurfaceElevated,
        title = { Text("App Icon", fontWeight = FontWeight.Bold, color = Color.White) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Your launcher may take a second to refresh after switching icons.",
                    style = MaterialTheme.typography.labelSmall,
                    color = YtmSubtext
                )
                AppIconStyle.entries.forEach { style ->
                    val selected = style == currentIcon
                    val bgColor = when (style) {
                        AppIconStyle.DEFAULT -> Color(0xFF0A0A0E)
                        AppIconStyle.AMOLED -> Color(0xFF000000)
                        AppIconStyle.MINIMAL -> Color(0xFFF5F5F7)
                    }
                    val badgeColor = when (style) {
                        AppIconStyle.DEFAULT -> Color(0xFFFF2E55)
                        AppIconStyle.AMOLED -> Color(0xFF1A1A20)
                        AppIconStyle.MINIMAL -> Color(0xFF111116)
                    }
                    val noteTint = when (style) {
                        AppIconStyle.DEFAULT -> Color.White
                        AppIconStyle.AMOLED -> Color(0xFFFF2E55)
                        AppIconStyle.MINIMAL -> Color.White
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) YtmAccent.copy(alpha = 0.2f) else YtmSurface)
                            .clickable(role = Role.Button) {
                                onSelectIcon(style)
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(bgColor)
                                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(badgeColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = noteTint, modifier = Modifier.size(16.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(style.label, color = Color.White, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                            Text(style.description, style = MaterialTheme.typography.labelSmall, color = YtmSubtext)
                        }
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = YtmAccent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = YtmSubtext)
            }
        }
    )
}
