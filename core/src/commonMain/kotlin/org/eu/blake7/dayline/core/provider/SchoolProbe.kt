package org.eu.blake7.dayline.core.provider

import io.ktor.client.HttpClient
import io.ktor.client.plugins.api.SendingRequest
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.request.get
import io.ktor.client.request.url
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import io.ktor.http.takeFrom
import org.eu.blake7.dayline.core.storage.proxyBaseUrl

/**
 * Web only: rewrite every portal fetch to the same-origin Worker proxy
 * (`/api/proxy?url=<original>`). Browsers forbid reading cross-origin responses
 * (the portal sends no CORS headers) and forbid setting Cookie headers, so the
 * cookie Ktor attached rides as X-Portal-Cookie and the Worker injects it
 * server-side where same-origin rules do not apply. Native targets never
 * install this (proxyBaseUrl() is null there).
 *
 * ponytail: rewrite-everything is fine while the proxy allowlists paths
 * strictly; per-host opt-in if the allowlist ever grows teeth.
 */
private val ProxyRewrite = createClientPlugin("DaylineProxy") {
    on(SendingRequest) { request, _ ->
        val base = proxyBaseUrl()
        if (base != null) {
            val original = request.url.build().toString()
            val cookies = request.headers.getAll(HttpHeaders.Cookie).orEmpty().joinToString("; ")
            if (cookies.isNotEmpty()) {
                request.headers.remove(HttpHeaders.Cookie)
                request.headers.append("X-Portal-Cookie", cookies)
            }
            request.url {
                takeFrom(Url(base))
                pathSegments = listOf("api", "proxy")
                parameters.append("url", original)
            }
        }
    }
}

/** Creates the platform default Ktor client (Android engine / Wasm fetch via the proxy). */
fun daylineHttpClient(): HttpClient = HttpClient {
    expectSuccess = false // providers inspect status bodies themselves
    if (proxyBaseUrl() != null) install(ProxyRewrite)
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
