# Dayline Architecture

## 1. Stack decision

Options evaluated for "Android first, share as much as practical, prefer Kotlin":

| Option | Verdict |
|--------|---------|
| **Compose Multiplatform (Kotlin)**, one UI for Android; JVM hosts the tests | **Chosen.** Matches the Kotlin/Gradle-KTS preference; domain code is shared by construction; the repo already had a KMP scaffold. |
| KMP domain plus a separate React/TS web UI | Best raw web polish, but doubles UI work and abandons the Kotlin preference. |
| Flutter | Not Kotlin. Rejected by stated preference. |
| Two fully native apps | No sharing, double maintenance for a solo project. Rejected. |

A Kotlin/Wasm web target shipped early on, was removed (December 2026) for fetching
nothing, then restored as a companion behind a same-origin Cloudflare Worker proxy
(see §6): the school server sends no `Access-Control-Allow-Origin`, so the Worker
proxies allowlisted portal requests and public notices, classic KAMAR logon and
(school.kiwi) pasted session cookies all work in the browser. Tasks, settings and
export/import are local to the tab/site storage; secrets never persist on the web.
Android and desktop remain the native platforms; desktop runs the same shared UI
with a desktop-shaped shell (sidebar, wide two-column dashboard). The legacy JS
target was not restored; Wasm only for web.

Toolchain (already in repo): Kotlin 2.4.21, Compose Multiplatform 1.12.2, AGP 9.5.3,
Gradle KTS, Ktor 3.6, JDK 21.

## 2. Module layout

```
:core              shared, UI-free: models, provider SPI, KAMAR provider,
                   public-feed provider, storage, network
:app:shared        shared Compose UI: theme, shell, navigation, screens
:app:androidApp    Android entry point (Activity, permissions)
:app:webApp        Web entry point (Kotlin/Wasm viewport, index.html; Cloudflare Workers)
:app:desktopApp    Desktop entry point (Compose Desktop window; bundled JRE)
iosApp             iOS SwiftUI host + Xcode project (embeds shared.framework)
```

The shared module also builds `iosArm64` and `iosSimulatorArm64` static
frameworks. iOS actuals live in `core/src/iosMain` and `app/shared/src/iosMain`:
`NSUserDefaults` KV, Keychain secrets (`KeychainSettings`), Ktor Darwin engine,
UIKit URL/document presentation, and a `WKWebView` portal login that harvests
`sk`/`skcsrf` from `WKHTTPCookieStore` after the logout link appears.

Deleted from the generated wizard scaffold: `:server` (local-first, no central server
exists). The iOS scaffold was later restored as `iosApp` + `iosArm64` /
`iosSimulatorArm64` targets above (the older `:app:iosApp` module name is gone).
JVM targets of `:core` and `:app:shared` remain; they host the desktop app and the
unit tests. Desktop release packaging runs
with ProGuard shrinking disabled (it strips the ServiceLoader-loaded Ktor Java
engine, crashing launch) and includes the `java.net.http` module in the runtime
image for that engine. Desktop portal login runs in an embedded Chromium (JCEF):
its per-OS native bundle is extracted at packaging time into `lib/app/cef` and put
on `java.library.path` by the launcher (the dev `run` task swaps the packaged
`$APPDIR` path for the build-dir extraction); a CEF init failure falls back to the
paste-cookies dialog.

Dependency direction: entry points, then app:shared, then core. Core knows nothing
about Compose.

## 3. Domain model (`core/model`)

```
School(id, name, portalUrl, providerType, wsUrl?, logoUrl?, availability)
TimetableSlot(date, period, startTime?, subject, room?, teacher?, attendanceCode?)
TimetableWeek(weekNumber?, prevWeek?, nextWeek?, days, students, accountName?)
Notice(id, date, category, title, body)
CalendarEvent(id, date, title, kind)          // school events, holidays, assessments
AttendanceSummary(present, late, justified, unjustified, other, unmarked)
NceaStandard(id, name, credits, achievedAt, result)
Task(id, title, due?, notes?, done)          // local-only manual tasks
AppSettings(themeMode, dynamicColor, startScreen, remindersEnabled, dashboard cards)
PortalAccount(id, name, cookies, expired)    // several saved logins per school
```

All serialisable (kotlinx-serialization). The shape supports multiple saved portal
accounts and caregiver children without schema churn; the school platform decides
what a login can see.

## 4. Provider SPI (`core/provider`)

```kotlin
interface SchoolProvider {
    val type: ProviderType
    val capabilities: Set<Capability>   // Notices, Timetable, Calendar, Attendance, Ncea, ...
    suspend fun probe(schoolUrl: String): ProbeResult   // never throws; Failed if nothing found
    suspend fun logon(school: School, credentials: Credentials): PortalSession
    suspend fun logoff(school: School, session: PortalSession)
    suspend fun notices(school: School, session: PortalSession?, date: LocalDate): List<Notice>
    // Phase 2+: timetable, calendar, attendance, ncea, same session-in, list-out pattern
}
```

- A provider is discovered for a school by probing: try KAMAR web services
  (`GetSettings`), then public feeds (RSS), else "portal-only" (link-out capability only).
- Providers never touch storage or UI. They get an injected `HttpClient`, so tests use
  Ktor's `MockEngine` and no live school is contacted in tests.
- No fake providers, no hardcoded schools. If a school exposes nothing, the app still
  works as a dashboard shell with portal link-out and manual tasks.

## 5. What the school platforms actually expose (research findings)

### KAMAR web services (unofficial, community-documented, stable for years)

- Endpoint: `POST https://<portal>/api/api.php`, body
  `application/x-www-form-urlencoded`.
- Initial `Key=vtku`; commands: `GetSettings`, `Logon`, `Logoff`, `GetGlobals`,
  `GetCalendar`, `GetEvents`, `GetNotices`, `GetStudentTimetable`, `GetStudentAttendance`,
  `GetStudentAbsenceStats`, `GetStudentDetails`, `GetStudentNCEASummary`,
  `GetStudentOfficialResults`, `GetStudentResults`, `GetStudentGroups`,
  `GetStudentPastoral`.
- `Logon` returns a session `Key` plus `LogonLevel` (a school-specific user-type index).
- Server checks app-ish headers (`X-Requested-With: nz.co.KAMAR`,
  `User-Agent: KAMAR/… CFNetwork/…`), which the provider sends.
- Responses are XML by default; each school's admin controls per-user-level feature
  availability (`UserAccess` in `GetSettings`). The app must read that matrix and show
  only what the school grants.
- Timetable needs `Grid = "<year>TT"` and pairs with `GetGlobals` for period times;
  attendance uses the JULOP code system.

### school.kiwi (what Freyberg actually runs)

- It is KAMAR's newer hosted web-portal platform (its RSS feed literally identifies as
  "KAMAR Web Portal"), but it is not the classic portal: `freyberg.school.kiwi`
  serves a server-rendered PHP app and does not expose `/api/api.php` (404, verified
  with correct KAMAR headers).
- Public, no login: daily notices via `https://<school>/rss` (RSS 2.0, verified
  working) and public calendar/notices/enrolment pages.
- Login: `POST /auth/login/token` with a per-session CSRF field, guarded by Cloudflare
  Turnstile. Non-browser clients fail silently (302 home, no error). This is why the
  app's authenticated flow must run a real login once, in a WebView or Custom Tab,
  then carry the session cookies (`sk`, `skcsrf`) it earns. Data endpoints are not
  Turnstile-gated.

### Authenticated surface (verified against a real student session, Dec 2026)

All pages are server-rendered HTML; no JSON API exists. Parsed with CSS-class
selectors, defensively.

| Endpoint | Contents | Parse notes |
|----------|----------|-------------|
| `/attendance`, `/attendance/week/{n}` | The week's timetable AND per-period attendance in one page (Freyberg presents them together; there is no separate timetable page) | Day blocks `div.tt-day-YYYY-MM-DD`; per period: `h6` name, `small` start time, `strong` class code, `.attendance-icon` JULOP code, trailing `small`s for teacher (often blank) and room |
| `/results_summary` | NZQA qualifications, NCEA credit summary (NA/A/M/E counts, endorsements, UE literacy, credits attempted vs achieved) | tables + `#ncea-chart` |
| `/results_list` | per-standard results: sections (`th.results-section-level` = NCEA level or School Assessments, header "N credits earned"), class groups (`tr.sk_thead`), standard rows (`result_title` kbd grade + `<b>CODE - Name</b>`, `result-credits`, `result-value`) | HTML |
| `/results_all`, `/results_awards` | per-standard detail, awards | HTML, rendered natively by the generic portal-page renderer |
| `/notices` | authenticated daily notices (same content as the public RSS) | HTML |
| `/calendar/month/{y}/{m}` | month grid: `td` cells with `calendar-date` day numbers and `calendar-events` badge links (`data-calendar-item-type`), prev/next month links | HTML |
| `/student_details` | NSN, names, DOB, first attendance | table |
| `/absence_report` | a form for *reporting* future absences (Today/Tomorrow + type + reason), not statistics | HTML |
| `/reports` | school report documents | HTML, PDF links |
| `/groups`, `/financial`, `/caregiver_details`, `/medical_details`, `/results_awards` | groups, finances, caregiver and medical details, awards | HTML, rendered natively from generic blocks (headings, paragraphs, tables, links) |
| `/careers_pathways` | standards by sector with the student's results | HTML, same generic blocks; in-page anchors stay text, job links open in the browser |
| `/absence_report` | the absence-reporting form | HTML, dedicated native form (CSRF captured fresh, multipart POST), verified field-for-field in a real browser |
| `/details/change_password`, `/details/data_sharing`, `/courseselection` | password change, per-service sharing consents, course programmes when open | HTML, one generic native form renderer: intro blocks plus parsed fields (hidden carried verbatim, radios grouped by name, submit label from the page), submitted urlencoded or multipart per the form's enctype; the child-switch modal form riding on every page is skipped when locating the page's own form |
| `/students/profile` | profile photo (binary image) | image |
| `/auth/logout` | ends the session | |

The pages carry a "Switch Account" control, which is how a caregiver moves between
children. That is the hook for the Phase 5 multi-child flow.

Caregiver multi-child (verified against a real caregiver session, December 2026): the
account menu carries a "Profile Switcher" — one `button.dropdown-item[data-href]` per
child, the active child `active disabled` with a token-less data-href. For sessions
where the sibling button has `no-auth-required`, switching is a plain GET of the
sibling's data-href with the same cookies; the portal then serves that child's data.
Password-gated switches (the `modal-switch-login` path) stay out of scope: Dayline
never replays passwords it did not store. The switcher is parsed from every
authenticated page fetch (TimetableWeek.students), and the More tab shows it only
when more than one child is listed.

Saved logins: several portal accounts can live on one device (shared computer). Each
keeps its own captured session in the secure store; the active one is what every
fetch uses, and switching accounts never signs the others out. The account display
name comes from the account menu (`strong` in the first dropdown header) at harvest
time and is refreshed from each week fetch.

### Consequence for the MVP

Dayline ships two real providers: `KamarProvider` (full WS client) and
`KiwiPublicProvider` (RSS notices and portal link-out). Onboarding probes and picks
what the school supports. No fake integration anywhere.

## 6. Technical limitations (honest list)

1. **school.kiwi portals have no JSON API.** Authenticated data is server-rendered
   HTML parsed with class selectors. It is stable (a hosted product) but unofficial:
   a school.kiwi redesign could break parsers. Parsed defensively, failures degrade to
   cached or empty states.
2. **The login is Turnstile-gated**, so authenticated data needs a WebView login:
   Android WebView, iOS WKWebView, or desktop embedded Chromium (JCEF). The
   portal's CSP forbids framing, and the web build pastes session cookies instead.
3. **CORS blocks every school fetch from a browser** (verified December 2026): the
   school server sends no `Access-Control-Allow-Origin`, so no web page could fetch
   even the public RSS feed cross-origin, and the Turnstile login cannot run
   cross-origin either (§2). The wasm companion therefore routes portal fetches
   through a same-origin Cloudflare Worker proxy (`worker/`): strictly allowlisted
   paths only, cookies forwarded as `X-Portal-Cookie` and injected server-side,
   nothing stored. That makes public notices and classic KAMAR username/password
   logon work on the web; school.kiwi accounts instead paste their session cookies
   (the login itself cannot be proxied), kept only in tab memory.
4. **KAMAR WS is opt-in per school** for schools on classic hosting. An admin must
   enable it and can restrict it by user level.
5. **Header gating.** Classic WS may reject requests without official-app headers; the
   provider sends them, but a server could further restrict (contract versions, say).
6. **No official auth flow** (no OAuth): passwords go once, over HTTPS, straight from
   the device to the school server, and are not stored on web (see section 7).
7. **Caregiver multi-child flow** rides on the portal's "Switch Account" control
   (verified against a real caregiver session, December 2026; see above).

## 7. Storage and security

| Concern | Approach |
|---------|----------|
| School config, cached feeds | A ~40-line owned `KVStore` interface (SharedPreferences on Android, `localStorage` via `js()` interop on web, `Preferences` on JVM), chosen over a settings library after its wasmJs variant broke against the new Kotlin/Wasm wrappers; JSON-serialised values |
| Portal password | On Android, Android Keystore-backed AES/GCM ciphertext in app storage. On desktop, AES-256/GCM ciphertext in `~/.dayline/` (key in an owner-only file; no OS keyring binding). On web, never persisted; held in memory for the tab's lifetime only |
| Session keys | Same secure store as passwords; short-lived, re-logon on expiry |
| Transport | HTTPS only, to the school's own host |
| Telemetry | None. No dependency that phones home |
| iOS notes | Client, login, Keychain secrets, UserDefaults KV, tasks, export/import, portal pages, local UNUserNotificationCenter reminders (tasks at 08:00 on their due date, next/first class ten minutes before) and background session keep-alive (`BGAppRefreshTask` id `org.eu.blake7.dayline.refresh`, earliest 15 minutes after backgrounding, sharing `SessionKeepAlive.refresh` with Android's 15-minute WorkManager keep-alive) work. iOS CI builds an unsigned `.ipa` (sideload/re-sign via AltStore/Sideloadly) and an unsigned simulator `.app`; a directly signed IPA/App Store build needs Apple signing credentials |
| Export/import | All local data as a JSON bundle (roadmap Phase 4, format reserved in model design) |

`SecureStore` is an `expect/actual` in core. The Android actual uses Keystore crypto;
the desktop actual encrypts secrets with AES-GCM under `~/.dayline/` (owner-only
files, key kept alongside — at-rest obfuscation, not an OS keystore); the web and
unit-test actual is memory-only, so secrets do not survive a reload. The "never
plaintext passwords" promise is enforceable in one place.

## 8. UI architecture

- Compose Material 3, light and dark themes, one design system in `app:shared/theme`.
- Hand-rolled navigation: a sealed `Screen` set, a `Navigator` (StateFlow) and back
  handling on Android. No navigation dependency, which avoids wasm-support risk for
  about 40 lines of code. Revisited if routing grows teeth.
- One `AppViewModel` owns app state (config, session, screens); feature state is
  per-screen. State hoisted, no DI framework.

## 9. Testing

- `core` common tests: KAMAR request-shape (form body, headers, key flow) against
  `MockEngine`; XML parsing of recorded response fixtures; storage round-trips.
- Provider fixtures live as string constants in the test file, real recorded XML, no
  network in tests.
- UI: keep logic in ViewModels; manual smoke on device and wasm browser for now.
