package org.eu.blake7.dayline.core.provider.kiwi

import io.ktor.client.HttpClient
import io.ktor.client.request.cookie
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import org.eu.blake7.dayline.core.model.CalendarMonth
import org.eu.blake7.dayline.core.model.CookieSession
import org.eu.blake7.dayline.core.model.NceaResultSection
import org.eu.blake7.dayline.core.model.NceaYearSummary
import org.eu.blake7.dayline.core.model.School
import org.eu.blake7.dayline.core.model.TimetableWeek

/** The captured portal cookies no longer work; the app must run the login again. */
class SessionExpiredException(message: String = "Portal session expired") : Exception(message)

/**
 * Authenticated client for school.kiwi hosted portals (KAMAR's newer web portal).
 * There is no JSON API: pages are server-rendered HTML, parsed with the documented
 * CSS-class structure. The session is the cookie pair captured from a real login
 * (WebView/Custom Tab), because the login form sits behind Cloudflare Turnstile and
 * cannot be driven over plain HTTP.
 *
 * Verified against a live student session, December 2026. See ARCHITECTURE.md for the
 * full endpoint table.
 */
class KiwiSessionClient(private val http: HttpClient) {

    /** The week's timetable and attendance, one page. [weekNumber] null = current. */
    suspend fun attendanceWeek(school: School, session: CookieSession, weekNumber: Int? = null): TimetableWeek {
        val url = if (weekNumber == null) {
            school.portalUrl.trimEnd('/') + "/attendance"
        } else {
            school.portalUrl.trimEnd('/') + "/attendance/week/$weekNumber"
        }
        return parseAttendancePage(fetch(school, session, url))
    }

    /** NCEA credit counts per year from the results summary page. */
    suspend fun nceaSummary(school: School, session: CookieSession): List<NceaYearSummary> =
        parseNceaSummary(fetch(school, session, school.portalUrl.trimEnd('/') + "/results_summary"))

    /**
     * Make [studentUrl] the session's active child: a plain GET of the Profile
     * Switcher's data-href (verified live, December 2026). Refetch week/NCEA after.
     */
    suspend fun switchStudent(school: School, session: CookieSession, studentUrl: String) {
        fetch(school, session, studentUrl)
    }

    /** Best-effort server-side logout of one account's session. */
    suspend fun logout(school: School, session: CookieSession) {
        fetch(school, session, school.portalUrl.trimEnd('/') + "/auth/logout")
    }

    /** One month of the school calendar. [month] is 1-12. */
    suspend fun calendarMonth(
        school: School,
        session: CookieSession,
        year: Int,
        month: Int,
    ): CalendarMonth =
        parseCalendarMonth(
            fetch(school, session, "${school.portalUrl.trimEnd('/')}/calendar/month/$year/$month"),
            year,
            month,
        )

    /** Official results: NCEA levels and school assessments with per-standard grades. */
    suspend fun resultsList(school: School, session: CookieSession): List<NceaResultSection> =
        parseResultsList(fetch(school, session, school.portalUrl.trimEnd('/') + "/results_list"))

    /** The student's own details page (NSN, names, dates) as label/value pairs. */
    suspend fun studentDetails(school: School, session: CookieSession): List<Pair<String, String>> =
        parseStudentDetails(fetch(school, session, school.portalUrl.trimEnd('/') + "/student_details"))

    private suspend fun fetch(school: School, session: CookieSession, url: String): String {
        val response = http.get(url) {
            session.cookies.forEach { (name, value) -> cookie(name, value) }
            header("User-Agent", BROWSER_UA)
            header("Referer", school.portalUrl.trimEnd('/') + "/")
        }
        val body = response.bodyAsText()
        println("Dayline fetch ${url.substringAfterLast('/')} -> ${response.status.value}, ${body.length} bytes")
        if (body.contains("/auth/login/token")) {
            // The page served is the public one; the session is gone.
            throw SessionExpiredException()
        }
        return body
    }

    companion object {
        /** Match the browser the login happened in; some WAFs bind sessions to it. */
        const val BROWSER_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36"
    }
}

/** "8:45am"/"2:00pm" → minutes since midnight (525 / 840). Null when unparsable. */
internal fun parseAmPmMinutes(raw: String): Int? {
    val m = Regex("(\\d{1,2}):(\\d{2})\\s*([ap]m)", RegexOption.IGNORE_CASE).find(raw.trim()) ?: return null
    var hour = m.groupValues[1].toInt()
    val minute = m.groupValues[2].toInt()
    val pm = m.groupValues[3].lowercase() == "pm"
    if (hour !in 1..12 || minute !in 0..59) return null
    if (pm && hour != 12) hour += 12
    if (!pm && hour == 12) hour = 0
    return hour * 60 + minute
}
