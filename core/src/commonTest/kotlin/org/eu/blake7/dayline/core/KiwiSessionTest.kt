package org.eu.blake7.dayline.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.eu.blake7.dayline.core.model.AttendanceSummary
import org.eu.blake7.dayline.core.model.CalendarEvent
import org.eu.blake7.dayline.core.model.CalendarMonth
import org.eu.blake7.dayline.core.model.CookieSession
import org.eu.blake7.dayline.core.model.EventKind
import org.eu.blake7.dayline.core.model.MonthRef
import org.eu.blake7.dayline.core.model.PortalAccount
import org.eu.blake7.dayline.core.model.PortalAccountList
import org.eu.blake7.dayline.core.model.ProviderType
import org.eu.blake7.dayline.core.model.School
import org.eu.blake7.dayline.core.model.Student
import org.eu.blake7.dayline.core.model.TimetableDay
import org.eu.blake7.dayline.core.model.TimetableSlot
import org.eu.blake7.dayline.core.model.TimetableWeek
import org.eu.blake7.dayline.core.model.julopLabel
import org.eu.blake7.dayline.core.model.nextClassSlot
import org.eu.blake7.dayline.core.model.nextSchoolDay
import org.eu.blake7.dayline.core.provider.kiwi.KiwiSessionClient
import org.eu.blake7.dayline.core.provider.kiwi.SessionExpiredException
import org.eu.blake7.dayline.core.provider.kiwi.SessionKeepAlive
import org.eu.blake7.dayline.core.provider.kiwi.parseAccountName
import org.eu.blake7.dayline.core.provider.kiwi.parseAmPmMinutes
import org.eu.blake7.dayline.core.provider.kiwi.parseAttendancePage
import org.eu.blake7.dayline.core.provider.kiwi.parseCalendarMonth
import org.eu.blake7.dayline.core.provider.kiwi.parseAbsenceForm
import org.eu.blake7.dayline.core.provider.kiwi.parsePortalFormPage
import org.eu.blake7.dayline.core.provider.kiwi.parseNceaSummary
import org.eu.blake7.dayline.core.provider.kiwi.parsePortalBlocks
import org.eu.blake7.dayline.core.provider.kiwi.parseResultsList
import org.eu.blake7.dayline.core.provider.kiwi.parseStudentDetails
import org.eu.blake7.dayline.core.provider.kiwi.parseStudents
import org.eu.blake7.dayline.core.provider.Xml
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertTrue
import kotlin.test.fail

/** Mirrors the markup structure verified against the live Freyberg portal,
 *  including the lowercase doctype the real pages carry. */
private const val ATTENDANCE_HTML = """<!doctype html>
<html><head><title>Attendance</title>
<script>if (a < b) { render("<div>fake</div>"); }</script>
</head><body><div class="container">
<a href="https://freyberg.school.kiwi/attendance/week/38">prev</a>
<a href="https://freyberg.school.kiwi/attendance/week/39">this</a>
<span>← Monday 23/11/2026 Week 39</span>
<div class="tt-day-2026-11-30 tt-day-wrap not-today">
  <div class="calendar-day sk_border">
    <div class="d-flex align-items-top justify-content-between">
      <h6>wā ārahi</h6>
      <small class="text-muted">8:45am</small>
    </div>
    <div class="d-flex align-items-center justify-content-between">
      <strong class="b-block text-center">10TKC</strong>
      <div class="h-100"><div class="attendance-icon bg-success">P</div></div>
    </div>
    <div class="d-flex align-items-center justify-content-between">
      <small>&nbsp;</small><small>H4</small>
    </div>
  </div>
  <div class="calendar-day non-period sk_border">
    <h6>Interval</h6><small class="text-muted">11:00am</small>
  </div>
  <div class="calendar-day sk_border">
    <div class="d-flex align-items-top justify-content-between">
      <h6>Period 1</h6>
      <small class="text-muted">9:00am</small>
    </div>
    <div class="d-flex align-items-center justify-content-between">
      <strong class="b-block text-center">10PD</strong>
      <div class="h-100"><div class="attendance-icon bg-warning">L</div></div>
    </div>
    <div class="d-flex align-items-center justify-content-between">
      <small>Mr Blake</small><small>F7</small>
    </div>
  </div>
</div>
<div class="tt-day-2026-11-30"><div>
  <h6 class="calendar-dayname">Monday - Day 1</h6>
  <small class="calendar-date">30 Nov 2026</small>
</div></div>
</div></body></html>"""

private const val NCEA_HTML = """<html><body>
<h4>NCEA Credit Summary</h4>
<table>
<tr><th>Year Sat</th><th>NA</th><th>A</th><th>M</th><th>E</th><th>Total Credits</th><th>Total Attempted</th></tr>
<tr><th>2026</th><td>0</td><td>10</td><td>0</td><td>0</td><td>10</td><td>10</td></tr>
<tr><th>2025</th><td>0</td><td>0</td><td>0</td><td>0</td><td>0</td><td>0</td></tr>
</table>
<table><tr><th>Year</th><th>Achievement</th></tr><tr><td>2026</td><td>NCEA Level 1</td></tr></table>
</body></html>"""

/** Results page, structure captured from a live caregiver page (December 2026). */
private const val RESULTS_HTML = """<html><body>
<table class="table sk_table"><tbody>
<tr>
<th class="results-section-level sk_thead_cell">NCEA Level: 1</th>
<th colspan="2" class="results-section-header sk_thead_cell">10 credits earned</th>
</tr>
<tr class="sk_thead"><th>Other</th><td colspan="2"></td></tr>
<tr><td class="result_title" valign="top"><kbd>A</kbd> <b>US 32406 - Apply mathematics and statistics</b></td><td class="result result-credits" width="120">10 credits</td><td class="result result-value" width="400">Achieved</td></tr>
<tr>
<th class="results-section-level sk_thead_cell">School Assessments</th>
<th colspan="2" class="results-section-header sk_thead_cell">0 credits earned</th>
</tr>
<tr class="sk_thead"><th>10CM</th><td colspan="2"></td></tr>
<tr><td class="result_title" valign="top"><kbd>N</kbd> <b>Programming Outcome</b></td><td class="result result-credits">3 credits</td><td class="result result-value">Not Achieved</td></tr>
<tr><td class="result_title" valign="top"><kbd>G</kbd> <b>Reading Assessments Year 10</b></td><td class="result result-credits">0 credits</td><td class="result result-value">Mid YearConsolidatingEnd YearEmerging</td></tr>
</tbody></table>
</body></html>"""

private const val LOGIN_PAGE_HTML = """<html><body>
<form action="https://freyberg.school.kiwi/auth/login/token" method="post"></form>
</body></html>"""

/** Month grid, structure captured from a live caregiver page (December 2026). */
private const val CALENDAR_HTML = """<html><body><table>
<tr>
<td class="other-month sk_text p-1 text-muted"><div class="calendar-day">29</div></td>
<td class="sk_border p-1" width="14%"><div class="calendar-day sk_border"><div class="calendar-date">1</div></div></td>
<td class="sk_heading p-1" width="14%"><div class="calendar-day sk_border"><div class="calendar-date highlight">2</div></div></td>
<td class="sk_border p-1" width="14%"><div class="calendar-day sk_border"><div class="calendar-date">3</div><div class="calendar-events"><a href="#event565512/03/2026" title="Teacher Only Day" data-calendar-item-type="event" class="badge calendar-amazon">Teacher Only Day</a></div></div></td>
<td class="sk_border p-1" width="14%"><div class="calendar-day sk_border"><div class="calendar-date">9</div><div class="calendar-events"><a href="#event6654" title="Science Assessment" data-calendar-item-type="event" class="badge calendar-black">Science Assessment</a><a href="#event6724" title="Board Meeting" data-calendar-item-type="event" class="badge calendar-black">Board Meeting</a></div></div></td>
</tr>
<tr><td colspan="5"><a href="https://freyberg.school.kiwi/calendar/month/2026/11">prev</a><a href="https://freyberg.school.kiwi/calendar/month/2027/01">next</a></td></tr>
</table></body></html>"""

/** The account menu's Profile Switcher, structure captured from a live caregiver page. */
private const val SWITCHER_HTML = """<html><body>
<div class="collapse nav-menu sk_nav" id="user-menu">
  <div class="dropdown-header sk_nav_text">
    <strong class="d-block">Caregiver Name</strong>
    <small class="d-block">caregiverlogin</small>
    <small class="d-block">Caregiver Account</small>
  </div>
  <a href="https://freyberg.school.kiwi/auth/logout" class="sk_nav_text nav-link">Logout</a>
  <div class="dropdown-header sk_nav_text">Profile Switcher</div>
  <button type="button" data-href="https://freyberg.school.kiwi/auth/sibling/aaa"
      class="btn btn-link sk_nav_text dropdown-item active disabled">Alex</button>
  <button type="button"
      data-href="https://freyberg.school.kiwi/auth/sibling/bbb/ccc"
      class="btn btn-link sk_nav_text dropdown-item toggle-switch-login no-auth-required">Sam</button>
</div>
</body></html>"""

private fun testSchool() = School(
    id = "freyberg.school.kiwi",
    name = "Freyberg High School",
    portalUrl = "https://freyberg.school.kiwi",
    providerType = ProviderType.PUBLIC_FEED,
)

class KiwiSessionTest {

    @Test
    fun attendanceParsing() {
        val week = parseAttendancePage(ATTENDANCE_HTML)
        assertEquals(39, week.weekNumber)
        assertEquals(38, week.prevWeek)
        assertNull(week.nextWeek)
        assertEquals(1, week.days.size)

        val day = week.days.first()
        assertEquals("2026-11-30".let { kotlinx.datetime.LocalDate(2026, 11, 30) }, day.date)
        assertEquals("Monday - Day 1", day.dayName)
        // Interval (non-period) is dropped; two class periods remain.
        assertEquals(2, day.slots.size)

        val first = day.slots[0]
        assertEquals("wā ārahi", first.period)
        assertEquals("08:45", first.startTime)
        assertEquals("10TKC", first.subject)
        assertEquals("H4", first.room)
        assertNull(first.teacher)
        assertEquals("P", first.attendanceCode)

        val second = day.slots[1]
        assertEquals("09:00", second.startTime)
        assertEquals("10PD", second.subject)
        assertEquals("Mr Blake", second.teacher)
        assertEquals("F7", second.room)
        assertEquals("L", second.attendanceCode)
    }

    @Test
    fun amPmTimeParsing() {
        assertEquals(525, parseAmPmMinutes("8:45am"))
        assertEquals(840, parseAmPmMinutes("2:00pm"))
        assertEquals(720, parseAmPmMinutes("12:00pm"))
        assertEquals(0, parseAmPmMinutes("12:00am"))
        assertNull(parseAmPmMinutes("junk"))
        assertNull(parseAmPmMinutes("9:00"))
    }

    @Test
    fun nceaSummaryParsing() {
        val summary = parseNceaSummary(NCEA_HTML)
        assertEquals(2, summary.size)
        val y2026 = summary.first { it.year == 2026 }
        assertEquals(0, y2026.notAchieved)
        assertEquals(10, y2026.achieved)
        assertEquals(0, y2026.merit)
        assertEquals(0, y2026.excellence)
        assertEquals(10, y2026.totalCredits)
        assertEquals(10, y2026.totalAttempted)
    }

    @Test
    fun attendanceSummariesAddUp() {
        val week = parseAttendancePage(ATTENDANCE_HTML) // 1 P, 1 L
        val total = AttendanceSummary.ofWeek(week) + AttendanceSummary.ofWeek(week)
        assertEquals(2, total.present)
        assertEquals(2, total.late)
        assertEquals(4, total.marked)
        assertEquals(4, total.periods)
    }

    @Test
    fun attendancePercentCountsPresentAndLate() {
        // Present+late over marked; unmarked excluded from both sides.
        assertEquals(100.0, AttendanceSummary(present = 3, unmarked = 5).attendancePercent!!, 0.001)
        assertEquals(75.0, AttendanceSummary(present = 2, late = 1, justified = 1).attendancePercent!!, 0.001)
        assertEquals(0.0, AttendanceSummary(unjustified = 2).attendancePercent!!, 0.001)
        assertEquals(null, AttendanceSummary(unmarked = 3).attendancePercent)
    }

    @Test
    fun attendanceSummaryCountsJulopCodes() {
        val summary = AttendanceSummary.ofWeek(parseAttendancePage(ATTENDANCE_HTML))
        assertEquals(1, summary.present)
        assertEquals(1, summary.late)
        assertEquals(0, summary.unjustified)
        assertEquals(2, summary.marked)
        assertEquals(2, summary.periods)
    }

    @Test
    fun absenceFormParsing() {
        val html = """<html><body><form action="https://freyberg.school.kiwi/absence_report" enctype="multipart/form-data" method="post">
<input type="hidden" name="sk336875ea58dc9067ed5e854907f5beb7" value="9968b2ab749cceca931f50a592534210">
<div class="absence-day"><div class="form-label">This absence is for:</div>
<input type="radio" id="absence_day_yesterday" name="absence_day" value="yesterday">
<label for="absence_day_yesterday">Yesterday</label>
<input type="radio" id="absence_day_today" name="absence_day" value="today">
<label for="absence_day_today">Today</label>
<input type="radio" id="absence_day_tomorrow" name="absence_day" value="tomorrow" checked="">
<label for="absence_day_tomorrow">Tomorrow</label></div>
<select name="absence_type" required="">
<option></option>
<option value="L" data-target=".absence-type-response-a">Late</option>
<option value="M" data-target=".absence-type-response-b">Illness/Medical</option>
</select>
<div class="absence-type-response absence-type-response-a"><h5>Late</h5><div>Please state the reason why Blake will be late.</div></div>
<div class="absence-type-response absence-type-response-b"><h5>Illness/Medical</h5><div>Please state the illness Blake is experiencing.</div></div>
<textarea name="absence_reason" required=""></textarea>
<input type="text" name="absence_name" required="">
</form></body></html>"""
        val form = parseAbsenceForm(html) ?: fail("form not parsed")
        assertEquals("https://freyberg.school.kiwi/absence_report", form.action)
        assertEquals("sk336875ea58dc9067ed5e854907f5beb7", form.csrfName)
        assertEquals("9968b2ab749cceca931f50a592534210", form.csrfValue)
        assertEquals("tomorrow", form.defaultDay)
        assertEquals(listOf("yesterday", "today", "tomorrow"), form.days.map { it.first })
        assertEquals(2, form.types.size)
        assertEquals("Late", form.types[0].label)
        assertEquals("Please state the reason why Blake will be late.", form.types[0].helper)
        assertEquals("Please state the illness Blake is experiencing.", form.types[1].helper)
    }

    @Test
    fun portalBlocksParsing() {
        val html = """<html><body><main>
<h2>Required Payments</h2>
<table><tr><th>Charge</th><th>Amount</th></tr>
<tr><td>Stationery</td><td>$15.00</td></tr></table>
<p>A note from the school.</p>
<div><span>Junior Report 07/12/2026</span><a href="/reports/download/abc.pdf">Download</a></div>
</main></body></html>"""
        val blocks = parsePortalBlocks(html)
        assertTrue(blocks[0] is org.eu.blake7.dayline.core.model.PortalBlock.Heading)
        val table = blocks[1] as org.eu.blake7.dayline.core.model.PortalBlock.Table
        assertEquals(listOf("Charge", "Amount"), table.headers)
        assertEquals("Stationery", table.rows[0][0].text)
        assertTrue(blocks[2] is org.eu.blake7.dayline.core.model.PortalBlock.Text)
        // The report title is a span (its own text block); the link follows it.
        assertTrue(blocks[3] is org.eu.blake7.dayline.core.model.PortalBlock.Text)
        val link = blocks[4] as org.eu.blake7.dayline.core.model.PortalBlock.Link
        assertEquals("Download", link.text)
        assertEquals("/reports/download/abc.pdf", link.href)
    }

    @Test
    fun changePasswordFormParsing() {
        val html = """<html><body><main>
<p>Your Password must be 16 characters long or more.</p>
<form action="https://freyberg.school.kiwi/details/change_password" method="post">
<input type="hidden" name="sk97484f2740057c4b7b89bd55ecde9b4d" value="594aa62d405c7655293013c6e58cab3f">
<div><label>Current Password *</label><input type="password" name="currentPassword"></div>
<div><label>New Password *</label><input type="password" name="newPassword"></div>
<div><label>Confirm Password *</label><input type="password" name="confirmPassword"></div>
<button type="submit">Update Password</button>
</form></main></body></html>"""
        val page = parsePortalFormPage(html)
        val form = page.form ?: fail("form not parsed")
        assertEquals("https://freyberg.school.kiwi/details/change_password", form.action)
        assertEquals("sk97484f2740057c4b7b89bd55ecde9b4d", form.csrfName)
        assertEquals("Update Password", form.submitLabel)
        assertTrue(page.intro.any { it is org.eu.blake7.dayline.core.model.PortalBlock.Text })
        val fields = form.sections.flatMap { it.fields }
        assertEquals(4, fields.size)
        assertTrue(fields[0] is org.eu.blake7.dayline.core.model.FormField.Hidden)
        assertTrue(fields[1] is org.eu.blake7.dayline.core.model.FormField.Password)
        assertEquals("currentPassword", fields[1].name)
        assertEquals("newPassword", fields[2].name)
        assertEquals("confirmPassword", fields[3].name)
    }

    @Test
    fun dataSharingFormParsing() {
        val html = """<html><body><main>
<form action="https://freyberg.school.kiwi/details/data_sharing" method="post">
<input type="hidden" name="sk97484f2740057c4b7b89bd55ecde9b4d" value="594aa62d405c7655293013c6e58cab3f">
<input type="hidden" name="action" value="update">
<h3>Wonde</h3>
<input type="hidden" name="data_sharing[999][id]" value="108">
<input type="hidden" name="data_sharing[999][Share_Details]" value="0">
<input type="radio" name="data_sharing[999][Share_Details]" id="default_details_send_all" value="1">
<input type="radio" name="data_sharing[999][Share_Details]" id="default_details_send_required" value="2" checked="">
<input type="radio" name="data_sharing[999][Share_Details]" id="default_details_dont_send" value="0">
<button type="submit">Save Changes</button>
</form></main></body></html>"""
        val page = parsePortalFormPage(html)
        val form = page.form ?: fail("form not parsed")
        assertEquals("Save Changes", form.submitLabel)
        // CSRF + action sit in a heading-less first section; Wonde is the second.
        val wonde = form.sections.first { it.heading == "Wonde" }
        val fields = wonde.fields
        val group = fields.filterIsInstance<org.eu.blake7.dayline.core.model.FormField.RadioGroup>().single()
        assertEquals("data_sharing[999][Share_Details]", group.name)
        assertEquals("Details", group.label)
        assertEquals(listOf("1", "2", "0"), group.options.map { it.first })
        assertEquals(listOf("Send All", "Send Required Only", "Don't Send"), group.options.map { it.second })
        assertEquals("2", group.selected)
        assertEquals("108", (fields[0] as org.eu.blake7.dayline.core.model.FormField.Hidden).value)
    }

    @Test
    fun formlessPageFallsBackToBlocks() {
        val html = """<html><body><main>
<h2>Course Selection</h2>
<p>There are currently no Course Selection Programmes available.</p>
</main></body></html>"""
        val page = parsePortalFormPage(html)
        assertNull(page.form)
        assertTrue(page.intro.isNotEmpty())
    }

    @Test
    fun modalSwitchFormIsNotThePageForm() {
        // Every portal page carries the child-switch modal form; a page whose only
        // CSRF form is that modal has no form of its own.
        val html = """<html><body><main>
<h2>Course Selection</h2>
<p>There are currently no Course Selection Programmes available.</p>
</main>
<div class="modal fade"><form action="https://freyberg.school.kiwi/" method="POST">
<input type="hidden" name="sk336875ea58dc9067ed5e854907f5beb7" value="abc">
<input type="password" name="horse-goat-pig-f78f53b3dd22c9529c9e06e75ed85dcc">
<button type="submit">Switch</button>
</form></div>
</body></html>"""
        val page = parsePortalFormPage(html)
        assertNull(page.form)
        assertTrue(page.intro.any { it is org.eu.blake7.dayline.core.model.PortalBlock.Text })
    }

    @Test
    fun nextSchoolDaySkipsEmptyDays() {
        fun day(date: String, classes: Int) = TimetableDay(
            date = LocalDate.parse(date),
            dayName = date,
            slots = List(classes) { TimetableSlot(date = LocalDate.parse(date), period = "", subject = "X") },
        )
        val days = listOf(
            day("2026-12-11", 3), // today (Friday)
            day("2026-12-12", 0), // Saturday
            day("2026-12-13", 0), // Sunday
            day("2026-12-14", 2), // Monday
        )
        assertEquals("2026-12-14", nextSchoolDay(days, LocalDate.parse("2026-12-11"))?.date?.toString())
        assertNull(nextSchoolDay(days, LocalDate.parse("2026-12-14")))
        assertNull(nextSchoolDay(emptyList(), LocalDate.parse("2026-12-11")))
    }

    @Test
    fun nextClassSlotFindsUpcoming() {
        fun slot(date: String, time: String, subject: String) =
            TimetableSlot(date = LocalDate.parse(date), period = "", subject = subject, startTime = time)
        fun day(date: String, vararg slots: TimetableSlot) =
            TimetableDay(date = LocalDate.parse(date), dayName = date, slots = slots.toList())
        val week = TimetableWeek(
            days = listOf(
                day("2026-12-11", slot("2026-12-11", "08:45", "Past"), slot("2026-12-11", "15:00", "TodayLater")),
                day("2026-12-14", slot("2026-12-14", "09:00", "MondayFirst")),
            ),
        )
        // 10:00 today: today's later class wins over Monday.
        val morning = nextClassSlot(week, LocalDate.parse("2026-12-11"), 10 * 60)
        assertEquals("TodayLater", morning?.second?.subject)
        // 16:00 today: Monday's first class is next.
        val evening = nextClassSlot(week, LocalDate.parse("2026-12-11"), 16 * 60)
        assertEquals("MondayFirst", evening?.second?.subject)
        assertEquals("2026-12-14", evening?.first?.toString())
        // Past everything: nothing.
        assertNull(nextClassSlot(week, LocalDate.parse("2026-12-14"), 23 * 60))
        assertNull(nextClassSlot(null, LocalDate.parse("2026-12-11"), 0))
    }

    @Test
    fun caregiverDetailTableParsing() {
        val html = """<html><body><main><div class="tab-pane fade show active">
<table class="table sk_table caregiver-table mb-4">
<thead>
<tr class="sk_thead">
<th colspan="2"><b>Residence A Details</b></th>
</tr>
</thead>
<tbody>
<tr class="sk_thead">
<th class="single-border" width="20%"><b>Caregiver Title</b></th>
<td>
Mr &amp; Mrs Carlyon
</td>
</tr>
<tr class="sk_thead">
<th width="20%"><b>Caregiver Salutation</b></th>
<td>
Mr B &amp; Mrs K Carlyon
</td>
</tr>
<tr class="sk_thead">
<th width="20%"><b>Phone (Landline)</b></th>
<td>021 031 4754</td>
</tr>
<tr class="sk_thead">
<th width="20%"><b>Email</b></th>
<td>kaycarlyon@hotmail.com</td>
</tr>
<tr class="sk_thead">
<th width="20%"><b>Physical Address</b></th>
<td>
<div>29 Ihle Street</div>
<div></div>
<div>Terrace End</div>
<div>Palmerston North</div>
<div>4410</div>
<div>
<p class="text-muted">New Zealand</p>
</div>
</td>
</tr>
</tbody>
</table>
</div></main></body></html>"""
        val blocks = parsePortalBlocks(html)
        assertEquals(2, blocks.size)
        assertEquals(
            "Residence A Details",
            (blocks[0] as org.eu.blake7.dayline.core.model.PortalBlock.Heading).text,
        )
        val table = blocks[1] as org.eu.blake7.dayline.core.model.PortalBlock.Table
        assertEquals(5, table.rows.size)
        assertEquals("Caregiver Title", table.rows[0][0].text)
        assertEquals("Mr & Mrs Carlyon", table.rows[0][1].text)
        assertEquals("Mr B & Mrs K Carlyon", table.rows[1][1].text)
        assertEquals("021 031 4754", table.rows[2][1].text)
        // Multi-line address cells keep their line breaks as spaces, not mashups.
        assertEquals(
            "29 Ihle Street Terrace End Palmerston North 4410 New Zealand",
            table.rows[4][1].text,
        )
    }

    @Test
    fun studentDetailsParsing() {
        val html = """<html><body><table>
<tr><th>NSN</th><td>123456789</td></tr>
<tr><th>First name</th><td>Blake</td><td>Carlyon</td></tr>
<tr><td></td><td></td></tr>
<tr><th>Attendance Since</th><td>29 January 2026</td></tr>
</table></body></html>"""
        val details = parseStudentDetails(html)
        assertEquals(3, details.size)
        assertEquals("NSN" to "123456789", details[0])
        assertEquals("First name" to "Blake · Carlyon", details[1])
        assertEquals("Attendance Since" to "29 January 2026", details[2])
    }

    @Test
    fun resultsListParsing() {
        val sections = parseResultsList(RESULTS_HTML)
        assertEquals(2, sections.size)
        val level1 = sections[0]
        assertEquals("NCEA Level: 1", level1.level)
        assertEquals(10, level1.creditsEarned)
        assertEquals(1, level1.groups.size)
        val standard = level1.groups[0].standards[0]
        assertEquals("US 32406", standard.id)
        assertEquals("Apply mathematics and statistics", standard.name)
        assertEquals(10, standard.credits)
        assertEquals("Achieved", standard.result)
        assertEquals("A", standard.grade)

        val schoolAssessments = sections[1]
        assertEquals("School Assessments", schoolAssessments.level)
        assertEquals("10CM", schoolAssessments.groups[0].name)
        assertEquals("Not Achieved", schoolAssessments.groups[0].standards[0].result)
        // The live page concatenates per-report grades; they arrive separated.
        assertEquals(
            "Mid Year · Consolidating · End Year · Emerging",
            schoolAssessments.groups[0].standards[1].result,
        )
    }

    @Test
    fun holidayAwarenessOnlyTrustsHolidayTypedEvents() {
        val month = CalendarMonth(
            year = 2026, month = 12,
            events = listOf(
                CalendarEvent("e1", LocalDate(2026, 12, 3), "Prize Giving", EventKind.Event),
                CalendarEvent("e2", LocalDate(2026, 12, 9), "Teacher Only Day", EventKind.Holiday),
                CalendarEvent("e3", LocalDate(2026, 12, 10), "Sports Day", EventKind.Assessment),
            ),
        )
        // An event on the day is not a closure unless the portal typed it holiday.
        assertNull(month.holidayOn(LocalDate(2026, 12, 3)))
        assertEquals("Teacher Only Day", month.holidayOn(LocalDate(2026, 12, 9))?.title)
        assertNull(month.holidayOn(LocalDate(2026, 12, 10)))
        assertNull(month.holidayOn(LocalDate(2026, 12, 25)))
    }

    @Test
    fun calendarMonthParsing() {
        val month = parseCalendarMonth(CALENDAR_HTML, 2026, 12)
        assertEquals(3, month.events.size)
        // One event on the 3rd, two on the 9th, other-month cells skipped.
        assertEquals(LocalDate(2026, 12, 3), month.events[0].date)
        assertEquals("Teacher Only Day", month.events[0].title)
        assertEquals(LocalDate(2026, 12, 9), month.events[1].date)
        assertEquals("Board Meeting", month.events[1].title)
        assertEquals("Science Assessment", month.events[2].title)
        assertEquals(MonthRef(2026, 11), month.prevMonth)
        assertEquals(MonthRef(2027, 1), month.nextMonth)
    }

    @Test
    fun calendarDecemberLinksDecodeToMonth12NotMonth0() {
        // Regression: year*12 + month made a December link decode as month 0 of
        // the next year and crashed Month(0) when navigating back from January.
        val html = """<html><body><table><tr>
            <td colspan="5">
              <a href="https://freyberg.school.kiwi/calendar/month/2026/12">prev</a>
              <a href="https://freyberg.school.kiwi/calendar/month/2027/02">next</a>
            </td></tr></table></body></html>"""
        val jan = parseCalendarMonth(html, 2027, 1)
        assertEquals(MonthRef(2026, 12), jan.prevMonth)
        assertEquals(MonthRef(2027, 2), jan.nextMonth)
        assertEquals(12, jan.prevMonth!!.month)
    }

    @Test
    fun accountMenuNamesTheLoggedInUser() {
        assertEquals("Caregiver Name", parseAccountName(Xml.parse(SWITCHER_HTML)))
        // No account menu on a bare page: null, not a crash.
        assertNull(parseAccountName(Xml.parse(NCEA_HTML)))
    }

    @Test
    fun profileSwitcherParsesStudents() {
        val students = parseStudents(Xml.parse(SWITCHER_HTML))
        assertEquals(2, students.size)
        assertEquals(Student("Alex", active = true, switchUrl = null), students[0])
        assertEquals(
            Student("Sam", active = false, switchUrl = "https://freyberg.school.kiwi/auth/sibling/bbb/ccc"),
            students[1],
        )
    }

    @Test
    fun pagesWithoutASwitcherHaveNoStudents() {
        assertTrue(parseAttendancePage(ATTENDANCE_HTML).students.isEmpty())
        assertTrue(parseStudents(Xml.parse(NCEA_HTML)).isEmpty())
    }

    @Test
    fun julopLabelsCoverTheBaseSystem() {
        assertEquals("Present", julopLabel("p"))
        assertEquals("Late", julopLabel("L"))
        assertEquals("Justified absence", julopLabel("J"))
        assertEquals("Unjustified absence", julopLabel("U"))
        assertEquals("Other explained", julopLabel("O"))
        assertNull(julopLabel("Q"))
    }

    @Test
    fun sessionKeepAliveExpiresDeadAccountsAndFallsBackToALiveOne() = runTest {
        val engine = MockEngine { request ->
            val cookie = request.headers.getAll("Cookie").orEmpty().joinToString(";")
            if (cookie.contains("sk=live")) {
                respond(ATTENDANCE_HTML, HttpStatusCode.OK)
            } else {
                respond(LOGIN_PAGE_HTML, HttpStatusCode.OK)
            }
        }
        val client = KiwiSessionClient(HttpClient(engine))
        val dead = PortalAccount("a1", "Old", CookieSession(mapOf("sk" to "dead")))
        val live = PortalAccount("a2", "Live", CookieSession(mapOf("sk" to "live")))
        val alreadyExpired = PortalAccount("a3", "Gone", CookieSession(mapOf("sk" to "x")), expired = true)
        val accounts = PortalAccountList(listOf(dead, live, alreadyExpired), activeId = "a1")

        val updated = SessionKeepAlive.refresh(testSchool(), accounts, client)
        assertTrue(updated.accounts.first { it.id == "a1" }.expired)
        assertFalse(updated.accounts.first { it.id == "a2" }.expired)
        assertTrue(updated.accounts.first { it.id == "a3" }.expired)
        assertEquals("a2", updated.activeId)

        // When nothing changes the original list (and active id) is returned untouched.
        val onlyLive = PortalAccountList(listOf(live), activeId = "a2")
        assertEquals(onlyLive, SessionKeepAlive.refresh(testSchool(), onlyLive, client))

        // A network failure is not an expired session: leave the accounts alone.
        val offlineEngine = MockEngine { throw IllegalStateException("offline") }
        val offlineClient = KiwiSessionClient(HttpClient(offlineEngine))
        assertEquals(accounts, SessionKeepAlive.refresh(testSchool(), accounts, offlineClient))
    }

    @Test
    fun sessionCookiesAreSentAndExpiredPagesAreDetected() = runTest {
        val engine = MockEngine { request ->
            val cookie = request.headers.getAll("Cookie").orEmpty().joinToString(";")
            if (!cookie.contains("sk=session123")) {
                fail("session cookies missing from request: $cookie")
            }
            if (request.headers["Referer"] != "https://freyberg.school.kiwi/") {
                fail("referer missing")
            }
            respond(LOGIN_PAGE_HTML, HttpStatusCode.OK) // portal bounced us to the login page
        }
        val client = KiwiSessionClient(HttpClient(engine))
        try {
            client.attendanceWeek(testSchool(), CookieSession(mapOf("sk" to "session123", "skcsrf" to "x")))
            fail("expected SessionExpiredException")
        } catch (e: SessionExpiredException) {
            // expected: the portal served the login page
        }
    }
}
