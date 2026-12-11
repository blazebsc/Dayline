package org.eu.blake7.dayline.core.provider

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText

/** Creates the platform default Ktor client (Android engine / JS fetch / Wasm fetch). */
fun daylineHttpClient(): HttpClient = HttpClient {
    expectSuccess = false // providers inspect status bodies themselves
}

/**
 * Onboarding probe: given whatever URL the user typed, work out what the school
 * exposes and build a [org.eu.blake7.dayline.core.model.School]. Never throws; always
 * yields a school (worst case: PORTAL_ONLY with the host as name).
 */
class SchoolProbe(
    private val http: HttpClient,
    private val kamar: KamarProvider = KamarProvider(http),
    private val public: KiwiPublicProvider = KiwiPublicProvider(http),
) {

    suspend fun probeSchool(rawUrl: String): org.eu.blake7.dayline.core.model.School {
        val base = normalizeUrl(rawUrl)
        val host = hostOf(base)
        val fallback = org.eu.blake7.dayline.core.model.School(
            id = host,
            name = host,
            portalUrl = base,
            providerType = org.eu.blake7.dayline.core.model.ProviderType.PORTAL_ONLY,
        )
        val kamarResult = runCatching { kamar.probe(base) }.getOrNull()
        if (kamarResult is ProbeResult.Success) {
            return fallback.copy(
                name = kamarResult.schoolName ?: host,
                providerType = org.eu.blake7.dayline.core.model.ProviderType.KAMAR_WS,
                wsUrl = kamarResult.wsUrl,
                logoUrl = kamarResult.logoUrl,
                availability = kamarResult.availability.entries.associate { (cap, on) -> cap.name to on },
            )
        }
        val rssResult = runCatching { public.probe(base) }.getOrNull()
        if (rssResult is ProbeResult.Success) {
            return fallback.copy(
                name = homepageName(base, http) ?: host,
                providerType = org.eu.blake7.dayline.core.model.ProviderType.PUBLIC_FEED,
            )
        }
        return fallback
    }

    companion object {

        /**
         * The school's name from its homepage `<title>`. Titles like
         * "Freyberg High School - Portal" name the school in their longest part;
         * null when the page is unreadable or the title adds nothing over [url]'s host.
         */
        suspend fun homepageName(url: String, http: HttpClient): String? =
            runCatching {
                val html = http.get(url).bodyAsText()
                val title = Regex("(?is)<title[^>]*>(.*?)</title>").find(html)
                    ?.groupValues?.get(1)
                    ?.replace(Regex("\\s+"), " ")
                    ?.trim()
                    .orEmpty()
                title.split(" | ", " - ", " – ", " — ", " · ")
                    .maxByOrNull { it.length }
                    ?.trim()
                    ?.takeIf {
                        it.isNotEmpty() && !it.equals(hostOf(url), ignoreCase = true)
                    }
            }.getOrNull()

        /**
         * "freyberg.school.kiwi" → "https://freyberg.school.kiwi". Scheme is always
         * normalised to https (school portals are https; http input is upgraded).
         * Paths, queries and fragments are dropped, as they carry no config value.
         */
        fun normalizeUrl(raw: String): String {
            var url = raw.trim()
            if (url.isEmpty()) throw ProviderException("Empty URL")
            val scheme = Regex("(?i)^https?://").find(url)
            url = if (scheme != null) {
                "https://" + url.substring(scheme.value.length)
            } else {
                "https://$url"
            }
            val host = url.removePrefix("https://")
                .substringBefore('/').substringBefore('?').substringBefore('#')
            if (host.isEmpty()) throw ProviderException("No host in URL")
            return "https://$host"
        }

        fun hostOf(url: String): String =
            url.substringAfter("://").substringBefore('/').substringBefore(':')
    }
}
