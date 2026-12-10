package org.eu.blake7.dayline

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
actual fun rememberOpenUrl(): (String) -> Unit = remember {
    { url: String -> jsOpen(url) }
}

// Top-level so Kotlin/Wasm accepts the js() body.
private fun jsOpen(url: String): Unit = js("globalThis.open(url, '_blank')")

@Composable
actual fun BackPressHandler(enabled: Boolean, onBack: () -> Unit) {
    // Browser back navigates away; no in-app back stack exists.
}
