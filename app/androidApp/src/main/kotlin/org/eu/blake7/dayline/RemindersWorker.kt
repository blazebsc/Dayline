package org.eu.blake7.dayline

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.todayIn
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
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
        val week = store.cachedWeek(school.id)
        val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
        // Exact next-class alarm for ten minutes before it starts; the periodic
        // digest below stays as the fallback when exact alarms are not granted.
        scheduleNextClassAlarm(context, week, today)
        val summary = buildSummary(
            tasks = store.loadTasks(),
            week = week,
            today = today,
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

        /**
         * (Re)schedule the exact alarm for ten minutes before the next class in
         * the cached week, replacing any previous one. No-ops when exact alarms
         * are not granted (Android 12+ needs user approval for them): the 15-minute
         * digest above still covers reminders then. Runs on every worker pass, so
         * the alarm always reflects the latest fetched week.
         */
        fun scheduleNextClassAlarm(context: Context, week: TimetableWeek?, today: LocalDate) {
            val manager = context.getSystemService(AlarmManager::class.java) ?: return
            val intent = Intent(context, ClassReminderReceiver::class.java)
            val pending = PendingIntent.getBroadcast(
                context,
                ClassReminderReceiver.REQUEST_CODE,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val zone = TimeZone.currentSystemDefault()
            val now = Clock.System.now().toLocalDateTime(zone)
            val next = findNextSlot(week, today, now.hour * 60 + now.minute) ?: run {
                manager.cancel(pending)
                return
            }
            val (date, slot) = next
            val startMinutes = minutesOf(slot.startTime).takeIf { it != Int.MAX_VALUE } ?: run {
                manager.cancel(pending)
                return
            }
            val triggerMillis = (date.atStartOfDayIn(zone) + startMinutes.minutes - 10.minutes)
                .toEpochMilliseconds()
            if (triggerMillis <= Clock.System.now().toEpochMilliseconds()) {
                manager.cancel(pending)
                return
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms()) return
            intent.putExtra(ClassReminderReceiver.EXTRA_TITLE, "Next class in 10 minutes")
            intent.putExtra(
                ClassReminderReceiver.EXTRA_TEXT,
                "${slot.subject}" + (slot.room?.let { " in $it" } ?: ""),
            )
            val freshPending = PendingIntent.getBroadcast(
                context,
                ClassReminderReceiver.REQUEST_CODE,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, freshPending)
        }

        /** First slot starting after now, scanning today then the week's later days. */
        private fun findNextSlot(
            week: TimetableWeek?,
            today: LocalDate,
            nowMinutes: Int,
        ): Pair<LocalDate, org.eu.blake7.dayline.core.model.TimetableSlot>? {
            val days = week?.days?.sortedBy { it.date } ?: return null
            for (day in days) {
                if (day.date < today) continue
                val slots = day.slots.sortedBy { minutesOf(it.startTime) }
                val slot = if (day.date == today) {
                    slots.firstOrNull { minutesOf(it.startTime) > nowMinutes }
                } else {
                    slots.firstOrNull()
                }
                if (slot != null) return day.date to slot
            }
            return null
        }
    }
}
