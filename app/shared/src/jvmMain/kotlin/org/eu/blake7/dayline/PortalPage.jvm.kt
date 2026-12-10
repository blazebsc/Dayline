package org.eu.blake7.dayline

import androidx.compose.runtime.Composable
import org.eu.blake7.dayline.core.model.School

/** The JVM target hosts tests only; there is no UI to host a page in. */
@Composable
actual fun PortalPageDialog(
    school: School,
    path: String,
    title: String,
    onDismiss: () -> Unit,
) = Unit
