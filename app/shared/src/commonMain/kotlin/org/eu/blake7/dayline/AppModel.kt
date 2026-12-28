package org.eu.blake7.dayline

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import org.eu.blake7.dayline.core.model.AbsenceForm
import org.eu.blake7.dayline.core.model.AppSettings
import org.eu.blake7.dayline.core.model.AttendanceSummary
import org.eu.blake7.dayline.core.model.CalendarEvent
import org.eu.blake7.dayline.core.model.CalendarMonth
import org.eu.blake7.dayline.core.model.CookieSession
import org.eu.blake7.dayline.core.model.Credentials
import org.eu.blake7.dayline.core.model.Notice
import org.eu.blake7.dayline.core.model.NceaResultSection
import org.eu.blake7.dayline.core.model.NceaYearSummary
import org.eu.blake7.dayline.core.model.PortalAccount
import org.eu.blake7.dayline.core.model.PortalBlock
import org.eu.blake7.dayline.core.model.PortalFormPage
import org.eu.blake7.dayline.core.model.PortalAccountList
import org.eu.blake7.dayline.core.model.PortalSession
import org.eu.blake7.dayline.core.model.MonthRef
import org.eu.blake7.dayline.core.model.ProviderType
import org.eu.blake7.dayline.core.model.School
import org.eu.blake7.dayline.core.model.Student
import org.eu.blake7.dayline.core.model.Task
import org.eu.blake7.dayline.core.model.TimetableWeek
import org.eu.blake7.dayline.core.provider.KamarProvider
import org.eu.blake7.dayline.core.provider.KiwiPublicProvider
import org.eu.blake7.dayline.core.provider.ProviderException
import org.eu.blake7.dayline.core.provider.SchoolProbe
import org.eu.blake7.dayline.core.provider.daylineHttpClient
import org.eu.blake7.dayline.core.provider.kiwi.KiwiSessionClient
import org.eu.blake7.dayline.core.provider.kiwi.SessionExpiredException
import org.eu.blake7.dayline.core.storage.SchoolStore
import org.eu.blake7.dayline.core.storage.createKVStore
import org.eu.blake7.dayline.core.storage.createSecureStore

/** Screens reference PortalPagesModel.PortalPage; the state itself lives in PortalPagesModel. */
typealias PortalPage = PortalPagesModel.PortalPage

/** Top-level tabs of the app shell, plus [Tasks], [Results] and [Settings] pushed from cards. */
enum class Screen(val label: String) {
    Dashboard("Today"),
    Timetable("Timetable"),
    Calendar("Calendar"),
    Notices("Notices"),
    More("More"),
    Tasks("Tasks"),
    Results("Results"),
    Settings("Settings"),
}

enum class OnboardingStep { EnterSchool, Account, Done }

sealed interface ProbeState {
    data object Idle : ProbeState
    data object Probing : ProbeState
    data object Done : ProbeState
    data class Error(val message: String) : ProbeState
}

sealed interface SignInState {
    data object Idle : SignInState
    data object Working : SignInState
    data object Done : SignInState
    data class Error(val message: String) : SignInState
}

sealed interface LoadState {
    data object Idle : LoadState
    data object Loading : LoadState
    data object Ready : LoadState
    data class Error(val message: String, val expired: Boolean = false) : LoadState
}

/**
 * The whole app state for the MVP. One class, compose-observable properties, no DI.
 * Split it when it earns the split.
 */
class AppModel : PortalPagesModel(
    KiwiSessionClient(daylineHttpClient()),
    SchoolStore(createKVStore(), createSecureStore()),
    CoroutineScope(SupervisorJob() + Dispatchers.Main),
) {
    private val http = daylineHttpClient()
    private val probe = SchoolProbe(http)
    private val kamar = KamarProvider(http)
    private val public = KiwiPublicProvider(http)

    // ---- persistent app state -------------------------------------------------
    override var school by mutableStateOf<School?>(null)
        private set

    /** User choices: theme, wallpaper color, start screen, dashboard, reminders. */
    var settings by mutableStateOf(AppSettings())
        private set

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        settings = transform(settings)
        store.saveSettings(settings)
        syncReminders()
    }

    /** Push the current reminder schedule to the platform (no-op where a worker owns it). */
    private fun syncReminders() {
        val s = school
        if (s == null || onboardingStep != OnboardingStep.Done) {
            syncLocalReminders(emptyList(), null, false, "Dayline")
            return
        }
        syncLocalReminders(
            tasks = tasks,
            week = week ?: store.cachedWeek(s.id),
            enabled = settings.remindersEnabled,
            schoolName = s.name,
        )
    }

    // ---- navigation -----------------------------------------------------------
    var screen by mutableStateOf(Screen.Dashboard)
        private set

    // ---- onboarding -----------------------------------------------------------
    var onboardingStep by mutableStateOf(OnboardingStep.EnterSchool)
        private set
    var probeState by mutableStateOf<ProbeState>(ProbeState.Idle)
        private set
    var draftSchool by mutableStateOf<School?>(null)
        private set
    var username by mutableStateOf("")
    var password by mutableStateOf("")
    var signInState by mutableStateOf<SignInState>(SignInState.Idle)
        private set

    // ---- live data ------------------------------------------------------------
    var notices by mutableStateOf<List<Notice>>(emptyList())
        private set

    /** The signed-in student's own details (NSN, names, dates) as label/value rows. */
    var studentDetails by mutableStateOf<List<Pair<String, String>>>(emptyList())
        private set

    /** Everything cached locally, for search. */
    var noticeHistory by mutableStateOf<List<Notice>>(emptyList())
        private set
    var noticeQuery by mutableStateOf("")
    var noticesState by mutableStateOf<LoadState>(LoadState.Idle)
        private set

    /**
     * Saved portal logins (school.kiwi). Several accounts can live side by side on a
     * shared device; each keeps its own session, so switching signs nobody out.
     */
    override val hasAnyAccount: Boolean get() = accounts.isNotEmpty()

    var accounts by mutableStateOf<List<PortalAccount>>(emptyList())
        private set
    var activeAccountId by mutableStateOf<String?>(null)
        private set

    val activeAccount: PortalAccount? get() = accounts.firstOrNull { it.id == activeAccountId }

    /** The active account's session: what every authenticated fetch uses. */
    override val webSession: CookieSession? get() = activeAccount?.takeIf { !it.expired }?.cookies
    var week by mutableStateOf<TimetableWeek?>(null)
        private set
    var weekState by mutableStateOf<LoadState>(LoadState.Idle)
        private set
    var ncea by mutableStateOf<List<NceaYearSummary>>(emptyList())
        private set

    /** Children the caregiver session can switch between; from the latest week fetch. */
    var students by mutableStateOf<List<Student>>(emptyList())
        private set

    val activeStudent: Student? get() = students.firstOrNull { it.active }

    private var session: PortalSession? = null
    private var requestedWeek: Int? = null

    /** The latest fetched (or cached-fallback) day's notices, shown when search is empty. */
    private var latestNotices: List<Notice> = emptyList()

    // ---- tasks (local, no account) ---------------------------------------------

    var tasks by mutableStateOf<List<Task>>(emptyList())
        private set

    fun addTask(title: String, due: LocalDate? = null) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        val task = Task(
            id = "t" + Clock.System.now().toEpochMilliseconds(),
            title = clean,
            due = due,
        )
        tasks = (tasks + task).sortedWith(compareBy(nullsLast()) { it.due })
        store.saveTasks(tasks)
        syncReminders()
    }

    fun toggleTask(id: String) {
        tasks = tasks.map { if (it.id == id) it.copy(done = !it.done) else it }
        store.saveTasks(tasks)
        syncReminders()
    }

    fun deleteTask(id: String) {
        tasks = tasks.filterNot { it.id == id }
        store.saveTasks(tasks)
        syncReminders()
    }

    fun go(screen: Screen) {
        this.screen = screen
    }

    // ---- export / import -------------------------------------------------------

    fun exportBundle(): String = store.exportBundle()

    /** Restores a data bundle; null on success, else the reason. */
    fun importBundle(text: String): String? {
        val error = store.importBundle(text)
        if (error != null) return error
        // The bundle may describe a different school: drop the live session and reload.
        session = null
        accounts = emptyList()
        activeAccountId = null
        week = null
        weekState = LoadState.Idle
        ncea = emptyList()
        results = emptyList()
        students = emptyList()
        clearAttendanceStats()
        calendar = null
        calendarState = LoadState.Idle
        requestedCalendarMonth = null
        signInState = SignInState.Idle
        val s = store.loadSchool()
        school = s
        tasks = store.loadTasks()
        settings = store.loadSettings()
        noticeHistory = s?.let { store.cachedNotices(it.id) } ?: emptyList()
        noticeQuery = ""
        latestNotices = emptyList()
        notices = emptyList()
        noticesState = LoadState.Idle
        if (s == null) {
            onboardingStep = OnboardingStep.EnterSchool
            screen = Screen.Dashboard
            syncLocalReminders(emptyList(), null, false, "Dayline")
        } else {
            onboardingStep = OnboardingStep.Done
            screen = startScreenOrDefault(settings.startScreen)
            restoreSession()
            syncReminders()
        }
        return null
    }

    // ---- lifecycle ------------------------------------------------------------

    fun boot() {
        val s = store.loadSchool()
        school = s
        tasks = store.loadTasks()
        settings = store.loadSettings()
        if (s != null) {
            onboardingStep = OnboardingStep.Done
            noticeHistory = store.cachedNotices(s.id)
            screen = startScreenOrDefault(settings.startScreen)
            restoreSession()
            syncReminders()
        }
    }

    /** The saved start screen if it is still a real tab, else the dashboard. */
    private fun startScreenOrDefault(name: String): Screen =
        Screen.entries.firstOrNull { it.name == name && it !in pushedScreens } ?: Screen.Dashboard

    private val pushedScreens = setOf(Screen.Tasks, Screen.Results, Screen.Settings)

    private fun restoreSession() {
        scope.launch {
            val s = school ?: return@launch
            when (s.providerType) {
                ProviderType.KAMAR_WS -> {
                    val creds = store.loadCredentials(s.id)
                    if (creds != null) {
                        session = runCatching { kamar.logon(s, creds) }.getOrNull()
                    }
                    refreshNotices()
                }
                ProviderType.PUBLIC_FEED -> {
                    // Schools configured before the probe read homepage titles still
                    // carry the host as their name; repair once, then it persists.
                    if (s.name == SchoolProbe.hostOf(s.portalUrl)) {
                        scope.launch {
                            SchoolProbe.homepageName(s.portalUrl, http)?.let { better ->
                                val fixed = s.copy(name = better)
                                store.saveSchool(fixed)
                                school = fixed
                            }
                        }
                    }
                    val list = store.loadPortalAccounts(s.id)
                    // Drop expired duplicates when a live login with the same account
                    // name exists (e.g. reconnecting via "Connect portal" instead of
                    // reviving the expired row).
                    val cleaned = list.accounts.filterNot { candidate ->
                        candidate.expired && list.accounts.any { live ->
                            !live.expired && live.name.isNotBlank() &&
                                live.name.equals(candidate.name, ignoreCase = true)
                        }
                    }
                    accounts = cleaned
                    // Expired sessions must never be restored as active (they were
                    // showing "Connected" while the account row said expired).
                    activeAccountId = cleaned.firstOrNull { it.id == list.activeId && !it.expired }?.id
                        ?: cleaned.firstOrNull { !it.expired }?.id
                    if (cleaned != list.accounts || list.activeId != activeAccountId) {
                        store.savePortalAccounts(s.id, PortalAccountList(accounts, activeAccountId))
                    }
                    if (webSession != null) {
                        refreshWeek()
                        refreshNcea()
                        refreshStudentDetails()
                        refreshCalendar() // feeds school-day awareness on the dashboard
                    }
                    refreshNotices() // public RSS, no session needed
                }
                ProviderType.PORTAL_ONLY -> {}
            }
        }
    }

    // ---- onboarding -----------------------------------------------------------

    fun probeSchool(url: String) {
        scope.launch {
            probeState = ProbeState.Probing
            probeState = try {
                draftSchool = probe.probeSchool(url)
                ProbeState.Done
            } catch (e: ProviderException) {
                ProbeState.Error(e.message ?: "Could not read that URL")
            } catch (e: Exception) {
                ProbeState.Error("Could not reach that address. Check the URL and connection.")
            }
        }
    }

    fun confirmSchool() {
        val s = draftSchool ?: return
        school = s
        store.saveSchool(s)
        // Schools with accounts to connect (KAMAR WS or school.kiwi portals) get the
        // sign-in step; everything else is ready now.
        val needsAccount = s.providerType == ProviderType.KAMAR_WS ||
            s.providerType == ProviderType.PUBLIC_FEED
        onboardingStep = if (needsAccount) OnboardingStep.Account else OnboardingStep.Done
    }

    /** Back to URL entry from the probe-result card. */
    fun editSchoolUrl() {
        probeState = ProbeState.Idle
        draftSchool = null
    }

    fun completeOnboarding() {
        onboardingStep = OnboardingStep.Done
        restoreSession()
        syncReminders()
    }

    // ---- account (KAMAR schools) ---------------------------------------------

    fun signIn() {
        val s = school ?: return
        if (s.providerType != ProviderType.KAMAR_WS) return
        scope.launch {
            signInState = SignInState.Working
            signInState = try {
                val creds = Credentials(username.trim(), password)
                session = kamar.logon(s, creds)
                // Encrypted at rest on Android; on the web this stays in memory only.
                store.saveCredentials(s.id, creds)
                SignInState.Done
            } catch (e: ProviderException) {
                session = null
                SignInState.Error(e.message ?: "Sign in failed")
            } catch (e: Exception) {
                session = null
                SignInState.Error("Could not reach the portal")
            }
        }
    }

    fun signOut() {
        val s = school ?: return
        scope.launch {
            session?.let { runCatching { kamar.logoff(s, it) } }
            session = null
            clearWebViewCookies() // or the login WebView silently reuses the old session
            store.clearCredentials(s.id)
            // Only the active portal account signs out; other saved logins keep their
            // sessions (shared-device accounts must not sign each other out).
            if (activeAccountId != null) {
                removeAccountInternal(s, activeAccountId!!)
            }
            week = null
            weekState = LoadState.Idle
            ncea = emptyList()
            results = emptyList()
            resultsState = LoadState.Idle
            students = emptyList()
            clearAttendanceStats()
            clearCalendar()
            signInState = SignInState.Idle
            username = ""
            password = ""
            syncReminders()
            refreshNotices()
        }
    }

    val isSignedIn: Boolean get() = session != null || webSession != null

    // ---- authenticated school.kiwi data ---------------------------------------

    /** Called by the login WebView when the portal reports a signed-in session. */
    fun connectPortal(cookies: Map<String, String>, accountName: String? = null, replaceId: String? = null) {
        val s = school ?: return
        if (cookies.isEmpty()) return
        scope.launch {
            signInState = SignInState.Working
            signInState = try {
                val cookieSession = CookieSession(cookies)
                kiwi.attendanceWeek(s, cookieSession) // validation fetch
                saveAccount(cookieSession, accountName, replaceId)
                refreshWeek()
                refreshNcea()
                refreshStudentDetails()
                refreshCalendar()
                SignInState.Done
            } catch (e: SessionExpiredException) {
                SignInState.Error("The portal did not accept that session. Try signing in again.")
            } catch (e: Exception) {
                println("Dayline connectPortal failed: ${e::class.simpleName}: ${e.message}")
                e.printStackTrace()
                SignInState.Error(
                    "Could not reach the portal (" + (e::class.simpleName ?: "error") +
                        (e.message?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "") + ")",
                )
            }
        }
    }

    /** Add or refresh the account these cookies belong to, and make it active. */
    private fun saveAccount(cookieSession: CookieSession, name: String?, replaceId: String? = null) {
        val s = school ?: return
        val sk = cookieSession.cookies["sk"]
        val cleanName = name?.trim()?.ifEmpty { null }
        val existing = when {
            // Re-authenticating a specific (expired) account revives it in place.
            replaceId != null -> accounts.firstOrNull { it.id == replaceId }
            else -> accounts.firstOrNull { sk != null && it.cookies.cookies["sk"] == sk && !it.expired }
                // Reconnecting an expired account by name revives it instead of
                // leaving an expired duplicate beside the new login.
                ?: cleanName?.let { n ->
                    accounts.firstOrNull { it.expired && it.name.equals(n, ignoreCase = true) }
                }
        }
        val account = when {
            existing != null -> existing.copy(
                cookies = cookieSession,
                name = name?.trim()?.ifEmpty { null } ?: existing.name,
                expired = false,
            )
            else -> PortalAccount(
                id = "a" + Clock.System.now().toEpochMilliseconds(),
                name = name?.trim()?.ifEmpty { null } ?: "Portal account",
                cookies = cookieSession,
            )
        }
        accounts = accounts.filterNot { it.id == account.id } + account
        activeAccountId = account.id
        clearAttendanceStats()
        scope.launch { store.savePortalAccounts(s.id, PortalAccountList(accounts, activeAccountId)) }
    }

    /** Switch which saved login is active; nobody else's session is touched. */
    fun switchAccount(id: String) {
        val s = school ?: return
        if (id == activeAccountId || accounts.none { it.id == id }) return
        activeAccountId = id
        clearAttendanceStats()
        scope.launch {
            store.savePortalAccounts(s.id, PortalAccountList(accounts, id))
            week = null
            ncea = emptyList()
            results = emptyList()
            students = emptyList()
            requestedWeek = null
            clearAttendanceStats()
            clearCalendar()
            refreshWeek()
            refreshNcea()
            refreshStudentDetails()
            refreshCalendar()
        }
    }

    /** Forget one saved login: log its session out server-side, then drop it. */
    fun removeAccount(id: String) {
        val s = school ?: return
        scope.launch { removeAccountInternal(s, id) }
    }

    private suspend fun removeAccountInternal(school: School, id: String) {
        val victim = accounts.firstOrNull { it.id == id } ?: return
        // Server-side logout of that account's session; best effort, its cookies are
        // discarded either way. The session-expired detection fires on the logout page.
        runCatching { kiwi.logout(school, victim.cookies) }
        accounts = accounts.filterNot { it.id == id }
        val wasActive = activeAccountId == id
        if (wasActive) {
            activeAccountId = accounts.firstOrNull()?.id
            week = null
            ncea = emptyList()
            results = emptyList()
            students = emptyList()
            clearAttendanceStats()
            clearCalendar()
        }
        store.savePortalAccounts(school.id, PortalAccountList(accounts, activeAccountId))
        if (wasActive && webSession != null) {
            refreshWeek()
            refreshNcea()
            refreshStudentDetails()
            refreshCalendar()
        } else {
            syncReminders()
        }
    }

    fun showWeek(weekNumber: Int?) {
        requestedWeek = weekNumber
        refreshWeek()
    }

    /** True when the on-screen week is the portal's current one (not navigated to). */
    val viewingCurrentWeek: Boolean get() = requestedWeek == null

    fun refreshWeek() {
        val s = school ?: return
        val cookieSession = webSession ?: return
        scope.launch {
            weekState = LoadState.Loading
            weekState = try {
                val fetched = kiwi.attendanceWeek(s, cookieSession, requestedWeek)
                week = fetched
                students = fetched.students
                // Cached for the Android reminder worker, offline reads and absence stats.
                store.cacheWeek(s.id, fetched)
                store.cacheAttendanceWeek(s.id, fetched, attendanceScope())
                // The portal names the logged-in account; keep the label current
                // (migrated accounts start unnamed).
                val active = activeAccount
                if (fetched.accountName != null && active != null && active.name != fetched.accountName) {
                    accounts = accounts.map {
                        if (it.id == active.id) it.copy(name = fetched.accountName!!) else it
                    }
                    store.savePortalAccounts(s.id, PortalAccountList(accounts, activeAccountId))
                }
                syncReminders()
                LoadState.Ready
            } catch (e: SessionExpiredException) {
                sessionExpired(s.id)
                LoadState.Error("Portal session expired.", expired = true)
            } catch (e: Exception) {
                println("Dayline refreshWeek failed: ${e::class.simpleName}: ${e.message}")
                e.printStackTrace()
                LoadState.Error("Could not load the week (" + (e::class.simpleName ?: "error") + ")")
            }
        }
    }

    /** Caregiver flow: make this child the session's active one, then refetch. */
    fun switchStudent(student: Student) {
        val s = school ?: return
        val cookieSession = webSession ?: return
        val url = student.switchUrl ?: return
        scope.launch {
            try {
                kiwi.switchStudent(s, cookieSession, url)
            } catch (e: SessionExpiredException) {
                sessionExpired(s.id)
                return@launch
            } catch (e: Exception) {
                return@launch // switch failed; the portal stays on the current child
            }
            requestedWeek = null
            ncea = emptyList()
            results = emptyList()
            resultsState = LoadState.Idle
            clearAttendanceStats()
            clearCalendar()
            refreshWeek()
            refreshNcea()
            refreshStudentDetails()
            refreshCalendar()
        }
    }

    // ---- calendar ----------------------------------------------------------------

    var calendar by mutableStateOf<CalendarMonth?>(null)
        private set
    var calendarState by mutableStateOf<LoadState>(LoadState.Idle)
        private set

    private var requestedCalendarMonth: MonthRef? = null

    /** The holiday the calendar marks on today's date, if the current month is loaded. */
    val todayHoliday: CalendarEvent?
        get() {
            val cal = calendar ?: return null
            val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
            return cal.holidayOn(today)
        }

    // ---- portal login window (hosted once at the app shell) ---------------------

    /** Open everywhere an expired session blocks progress, not just the More tab. */
    var portalLoginOpen by mutableStateOf(false)
        private set
    var portalLoginReauthId by mutableStateOf<String?>(null)
        private set

    fun openPortalLogin(reauthId: String? = null) {
        portalLoginReauthId = reauthId
        portalLoginOpen = true
    }

    fun closePortalLogin() {
        portalLoginOpen = false
        portalLoginReauthId = null
    }

    /** Load the current month, or whichever month was asked for last. */
    fun refreshCalendar() {
        val s = school ?: return
        val cookieSession = webSession ?: return
        scope.launch {
            calendarState = LoadState.Loading
            calendarState = try {
                val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
                val ref = requestedCalendarMonth ?: MonthRef(today.year, today.monthNumber)
                calendar = kiwi.calendarMonth(s, cookieSession, ref.year, ref.month)
                LoadState.Ready
            } catch (e: SessionExpiredException) {
                sessionExpired(s.id)
                LoadState.Error("Portal session expired.", expired = true)
            } catch (e: Exception) {
                LoadState.Error("Could not load the calendar")
            }
        }
    }

    fun showCalendarMonth(ref: MonthRef?) {
        requestedCalendarMonth = ref
        refreshCalendar()
    }

    // ---- official results ---------------------------------------------------------

    override var results by mutableStateOf<List<NceaResultSection>>(emptyList())
        private set
    var resultsState by mutableStateOf<LoadState>(LoadState.Idle)
        private set

    fun refreshResults() {
        val s = school ?: return
        val cookieSession = webSession ?: return
        scope.launch {
            resultsState = LoadState.Loading
            resultsState = try {
                results = kiwi.resultsList(s, cookieSession)
                LoadState.Ready
            } catch (e: SessionExpiredException) {
                sessionExpired(s.id)
                LoadState.Error("Portal session expired.", expired = true)
            } catch (e: Exception) {
                LoadState.Error("Could not load results")
            }
        }
    }

    // ---- absence statistics -------------------------------------------------------

    /** Cache scope for attendance weeks: one bucket per saved login / child. */
    private fun attendanceScope(): String = activeAccountId ?: "default"

    /** Wipe prior student's/account's stats on any identity or session switch. */
    private fun clearAttendanceStats() {
        attendanceStats = null
        attendanceWeeks = emptyList()
        attendanceStatsWeeks = 0
        attendanceYearLoaded = false
        attendanceStatsState = LoadState.Idle
        clearAllResults()
    }

    /** Calendar data belongs to the active child/login too; never show it stale. */
    private fun clearCalendar() {
        calendar = null
        calendarState = LoadState.Idle
        requestedCalendarMonth = null
    }

    /** Aggregated over the weeks fetched on demand (the portal has no stats page). */
    var attendanceStats by mutableStateOf<AttendanceSummary?>(null)
        private set
    /** Per-week summaries, oldest first, for the attendance chart. */
    var attendanceWeeks by mutableStateOf<List<AttendanceSummary>>(emptyList())
        private set
    var attendanceStatsWeeks by mutableStateOf(0)
        private set
    /** True when [attendanceStats] covers the whole year, not just 10 weeks. */
    var attendanceYearLoaded by mutableStateOf(false)
        private set
    var attendanceStatsState by mutableStateOf<LoadState>(LoadState.Idle)
        private set

    /**
     * Walk back via the portal's own prev-week links and aggregate the JULOP codes:
     * [WEEKS_FOR_STATS] weeks, or to the end of the chain (week 1) for the full
     * year when [fullYear]. Already-cached weeks cost no fetch, so repeat loads
     * are instant.
     */
    fun loadAttendanceSummary(fullYear: Boolean = false) {
        val s = school ?: return
        val cookieSession = webSession ?: return
        scope.launch {
            attendanceStatsState = LoadState.Loading
            attendanceStatsState = try {
                val scope = attendanceScope()
                // Always anchor at the portal's current week — not whichever week
                // the user happened to browse to — or "full year" would cover only
                // the stretch backwards from that week and miss later weeks.
                var cursor = if (viewingCurrentWeek && week != null && week!!.days.isNotEmpty()) {
                    week!!
                } else {
                    kiwi.attendanceWeek(s, cookieSession, null)
                }
                store.cacheAttendanceWeek(s.id, cursor, scope)
                var weeks = listOf(cursor)
                while ((fullYear || weeks.size < WEEKS_FOR_STATS) && weeks.size < MAX_WEEKS) {
                    val prev = cursor.prevWeek ?: break
                    val cached = store.cachedAttendanceWeeks(s.id, scope)
                        .firstOrNull { it.weekNumber == prev }
                    val fetched = cached ?: kiwi.attendanceWeek(s, cookieSession, prev)
                    store.cacheAttendanceWeek(s.id, fetched, scope)
                    weeks = weeks + fetched
                    cursor = fetched
                }
                // Identity changed while we walked the chain: drop this result.
                if (attendanceScope() != scope) return@launch
                attendanceWeeks = weeks.reversed().map { AttendanceSummary.ofWeek(it) }
                attendanceStats = weeks.fold(AttendanceSummary()) { acc, w ->
                    acc + AttendanceSummary.ofWeek(w)
                }
                attendanceStatsWeeks = weeks.size
                attendanceYearLoaded = fullYear
                LoadState.Ready
            } catch (e: SessionExpiredException) {
                sessionExpired(s.id)
                LoadState.Error("Portal session expired.", expired = true)
            } catch (e: Exception) {
                LoadState.Error("Could not load attendance history")
            }
        }
    }

    private companion object {
        const val WEEKS_FOR_STATS = 10
        /** Safety bound for the full-year walk (a school year has ≲44 weeks). */
        const val MAX_WEEKS = 45
    }

    /** The /student_details page as label/value rows; a failed parse just stays hidden. */
    private fun refreshStudentDetails() {
        val s = school ?: return
        val cookieSession = webSession ?: return
        scope.launch {
            studentDetails = try {
                kiwi.studentDetails(s, cookieSession)
            } catch (e: SessionExpiredException) {
                emptyList()
            } catch (e: Exception) {
                emptyList()
            }
        }
    }

    private fun refreshNcea() {
        val s = school ?: return
        val cookieSession = webSession ?: return
        scope.launch {
            ncea = try {
                kiwi.nceaSummary(s, cookieSession)
            } catch (e: SessionExpiredException) {
                sessionExpired(s.id)
                emptyList()
            } catch (e: Exception) {
                ncea // keep whatever we had
            }
        }
    }

    override fun sessionExpired(schoolId: String) {
        scope.launch {
            // The active account's session died (portal timeout). Keep the account so
            // one "sign in again" revives it; fall back to a live login if there is one.
            accounts = accounts.map { if (it.id == activeAccountId) it.copy(expired = true) else it }
            activeAccountId = accounts.firstOrNull { !it.expired }?.id
            week = null
            ncea = emptyList()
            results = emptyList()
            students = emptyList()
            clearAttendanceStats()
            clearCalendar()
            store.savePortalAccounts(schoolId, PortalAccountList(accounts, activeAccountId))
            if (webSession != null) {
                refreshWeek()
                refreshNcea()
                refreshStudentDetails()
                refreshCalendar()
            } else {
                syncReminders()
            }
        }
    }

    // ---- data -----------------------------------------------------------------

    /** Search the accumulated local history; a blank query returns to the latest day. */
    fun searchNotices(query: String) {
        noticeQuery = query
        notices = if (query.isBlank()) {
            latestNotices
        } else {
            noticeHistory.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.body.contains(query, ignoreCase = true)
            }
        }
    }

    fun refreshNotices() {
        val s = school ?: return
        scope.launch {
            noticesState = LoadState.Loading
            noticesState = try {
                val today: LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())
                val list = when (s.providerType) {
                    ProviderType.KAMAR_WS -> {
                        val sess = session
                            ?: throw ProviderException("Sign in to read notices from the portal")
                        kamar.notices(s, sess, today)
                    }
                    ProviderType.PUBLIC_FEED -> public.notices(s, null, today)
                    ProviderType.PORTAL_ONLY -> emptyList()
                }
                latestNotices = list
                if (list.isNotEmpty()) store.cacheNotices(s.id, list)
                noticeHistory = store.cachedNotices(s.id)
                // Keep an active search applied after a refresh.
                if (noticeQuery.isBlank()) notices = list else searchNotices(noticeQuery)
                LoadState.Ready
            } catch (e: Exception) {
                // Show whatever we cached last time rather than an empty screen.
                val cached = store.cachedNotices(s.id)
                latestNotices = cached
                if (cached.isNotEmpty()) {
                    if (noticeQuery.isBlank()) notices = cached else searchNotices(noticeQuery)
                }
                LoadState.Error(e.message ?: "Could not load notices")
            }
        }
    }

    /** Forget everything local and restart onboarding. */
    fun resetApp() {
        scope.launch {
            session?.let { s -> school?.let { runCatching { kamar.logoff(it, s) } } }
            clearWebViewCookies() // or the next portal sign-in auto-logs-in
            store.clearAll()
            school = null
            session = null
            accounts = emptyList()
            activeAccountId = null
            clearCalendar()
            week = null
            weekState = LoadState.Idle
            ncea = emptyList()
            results = emptyList()
            resultsState = LoadState.Idle
            students = emptyList()
            clearAttendanceStats()
            tasks = emptyList()
            notices = emptyList()
            noticeHistory = emptyList()
            noticeQuery = ""
            latestNotices = emptyList()
            noticesState = LoadState.Idle
            probeState = ProbeState.Idle
            draftSchool = null
            username = ""
            password = ""
            signInState = SignInState.Idle
            onboardingStep = OnboardingStep.EnterSchool
            screen = Screen.Dashboard
            settings = AppSettings()
            syncLocalReminders(emptyList(), null, false, "Dayline")
        }
    }
}
