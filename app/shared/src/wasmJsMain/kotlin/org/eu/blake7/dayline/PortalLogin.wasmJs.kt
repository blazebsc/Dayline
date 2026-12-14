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
    var cookieText by remember { mutableStateOf("") }
    val parsed = remember(cookieText) { parseCookieHeaderText(cookieText) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Connect ${school.name}") },
        text = {
            Column {
                Text(
                    "1. Sign in at your portal in this browser.\n" +
                        "2. Open DevTools (F12) → Application → Cookies for " +
                        "${school.portalUrl.removePrefix("https://")}.\n" +
                        "3. Paste the sk and skcsrf values below.",
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = cookieText,
                    onValueChange = { cookieText = it },
                    label = { Text("sk=...; skcsrf=...") },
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
                enabled = parsed.isNotEmpty(),
                onClick = { onSession(CookieSession(parsed), null) },
            ) { Text("Connect") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        modifier = Modifier.padding(16.dp).fillMaxWidth(),
    )
}

/** "a=1; b=2" → {a: 1, b: 2}; same tolerant split as the Android WebView harvest. */
private fun parseCookieHeaderText(raw: String): Map<String, String> =
    raw.split(';')
        .mapNotNull {
            val idx = it.indexOf('=')
            if (idx <= 0) null else it.substring(0, idx).trim() to it.substring(idx + 1).trim()
        }
        .filter { (k, v) -> k.isNotEmpty() && v.isNotEmpty() }
        .toMap()

actual fun clearWebViewCookies() {
    // No WebView: the browser owns its own cookies for the portal origin.
}
