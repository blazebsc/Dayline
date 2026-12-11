package org.eu.blake7.dayline.core.model

import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

@Serializable
data class School(
    val id: String,
    val name: String,
    val portalUrl: String,
    val providerType: ProviderType,
    val wsUrl: String? = null,
    val logoUrl: String? = null,
    /**
     * Per-feature availability from the platform's own settings (KAMAR UserAccess),
     * keyed by capability name. Absent entries mean "not restricted as far as we
     * know"; the UI hides a tab only on an explicit false.
     */
    val availability: Map<String, Boolean> = emptyMap(),
)

@Serializable
data class Credentials(
    val username: String,
    val password: String,
)

@Serializable
data class Notice(
    val id: String,
    val date: LocalDate,
    val category: String,
    val title: String,
    val body: String = "",
)

@Serializable
data class TimetableSlot(
    val date: LocalDate,
    val period: String,
    val startTime: String? = null,
    val subject: String,
    val room: String? = null,
    val teacher: String? = null,
    val attendanceCode: String? = null,
)

@Serializable
data class TimetableDay(
    val date: LocalDate,
    val dayName: String,
    val slots: List<TimetableSlot> = emptyList(),
)

@Serializable
data class TimetableWeek(
    val weekNumber: Int? = null,
    val prevWeek: Int? = null,
    val nextWeek: Int? = null,
    val days: List<TimetableDay> = emptyList(),
    val students: List<Student> = emptyList(),
    val accountName: String? = null,
)

@Serializable
data class Student(
    val name: String,
    val active: Boolean,
    /** data-href of the Profile Switcher button; null for the active child. */
    val switchUrl: String? = null,
)

@Serializable
data class CalendarEvent(
    val id: String,
    val date: LocalDate,
    val title: String,
    val kind: EventKind = EventKind.Event,
)

@Serializable
data class CalendarMonth(
    val year: Int,
    val month: Int,
    val events: List<CalendarEvent> = emptyList(),
    val prevMonth: MonthRef? = null,
    val nextMonth: MonthRef? = null,
) {
    /** The holiday event the portal typed onto [date], if any. */
    fun holidayOn(date: LocalDate): CalendarEvent? =
        events.firstOrNull { it.date == date && it.kind == EventKind.Holiday }
}

@Serializable
data class MonthRef(val year: Int, val month: Int)

@Serializable
enum class EventKind { Event, Holiday, Assessment, Other }

@Serializable
data class NceaYearSummary(
    val year: Int,
    val achieved: Int = 0,
    val merit: Int = 0,
    val excellence: Int = 0,
    val notAchieved: Int = 0,
    val totalCredits: Int = 0,
    val totalAttempted: Int = 0,
)

/** Single-letter portal grade code (the kbd badge on the results page). */
@Serializable
data class NceaStandard(
    val id: String,
    val name: String,
    val credits: Int = 0,
    val result: String = "",
    /** Single-letter portal grade code (the kbd badge on the results page). */
    val grade: String? = null,
)

/**
 * One section of the official results page: an NCEA level ("NCEA Level: 1") or the
 * school's own assessments, each holding class/topic groups of standards.
 */
@Serializable
data class NceaResultSection(
    val level: String,
    /** Credits the level section earned; school-assessment sections have none. */
    val creditsEarned: Int? = null,
    val groups: List<NceaResultGroup> = emptyList(),
)

@Serializable
data class NceaResultGroup(
    val name: String,
    val standards: List<NceaStandard> = emptyList(),
)

@Serializable
data class Task(
    val id: String,
    val title: String,
    val due: LocalDate? = null,
    val notes: String? = null,
    val done: Boolean = false,
)

@Serializable
enum class ProviderType { KAMAR_WS, PUBLIC_FEED, PORTAL_ONLY }

/** Session cookies captured from a real portal login (WebView/Custom Tab). */
@Serializable
data class CookieSession(
    val cookies: Map<String, String>,
)

/** A classic KAMAR web-services session. */
@Serializable
data class PortalSession(
    val key: String,
    val logonLevel: Int? = null,
    val studentId: String? = null,
)

/**
 * One portal login saved on this device: its captured session and whether it has
 * expired (a "sign in again" revives it in place). Several can live side by side.
 */
@Serializable
data class PortalAccount(
    val id: String,
    val name: String,
    val cookies: CookieSession,
    val expired: Boolean = false,
)

@Serializable
data class PortalAccountList(
    val accounts: List<PortalAccount> = emptyList(),
    val activeId: String? = null,
)

@Serializable
enum class UserRole { STUDENT, PARENT }

@Serializable
data class UserProfile(
    val role: UserRole,
    val displayName: String = "",
)

/** One period's attendance code (JULOP letter) for a day. */
@Serializable
data class PeriodAttendance(
    val period: String,
    val code: String,
)

@Serializable
data class AttendanceDay(
    val date: LocalDate,
    val periods: List<PeriodAttendance> = emptyList(),
)

/**
 * One block of a generically rendered portal page, in document order: headings,
 * plain text, download-style links and tables. This is how pages without a
 * purpose-built parser (reports, finances, medical details, …) render natively.
 */
sealed interface PortalBlock {
    data class Heading(val text: String) : PortalBlock
    data class Text(val text: String) : PortalBlock
    data class Link(val text: String, val href: String) : PortalBlock
    data class Table(
        val headers: List<String> = emptyList(),
        val rows: List<List<PortalCell>> = emptyList(),
    ) : PortalBlock
}

data class PortalCell(val text: String, val href: String? = null)

/**
 * The portal's absence-reporting form, captured from the live page: the CSRF field
 * is session-bound (its very name changes), so the form must be fetched before every
 * submission and posted back with those exact fields.
 */
data class AbsenceForm(
    val action: String,
    val csrfName: String,
    val csrfValue: String,
    /** (value, label) radio choices: yesterday / today / tomorrow. */
    val days: List<Pair<String, String>> = emptyList(),
    /** The day the portal pre-selects. */
    val defaultDay: String? = null,
    val types: List<AbsenceTypeOption> = emptyList(),
)

data class AbsenceTypeOption(
    val value: String,
    val label: String,
    /** The per-type instruction shown under the type selector on the portal. */
    val helper: String = "",
)

/** How the app picks its light/dark palette. */
@Serializable
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * User choices, kept in the ordinary KV store so they ride along in export
 * bundles (unlike credentials, which never leave the secure store). Enum names
 * are stored verbatim; readers tolerate unknown values by falling back.
 */
@Serializable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** Follow the wallpaper palette on Android 12+; off uses the baseline above. */
    val dynamicColor: Boolean = true,
    /** Screen.Screen name the shell opens on after boot. */
    val startScreen: String = "Dashboard",
    /** The reminder worker's digest notifications (session keep-alive always runs). */
    val remindersEnabled: Boolean = true,
    val showTasksCard: Boolean = true,
    val showNoticesCard: Boolean = true,
    val showPortalCard: Boolean = true,
)

/**
 * A portal page's form, parsed generically: sections (split by in-form headings,
 * e.g. one per data-sharing service) holding fields in document order. Hidden
 * fields ride along untouched, so submission replays what the browser would send.
 */
data class PortalForm(
    val action: String,
    val enctype: String? = null,
    /** The session-bound CSRF field name, for telling acceptance from a re-render. */
    val csrfName: String = "",
    val submitLabel: String = "Submit",
    val sections: List<FormSection> = emptyList(),
)

data class FormSection(
    val heading: String = "",
    val fields: List<FormField> = emptyList(),
)

sealed interface FormField {
    data class Hidden(override val name: String, val value: String) : FormField
    data class Text(override val name: String, val label: String, val initial: String = "") : FormField
    data class Password(override val name: String, val label: String) : FormField
    data class Textarea(override val name: String, val label: String, val initial: String = "") : FormField
    data class Select(
        override val name: String,
        val label: String,
        val options: List<Pair<String, String>>,
        val selected: String = "",
    ) : FormField
    data class RadioGroup(
        override val name: String,
        val label: String = "",
        val options: List<Pair<String, String>>,
        val selected: String? = null,
    ) : FormField
    data class Checkbox(
        override val name: String,
        val label: String,
        val value: String = "on",
        val checked: Boolean = false,
    ) : FormField

    /** The field name carries the value in submissions and the UI state map. */
    val name: String
}

/** A portal page split at its form: content before it, and the form itself. */
data class PortalFormPage(
    val intro: List<PortalBlock> = emptyList(),
    val form: PortalForm? = null,
)

/**
 * The next day after [today] that actually has classes, from the loaded weeks.
 * Weekends and holidays fall out naturally: those days carry no slots. Null when
 * the loaded data holds no future class day (say, the last week of term).
 */
fun nextSchoolDay(days: List<TimetableDay>, today: LocalDate): TimetableDay? =
    days.filter { it.date > today && it.slots.isNotEmpty() }.minByOrNull { it.date }

/**
 * The next class slot at or after [nowMinutes] (minutes since midnight on
 * [today]): today's remaining slots first, then later days in order. Slots with
 * unparsable start times sort last within their day. Null when the week holds
 * nothing upcoming. Pure, so the reminder scheduler and the tests share it.
 */
fun nextClassSlot(
    week: TimetableWeek?,
    today: LocalDate,
    nowMinutes: Int,
): Pair<LocalDate, TimetableSlot>? {
    fun minutesOf(hhmm: String?): Int {
        if (hhmm == null) return Int.MAX_VALUE
        val parts = hhmm.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: return Int.MAX_VALUE
        val m = parts.getOrNull(1)?.toIntOrNull() ?: return Int.MAX_VALUE
        return h * 60 + m
    }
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
