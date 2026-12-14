# Dayline Product Spec

Dayline is an independent, open-source frontend for school portals, starting with
KAMAR and `school.kiwi` schools. Existing school apps are usually little more than a
WebView full of links. Dayline replaces that with a genuinely useful app: one
dashboard for the school day, native navigation, offline caching and notifications.
School data stays under the student or parent's own login.

Dayline is not Freyberg-specific. Every school config lives in data; every platform
integration lives behind a provider interface.

## Target platforms

| Platform | Priority | Notes |
|----------|----------|-------|
| Android  | 1        | Primary daily-driver target |
| Web      | limited  | Restored December 2026 as a companion: tasks, settings, export/import and portal links. Live school data stays Android-only (no CORS headers from the portal, Turnstile login); importing an Android export shows its saved data |
| iOS      | later    | Shared code already multiplatform; defer UI |
| Desktop  | later    | Free bonus of the shared codebase, not a goal |

## Users

Students and parents both use Dayline with their own portal credentials. Dayline is a
frontend: every byte of private data is fetched with the user's own session, so it can
only ever show what that account can see in the portal itself. Where a platform
exposes multiple children to a caregiver account, the caregiver picks a child to view.

Onboarding does not ask which one you are. The school platform decides what your
login can see, and Dayline shows exactly that.

## Features (long-term)

1. **Dashboard**, a personalised view of the day: next class, due tasks, notices, events.
2. **Timetable**, daily and weekly views with classes, times, rooms, teachers.
3. **Calendar** for school events, assessments, holidays and personal overlays.
4. **Attendance** summaries and history from legitimate API access.
5. **Academic results**: NCEA credits, standards, progress where the platform provides it.
6. **Notices**, a searchable feed of daily notices and announcements.
7. **Homework and assessments**, a personal task list with due dates and reminders.
8. **Notifications** for upcoming classes, deadlines, events and personal reminders.
9. **Resources**: quick links to school websites and learning platforms.
10. **Portal access**, one tap to the real portal when needed.

## Privacy commitments

- Local-first: all user data is stored on-device by default.
- Sensitive values (portal passwords, session keys) are stored via platform secure
  storage, never in plaintext. On the web no password is persisted at all, because
  browsers have no equivalent of a hardware keystore, so the password is kept in
  memory for the tab's lifetime only.
- No cloud account, no analytics, no telemetry, no central collection.
- School-specific configuration is data, never code.
- Import and export of all local data (JSON).
- The app talks only to the school's own servers.

## School onboarding

1. Enter the portal URL manually (e.g. `https://freyberg.school.kiwi`), or
2. pick from a downloaded directory list. The directory is an optional convenience;
   the app never requires it, and custom domains work the same way.

The app probes the URL, detects what the school exposes (KAMAR web services, public
feeds, or portal only), and configures itself accordingly. Saved config can be edited
or replaced later. No central server is ever needed.

## Non-goals (v1)

- Being a data source. Dayline mirrors what the school's own systems expose.
- Bypassing any authorisation model. Ever.
- Replacement for the school's official absence-reporting or payment flows. Deep link
  to the portal instead.

## Open questions

- Does any school.kiwi-hosted school expose KAMAR web services? Freyberg's does not
  expose `/api/api.php` (see ARCHITECTURE.md for the KAMAR section).
- Caregiver multi-child logon shape on real KAMAR servers. Verify with a real account.
