package org.eu.blake7.dayline

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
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
 * The web build cannot embed the portal login (CSP forbids framing, Turnstile
 * needs the portal origin), so the user signs in at the portal in this browser
 * and pastes the session cookies the Worker proxy then injects server-side.
 * Cookies are full session credentials: kept only in this tab's memory.
 */
@Composable
actual fun PortalLoginDialog(
    school: School,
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
                    "1. Sign in at your portal in this browser (button below).\n" +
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
                    "These cookies sign in as you. They are kept only in this tab and " +
                        "sent through this site's proxy to the portal. Only paste them " +
                        "into a deployment you trust, or deploy your own worker (README).",
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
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

actual fun clearWebViewCookies() {
    // No WebView: the browser owns its own cookies for the portal origin.
}
