package org.eu.blake7.dayline

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import org.eu.blake7.dayline.core.model.Task
import org.eu.blake7.dayline.core.model.TimetableWeek

actual fun isWebTarget(): Boolean = true

actual fun supportsDynamicColor(): Boolean = false

actual fun supportsLocalReminders(): Boolean = false

actual fun syncLocalReminders(tasks: List<Task>, week: TimetableWeek?, enabled: Boolean, schoolName: String) {}

actual fun exactAlarmPermissionNeeded(): Boolean = false

actual fun openExactAlarmSettings() {}

actual fun Modifier.gestureSafe(): Modifier = this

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

@OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
actual fun openDocument(name: String, bytes: ByteArray) {
    // ponytail: unreachable today (no web session means no downloads); a blob
    // download is the right behaviour if that ever changes. ByteArray cannot
    // cross js() interop, so it rides as base64 text.
    jsDownloadDocument(kotlin.io.encoding.Base64.encode(bytes), name)
}

// Top-level so Kotlin/Wasm accepts the js() body.
private fun jsDownloadDocument(b64: String, name: String): Unit = js(
    """
    (() => {
        const bin = atob(b64);
        const arr = new Uint8Array(bin.length);
        for (let i = 0; i < bin.length; i++) arr[i] = bin.charCodeAt(i);
        const blob = new Blob([arr], {type: 'application/pdf'});
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = name;
        a.click();
        setTimeout(() => URL.revokeObjectURL(url), 10000);
    })()
    """,
)
