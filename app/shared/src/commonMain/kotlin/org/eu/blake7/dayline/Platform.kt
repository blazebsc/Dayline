package org.eu.blake7.dayline

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.eu.blake7.dayline.core.model.Task
import org.eu.blake7.dayline.core.model.TimetableWeek

/**
 * Excludes an edge control from Android's system back-gesture zone so taps near
 * the left/right screen edge reach the control instead of acting as Back.
 */
expect fun Modifier.gestureSafe(): Modifier

/** True on the web build, where portal fetches ride the Cloudflare Worker proxy. */
expect fun isWebTarget(): Boolean

/** True where wallpaper-based dynamic colour exists (Android 12+). */
expect fun supportsDynamicColor(): Boolean

/** True where background reminder notifications are implemented (Android, iOS). */
expect fun supportsLocalReminders(): Boolean

/** Android 12+: exact alarms are denied until the user grants Alarms & reminders access. */
expect fun exactAlarmPermissionNeeded(): Boolean

/** Opens the system screen where the user can grant exact-alarm access (Android 12+). */
expect fun openExactAlarmSettings()

/** Replace scheduled local reminders from the current tasks and cached week. */
expect fun syncLocalReminders(
    tasks: List<Task>,
    week: TimetableWeek?,
    enabled: Boolean,
    schoolName: String,
)

/** Opens a URL in the platform browser (portal access, school website links). */
@Composable
expect fun rememberOpenUrl(): (String) -> Unit

/** System back closes a pushed (non-tab) screen. No-op where back means "leave". */
@Composable
expect fun BackPressHandler(enabled: Boolean = true, onBack: () -> Unit)

/**
 * Hand a downloaded school document (a report PDF) to the platform's viewer.
 * The bytes were fetched with the portal session; write them somewhere the
 * platform viewer can read and open them.
 */
expect fun openDocument(name: String, bytes: ByteArray)
