package io.github.reehalrohit.ytmfloss.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import io.github.reehalrohit.ytmfloss.data.SupportPromptPolicy

@Composable
fun SupportDevelopmentDialog(
    onLater: () -> Unit,
    onDontShowAgain: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val upiId = SupportPromptPolicy.UPI_ID

    AlertDialog(
        onDismissRequest = onLater,
        containerColor = YtmSurfaceElevated,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(YtmAccent, Color(0xFFFF7A90)))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VolunteerActivism,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Support Development",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "YTM Floss is free, open-source, and ad-free. If you enjoy using it, consider supporting ongoing development via UPI.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = YtmSubtext,
                    textAlign = TextAlign.Center
                )
                Surface(
                    color = YtmSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, YtmAccent.copy(alpha = 0.42f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) {
                            copyUpiId(context, upiId)
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "DONATE VIA UPI",
                                style = MaterialTheme.typography.labelSmall,
                                color = YtmAccent,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            SelectionContainer {
                                Text(
                                    text = upiId,
                                    color = Color.White,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                        IconButton(onClick = { copyUpiId(context, upiId) }) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy UPI ID",
                                tint = YtmAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        openUpiApp(context, upiId)
                        onLater()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = YtmAccent)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Donate via UPI App", fontWeight = FontWeight.Bold)
                }
                if (onDontShowAgain != null) {
                    TextButton(
                        onClick = onDontShowAgain,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Don't show again",
                            color = YtmSubtext,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onLater) {
                Text(
                    text = if (onDontShowAgain != null) "Maybe later" else "Close",
                    color = Color.White
                )
            }
        }
    )
}

private fun copyUpiId(context: Context, upiId: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText("UPI ID", upiId))
    Toast.makeText(context, "UPI ID copied: $upiId", Toast.LENGTH_SHORT).show()
}

private fun openUpiApp(context: Context, upiId: String) {
    val intent = Intent(Intent.ACTION_VIEW, SupportPromptPolicy.buildUpiUri(upiId).toUri())
    runCatching { context.startActivity(intent) }
        .onFailure {
            copyUpiId(context, upiId)
            Toast.makeText(context, "No UPI app found — UPI ID copied", Toast.LENGTH_SHORT).show()
        }
}
