package org.eu.blake7.dayline.core.provider

import io.ktor.client.HttpClient
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Parameters
import kotlinx.datetime.LocalDate
import org.eu.blake7.dayline.core.model.Credentials
import org.eu.blake7.dayline.core.model.Notice
import org.eu.blake7.dayline.core.model.PortalSession
import org.eu.blake7.dayline.core.model.ProviderType
import org.eu.blake7.dayline.core.model.School

/**
 * Client for classic KAMAR web services (`POST {portal}/api/api.php`,
 * url-encoded commands, XML responses). Community-documented since 2016; responses are
 * parsed defensively because the format is unofficial and school-configurable.
 */
class KamarProvider(private val http: HttpClient) : SchoolProvider {

    override val type = ProviderType.KAMAR_WS

    // Web services can serve all of these; the school's UserAccess matrix (GetSettings)
    // decides per user level what is actually allowed. Enforced when those features ship.
    override val capabilities = setOf(
        Capability.Notices, Capability.Timetable, Capability.Calendar,
        Capability.Attendance, Capability.Ncea,
    )

    override suspend fun probe(schoolUrl: String): ProbeResult {
        val wsUrl = wsEndpoint(schoolUrl)
        val xml = runCatching { call(wsUrl, mapOf("Command" to "GetSettings", "Key" to INITIAL_KEY)) }
            .getOrNull() ?: return ProbeResult.Failed
        val root = runCatching { Xml.parse(xml) }.getOrNull() ?: return ProbeResult.Failed
        if (root.text("ErrorCode") != "0" && root.tag != "SettingsResults") {
            // Some servers return the error inside a different root; accept any root
            // that carries a SchoolName.
            if (root.first("SchoolName") == null) return ProbeResult.Failed
        }
        val schoolName = root.text("SchoolName").ifEmpty { null }
        val logo = root.text("LogoPath").ifEmpty { null }
        return ProbeResult.Success(
            capabilities = capabilities,
            schoolName = schoolName,
            wsUrl = wsUrl,
            logoUrl = logo?.takeIf { it.startsWith("http") },
        )
    }

    override suspend fun logon(school: School, credentials: Credentials): PortalSession {
        val wsUrl = school.wsUrl ?: wsEndpoint(school.portalUrl)
        val xml = call(
            wsUrl,
            mapOf(
                "Command" to "Logon",
                "Key" to INITIAL_KEY,
                "Username" to credentials.username,
                "Password" to credentials.password,
            ),
        )
        val root = Xml.parse(xml)
        val errorCode = root.text("ErrorCode")
        if (errorCode != "0") throw ProviderException("KAMAR logon failed (error $errorCode)")
        if (!root.text("Success").equals("YES", ignoreCase = true)) {
            throw ProviderException("KAMAR rejected the logon")
        }
        val key = root.text("Key")
        if (key.isEmpty()) throw ProviderException("KAMAR returned no session key")
        return PortalSession(
            key = key,
            logonLevel = root.text("LogonLevel").toIntOrNull(),
            studentId = root.text("CurrentStudent").ifEmpty { null },
        )
    }

    override suspend fun logoff(school: School, session: PortalSession) {
        val wsUrl = school.wsUrl ?: return
        runCatching {
            call(wsUrl, mapOf("Command" to "Logoff", "Key" to session.key))
        }
    }

    override suspend fun notices(school: School, session: PortalSession?, date: LocalDate): List<Notice> {
        val key = session?.key ?: throw ProviderException("Sign in to read notices from KAMAR")
        val wsUrl = school.wsUrl ?: wsEndpoint(school.portalUrl)
        val xml = call(
            wsUrl,
            mapOf(
                "Command" to "GetNotices",
                "Key" to key,
                "Date" to date.formatKamar(),
                "ShowAll" to "NO",
            ),
        )
        val root = Xml.parse(xml)
        if (root.text("ErrorCode").toIntOrNull()?.let { it != 0 } == true) {
            throw ProviderException("KAMAR returned error ${root.text("ErrorCode")}")
        }
        val out = mutableListOf<Notice>()
        for (notice in root.all("GeneralNotice")) {
            val title = notice.text("Title")
            if (title.isEmpty()) continue
            out.add(
                Notice(
                    id = "${school.id}-$date-${out.size}",
                    date = date,
                    category = notice.text("Level").ifEmpty { "All" },
                    title = title,
                    body = notice.text("Body"),
                ),
            )
        }
        return out
    }

    private suspend fun call(wsUrl: String, params: Map<String, String>): String {
        val response = http.post(wsUrl) {
            header("X-Requested-With", "nz.co.KAMAR")
            header("User-Agent", USER_AGENT)
            setBody(
                FormDataContent(
                    Parameters.build {
                        params.forEach { (key, value) -> append(key, value) }
                    },
                ),
            )
        }
        return response.bodyAsText()
    }

    companion object {
        /** Fixed key used by every client for the initial Logon/GetSettings calls. */
        const val INITIAL_KEY = "vtku"

        /**
         * Servers gate the API on official-app-looking requests; mimic the documented
         * iOS client header set.
         */
        const val USER_AGENT = "KAMAR/2.76.1 CFNetwork/758.4.3 Darwin/15.5.0"

        /** Classic endpoint path; schools without it simply fail the probe. */
        fun wsEndpoint(schoolUrl: String): String =
            schoolUrl.trimEnd('/') + "/api/api.php"
    }
}

/** KAMAR expects d/M/yyyy (e.g. 1/12/2026). */
internal fun LocalDate.formatKamar(): String = "$day/${month.ordinal + 1}/$year"
