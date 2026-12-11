package org.eu.blake7.dayline

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import org.eu.blake7.dayline.core.model.ProviderType
import org.eu.blake7.dayline.core.model.PortalAccountList
import org.eu.blake7.dayline.core.model.Task
import org.eu.blake7.dayline.core.model.TimetableWeek
import org.eu.blake7.dayline.core.storage.SchoolStore
import org.eu.blake7.dayline.core.storage.createKVStore
import org.eu.blake7.dayline.core.storage.createSecureStore
import org.eu.blake7.dayline.core.provider.kiwi.KiwiSessionClient
import org.eu.blake7.dayline.core.provider.daylineHttpClient
import java.util.concurrent.TimeUnit

/**
 * The roadmap Phase 4 reminder: one periodic notification covering what is due (local
 * tasks) and what is next (the timetable week the app last fetched). Data comes from
 * the KV store only; the worker never touches the network or the secure store.
 * ponytail: a 6h periodic digest instead of exact per-event alarms; exact alarms are
 * the upgrade if the digest is not enough.
 */
class RemindersWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val store = SchoolStore(createKVStore(), createSecureStore())
        keepAlive(store)

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return Result.success() // notifications declined; stay quiet
        }
        if (!store.loadSettings().remindersEnabled) {
            return Result.success() // user turned reminders off in Settings; keep-alive above still ran
        }
        val school = store.loadSchool() ?: return Result.success()
        val summary = buildSummary(
            tasks = store.loadTasks(),
            week = store.cachedWeek(school.id),
            today = Clock.System.todayIn(TimeZone.currentSystemDefault()),
        ) ?: return Result.success() // nothing to say

        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Reminders", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(school.name)
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
        return Result.success()
    }

    companion object {
        const val CHANNEL_ID = "reminders"
        const val NOTIFICATION_ID = 1

        /** Due lines + today's next class; null when there is nothing to remind about. */
        fun buildSummary(
            tasks: List<Task>,
            week: TimetableWeek?,
            today: LocalDate,
            nowMinutes: Int = Clock.System.now()
                .toLocalDateTime(TimeZone.currentSystemDefault())
                .let { it.time.hour * 60 + it.time.minute },
        ): String? {
            val lines = buildList {
                val due = tasks.filter { !it.done && (it.due?.let { d -> d <= today } == true) }
                if (due.isNotEmpty()) {
                    add(
                        when (due.size) {
                            1 -> "Task due today: ${due[0].title}"
                            else -> "${due.size} tasks due today or overdue"
                        },
                    )
                }
                week?.days
                    ?.firstOrNull { it.date == today }
                    ?.slots
                    ?.sortedBy { minutesOf(it.startTime) }
                    ?.firstOrNull { minutesOf(it.startTime) > nowMinutes }
                    ?.let {
                        add(
                            "Next class: ${it.startTime ?: "?"} ${it.subject}" +
                                (it.room?.let { r -> " in $r" } ?: ""),
                        )
                    }
            }
            return lines.joinToString("\n").ifEmpty { null }
        }

        /** "HH:mm" → minutes since midnight; null/unparsable sorts last. */
        private fun minutesOf(hhmm: String?): Int {
            if (hhmm == null) return Int.MAX_VALUE
            val h = hhmm.substringBefore(':').toIntOrNull() ?: return Int.MAX_VALUE
            val m = hhmm.substringAfter(':').toIntOrNull() ?: return Int.MAX_VALUE
            return h * 60 + m
        }

        /**
         * Sessions die from idleness (the portal's server-side timeout), so every
         * hour the worker touches the portal once per saved login. Sessions marked
         * expired stay expired until the user signs in again; live ones stay live.
         * ponytail: 15-minute pings (the WorkManager floor) trade a little radio for far fewer re-logins; the portal idle timeout measured under an hour.
         */
        private suspend fun keepAlive(store: SchoolStore) {
            val school = store.loadSchool() ?: return
            if (school.providerType != ProviderType.PUBLIC_FEED) return
            val accounts = store.loadPortalAccounts(school.id)
            if (accounts.accounts.isEmpty()) return
            val client = KiwiSessionClient(daylineHttpClient())
            var changed = false
            val updated = accounts.accounts.map { account ->
                if (account.expired) return@map account
                val alive = runCatching {
                    client.attendanceWeek(school, account.cookies)
                }.isSuccess
                if (!alive) changed = true
                if (alive) account else account.copy(expired = true)
            }
            if (changed) {
                val activeStillAlive = updated.firstOrNull {
                    it.id == accounts.activeId && !it.expired
                }?.id ?: updated.firstOrNull { !it.expired }?.id
                store.savePortalAccounts(school.id, PortalAccountList(updated, activeStillAlive))
            }
        }

        /**
         * 15 minutes — the WorkManager floor, and the fastest safe cadence: the
         * portal's idle timeout is under an hour, so an hourly touch lost sessions.
         */
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "reminders",
                ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<RemindersWorker>(15, TimeUnit.MINUTES).build(),
            )
        }
    }
}
