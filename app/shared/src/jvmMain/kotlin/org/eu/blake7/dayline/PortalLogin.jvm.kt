package org.eu.blake7.dayline

import androidx.compose.runtime.Composable
import org.eu.blake7.dayline.core.model.CookieSession
import org.eu.blake7.dayline.core.model.School

/**
 * Desktop login, for now: classic KAMAR schools sign in with username/password
 * directly (no WebView needed), and school.kiwi accounts paste session cookies
 * like the web build. A real embedded WebView (JCEF) is the upgrade path.
 */
@Composable
actual fun PortalLoginDialog(
    school: School,
    onSession: (CookieSession, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    PasteCookiesDialog(school, viaProxyWarning = false, onSession, onDismiss)
}

actual fun clearWebViewCookies() {
    // No WebView on desktop yet.
}
