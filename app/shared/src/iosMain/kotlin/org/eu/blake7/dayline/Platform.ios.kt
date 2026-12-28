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
import platform.UIKit.UIApplication

actual fun isWebTarget(): Boolean = false

actual fun supportsDynamicColor(): Boolean = false

actual fun supportsLocalReminders(): Boolean = false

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
