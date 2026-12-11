package org.eu.blake7.dayline.core.provider.kiwi

import io.ktor.client.HttpClient
import io.ktor.client.request.cookie
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.http.Parameters
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import org.eu.blake7.dayline.core.model.AbsenceForm
import org.eu.blake7.dayline.core.model.CalendarMonth
import org.eu.blake7.dayline.core.model.FormField
import org.eu.blake7.dayline.core.model.CookieSession
import org.eu.blake7.dayline.core.model.NceaResultSection
import org.eu.blake7.dayline.core.model.NceaYearSummary
import org.eu.blake7.dayline.core.model.PortalBlock
import org.eu.blake7.dayline.core.model.PortalCell
import org.eu.blake7.dayline.core.model.PortalForm
import org.eu.blake7.dayline.core.model.PortalFormPage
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

    /** Any portal page as ordered native blocks (headings, text, tables, links). */
    suspend fun portalBlocks(school: School, session: CookieSession, path: String): List<PortalBlock> =
        resolveLinks(parsePortalBlocks(fetch(school, session, school.portalUrl.trimEnd('/') + path)), school.portalUrl)

    /** A portal page split at its form: intro blocks plus the generic native form. */
    suspend fun portalFormPage(school: School, session: CookieSession, path: String): PortalFormPage {
        val base = school.portalUrl.trimEnd('/')
        val page = parsePortalFormPage(fetch(school, session, base + path))
        val form = page.form?.let { it.copy(action = resolveUrl(it.action, base)) }
        return PortalFormPage(resolveLinks(page.intro, base), form)
    }

    /**
     * Replay the portal form exactly as a browser would: hidden fields in place,
     * chosen radios and checkboxes, in document order, encoded per the form's own
     * enctype. True when the response no longer carries the form's CSRF field
     * (accepted and redirected) or shows a success banner; a re-rendered form
     * means the portal rejected the values.
     */
    suspend fun submitPortalForm(
        school: School,
        session: CookieSession,
        form: PortalForm,
        values: Map<String, String>,
    ): Boolean {
        val pairs = mutableListOf<Pair<String, String>>()
        form.sections.forEach { section ->
            section.fields.forEach { field ->
                when (field) {
                    is FormField.Hidden -> pairs.add(field.name to field.value)
                    is FormField.Text -> pairs.add(field.name to (values[field.name] ?: field.initial))
                    is FormField.Password -> pairs.add(field.name to (values[field.name] ?: ""))
                    is FormField.Textarea -> pairs.add(field.name to (values[field.name] ?: field.initial))
                    is FormField.Select -> pairs.add(field.name to (values[field.name] ?: field.selected))
                    is FormField.RadioGroup -> values[field.name]?.takeIf { it.isNotEmpty() }
                        ?.let { pairs.add(field.name to it) }
                    is FormField.Checkbox -> if (values[field.name] == "true") pairs.add(field.name to field.value)
                }
            }
        }
        val response = http.post(form.action) {
            session.cookies.forEach { (n, v) -> cookie(n, v) }
            header("User-Agent", BROWSER_UA)
            header("Referer", school.portalUrl.trimEnd('/') + "/")
            if (form.enctype?.contains("multipart", ignoreCase = true) == true) {
                setBody(MultiPartFormDataContent(formData { pairs.forEach { (k, v) -> append(k, v) } }))
            } else {
                setBody(FormDataContent(Parameters.build { pairs.forEach { (k, v) -> append(k, v) } }))
            }
        }
        val body = response.bodyAsText()
        if (body.contains("/auth/login/token")) throw SessionExpiredException()
        return body.contains("alert-success", ignoreCase = true) ||
            (form.csrfName.isNotEmpty() && !body.contains(form.csrfName))
    }

    /** The absence-reporting form, captured fresh before every submission. */
    suspend fun absenceForm(school: School, session: CookieSession): AbsenceForm =
        parseAbsenceForm(fetch(school, session, school.portalUrl.trimEnd('/') + "/absence_report"))
            ?: throw SessionExpiredException("Could not read the absence form")

    /**
     * Submit the absence report with the exact fields the captured form carried
     * (multipart, as the portal's form declares). True when the portal's response
     * no longer contains the form, i.e. it accepted the report.
     */
    suspend fun submitAbsence(
        school: School,
        session: CookieSession,
        form: AbsenceForm,
        day: String,
        type: String,
        reason: String,
        name: String,
    ): Boolean {
        val response = http.post(form.action) {
            session.cookies.forEach { (n, v) -> cookie(n, v) }
            header("User-Agent", BROWSER_UA)
            header("Referer", school.portalUrl.trimEnd('/') + "/")
            setBody(MultiPartFormDataContent(formData {
                append(form.csrfName, form.csrfValue)
                append("absence_day", day)
                append("absence_type", type)
                append("absence_reason", reason)
                append("absence_name", name)
            }))
        }
        val body = response.bodyAsText()
        return body.contains("alert-success", ignoreCase = true) || !body.contains("absence_reason")
    }

    /** A portal document (school report PDF) as raw bytes, session included. */
    suspend fun documentBytes(school: School, session: CookieSession, href: String): ByteArray =
        http.get(href) {
            session.cookies.forEach { (n, v) -> cookie(n, v) }
            header("User-Agent", BROWSER_UA)
        }.bodyAsBytes()

    /** The full results history (every year, every standard). */
    suspend fun allResults(school: School, session: CookieSession): List<NceaResultSection> =
        parseResultsList(fetch(school, session, school.portalUrl.trimEnd('/') + "/results_all"))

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

    private fun resolveUrl(url: String, baseUrl: String): String = when {
        url.isEmpty() -> baseUrl.trimEnd('/') + "/"
        url.startsWith("http://") || url.startsWith("https://") -> url
        url.startsWith("/") -> baseUrl.trimEnd('/') + url
        else -> baseUrl.trimEnd('/') + "/" + url
    }

    /** Root-relative links (report downloads) become absolute against the portal. */
    private fun resolveLinks(blocks: List<PortalBlock>, baseUrl: String): List<PortalBlock> =
        blocks.map { block ->
            when (block) {
                is PortalBlock.Link ->
                    if (block.href.startsWith("/")) PortalBlock.Link(block.text, baseUrl.trimEnd('/') + block.href) else block
                is PortalBlock.Table -> PortalBlock.Table(
                    block.headers,
                    block.rows.map { row ->
                        row.map { cell ->
                            if (cell.href?.startsWith("/") == true) PortalCell(cell.text, baseUrl.trimEnd('/') + cell.href) else cell
                        }
                    },
                )
                else -> block
            }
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
