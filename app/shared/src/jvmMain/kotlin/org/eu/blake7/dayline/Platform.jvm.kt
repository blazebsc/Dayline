package org.eu.blake7.dayline

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import org.eu.blake7.dayline.core.model.Task
import org.eu.blake7.dayline.core.model.TimetableWeek
import java.awt.Desktop
import java.net.URI

actual fun isWebTarget(): Boolean = false

actual fun supportsDynamicColor(): Boolean = false

actual fun supportsLocalReminders(): Boolean = false

actual fun syncLocalReminders(tasks: List<Task>, week: TimetableWeek?, enabled: Boolean, schoolName: String) {}

actual fun exactAlarmPermissionNeeded(): Boolean = false

actual fun openExactAlarmSettings() {}

actual fun Modifier.gestureSafe(): Modifier = this

actual fun openDocument(name: String, bytes: ByteArray) {
    // Park the bytes in a temp file and hand them to the OS default viewer.
    runCatching {
        val safe = name.replace(Regex("[^A-Za-z0-9 ._()-]"), "_").trim().ifBlank { "document" }
        val file = java.io.File.createTempFile("dayline-", "-" + safe).apply { writeBytes(bytes) }
        Desktop.getDesktop().open(file)
    }.onFailure { println("Dayline: could not open $name: $it") }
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
