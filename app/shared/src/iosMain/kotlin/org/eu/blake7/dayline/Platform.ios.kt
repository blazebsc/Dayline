package org.eu.blake7.dayline

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.dataWithBytes
import platform.Foundation.writeToFile
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIViewController
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.Foundation.NSDateComponents
import platform.UserNotifications.*
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.eu.blake7.dayline.core.model.Task
import org.eu.blake7.dayline.core.model.TimetableWeek
import org.eu.blake7.dayline.core.model.planLocalReminders
import platform.UIKit.UIApplication

actual fun isWebTarget(): Boolean = false

actual fun supportsDynamicColor(): Boolean = false

actual fun supportsLocalReminders(): Boolean = true

actual fun exactAlarmPermissionNeeded(): Boolean = false

actual fun openExactAlarmSettings() {}

actual fun Modifier.gestureSafe(): Modifier = this

@Composable
actual fun rememberOpenUrl(): (String) -> Unit = remember {
    { url ->
        NSURL.URLWithString(url)?.let { nsUrl ->
            UIApplication.sharedApplication.openURL(
                nsUrl,
                emptyMap<Any?, Any>(),
                null,
            )
        }
    }
}

@Composable
actual fun BackPressHandler(enabled: Boolean, onBack: () -> Unit) {
    // Single-view iOS app: there is no system back stack.
}

@OptIn(ExperimentalForeignApi::class)
actual fun openDocument(name: String, bytes: ByteArray) {
    runCatching {
        val safe = name.replace(Regex("[^A-Za-z0-9 ._()-]"), "_").trim().ifBlank { "document" }
        val fileName = if (safe.lowercase().endsWith(".pdf")) safe else "$safe.pdf"
        val path = NSTemporaryDirectory().trimEnd('/') + "/" + fileName
        val data = if (bytes.isEmpty()) NSData() else bytes.usePinned { pinned ->
            NSData.dataWithBytes(pinned.addressOf(0), bytes.size.toULong())
        }
        data.writeToFile(path, atomically = true)
        dispatch_async(dispatch_get_main_queue()) {
            val top = topViewController() ?: return@dispatch_async
            val sheet = UIActivityViewController(
                activityItems = listOf(NSURL.fileURLWithPath(path)),
                applicationActivities = null,
            )
            top.presentViewController(sheet, animated = true, completion = null)
        }
    }.onFailure { println("Dayline: could not open $name: $it") }
}

private fun topViewController(): UIViewController? {
    val window = UIApplication.sharedApplication.keyWindow ?: return null
    var controller = window.rootViewController
    while (controller?.presentedViewController != null) {
        controller = controller.presentedViewController
    }
    return controller
}


actual fun syncLocalReminders(
    tasks: List<Task>,
    week: TimetableWeek?,
    enabled: Boolean,
    schoolName: String,
) {
    val center = UNUserNotificationCenter.currentNotificationCenter()
    val prefix = "dayline."
    center.getPendingNotificationRequestsWithCompletionHandler { requests ->
        val existing = requests.orEmpty()
            .mapNotNull { (it as? UNNotificationRequest)?.identifier }
            .filter { it.startsWith(prefix) }
        if (existing.isNotEmpty()) {
            center.removePendingNotificationRequestsWithIdentifiers(existing)
        }
        if (!enabled) return@getPendingNotificationRequestsWithCompletionHandler
        val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        val plans = planLocalReminders(
            schoolName = schoolName,
            tasks = tasks,
            week = week,
            today = now.date,
            nowMinutes = now.hour * 60 + now.minute,
        )
        if (plans.isEmpty()) return@getPendingNotificationRequestsWithCompletionHandler
        val options = UNAuthorizationOptionAlert or UNAuthorizationOptionSound or UNAuthorizationOptionBadge
        center.requestAuthorizationWithOptions(options) { granted, _ ->
            if (!granted) return@requestAuthorizationWithOptions
            for (plan in plans) {
                val content = UNMutableNotificationContent()
                content.setTitle(plan.title)
                content.setBody(plan.body)
                content.setSound(UNNotificationSound.defaultSound)
                val components = NSDateComponents()
                components.year = plan.year.toLong()
                components.month = plan.month.toLong()
                components.day = plan.day.toLong()
                components.hour = plan.hour.toLong()
                components.minute = plan.minute.toLong()
                val trigger = UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(
                    components,
                    false,
                )
                val request = UNNotificationRequest.requestWithIdentifier(
                    prefix + plan.id,
                    content = content,
                    trigger = trigger,
                )
                center.addNotificationRequest(request) { error ->
                    println(
                        "Dayline iOS reminder scheduled: ${plan.id} @ " +
                            "${plan.year}-${plan.month}-${plan.day} " +
                            "${plan.hour}:${plan.minute.toString().padStart(2, '0')}" +
                            (error?.let { " error=$it" } ?: ""),
                    )
                }
            }
        }
    }
}
