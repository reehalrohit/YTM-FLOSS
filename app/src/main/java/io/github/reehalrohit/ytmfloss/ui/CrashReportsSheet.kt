package io.github.reehalrohit.ytmfloss.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.reehalrohit.ytmfloss.R
import io.github.reehalrohit.ytmfloss.data.CrashReport
import io.github.reehalrohit.ytmfloss.data.CrashReportStore
import io.github.reehalrohit.ytmfloss.data.DownloadManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrashReportsSheet(
    onReportsChanged: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var reports by remember { mutableStateOf(CrashReportStore.listReports(context)) }
    var selectedReport by remember { mutableStateOf<CrashReport?>(null) }

    fun refresh() {
        reports = CrashReportStore.listReports(context)
        onReportsChanged()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = YtmSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.BugReport,
                    contentDescription = null,
                    tint = YtmAccent,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.crash_reports_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = YtmOnSurface,
                    modifier = Modifier.weight(1f)
                )
                if (reports.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            CrashReportStore.clearAll(context)
                            refresh()
                            Toast.makeText(
                                context,
                                context.getString(R.string.crash_reports_cleared),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    ) {
                        Text(stringResource(R.string.crash_reports_clear_all), color = YtmAccent)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(YtmSurfaceElevated)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = YtmSubtext,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.crash_reports_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = YtmSubtext
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        val latest = reports.firstOrNull()
                        val text = latest?.content ?: CrashReportStore.buildDeviceDiagnostics(context)
                        val subject = latest?.let {
                            context.getString(R.string.crash_reports_share_subject)
                        } ?: context.getString(R.string.crash_reports_diagnostics_subject)
                        shareTextReport(context, subject, text)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = YtmAccent, contentColor = Color.White),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (reports.isNotEmpty()) R.string.crash_reports_share_latest
                            else R.string.crash_reports_share_diagnostics
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = {
                        val latest = reports.firstOrNull()
                        val text = latest?.content ?: CrashReportStore.buildDeviceDiagnostics(context)
                        val titleHint = latest?.summary ?: "App issue report"
                        val issueUrl = CrashReportStore.buildGitHubIssueUrl(text, titleHint)
                        openExternalUrl(context, issueUrl)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = YtmOnSurface,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.crash_reports_report_github),
                        color = YtmOnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (reports.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircleOutline,
                        contentDescription = null,
                        tint = YtmSubtext.copy(alpha = 0.6f),
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.crash_reports_empty_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.crash_reports_empty_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = YtmSubtext,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(reports, key = { it.id }) { report ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(YtmSurfaceElevated)
                                .clickable(role = Role.Button) { selectedReport = report }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = report.summary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = YtmOnSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${report.timestampIso} • ${DownloadManager.formatBytes(report.sizeBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = YtmSubtext
                                )
                            }
                            IconButton(
                                onClick = {
                                    shareTextReport(
                                        context,
                                        context.getString(R.string.crash_reports_share_subject),
                                        report.content
                                    )
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.Share,
                                    contentDescription = stringResource(R.string.crash_reports_share_action),
                                    tint = YtmSubtext,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedReport?.let { report ->
        AlertDialog(
            onDismissRequest = { selectedReport = null },
            containerColor = YtmSurfaceElevated,
            title = {
                Text(
                    text = report.summary,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = report.timestampIso,
                        style = MaterialTheme.typography.labelSmall,
                        color = YtmSubtext
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(YtmBg)
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                            .padding(10.dp)
                    ) {
                        Text(
                            text = report.content,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = YtmOnSurface.copy(alpha = 0.9f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                copyReportToClipboard(context, report.content)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, tint = YtmOnSurface, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.crash_reports_copy), color = YtmOnSurface)
                        }
                        Button(
                            onClick = {
                                shareTextReport(
                                    context,
                                    context.getString(R.string.crash_reports_share_subject),
                                    report.content
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = YtmAccent, contentColor = Color.White),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.crash_reports_share_action))
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        CrashReportStore.deleteReport(context, report.fileName)
                        selectedReport = null
                        refresh()
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = YtmAccent)
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedReport = null }) {
                    Text(stringResource(R.string.action_close), color = YtmSubtext)
                }
            }
        )
    }
}

private fun shareTextReport(context: Context, subject: String, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, subject))
    }.onFailure {
        Toast.makeText(
            context,
            context.getString(R.string.crash_reports_share_error),
            Toast.LENGTH_SHORT
        ).show()
    }
}

private fun copyReportToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("YTM Floss Crash Report", text))
    Toast.makeText(
        context,
        context.getString(R.string.crash_reports_copied),
        Toast.LENGTH_SHORT
    ).show()
}
