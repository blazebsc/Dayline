package org.eu.blake7.dayline.core.provider

import kotlinx.datetime.LocalDate
import org.eu.blake7.dayline.core.model.Credentials
import org.eu.blake7.dayline.core.model.Notice
import org.eu.blake7.dayline.core.model.PortalSession
import org.eu.blake7.dayline.core.model.ProviderType
import org.eu.blake7.dayline.core.model.School

/** What a school's platform lets Dayline do. The SPI grows per roadmap phase. */
enum class Capability { Notices, Timetable, Calendar, Attendance, Ncea }

sealed interface ProbeResult {
    /** The platform answered and identified itself. */
    data class Success(
        val capabilities: Set<Capability>,
        val schoolName: String?,
        /** For KAMAR_WS: the exact web services endpoint to use. */
        val wsUrl: String? = null,
        val logoUrl: String? = null,
        /** Per-feature switches the platform itself reported (KAMAR UserAccess). */
        val availability: Map<Capability, Boolean> = emptyMap(),
    ) : ProbeResult

    /** Nothing usable found at this URL (the app can still save it as a portal link). */
    data object Failed : ProbeResult
}

/** Thrown when a platform operation is unavailable for this school/provider. */
class ProviderException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * One integration with one school platform. Implementations are stateless: sessions
 * are passed in, so the app owns storage and lifetime.
 */
interface SchoolProvider {
    val type: ProviderType

    /** What this platform can serve, assuming the school has enabled it. */
    val capabilities: Set<Capability>

    /**
     * Probe a school base URL (e.g. https://freyberg.school.kiwi) to detect this
     * platform. Must never throw: returns [ProbeResult.Failed] on anything unexpected.
     */
    suspend fun probe(schoolUrl: String): ProbeResult

    /** Authenticate; only meaningful for providers whose probe reported account features. */
    suspend fun logon(school: School, credentials: Credentials): PortalSession =
        throw ProviderException("This school platform does not support accounts")

    suspend fun logoff(school: School, session: PortalSession) {}

    /** Notices for one day. [session] may be null for unauthenticated providers. */
    suspend fun notices(school: School, session: PortalSession?, date: LocalDate): List<Notice>
}
