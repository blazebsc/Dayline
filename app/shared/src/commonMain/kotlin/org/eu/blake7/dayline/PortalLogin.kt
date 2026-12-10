package org.eu.blake7.dayline

import androidx.compose.runtime.Composable
import org.eu.blake7.dayline.core.model.CookieSession
import org.eu.blake7.dayline.core.model.School

/**
 * Opens the school portal's own login inside a platform WebView/Custom Tab. The user
 * solves any bot challenge and signs in as usual; when the page reports a logged-in
 * state, the captured session cookies are handed back via [onSession]. Dayline never
 * sees the password.
 */
@Composable
expect fun PortalLoginDialog(
    school: School,
    /** Called when the page reports a signed-in state; name is the portal display name when readable. */
    onSession: (CookieSession, String?) -> Unit,
    onDismiss: () -> Unit,
)

/**
 * One portal page (reports, absence form, finances, …) in the platform's own view.
 * Android reuses the shared WebView cookie jar, so the session carries over and the
 * page renders signed-in. Where there is no embedded browser, the page opens in the
 * system browser instead.
 */
@Composable
expect fun PortalPageDialog(
    school: School,
    /** Path on the portal host, e.g. "/reports". */
    path: String,
    title: String,
    onDismiss: () -> Unit,
)

/**
 * Drop the login WebView's cookie jar (Android keeps portal cookies app-wide, so a
 * "reset" must also forget them or the next sign-in silently reuses the old session).
 * No-op where the WebView has no cookie store of its own.
 */
expect fun clearWebViewCookies()
