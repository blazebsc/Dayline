package org.eu.blake7.dayline

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.eu.blake7.dayline.core.model.CookieSession
import org.eu.blake7.dayline.core.model.School
import org.eu.blake7.dayline.core.provider.SchoolProbe

@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun PortalLoginDialog(
    school: School,
    onSession: (CookieSession, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val host = SchoolProbe.hostOf(school.portalUrl)
    val portalUrl = school.portalUrl.trimEnd('/') + "/"

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Text(
                        "Sign in to ${school.name}",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 8.dp, end = 8.dp).weight(1f),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close sign-in")
                    }
                }
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView, url: String) {
                                    // The portal shows a logout link only when signed in;
                                    // that is the signal to harvest the session cookies.
                                    view.evaluateJavascript(
                                        "!!document.querySelector('a[href*=\"/auth/logout\"]')",
                                    ) { loggedIn ->
                                        if (loggedIn != "true") return@evaluateJavascript
                                        val raw = CookieManager.getInstance()
                                            .getCookie("https://$host/")
                                        val cookies = parseCookieHeader(raw)
                                        if (cookies.isEmpty()) return@evaluateJavascript
                                        // The account menu's first header names the logged-in user.
                                        view.evaluateJavascript(
                                            "(document.querySelector(" +
                                                "'.nav-menu.sk_nav .dropdown-header strong'" +
                                                ")||{}).textContent || ''",
                                        ) { name ->
                                            onSession(CookieSession(cookies), parseJsString(name))
                                        }
                                    }
                                }
                            }
                            loadUrl(portalUrl)
                        }
                    },
                )
            }
        }
    }
}

/** "a=1; b=2" → {a: 1, b: 2} */
internal fun parseCookieHeader(raw: String?): Map<String, String> {
    if (raw.isNullOrBlank()) return emptyMap()
    return raw.split(';')
        .mapNotNull {
            val idx = it.indexOf('=')
            if (idx <= 0) null else it.substring(0, idx).trim() to it.substring(idx + 1).trim()
        }
        .toMap()
}

/** evaluateJavascript returns a quoted JS string literal; unwrap it. */
internal fun parseJsString(raw: String?): String? =
    raw?.removeSurrounding("\"")?.ifBlank { null }?.replace("\\\"", "\"")

actual fun clearWebViewCookies() {
    // The WebView only ever hosts the portal login, so wiping everything is exact.
    CookieManager.getInstance().removeAllCookies(null)
    CookieManager.getInstance().flush()
}
