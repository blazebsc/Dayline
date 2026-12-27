package org.eu.blake7.dayline.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.eu.blake7.dayline.core.model.CookieSession
import org.eu.blake7.dayline.core.model.Credentials
import org.eu.blake7.dayline.core.model.ProviderType
import org.eu.blake7.dayline.core.provider.KamarProvider
import org.eu.blake7.dayline.core.provider.KiwiPublicProvider
import org.eu.blake7.dayline.core.provider.ProviderException
import org.eu.blake7.dayline.core.provider.SchoolProbe
import org.eu.blake7.dayline.core.provider.parseRss
import org.eu.blake7.dayline.core.provider.parseRssDate
import org.eu.blake7.dayline.core.storage.MemoryKVStore
import org.eu.blake7.dayline.core.storage.MemorySecureStore
import org.eu.blake7.dayline.core.storage.SchoolStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/** Minimal form-encoding decoder (values are ASCII-safe in tests; + means space). */
private fun percentDecode(value: String): String = buildString {
    var i = 0
    while (i < value.length) {
        when {
            value[i] == '+' -> { append(' '); i++ }
            value[i] == '%' && i + 2 < value.length -> {
                append(value.substring(i + 1, i + 3).toInt(16).toChar())
                i += 3
            }
            else -> { append(value[i]); i++ }
        }
    }
}

private const val LOGON_XML = """<?xml version="1.0" encoding="UTF-8"?>
<LogonResults apiversion="2.4.2">
    <FileName>Logon</FileName>
    <ErrorCode>0</ErrorCode>
    <Success>YES</Success>
    <LogonLevel>1</LogonLevel>
    <CurrentStudent>15999</CurrentStudent>
    <Key>sessionkey123</Key>
</LogonResults>"""

private const val SETTINGS_XML = """<?xml version="1.0" encoding="UTF-8"?>
<SettingsResults apiversion="2.4.2">
    <ErrorCode>0</ErrorCode>
    <SchoolName>Freyberg High School</SchoolName>
    <LogoPath>https://x.school.kiwi/school-assets/logo.png</LogoPath>
</SettingsResults>"""

private const val RSS_XML = """<?xml version="1.0" encoding="UTF-8"?>
<rss version="2.0"><channel>
<title>KAMAR Web Portal</title>
<item>
  <title>NO Visual Art Academy today</title>
  <description><![CDATA[Reminder &amp; bring <nothing>!]]></description>
  <category>All</category>
  <guid isPermaLink="false">freyberg7682</guid>
  <pubDate>Tue, 01 Dec 2026 00:00:00 +1300</pubDate>
</item>
<item>
  <title>STEM Academy</title>
  <description><![CDATA[No STEM today<br />and no Robotics</br>back tomorrow]]></description>
  <category>Juniors</category>
  <guid isPermaLink="false">freyberg7685</guid>
  <pubDate>Tue, 01 Dec 2026 00:00:00 +1300</pubDate>
</item>
</channel></rss>"""

/** Engine that answers by path so tests can script both providers at once. */
private fun fakeEngine(kamarResponse: Pair<Int, String>? = 200 to SETTINGS_XML): MockEngine =
    MockEngine { request ->
        when {
            request.url.encodedPath.contains("api.php") && kamarResponse != null ->
                respond(kamarResponse.second, HttpStatusCode.fromValue(kamarResponse.first))
            request.url.encodedPath.contains("rss") -> respond(RSS_XML, HttpStatusCode.OK)
            else -> respond("nope", HttpStatusCode.NotFound)
        }
    }

class ProviderTest {

    // ---- xml / rss parsing ---------------------------------------------------

    @Test
    fun rssParsingHandlesCdataAndEntities() {
        val notices = parseRss(RSS_XML, todayFallback = LocalDate(2026, 12, 1))
        assertEquals(2, notices.size)
        assertEquals("NO Visual Art Academy today", notices[0].title)
        // CDATA bodies are plain text: entities decoded, tags dropped.
        assertEquals("Reminder & bring !", notices[0].body)
        assertEquals("All", notices[0].category)
        assertEquals(LocalDate(2026, 12, 1), notices[0].date)
        assertEquals("freyberg7685", notices[1].id)
        assertEquals("Juniors", notices[1].category)
        // Every <br> variant the feed has been seen to use becomes a line break.
        assertEquals("No STEM today\nand no Robotics\nback tomorrow", notices[1].body)
    }

    @Test
    fun rssDateParsing() {
        assertEquals(LocalDate(2026, 12, 1), parseRssDate("Tue, 01 Dec 2026 00:00:00 +1300"))
        assertNull(parseRssDate("garbage"))
    }

    // ---- kamar wire format ---------------------------------------------------

    @Test
    fun logonSendsOfficialHeadersAndParsesSession() = runTest {
        val engine = MockEngine { request ->
            assertEquals("nz.co.KAMAR", request.headers["X-Requested-With"])
            assertTrue(request.headers["User-Agent"]!!.startsWith("KAMAR/"))
            val form = request.body as io.ktor.client.request.forms.FormDataContent
            val params = form.formData.entries().associate { (k, v) -> k to percentDecode(v.first()) }
            assertEquals("Logon", params["Command"])
            assertEquals(KamarProvider.INITIAL_KEY, params["Key"])
            assertEquals("bob", params["Username"])
            assertEquals("s3cret", params["Password"])
            respond(LOGON_XML, HttpStatusCode.OK)
        }
        val http = HttpClient(engine)
        val session = KamarProvider(http).logon(
            school = testSchool(),
            credentials = Credentials("bob", "s3cret"),
        )
        assertEquals("sessionkey123", session.key)
        assertEquals(1, session.logonLevel)
        assertEquals("15999", session.studentId)
    }

    @Test
    fun badLogonRaisesProviderException() = runTest {
        val engine = MockEngine {
            respond(
                """<LogonResults><ErrorCode>100</ErrorCode><Success>NO</Success></LogonResults>""",
                HttpStatusCode.OK,
            )
        }
        val provider = KamarProvider(HttpClient(engine))
        try {
            provider.logon(testSchool(), Credentials("bob", "wrong"))
            fail("expected ProviderException")
        } catch (e: ProviderException) {
            assertTrue("error 100" in e.message!!)
        }
    }

    // ---- probe / provider selection ------------------------------------------

    @Test
    fun probeDetectsKamarWebServices() = runTest {
        val school = SchoolProbe(HttpClient(fakeEngine())).probeSchool("freyberg.school.kiwi")
        assertEquals(ProviderType.KAMAR_WS, school.providerType)
        assertEquals("Freyberg High School", school.name)
        assertEquals("https://freyberg.school.kiwi/api/api.php", school.wsUrl)
    }

    @Test
    fun probeReadsUserAccessMatrix() = runTest {
        // Defensive shape: feature elements naming Get* commands with YES/NO text.
        // No classic account exists to verify against yet (ROADMAP blockers).
        val settings = """<?xml version="1.0"?>
<SettingsResults>
    <ErrorCode>0</ErrorCode>
    <SchoolName>Freyberg High School</SchoolName>
    <UserAccess>
        <GetNotices>YES</GetNotices>
        <GetStudentTimetable>NO</GetStudentTimetable>
        <GetStudentAttendance>YES</GetStudentAttendance>
    </UserAccess>
</SettingsResults>"""
        val engine = fakeEngine(kamarResponse = 200 to settings)
        val school = SchoolProbe(HttpClient(engine)).probeSchool("freyberg.school.kiwi")
        assertEquals(ProviderType.KAMAR_WS, school.providerType)
        assertEquals(true, school.availability["Notices"])
        assertEquals(false, school.availability["Timetable"])
        assertEquals(true, school.availability["Attendance"])
        assertNull(school.availability["Calendar"])
    }

    @Test
    fun probeFallsBackToPublicFeedWhenNoWebService() = runTest {
        val engine = fakeEngine(kamarResponse = 404 to "not found")
        val school = SchoolProbe(HttpClient(engine)).probeSchool("https://freyberg.school.kiwi/")
        assertEquals(ProviderType.PUBLIC_FEED, school.providerType)
        assertEquals("freyberg.school.kiwi", school.id)
    }

    @Test
    fun probeFallsBackToPortalOnlyWhenNothingAnswers() = runTest {
        val engine = MockEngine { respond("", HttpStatusCode.NotFound) }
        val school = SchoolProbe(HttpClient(engine)).probeSchool("https://nope.example")
        assertEquals(ProviderType.PORTAL_ONLY, school.providerType)
    }

    @Test
    fun urlNormalization() {
        assertEquals("https://freyberg.school.kiwi", SchoolProbe.normalizeUrl("freyberg.school.kiwi/notices"))
        assertEquals("https://portal.school.nz", SchoolProbe.normalizeUrl("HTTPS://portal.school.nz?x=1"))
        assertEquals("portal.school.nz", SchoolProbe.hostOf("https://portal.school.nz"))
    }

    // ---- storage -------------------------------------------------------------

    @Test
    fun schoolStoreRoundTrip() = runTest {
        val store = SchoolStore(MemoryKVStore(), MemorySecureStore())
        assertNull(store.loadSchool())
        val school = SchoolProbe(HttpClient(fakeEngine())).probeSchool("freyberg.school.kiwi")
        store.saveSchool(school)
        assertEquals(school, store.loadSchool())

        store.saveSettings(
            org.eu.blake7.dayline.core.model.AppSettings(startScreen = "Timetable", remindersEnabled = false),
        )
        assertEquals("Timetable", store.loadSettings().startScreen)
        assertEquals(false, store.loadSettings().remindersEnabled)

        store.saveCredentials(school.id, Credentials("bob", "s3cret"))
        assertEquals("s3cret", store.loadCredentials(school.id)!!.password)
        store.clearCredentials(school.id)
        assertNull(store.loadCredentials(school.id))

        store.cacheNotices(school.id, parseRss(RSS_XML, LocalDate(2026, 12, 1)))
        assertEquals(2, store.cachedNotices(school.id).size)
    }

    @Test
    fun exportImportBundleRoundTripsWithoutSecrets() = runTest {
        val store = SchoolStore(MemoryKVStore(), MemorySecureStore())
        val school = testSchool()
        store.saveSchool(school)
        store.saveTasks(listOf(org.eu.blake7.dayline.core.model.Task("t1", "Essay")))
        // Secrets live outside the settings KV and so cannot be bundled.
        store.saveCredentials(school.id, Credentials("bob", "s3cret"))

        val other = SchoolStore(MemoryKVStore(), MemorySecureStore())
        assertTrue(other.importBundle("not json") != null) // rejected with a reason
        assertNull(other.importBundle(store.exportBundle()))
        assertEquals(school, other.loadSchool())
        assertEquals("Essay", other.loadTasks().first().title)
    }

    @Test
    fun portalAccountsRoundTripThroughTheSecureStore() = runTest {
        val secure = MemorySecureStore()
        val store = SchoolStore(MemoryKVStore(), secure)
        val school = testSchool()
        // Pre-accounts installs migrate their single stored session on first read.
        secure.putSecret("portalsession:" + school.id, """{"cookies":{"sk":"old"}}""")
        val migrated = store.loadPortalAccounts(school.id)
        assertEquals(1, migrated.accounts.size)
        assertEquals("old", migrated.accounts[0].cookies.cookies["sk"])

        // Several accounts side by side, one active.
        val list = org.eu.blake7.dayline.core.model.PortalAccountList(
            accounts = listOf(
                org.eu.blake7.dayline.core.model.PortalAccount(
                    "a1", "Alex", CookieSession(mapOf("sk" to "one")),
                ),
                org.eu.blake7.dayline.core.model.PortalAccount(
                    "a2", "Sam", CookieSession(mapOf("sk" to "two")),
                ),
            ),
            activeId = "a2",
        )
        store.savePortalAccounts(school.id, list)
        assertEquals(list, store.loadPortalAccounts(school.id))
        store.clearPortalAccounts(school.id)
        assertTrue(store.loadPortalAccounts(school.id).accounts.isEmpty())
    }

    @Test
    fun attendanceWeeksCacheDedupesAndCaps() = runTest {
        val store = SchoolStore(MemoryKVStore(), MemorySecureStore())
        val school = testSchool()
        fun week(firstDay: String) = org.eu.blake7.dayline.core.model.TimetableWeek(
            weekNumber = 1,
            days = listOf(
                org.eu.blake7.dayline.core.model.TimetableDay(
                    date = kotlinx.datetime.LocalDate.parse(firstDay),
                    dayName = "Monday",
                    slots = emptyList(),
                ),
            ),
        )
        store.cacheAttendanceWeek(school.id, week("2026-11-30"))
        store.cacheAttendanceWeek(school.id, week("2026-12-07"))
        store.cacheAttendanceWeek(school.id, week("2026-11-30")) // same week, updated
        val cached = store.cachedAttendanceWeeks(school.id)
        assertEquals(2, cached.size)
        assertEquals("2026-12-07", cached.first().days[0].date.toString()) // newest first
    }

    @Test
    fun attendanceWeeksCacheIsScopedPerAccount() = runTest {
        val store = SchoolStore(MemoryKVStore(), MemorySecureStore())
        val school = testSchool()
        fun week(firstDay: String) = org.eu.blake7.dayline.core.model.TimetableWeek(
            weekNumber = 1,
            days = listOf(
                org.eu.blake7.dayline.core.model.TimetableDay(
                    date = kotlinx.datetime.LocalDate.parse(firstDay),
                    dayName = "Monday",
                    slots = emptyList(),
                ),
            ),
        )
        store.cacheAttendanceWeek(school.id, week("2026-11-30"), "child-a")
        store.cacheAttendanceWeek(school.id, week("2026-12-07"), "child-b")
        assertEquals(listOf("2026-11-30"), store.cachedAttendanceWeeks(school.id, "child-a").map { it.days[0].date.toString() })
        assertEquals(listOf("2026-12-07"), store.cachedAttendanceWeeks(school.id, "child-b").map { it.days[0].date.toString() })
        assertTrue(store.cachedAttendanceWeeks(school.id, "child-c").isEmpty())
    }

    @Test
    fun cachedNoticesAccumulateIntoDedupedHistory() = runTest {
        val store = SchoolStore(MemoryKVStore(), MemorySecureStore())
        val school = testSchool()
        val d1 = org.eu.blake7.dayline.core.model.Notice(
            "a", LocalDate(2026, 12, 1), "All", "One", "",
        )
        val d2 = org.eu.blake7.dayline.core.model.Notice(
            "b", LocalDate(2026, 12, 2), "All", "Two", "",
        )
        val d1Edited = org.eu.blake7.dayline.core.model.Notice(
            "a", LocalDate(2026, 12, 1), "All", "One edited", "",
        )
        store.cacheNotices(school.id, listOf(d1))
        store.cacheNotices(school.id, listOf(d2, d1Edited))
        val history = store.cachedNotices(school.id)
        // Newest first, one entry per id, fresh fetch wins.
        assertEquals(listOf("b", "a"), history.map { it.id })
        assertEquals("One edited", history.last().title)
    }

    private fun testSchool() = org.eu.blake7.dayline.core.model.School(
        id = "test.school",
        name = "Test",
        portalUrl = "https://test.school",
        providerType = ProviderType.KAMAR_WS,
        wsUrl = "https://test.school/api/api.php",
    )
}
