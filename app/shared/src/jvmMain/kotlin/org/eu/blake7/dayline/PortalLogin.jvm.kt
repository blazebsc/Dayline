package org.eu.blake7.dayline

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.unit.dp
import java.io.File
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.swing.SwingUtilities
import org.cef.CefApp
import org.cef.CefClient
import org.cef.CefSettings
import org.cef.browser.CefBrowser
import org.cef.callback.CefCookieVisitor
import org.cef.network.CefCookieManager
import org.eu.blake7.dayline.core.model.CookieSession
import org.eu.blake7.dayline.core.model.School

/**
 * Desktop portal login in an embedded Chromium (JCEF): the user signs in at
 * the portal inside Dayline, exactly like the Android WebView flow. When a
 * page reports a logged-in state, the sk/skcsrf cookies are harvested through
 * CEF's cookie manager (HttpOnly included) and handed back via [onSession].
 * Falls back to [PasteCookiesDialog] on request.
 */
@Composable
actual fun PortalLoginDialog(
    school: School,
    onSession: (CookieSession, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var usePaste by remember { mutableStateOf(false) }
    if (usePaste) {
        PasteCookiesDialog(school, viaProxyWarning = false, onSession, onDismiss)
        return
    }
    val harvested = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val stopped = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val browserRef = remember { mutableStateOf<CefBrowser?>(null) }

    // Poll-harvest once, race-free: the previous load-handler approach missed
    // pages that finished loading before the handler attached (already-signed-in
    // CEF sessions) and accumulated stale handlers on the shared client across
    // dialog instances. Polling the cookie store while the dialog is open has
    // neither problem; the store was cleared before the dialog opened, so any
    // sk/skcsrf present is a fresh sign-in. Harvest against the portal URL
    // directly and never touch the browser from the poll thread: reading
    // browser.url after the dialog closes (browser.close) races into native
    // code on a dead browser and takes the JVM down.
    val harvestLock = remember { Any() }
    fun attemptHarvest() {
        if (stopped.get() || harvested.get()) return
        val cookies = synchronized(harvestLock) {
            harvestCefCookies(school.portalUrl.trimEnd('/') + "/")
        }
        if (cookies.containsKey("sk") && cookies.containsKey("skcsrf") &&
            harvested.compareAndSet(false, true)
        ) {
            println("Dayline desktop login harvested: ${cookies.keys}")
            SwingUtilities.invokeLater { onSession(CookieSession(cookies), null) }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopped.set(true)
            browserRef.value?.close(true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sign in to ${school.name}") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                SwingPanel(
                    factory = {
                        // CEF init failure must never take the app down: fall
                        // back to the paste-cookies dialog instead.
                        val client = runCatching { cefClient() }.getOrNull()
                        if (client == null) {
                            SwingUtilities.invokeLater { usePaste = true }
                            return@SwingPanel javax.swing.JPanel()
                        }
                        val browser = client.createBrowser(
                            school.portalUrl.trimEnd('/') + "/",
                            true,
                            false,
                        )
                        browserRef.value = browser
                        Thread {
                            while (!stopped.get() && !harvested.get()) {
                                runCatching { attemptHarvest() }
                                Thread.sleep(1500)
                            }
                        }.apply { isDaemon = true; name = "dayline-cef-harvest" }.start()
                        browser.uiComponent
                    },
                    modifier = Modifier.fillMaxWidth().height(520.dp).padding(vertical = 8.dp),
                )
                Row {
                    TextButton(onClick = { usePaste = true }) {
                        Text("Paste cookies instead")
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = {
                        Thread { runCatching { attemptHarvest() } }.start()
                    }) {
                        Text("I've signed in")
                    }
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            }
        },
        confirmButton = {},
        modifier = Modifier.padding(16.dp).fillMaxWidth(),
    )
}

private var sharedClient: CefClient? = null

private fun cefClient(): CefClient {
    sharedClient?.let { return it }
    // Natives are extracted at packaging time and the launcher puts their dir
    // on java.library.path (see app/desktopApp/build.gradle.kts). CefApp on
    // Linux/macOS only loadLibrary("cef") (libcef) itself — libjcef, which
    // holds the JNI entry points, is never loaded there, so preload both by
    // absolute path first (verified: getInstance then succeeds).
    val cefDir = (System.getProperty("java.library.path")
        .split(File.pathSeparator)
        .map { File(it) } +
        // Dev-run fallbacks if the launcher path arg is wrong/absent.
        listOf(
            File(System.getProperty("user.dir"), "app/desktopApp/build/cef-natives"),
            File(System.getProperty("user.dir"), "build/cef-natives"),
        ))
        .firstOrNull { dir ->
            listOf("libjcef.so", "libjcef.dll", "libjcef.dylib", "jcef.dll")
                .any { File(dir, it).exists() }
        }
    if (cefDir != null) {
        for (name in listOf("libcef.so", "libcef.dll", "libcef.dylib", "libjcef.so", "libjcef.dll", "libjcef.dylib", "jcef.dll")) {
            val f = File(cefDir, name)
            if (f.exists()) {
                runCatching { System.load(f.absolutePath) }
                    .onFailure { println("Dayline CEF preload $name failed: $it") }
            }
        }
    }
    val settings = CefSettings()
    // OSR (off-screen rendering): the browser paints into its Swing component
    // instead of opening its own native window, which Compose's SwingPanel
    // cannot lay out (windowed CEF overflowed the dialog).
    settings.windowless_rendering_enabled = true
    settings.log_severity = CefSettings.LogSeverity.LOGSEVERITY_ERROR
    settings.cache_path = File(
        System.getProperty("java.io.tmpdir"),
        "dayline-cef-cache",
    ).absolutePath
    val app = CefApp.getInstance(settings)
    val client = app.createClient()
    sharedClient = client
    return client
}

/**
 * All sk/skcsrf cookies CEF holds for [host] (HttpOnly included), via the
 * cookie visitor. CEF calls back on its own thread; wait briefly for both.
 */
private fun harvestCefCookies(url: String?): Map<String, String> {
    if (url.isNullOrBlank()) return emptyMap()
    val found = Collections.synchronizedMap(mutableMapOf<String, String>())
    val latch = CountDownLatch(1)
    // URL-scoped visit with HttpOnly included; release on the last cookie
    // (count == total - 1) rather than only when both targets appear.
    val started = CefCookieManager.getGlobalManager().visitUrlCookies(
        url,
        true,
        CefCookieVisitor { cookie, count, total, _ ->
            println("Dayline CEF cookie: ${cookie.name} @${cookie.domain} httponly=${cookie.httponly}")
            if (cookie.name == "sk" || cookie.name == "skcsrf") {
                found[cookie.name] = cookie.value
            }
            if (total > 0 && count >= total - 1) latch.countDown()
            true
        },
    )
    println("Dayline CEF visitUrlCookies started=$started url=$url")
    latch.await(4, TimeUnit.SECONDS)
    return found.toMap()
}

actual fun clearWebViewCookies() {
    // A fresh login must not silently reuse the previous session (same reason
    // as Android). CEF side only exists once the browser has been created.
    runCatching {
        CefCookieManager.getGlobalManager().deleteCookies("", "")
        CefCookieManager.getGlobalManager().flushStore(null)
    }
}
