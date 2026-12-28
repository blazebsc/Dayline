package org.eu.blake7.dayline

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitViewController
import kotlin.coroutines.resume
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.CoreGraphics.*
import platform.Foundation.*
import platform.UIKit.*
import platform.WebKit.*
import org.eu.blake7.dayline.core.model.School
import org.eu.blake7.dayline.core.model.CookieSession

@OptIn(ExperimentalForeignApi::class, ExperimentalComposeUiApi::class)
@Composable
actual fun PortalLoginDialog(
    school: School,
    onSession: (CookieSession, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var usePaste by remember { mutableStateOf(false) }
    if (usePaste) {
        PasteCookiesDialog(school, viaProxyWarning = false, onSession, onDismiss)
        return
    }
    val portalUrl = remember(school.portalUrl) { school.portalUrl.trimEnd('/') + "/" }
    var harvested by remember { mutableStateOf(false) }
    val webViewRef = remember { mutableStateOf<WKWebView?>(null) }
    LaunchedEffect(portalUrl) {
        while (!harvested) {
            delay(1500)
            val webView = webViewRef.value ?: continue
            if (!isLoggedIn(webView)) continue
            val cookies = portalCookies(portalUrl)
            if (cookies.containsKey("sk") && cookies.containsKey("skcsrf")) {
                harvested = true
                onSession(CookieSession(cookies), null)
            }
        }
    }
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Sign in to ${school.name}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { usePaste = true }) { Text("Paste cookies") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
            HorizontalDivider()
            UIKitViewController(
                modifier = Modifier.fillMaxWidth().weight(1f),
                factory = {
                    val controller = UIViewController()
                    val configuration = WKWebViewConfiguration()
                    configuration.websiteDataStore = WKWebsiteDataStore.defaultDataStore()
                    val webView = WKWebView(
                        frame = CGRectMake(0.0, 0.0, 0.0, 0.0),
                        configuration = configuration,
                    )
                    webViewRef.value = webView
                    NSURL.URLWithString(portalUrl)?.let { url ->
                        webView.loadRequest(NSURLRequest(uRL = url))
                    }
                    controller.view = webView
                    controller
                },
            )
        }
    }
}

private suspend fun isLoggedIn(webView: WKWebView): Boolean =
    suspendCancellableCoroutine { continuation ->
        webView.evaluateJavaScript(
            "document.querySelector('a[href*=\"/auth/logout\"]') !== null",
        ) { result, _ ->
            val loggedIn = (result as? NSNumber)?.boolValue == true
            if (continuation.isActive) continuation.resume(loggedIn)
        }
    }

private suspend fun portalCookies(url: String): Map<String, String> {
    val host = NSURL.URLWithString(url)?.host ?: return emptyMap()
    val store = WKWebsiteDataStore.defaultDataStore().httpCookieStore
    return suspendCancellableCoroutine { continuation ->
        store.getAllCookies { cookies ->
            val found = mutableMapOf<String, String>()
            cookies?.forEach { raw ->
                val cookie = raw as? NSHTTPCookie ?: return@forEach
                val domain = cookie.domain ?: ""
                val matchesHost = domain.contains(host, ignoreCase = true) ||
                    host.contains(domain.trimStart('.'), ignoreCase = true)
                if (matchesHost && (cookie.name == "sk" || cookie.name == "skcsrf")) {
                    found[cookie.name] = cookie.value ?: ""
                }
            }
            if (continuation.isActive) continuation.resume(found)
        }
    }
}

actual fun clearWebViewCookies() {
    val store = WKWebsiteDataStore.defaultDataStore().httpCookieStore
    store.getAllCookies { cookies ->
        cookies?.forEach { raw ->
            val cookie = raw as? NSHTTPCookie ?: return@forEach
            store.deleteCookie(cookie, completionHandler = null)
        }
    }
}
