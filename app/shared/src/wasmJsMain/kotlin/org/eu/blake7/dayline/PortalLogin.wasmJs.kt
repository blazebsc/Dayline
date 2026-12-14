package org.eu.blake7.dayline

import androidx.compose.runtime.Composable
import org.eu.blake7.dayline.core.model.CookieSession
import org.eu.blake7.dayline.core.model.School

/**
 * The web build cannot embed the portal login (CSP forbids framing, Turnstile
 * needs the portal origin), so the user signs in at the portal in this browser
 * and pastes the session cookies the Worker proxy then injects server-side.
 */
@Composable
actual fun PortalLoginDialog(
    school: School,
    onSession: (CookieSession, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    PasteCookiesDialog(school, viaProxyWarning = true, onSession, onDismiss)
}

actual fun clearWebViewCookies() {
    // No WebView: the browser owns its own cookies for the portal origin.
}
