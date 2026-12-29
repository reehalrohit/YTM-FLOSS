package io.github.reehalrohit.ytmfloss.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import io.github.reehalrohit.ytmfloss.R
import io.github.reehalrohit.ytmfloss.data.AccountState
import io.github.reehalrohit.ytmfloss.data.YtAccountStore
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSheet(
    accountState: AccountState,
    isSyncing: Boolean,
    onCookiesCaptured: (String) -> Boolean,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    var showWebLogin by remember { mutableStateOf(false) }
    var showCookiePaste by remember { mutableStateOf(false) }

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.account_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            if (!accountState.isSignedIn) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(YtmSurfaceElevated)
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountCircle,
                        contentDescription = null,
                        tint = YtmAccent,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.account_signed_out_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = YtmOnSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.account_signed_out_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = YtmSubtext,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { showWebLogin = true },
                        colors = ButtonDefaults.buttonColors(containerColor = YtmAccent, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Login, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.account_sign_in_button))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { showCookiePaste = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.account_paste_cookie_button), color = YtmOnSurface)
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(YtmSurfaceElevated)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(YtmSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Person, null, tint = YtmSubtext, modifier = Modifier.size(28.dp))
                        if (!accountState.avatarUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = accountState.avatarUrl,
                                contentDescription = accountState.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = accountState.name ?: stringResource(R.string.account_connected_fallback),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        accountState.handle?.let { handle ->
                            Text(handle, style = MaterialTheme.typography.bodySmall, color = YtmSubtext)
                        }
                        if (accountState.lastSyncedMs > 0L) {
                            val formatted = remember(accountState.lastSyncedMs) {
                                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                    .format(Date(accountState.lastSyncedMs))
                            }
                            Text(
                                text = stringResource(R.string.account_last_synced_fmt, formatted),
                                style = MaterialTheme.typography.labelSmall,
                                color = YtmAccent
                            )
                        }
                    }
                }

                Button(
                    onClick = onSyncNow,
                    enabled = !isSyncing,
                    colors = ButtonDefaults.buttonColors(containerColor = YtmAccent, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(Icons.Rounded.Sync, null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        stringResource(
                            if (isSyncing) R.string.account_syncing else R.string.account_sync_now
                        )
                    )
                }

                OutlinedButton(
                    onClick = {
                        onSignOut()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, null, tint = YtmOnSurface, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.account_sign_out), color = YtmOnSurface)
                }
            }

            Text(
                text = stringResource(R.string.account_privacy_note),
                style = MaterialTheme.typography.bodySmall,
                color = YtmSubtext,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
            )
        }
    }

    if (showWebLogin) {
        WebViewLoginDialog(
            onCookiesCaptured = { cookies ->
                if (onCookiesCaptured(cookies)) {
                    showWebLogin = false
                }
            },
            onDismiss = { showWebLogin = false }
        )
    }

    if (showCookiePaste) {
        CookiePasteDialog(
            onConfirm = { cookies ->
                if (onCookiesCaptured(cookies)) {
                    showCookiePaste = false
                }
            },
            onDismiss = { showCookiePaste = false }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebViewLoginDialog(
    onCookiesCaptured: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var captured by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(modifier = Modifier.fillMaxSize().background(YtmBg)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(YtmSurface)
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
                }
                Text(
                    text = stringResource(R.string.account_webview_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = {
                        val cm = CookieManager.getInstance()
                        val ytCookies = cm.getCookie("https://music.youtube.com").orEmpty()
                        if (YtAccountStore.hasAuthCookies(ytCookies)) {
                            captured = true
                            onCookiesCaptured(ytCookies)
                        }
                    }
                ) {
                    Text(stringResource(R.string.action_done), color = YtmAccent)
                }
            }

            AndroidView(
                modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        webViewRef = this
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.userAgentString = settings.userAgentString.replace("; wv", "")
                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(this, true)

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean = false

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                if (captured || url.isNullOrBlank()) return
                                if (url.startsWith("https://music.youtube.com")) {
                                    val cookies = cm.getCookie("https://music.youtube.com").orEmpty()
                                    if (YtAccountStore.hasAuthCookies(cookies)) {
                                        captured = true
                                        onCookiesCaptured(cookies)
                                    }
                                }
                            }
                        }
                        loadUrl(
                            "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F"
                        )
                    }
                },
                onRelease = { view ->
                    view.stopLoading()
                    view.destroy()
                    webViewRef = null
                }
            )
        }
    }
}

@Composable
private fun CookiePasteDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = YtmSurfaceElevated,
        title = { Text(stringResource(R.string.account_paste_cookie_button), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.account_paste_cookie_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = YtmSubtext
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("SAPISID=...; __Secure-3PAPISID=...") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = YtAccountStore.hasAuthCookies(text),
                onClick = { onConfirm(text) }
            ) {
                Text(stringResource(R.string.action_save), color = YtmAccent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close), color = YtmSubtext)
            }
        }
    )
}
