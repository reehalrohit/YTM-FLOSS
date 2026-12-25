package io.github.reehalrohit.ytmfloss.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.net.toUri
import io.github.reehalrohit.ytmfloss.R

data class AppVersionInfo(
    val versionName: String,
    val versionCode: Long
)

private data class OpenSourceLibrary(
    val name: String,
    val license: String,
    val url: String
)

private val openSourceLibraries = listOf(
    OpenSourceLibrary(
        name = "NewPipeExtractor",
        license = "GPL-3.0-or-later",
        url = "https://github.com/TeamNewPipe/NewPipeExtractor"
    ),
    OpenSourceLibrary(
        name = "AndroidX Media3 (ExoPlayer & Session)",
        license = "Apache-2.0",
        url = "https://github.com/androidx/media"
    ),
    OpenSourceLibrary(
        name = "Jetpack Compose, Material 3, Room, Lifecycle & Palette",
        license = "Apache-2.0",
        url = "https://developer.android.com/jetpack"
    ),
    OpenSourceLibrary(
        name = "OkHttp",
        license = "Apache-2.0",
        url = "https://square.github.io/okhttp/"
    ),
    OpenSourceLibrary(
        name = "Coil",
        license = "Apache-2.0",
        url = "https://coil-kt.github.io/coil/"
    ),
    OpenSourceLibrary(
        name = "Mozilla Rhino (via NewPipeExtractor)",
        license = "MPL-2.0",
        url = "https://github.com/mozilla/rhino"
    ),
    OpenSourceLibrary(
        name = "LRCLIB Lyrics API",
        license = "Synced & plain lyrics service",
        url = "https://lrclib.net"
    )
)

@Composable
fun rememberAppVersionInfo(): AppVersionInfo {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            AppVersionInfo(
                versionName = packageInfo.versionName ?: "1.0.0",
                versionCode = PackageInfoCompat.getLongVersionCode(packageInfo)
            )
        }.getOrDefault(AppVersionInfo(versionName = "1.0.0", versionCode = 1L))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val versionInfo = rememberAppVersionInfo()
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showChangelogDialog by remember { mutableStateOf(false) }
    var showSupportDialog by remember { mutableStateOf(false) }

    val githubProfileUrl = stringResource(R.string.about_github_profile_url)
    val githubRepoUrl = stringResource(R.string.about_github_repo_url)
    val telegramUrl = stringResource(R.string.about_telegram_url)
    val issuesUrl = stringResource(R.string.about_issues_url)
    val appLicenseUrl = stringResource(R.string.about_app_license_url)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = YtmSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            // App Identity & Version Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(YtmSurfaceElevated)
                    .padding(vertical = 18.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(YtmAccent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = stringResource(R.string.about_tagline),
                    style = MaterialTheme.typography.bodySmall,
                    color = YtmSubtext,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = YtmAccent.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(role = Role.Button) { showChangelogDialog = true }
                ) {
                    Text(
                        text = stringResource(
                            R.string.about_version_fmt,
                            versionInfo.versionName,
                            versionInfo.versionCode
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = YtmAccent,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            AboutSectionLabel(stringResource(R.string.about_section_links))

            AboutLinkRow(
                icon = Icons.Rounded.VolunteerActivism,
                title = "Support Development",
                subtitle = "Donate via UPI — reehalrohit-1@oksbi",
                trailingIcon = Icons.Rounded.ChevronRight,
                onClick = { showSupportDialog = true }
            )
            AboutLinkRow(
                icon = Icons.Rounded.Person,
                title = stringResource(R.string.about_github_profile_title),
                subtitle = stringResource(R.string.about_github_profile_subtitle),
                onClick = { openExternalUrl(context, githubProfileUrl) }
            )
            AboutLinkRow(
                icon = Icons.Rounded.Code,
                title = stringResource(R.string.about_github_repo_title),
                subtitle = stringResource(R.string.about_github_repo_subtitle),
                onClick = { openExternalUrl(context, githubRepoUrl) }
            )
            AboutLinkRow(
                icon = Icons.AutoMirrored.Rounded.Send,
                title = stringResource(R.string.about_telegram_title),
                subtitle = stringResource(R.string.about_telegram_subtitle),
                onClick = { openExternalUrl(context, telegramUrl) }
            )
            AboutLinkRow(
                icon = Icons.Rounded.BugReport,
                title = stringResource(R.string.about_issues_title),
                subtitle = stringResource(R.string.about_issues_subtitle),
                onClick = { openExternalUrl(context, issuesUrl) }
            )

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.08f),
                modifier = Modifier.padding(vertical = 8.dp)
            )
            AboutSectionLabel(stringResource(R.string.about_section_licenses))

            AboutLinkRow(
                icon = Icons.Rounded.Gavel,
                title = stringResource(R.string.about_app_license_title),
                subtitle = stringResource(R.string.about_app_license_subtitle),
                onClick = { openExternalUrl(context, appLicenseUrl) }
            )
            AboutLinkRow(
                icon = Icons.AutoMirrored.Rounded.LibraryBooks,
                title = stringResource(R.string.about_oss_licenses_title),
                subtitle = stringResource(R.string.about_oss_licenses_subtitle),
                trailingIcon = Icons.Rounded.ChevronRight,
                onClick = { showLicensesDialog = true }
            )

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.about_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = YtmSubtext,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
            )
        }
    }

    if (showSupportDialog) {
        SupportDevelopmentDialog(
            onLater = { showSupportDialog = false }
        )
    }

    if (showChangelogDialog) {
        ChangelogDialog(onDismiss = { showChangelogDialog = false })
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            containerColor = YtmSurfaceElevated,
            title = {
                Text(
                    text = stringResource(R.string.about_oss_licenses_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(openSourceLibraries, key = { it.name }) { lib ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(YtmSurface)
                                .clickable(role = Role.Button) {
                                    openExternalUrl(context, lib.url)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = lib.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                                Text(
                                    text = lib.license,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = YtmSubtext
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = YtmSubtext,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) {
                    Text(stringResource(R.string.action_close), color = YtmAccent)
                }
            }
        )
    }
}

@Composable
private fun AboutSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = YtmSubtext,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
private fun AboutLinkRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailingIcon: ImageVector = Icons.AutoMirrored.Rounded.OpenInNew,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = YtmSubtext, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = YtmSubtext)
        }
        Icon(trailingIcon, contentDescription = null, tint = YtmSubtext, modifier = Modifier.size(18.dp))
    }
}

internal fun openExternalUrl(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, url.toUri())
    runCatching { context.startActivity(intent) }
        .onFailure {
            Toast.makeText(
                context,
                context.getString(R.string.about_open_link_error),
                Toast.LENGTH_SHORT
            ).show()
        }
}
