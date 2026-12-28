package org.eu.blake7.dayline

import androidx.compose.ui.window.ComposeUIViewController
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.eu.blake7.dayline.core.model.ProviderType
import org.eu.blake7.dayline.core.provider.daylineHttpClient
import org.eu.blake7.dayline.core.provider.kiwi.KiwiSessionClient
import org.eu.blake7.dayline.core.provider.kiwi.SessionKeepAlive
import org.eu.blake7.dayline.core.storage.SchoolStore
import org.eu.blake7.dayline.core.storage.createKVStore
import org.eu.blake7.dayline.core.storage.createSecureStore
import platform.BackgroundTasks.BGAppRefreshTask
import platform.BackgroundTasks.BGAppRefreshTaskRequest
import platform.BackgroundTasks.BGTask
import platform.BackgroundTasks.BGTaskScheduler
import platform.Foundation.*

private const val REFRESH_TASK_ID = "org.eu.blake7.dayline.refresh"
private val refreshScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/** Entry point used by the SwiftUI host in iosApp. */
fun MainViewController() = ComposeUIViewController { App() }

/** Register the BGAppRefreshTask handler; call before launch finishes (AppDelegate). */
fun registerBackgroundRefresh() {
    BGTaskScheduler.sharedScheduler.registerForTaskWithIdentifier(
        REFRESH_TASK_ID,
        usingQueue = null,
    ) { task: BGTask? ->
        handleBackgroundRefresh(task as? BGAppRefreshTask)
    }
    println("Dayline BG refresh handler registered")
}

/** Ask iOS to wake the app later to keep portal sessions alive. Safe to repeat. */
@OptIn(ExperimentalForeignApi::class)
fun scheduleBackgroundRefresh() {
    try {
        memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            val request = BGAppRefreshTaskRequest(identifier = REFRESH_TASK_ID)
            request.earliestBeginDate = NSDate.dateWithTimeIntervalSinceNow(15.0 * 60.0)
            BGTaskScheduler.sharedScheduler.cancelTaskRequestWithIdentifier(REFRESH_TASK_ID)
            val submitted = BGTaskScheduler.sharedScheduler.submitTaskRequest(request, error = error.ptr)
            if (submitted) {
                println("Dayline BG refresh scheduled ok")
            } else {
                println("Dayline BG refresh schedule failed: ${error.value?.localizedDescription ?: "unknown error"}")
            }
        }
    } catch (e: Throwable) {
        println("Dayline BG refresh schedule threw: ${e::class.simpleName}: ${e.message}")
    }
}

/** Touch the portal once per saved login; shared with Android's reminder worker. */
private suspend fun refreshStoredAccounts(): Boolean {
    val store = SchoolStore(createKVStore(), createSecureStore())
    val school = store.loadSchool()
    if (school == null || school.providerType != ProviderType.PUBLIC_FEED) {
        println("Dayline BG refresh completed: no public-feed school")
        return true
    }
    val accounts = store.loadPortalAccounts(school.id)
    if (accounts.accounts.isEmpty()) {
        println("Dayline BG refresh completed: 0 accounts")
        return true
    }
    val updated = SessionKeepAlive.refresh(
        school,
        accounts,
        KiwiSessionClient(daylineHttpClient()),
    )
    if (updated != accounts) store.savePortalAccounts(school.id, updated)
    println("Dayline BG refresh completed: ${updated.accounts.size} accounts, ${updated.accounts.count { it.expired }} expired")
    return true
}

@OptIn(ExperimentalForeignApi::class)
private fun handleBackgroundRefresh(task: BGAppRefreshTask?) {
    if (task == null) return
    val job = refreshScope.launch {
        val success = try {
            refreshStoredAccounts()
        } catch (e: Exception) {
            println("Dayline BG refresh failed: ${e::class.simpleName}: ${e.message}")
            false
        }
        withContext(Dispatchers.Main) {
            task.setTaskCompletedWithSuccess(success)
            scheduleBackgroundRefresh()
        }
    }
    task.expirationHandler = {
        job.cancel()
        task.setTaskCompletedWithSuccess(false)
    }
}

/** Simulator test hook (iOS simulator reports BGTaskScheduler unavailable): run the refresh path now. */
fun runBackgroundRefreshNow() {
    refreshScope.launch {
        val success = try {
            refreshStoredAccounts()
        } catch (e: Exception) {
            println("Dayline BG refresh test failed: ${e::class.simpleName}: ${e.message}")
            false
        }
        withContext(Dispatchers.Main) {
            println("Dayline BG refresh test done: $success")
            scheduleBackgroundRefresh()
        }
    }
}
