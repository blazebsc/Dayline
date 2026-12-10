package org.eu.blake7.dayline

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.browser.window
import org.eu.blake7.dayline.core.model.School

/** No embedded browser on the web: the portal page opens in a new tab. */
@Composable
actual fun PortalPageDialog(
    school: School,
    path: String,
    title: String,
    onDismiss: () -> Unit,
) {
    LaunchedEffect(school.id, path) {
        window.open(school.portalUrl.trimEnd('/') + path, "_blank")
        onDismiss()
    }
}
