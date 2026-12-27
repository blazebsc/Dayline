package org.eu.blake7.dayline.core.storage

import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import org.eu.blake7.dayline.core.model.AppSettings
import org.eu.blake7.dayline.core.model.CookieSession
import org.eu.blake7.dayline.core.model.Credentials
import org.eu.blake7.dayline.core.model.Notice
import org.eu.blake7.dayline.core.model.PortalAccount
import org.eu.blake7.dayline.core.model.PortalAccountList
import org.eu.blake7.dayline.core.model.School
import org.eu.blake7.dayline.core.model.Task
import org.eu.blake7.dayline.core.model.TimetableWeek

/**
 * Local-first persistence: school config, profile and cached feeds in key-value
 * storage; credentials in [SecureStore]. Everything is JSON-encoded so the export
 * format (roadmap Phase 4) matches the on-disk shape.
 */
class SchoolStore(
    private val settings: KVStore,
    private val secure: SecureStore,
) {
    private val json = Json { ignoreUnknownKeys = true }

    // ---- school config -------------------------------------------------------

    fun loadSchool(): School? = settings.get(KEY_SCHOOL)
        ?.let { runCatching { json.decodeFromString<School>(it) }.getOrNull() }

    fun saveSchool(school: School) = settings.put(KEY_SCHOOL, json.encodeToString(school))

    // ---- app settings (theme, start screen, dashboard cards) -------------------

    fun loadSettings(): AppSettings =
        settings.get(KEY_SETTINGS)
            ?.let { runCatching { json.decodeFromString<AppSettings>(it) }.getOrNull() }
            ?: AppSettings()

    fun saveSettings(value: AppSettings) = settings.put(KEY_SETTINGS, json.encodeToString(value))

    // ---- credentials (secure) ------------------------------------------------

    suspend fun saveCredentials(schoolId: String, credentials: Credentials) =
        secure.putSecret("$KEY_CREDENTIALS$schoolId", json.encodeToString(credentials))

    suspend fun loadCredentials(schoolId: String): Credentials? =
        secure.getSecret("$KEY_CREDENTIALS$schoolId")
            ?.let { runCatching { json.decodeFromString<Credentials>(it) }.getOrNull() }

    suspend fun clearCredentials(schoolId: String) = secure.removeSecret("$KEY_CREDENTIALS$schoolId")

    // ---- portal accounts (school.kiwi platforms; several logins per device) ----

    /**
     * Saved accounts live in the secure store: captured session cookies are secrets,
     * exactly like the single session they replace. Pre-accounts installs migrate
     * their one stored session into a single unnamed account on first read.
     */
    suspend fun loadPortalAccounts(schoolId: String): PortalAccountList {
        secure.getSecret("$KEY_PORTAL_ACCOUNTS$schoolId")
            ?.let { runCatching { json.decodeFromString<PortalAccountList>(it) }.getOrNull() }
            ?.let { return it }
        val legacy = loadPortalSession(schoolId) ?: return PortalAccountList()
        return PortalAccountList(
            accounts = listOf(PortalAccount(id = "a0", name = "", cookies = legacy)),
            activeId = "a0",
        )
    }

    suspend fun savePortalAccounts(schoolId: String, list: PortalAccountList) =
        secure.putSecret("$KEY_PORTAL_ACCOUNTS$schoolId", json.encodeToString(list))

    suspend fun clearPortalAccounts(schoolId: String) {
        secure.removeSecret("$KEY_PORTAL_ACCOUNTS$schoolId")
        secure.removeSecret("$KEY_PORTAL_SESSION$schoolId") // pre-accounts legacy copy
    }

    private suspend fun loadPortalSession(schoolId: String): CookieSession? =
        secure.getSecret("$KEY_PORTAL_SESSION$schoolId")
            ?.let { runCatching { json.decodeFromString<CookieSession>(it) }.getOrNull() }

    // ---- cached feeds --------------------------------------------------------

    /**
     * Merges the fetched notices into the accumulating local history (roadmap Phase 3:
     * searchable history), deduped by id with the fresh fetch winning, newest first.
     * ponytail: 500-notice cap bounds KV growth; raise it when a real school needs more.
     */
    fun cacheNotices(schoolId: String, notices: List<Notice>) {
        val byId = cachedNotices(schoolId).associateBy { it.id } + notices.associateBy { it.id }
        val history = byId.values.sortedByDescending { it.date }.take(500)
        settings.put("$KEY_NOTICES$schoolId", json.encodeToString(history))
    }

    fun cachedNotices(schoolId: String): List<Notice> =
        settings.get("$KEY_NOTICES$schoolId")
            ?.let { runCatching { json.decodeFromString<List<Notice>>(it) }.getOrNull() }
            ?: emptyList()

    // ---- tasks (local, no account; wiped by clearAll with everything else) ----

    fun loadTasks(): List<Task> =
        settings.get(KEY_TASKS)
            ?.let { runCatching { json.decodeFromString<List<Task>>(it) }.getOrNull() }
            ?: emptyList()

    fun saveTasks(tasks: List<Task>) = settings.put(KEY_TASKS, json.encodeToString(tasks))

    // ---- cached timetable week (feeds the Android reminder worker) -------------

    fun cacheWeek(schoolId: String, week: TimetableWeek) =
        settings.put(keyWeek(schoolId), json.encodeToString(week))

    fun cachedWeek(schoolId: String): TimetableWeek? =
        settings.get(keyWeek(schoolId))
            ?.let { runCatching { json.decodeFromString<TimetableWeek>(it) }.getOrNull() }

    /**
     * Cumulative cache of fetched weeks, keyed by the week's first day, the pool the
     * absence statistics aggregate over without re-fetching. Keyed by date, not week
     * number, so year rollover cannot collide.
     * ponytail: 45-week cap bounds KV growth; enough for a full school year.
     */
    fun cacheAttendanceWeek(schoolId: String, week: TimetableWeek, accountKey: String = "") {
        val key = week.days.minOfOrNull { it.date.toString() } ?: return
        val map = cachedAttendanceWeekMap(schoolId, accountKey).toMutableMap()
        map[key] = week
        val trimmed = map.entries.sortedBy { it.key }.takeLast(45).associate { it.key to it.value }
        settings.put(attendanceWeeksKey(schoolId, accountKey), json.encodeToString(trimmed))
    }

    fun cachedAttendanceWeeks(schoolId: String, accountKey: String = ""): List<TimetableWeek> =
        cachedAttendanceWeekMap(schoolId, accountKey).values
            .sortedByDescending { it.days.minOfOrNull { d -> d.date } ?: LocalDate(1970, 1, 1) }

    // Account-scoped so shared-device logins / caregiver children never mix weeks
    // in the attendance stats walk. Empty accountKey keeps the legacy single-account key.
    private fun attendanceWeeksKey(schoolId: String, accountKey: String): String =
        if (accountKey.isEmpty()) "$KEY_WEEKS$schoolId" else "$KEY_WEEKS$schoolId:$accountKey"

    private fun cachedAttendanceWeekMap(schoolId: String, accountKey: String): Map<String, TimetableWeek> =
        settings.get(attendanceWeeksKey(schoolId, accountKey))
            ?.let { runCatching { json.decodeFromString<Map<String, TimetableWeek>>(it) }.getOrNull() }
            ?: emptyMap()

    // ---- lifecycle -----------------------------------------------------------

    /** Wipes every local trace of the user (school switch / sign-out of life). */
    suspend fun clearAll() {
        settings.clear()
        secure.clearAll()
    }

    // ---- export / import (roadmap Phase 4 JSON bundle) ------------------------

    /**
     * Everything local as one JSON bundle. Secrets (passwords, portal sessions) live in
     * [SecureStore], never in the KV settings, so they cannot end up in a bundle;
     * import asks for credentials again, like a fresh install on the web.
     * ponytail: bundle rides the clipboard, not platform file pickers; add per-platform
     * file plumbing when someone needs bigger-than-clipboard exports.
     */
    fun exportBundle(): String = json.encodeToString(
        Bundle(format = BUNDLE_FORMAT, version = 1, entries = settings.all()),
    )

    /** Restores a bundle written by [exportBundle]. Null on success, else a reason. */
    fun importBundle(bundleText: String): String? {
        val bundle = runCatching { json.decodeFromString<Bundle>(bundleText) }.getOrNull()
            ?: return "That is not a Dayline export."
        if (bundle.format != BUNDLE_FORMAT) return "Unsupported export format."
        for ((key, value) in bundle.entries) settings.put(key, value)
        return null
    }

    @kotlinx.serialization.Serializable
    private data class Bundle(val format: String, val version: Int, val entries: Map<String, String>)

    companion object {
        private const val BUNDLE_FORMAT = "dayline-bundle"

        const val KEY_SCHOOL = "school"
        const val KEY_SETTINGS = "settings"
        const val KEY_CREDENTIALS = "credentials:"
        const val KEY_PORTAL_SESSION = "portalsession:"
        const val KEY_PORTAL_ACCOUNTS = "portalaccounts:"
        const val KEY_NOTICES = "notices:"
        const val KEY_TASKS = "tasks"
        const val KEY_WEEKS = "weeks:"

        /** KV key of the most recently fetched timetable week, for the Android worker. */
        fun keyWeek(schoolId: String): String = "week:$schoolId"
    }
}
