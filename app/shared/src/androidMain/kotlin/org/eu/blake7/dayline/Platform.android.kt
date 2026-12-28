package org.eu.blake7.dayline

import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import org.eu.blake7.dayline.core.model.Task
import org.eu.blake7.dayline.core.model.TimetableWeek
import java.io.File

private lateinit var appContext: android.content.Context

/** Called once from the Application class before anything opens a document. */
fun initAndroidPlatform(context: android.content.Context) {
    appContext = context.applicationContext
}

actual fun isWebTarget(): Boolean = false

actual fun supportsDynamicColor(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

actual fun supportsLocalReminders(): Boolean = true

// Android schedules reminders in RemindersWorker/ClassReminderReceiver.
actual fun syncLocalReminders(tasks: List<Task>, week: TimetableWeek?, enabled: Boolean, schoolName: String) {}

actual fun exactAlarmPermissionNeeded(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        appContext.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == false

actual fun openExactAlarmSettings() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    runCatching {
        appContext.startActivity(
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                .setData(Uri.parse("package:${appContext.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

actual fun Modifier.gestureSafe(): Modifier = systemGestureExclusion()

@Composable
actual fun rememberOpenUrl(): (String) -> Unit {
    val context = LocalContext.current
    return { url ->
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }
}

@Composable
actual fun BackPressHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

actual fun openDocument(name: String, bytes: ByteArray) {
    // The bytes came from the portal session; park them in cache and hand a
    // content URI to whatever PDF viewer the device has.
    val dir = File(appContext.cacheDir, "documents").apply { mkdirs() }
    var safe = name.replace(Regex("[^A-Za-z0-9 ._()-]"), "_").trim().ifBlank { "document" }
    if (!safe.lowercase().endsWith(".pdf")) safe += ".pdf"
    val file = File(dir, safe)
    file.writeBytes(bytes)
    val uri = FileProvider.getUriForFile(appContext, appContext.packageName + ".fileprovider", file)
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, "application/pdf")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { appContext.startActivity(intent) }
        .onFailure { println("Dayline: no PDF viewer available: $it") }
}
