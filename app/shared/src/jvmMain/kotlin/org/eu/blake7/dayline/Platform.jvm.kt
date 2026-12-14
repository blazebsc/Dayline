package org.eu.blake7.dayline

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.awt.Desktop
import java.net.URI

actual fun isWebTarget(): Boolean = false

actual fun openDocument(name: String, bytes: ByteArray) {
    // Desktop preview has no document viewer plumbing.
    println("Dayline: ${bytes.size} bytes for $name (no viewer on this target)")
}

@Composable
actual fun rememberOpenUrl(): (String) -> Unit = remember {
    { url: String ->
        runCatching { Desktop.getDesktop().browse(URI(url)) }
    }
}

@Composable
actual fun BackPressHandler(enabled: Boolean, onBack: () -> Unit) {
    // Desktop preview has no back stack.
}
