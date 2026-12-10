package org.eu.blake7.dayline

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.eu.blake7.dayline.core.model.CookieSession
import org.eu.blake7.dayline.core.model.School

/**
 * The web build cannot replay another origin's portal cookies (the portal's CSP
 * forbids framing and cookies are domain-locked), so account connection is an
 * Android-app feature there.
 */
@Composable
actual fun PortalLoginDialog(
    school: School,
    onSession: (CookieSession, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sign in on the app") },
        text = {
            Text(
                "Connecting your ${school.name} account needs the Dayline Android app, " +
                    "which signs you in inside a secure portal window. " +
                    "Public notices still work here without an account.",
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("OK") }
        },
        modifier = Modifier.padding(16.dp).fillMaxWidth(),
    )
}

actual fun clearWebViewCookies() {
    // No WebView: the browser owns its own cookies for the portal origin.
}
