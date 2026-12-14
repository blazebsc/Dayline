package org.eu.blake7.dayline

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
 * Drop the login WebView's cookie jar (Android keeps portal cookies app-wide, so a
 * "reset" must also forget them or the next sign-in silently reuses the old session).
 * No-op where the WebView has no cookie store of its own.
 */
expect fun clearWebViewCookies()

/**
 * The no-WebView login used on web and desktop: sign in at the portal in the
 * platform browser, then paste the `sk`/`skcsrf` session cookies. Cookies are
 * full session credentials: kept only in this window's memory (web: also sent
 * through the Worker proxy, whose warning is included in the text).
 */
@Composable
internal fun PasteCookiesDialog(
    school: School,
    viaProxyWarning: Boolean,
    onSession: (CookieSession, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var skValue by remember { mutableStateOf("") }
    var skcsrfValue by remember { mutableStateOf("") }
    val openUrl = rememberOpenUrl()
    val session = remember(skValue, skcsrfValue) {
        buildMap {
            cleanCookieValue(skValue, "sk")?.let { put("sk", it) }
            cleanCookieValue(skcsrfValue, "skcsrf")?.let { put("skcsrf", it) }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Connect ${school.name}") },
        text = {
            Column {
                Text(
                    "1. Sign in at your portal in this browser.\n" +
                        "2. Easiest: use the Dayline Cookie Helper extension (see README), " +
                        "or open DevTools (Chrome: ⋮ → More tools → Developer tools, " +
                        "or Ctrl+Shift+I / Cmd+Option+I on Mac) → Application → Cookies " +
                        "for ${school.portalUrl.removePrefix("https://")}.\n" +
                        "3. Paste the cookies below. Pasting both together " +
                        "(sk=...; skcsrf=...) into the first box splits them for you.",
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { openUrl(school.portalUrl) }) {
                    Text("Open portal sign-in")
                }
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = skValue,
                    onValueChange = { pasted ->
                        // One-paste flow (helper extension or DevTools copy): a combined
                        // "sk=...; skcsrf=..." splits itself into both boxes.
                        val both = parseCookieHeaderText(pasted)
                        if (both.containsKey("skcsrf")) {
                            skValue = both["sk"] ?: pasted
                            both["skcsrf"]?.let { skcsrfValue = it }
                        } else {
                            skValue = pasted
                        }
                    },
                    label = { Text("sk (session)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = skcsrfValue,
                    onValueChange = { skcsrfValue = it },
                    label = { Text("skcsrf (CSRF token)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (viaProxyWarning) {
                        "These cookies sign in as you. They are kept only in this tab and " +
                            "sent through this site's proxy to the portal. Only paste them " +
                            "into a deployment you trust, or deploy your own worker (README)."
                    } else {
                        "These cookies sign in as you. They are kept only in this window " +
                            "and sent straight to the portal, never anywhere else."
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = session["sk"] != null,
                onClick = { onSession(CookieSession(session), null) },
            ) { Text("Connect") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        modifier = Modifier.padding(16.dp).fillMaxWidth(),
    )
}

/** "a=1; b=2" → {a: 1, b: 2}; the tolerant split behind the combined-paste flow. */
private fun parseCookieHeaderText(raw: String): Map<String, String> =
    raw.split(';')
        .mapNotNull {
            val idx = it.indexOf('=')
            if (idx <= 0) null else it.substring(0, idx).trim() to it.substring(idx + 1).trim()
        }
        .filter { (k, v) -> k.isNotEmpty() && v.isNotEmpty() }
        .toMap()

/**
 * One pasted cookie value, tidied: surrounding whitespace dropped, a leading
 * "name=" from a copied cookie line stripped, anything after ';' cut (values
 * themselves never contain ';'). Null when nothing usable remains.
 */
private fun cleanCookieValue(raw: String, name: String): String? {
    var value = raw.trim().substringBefore(';').trim()
    if (value.startsWith("$name=", ignoreCase = true)) {
        value = value.substringAfter('=').trim()
    }
    return value.ifEmpty { null }
}
