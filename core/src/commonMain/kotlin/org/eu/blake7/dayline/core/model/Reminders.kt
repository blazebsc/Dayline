package org.eu.blake7.dayline.core.model

import kotlinx.datetime.LocalDate

/** A concrete local notification the platform should schedule. */
data class PlannedReminder(
    val id: String,
    val title: String,
    val body: String,
    val year: Int,
    val month: Int,
    val day: Int,
    val hour: Int,
    val minute: Int,
)

/**
 * Build the notification schedule for platforms that post local reminders directly
 * (iOS today; Android uses its WorkManager worker). Schedules:
 *  - every open task with a due date, at 08:00 on that date (skipped if past);
 *  - the next class of today (if still ahead) and the first class of each later
 *    day in the cached week, ten minutes before it starts.
 * Pure and deterministic so unit tests can cover the date/time edge cases.
 */
fun planLocalReminders(
    schoolName: String,
    tasks: List<Task>,
    week: TimetableWeek?,
    today: LocalDate,
    nowMinutes: Int,
    limit: Int = 12,
): List<PlannedReminder> {
    data class Scheduled(val key: Long, val reminder: PlannedReminder)

    val all = mutableListOf<Scheduled>()
    fun add(date: LocalDate, hour: Int, minute: Int, id: String, title: String, body: String) {
        all.add(
            Scheduled(
                key = date.toEpochDays() * 1440L + hour * 60L + minute,
                reminder = PlannedReminder(
                    id = id,
                    title = title,
                    body = body,
                    year = date.year,
                    month = date.month.ordinal + 1,
                    day = date.dayOfMonth,
                    hour = hour,
                    minute = minute,
                ),
            ),
        )
    }

    // Tasks at 08:00 on their due date.
    for (task in tasks) {
        if (task.done) continue
        val due = task.due ?: continue
        if (due < today) continue
        val trigger = 8 * 60
        if (due == today && trigger <= nowMinutes) continue
        val days = due.toEpochDays() - today.toEpochDays()
        val whenText = when (days) {
            0L -> "due today"
            1L -> "due tomorrow"
            else -> "due ${due.year}-${due.monthNumber.toString().padStart(2, '0')}-${due.dayOfMonth.toString().padStart(2, '0')}"
        }
        add(due, 8, 0, "task:${task.id}", schoolName.ifBlank { "Dayline" }, "Task $whenText: ${task.title}")
    }

    // Next class today (if still ahead) and first class of each later day in the week.
    for (day in week?.days.orEmpty().sortedBy { it.date }) {
        if (day.date < today) continue
        val slots = day.slots.sortedBy { minutesOf(it.startTime) }
        val slot = if (day.date == today) {
            slots.firstOrNull { minutesOf(it.startTime) > nowMinutes }
        } else {
            slots.firstOrNull()
        } ?: continue
        val start = minutesOf(slot.startTime)
        if (start == Int.MAX_VALUE) continue
        val trigger = start - 10
        if (trigger < 0) continue
        if (day.date == today && trigger <= nowMinutes) continue
        val where = listOfNotNull(slot.room, slot.teacher).filter { it.isNotBlank() }.joinToString(" · ")
        val body = "Next class in 10 minutes: ${slot.subject}" + if (where.isNotEmpty()) " ($where)" else ""
        add(
            date = day.date,
            hour = trigger / 60,
            minute = trigger % 60,
            id = "class:${day.date}:${slot.subject}",
            title = "Next class",
            body = body,
        )
    }

    return all.sortedBy { it.key }.take(limit).map { it.reminder }
}
