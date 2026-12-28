package org.eu.blake7.dayline.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import org.eu.blake7.dayline.core.model.Task
import org.eu.blake7.dayline.core.model.TimetableDay
import org.eu.blake7.dayline.core.model.TimetableSlot
import org.eu.blake7.dayline.core.model.TimetableWeek
import org.eu.blake7.dayline.core.model.planLocalReminders

class ReminderPlannerTest {

    private val today = LocalDate(2026, 12, 29)

    private fun day(date: LocalDate, vararg slots: Pair<String, String>) = TimetableDay(
        date = date,
        dayName = "Day",
        slots = slots.mapIndexed { i, (start, subject) ->
            TimetableSlot(
                date = date,
                period = "Period ${i + 1}",
                startTime = start,
                subject = subject,
                room = "R${i + 1}",
            )
        },
    )

    @Test
    fun tasksScheduleAtEightAndSkipDoneOrPast() {
        val reminders = planLocalReminders(
            schoolName = "Test School",
            tasks = listOf(
                Task("a", "Maths homework", due = today),
                Task("b", "Done task", due = today, done = true),
                Task("c", "Past task", due = LocalDate(2026, 12, 28)),
                Task("d", "Tomorrow essay", due = LocalDate(2026, 12, 30)),
                Task("e", "No due date"),
            ),
            week = null,
            today = today,
            nowMinutes = 7 * 60, // before 8am
        )
        assertEquals(listOf("task:a", "task:d"), reminders.map { it.id })
        assertEquals(8, reminders[0].hour)
        assertEquals(0, reminders[0].minute)
        assertEquals("Task due today: Maths homework", reminders[0].body)
        assertEquals("Task due tomorrow: Tomorrow essay", reminders[1].body)

        // After 08:00 a task due today is not scheduled again.
        val later = planLocalReminders(
            schoolName = "Test School",
            tasks = listOf(Task("a", "Maths homework", due = today)),
            week = null,
            today = today,
            nowMinutes = 9 * 60,
        )
        assertTrue(later.isEmpty())
    }

    @Test
    fun nextClassTodayAndFirstClassOfLaterDaysScheduleTenMinutesBefore() {
        val week = TimetableWeek(
            days = listOf(
                day(LocalDate(2026, 12, 28), "09:00" to "Yesterday"),
                day(today, "09:00" to "Maths", "11:00" to "English"),
                day(LocalDate(2026, 12, 30), "08:45" to "Science"),
            ),
        )
        val reminders = planLocalReminders(
            schoolName = "Test School",
            tasks = emptyList(),
            week = week,
            today = today,
            nowMinutes = 8 * 60, // 08:00, so Maths at 09:00 is ahead
        )
        assertEquals(listOf("class:2026-12-29:Maths", "class:2026-12-30:Science"), reminders.map { it.id })
        // 09:00 class reminder fires at 08:50 today.
        assertEquals(listOf(8, 50), listOf(reminders[0].hour, reminders[0].minute))
        // 08:45 class reminder fires at 08:35 tomorrow.
        assertEquals(listOf(8, 35), listOf(reminders[1].hour, reminders[1].minute))
        assertTrue(reminders[0].body.contains("Maths"))
        assertTrue(reminders[0].body.contains("R1"))
    }

    @Test
    fun classWithinTenMinutesIsSkipped() {
        val week = TimetableWeek(
            days = listOf(day(today, "09:00" to "Maths")),
        )
        val reminders = planLocalReminders(
            schoolName = "Test School",
            tasks = emptyList(),
            week = week,
            today = today,
            nowMinutes = 8 * 60 + 55, // 08:55: trigger 08:50 already passed
        )
        assertTrue(reminders.isEmpty())
    }

    @Test
    fun remindersAreSortedChronologicallyAndLimited() {
        val week = TimetableWeek(
            days = listOf(
                day(today, "09:00" to "Maths"),
                day(LocalDate(2026, 12, 30), "08:45" to "Science"),
            ),
        )
        val reminders = planLocalReminders(
            schoolName = "Test School",
            tasks = listOf(Task("a", "Task", due = LocalDate(2026, 12, 31))),
            week = week,
            today = today,
            nowMinutes = 7 * 60,
            limit = 2,
        )
        assertEquals(2, reminders.size)
        assertEquals(listOf("class:2026-12-29:Maths", "class:2026-12-30:Science"), reminders.map { it.id })
    }
}
