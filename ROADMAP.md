# Dayline Roadmap

Phases are vertical slices. Each ends with something runnable on Android.
"Do not implement fake integrations" applies throughout: a phase only ships what a
real school exposes.

## Phase 0: Foundations (done)
KMP scaffold, Compose Multiplatform, toolchain verified.

## Phase 1: Shell and onboarding (done)
- Trimmed scaffold to Android and web targets
- Domain models, provider SPI, storage (KV store plus secure store)
- `KamarProvider` (GetSettings/Logon/Logoff) and `KiwiPublicProvider` (RSS notices)
- Onboarding: URL entry, probe, save, portal sign-in for KAMAR schools
- App shell: today/timetable/calendar/notices/more, light and dark themes
- Honest empty states for not-yet-wired features, portal link-out

Accepts: fresh install, enter `https://freyberg.school.kiwi`, the app detects the
public notices feed and shows real notices. Schools can be switched or reset later.

## Phase 2: Live authenticated data (done, verified on emulator)
- WebView login for school.kiwi portals (Turnstile-gated), session cookies captured
  into the secure store, expiry detection, re-login
- `KiwiSessionClient`: parses `/attendance` (week timetable + attendance codes in one
  page) and `/results_summary` (NCEA credits per year)
- Timetable screen with week navigation, dashboard next-class and attendance codes,
  NCEA credits card
- Verified against a real Freyberg student account on an emulator: sign in once, the
  week, attendance and credits load; the session survives app restarts
- KAMAR WS notices/calendar/timetable for classic-hosted schools, availability matrix
  from `GetSettings` gates visible features (shipped defensively: tolerant parser, tabs hide only on explicit false; still unverified against a real classic account, see blockers)

## Phase 3: Depth
- Attendance: week summary from the JULOP codes (shipped) plus absence statistics
  aggregated over the last 10 weeks or the full year, with an overall attendance
  percentage and weekly bar chart — the portal has no stats page (`/absence_report`
  is a form for reporting future absences), so Dayline walks the portal's own
  prev-week links from the current week, caches each week per account and sums the
  JULOP codes (shipped).
- NCEA summary and official results views (done: credits card on More pushes a
  Results screen with per-level sections, class groups and per-standard grades,
  parsed from `/results_list`, verified against a real session on the emulator).
  `/results_awards` verified as an empty table for this account — a populated
  awards page is needed before its parser can be written honestly.
- Calendar events and assessments (done: month view with navigation on the Calendar
  tab, parsed from the portal's month grid, verified against a real session).
  School-day awareness (done: the dashboard names the next class day across
  weekends, holidays and gaps in the loaded week).
- Searchable notices history (done: the local cache now accumulates, deduped and
  newest first, with a search field on the notices tab)

## Phase 4: Tasks and notifications (done)
- Manual homework and assessment tracker: local-only Task list with due dates, full
  screen pushed from the dashboard card, nothing shared with the school
- Local notifications, Android first: a 15-minute WorkManager pass covering tasks
  due, the next class and portal session keep-alive, plus an exact alarm ten minutes
  before the next class when Alarms & reminders access is granted from Settings;
  POST_NOTIFICATIONS requested at first launch. iOS schedules task/next-class
  reminders with UNUserNotificationCenter. Web stays notification-free for now
- Data export and import: JSON bundle of the local KV store via the clipboard, on all
  platforms. Secrets never leave the secure store, so they are structurally excluded

## Phase 5: Polish and release
- Design pass (typography, spacing, empty and error states), accessibility audit;
  settings screen shipped: theme mode, wallpaper colors, startup screen, dashboard
  cards, reminder toggle (all persisted, exported with the data bundle)
- Optional school directory (static JSON, non-blocking)
- Open-source packaging: CI builds (done: GitHub Actions runs core tests, Android
  debug build, and web wasm compile check) and signed release builds (done: local
  keystore wired via `keystore/keystore.properties`, gitignored; the same keystore is
  stored as `KEYSTORE_BASE64`/`KEYSTORE_PROPERTIES` repository secrets so tagged
  releases publish one signed installable APK). MIT licence added.
- Desktop app (done: Windows exe/msi, macOS dmg, Linux deb/rpm/AppImage via the
  `desktop` workflow; sidebar + wide dashboard layout; portal login in embedded
  Chromium/JCEF with paste-cookies fallback; sessions persist encrypted on desktop).
- Web companion (done: Wasm app behind the Cloudflare Worker proxy, deployed by the
  `cloudflare` workflow; classic KAMAR logon and pasted school.kiwi cookies).
- Caregiver multi-child flow (done, verified against a real caregiver account: the
  Profile Switcher is parsed from the pages already fetched, the More tab switches
  children via the portal's own no-auth-required switch URL and refetches)

## Phase 6: Beyond KAMAR
- Second platform provider (SchoolBridge, SchoolPoint, Edge, or similar) via the SPI
- iOS target shipped: SwiftUI host in `iosApp/`, shared Compose framework
  (`iosArm64` + `iosSimulatorArm64`), WKWebView portal login, Keychain secrets,
  UserDefaults storage, Ktor Darwin networking, local task/next-class reminders
  via UNUserNotificationCenter, and background session keep-alive via BGAppRefreshTask

## Blockers to resolve with real accounts
1. Does any school.kiwi school expose KAMAR WS? If none, authenticated student data
   on that platform stays out of scope until the platform offers a sanctioned API.
2. Caregiver logon response shape (children list) on current KAMAR servers.
3. Whether JSON responses are consistently available across KAMAR versions, or XML
   only. The current provider parses XML, the lowest common denominator.
