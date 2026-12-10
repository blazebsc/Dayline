package org.eu.blake7.dayline.core.provider

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.datetime.LocalDate
import org.eu.blake7.dayline.core.model.Notice
import org.eu.blake7.dayline.core.model.PortalSession
import org.eu.blake7.dayline.core.model.ProviderType
import org.eu.blake7.dayline.core.model.School

/**
 * Provider for school platforms that publish public, unauthenticated feeds only.
 * Verified against school.kiwi hosted portals (KAMAR's newer web portal), which serve
 * daily notices at `https://<school>/rss` with no login.
 */
class KiwiPublicProvider(private val http: HttpClient) : SchoolProvider {

    override val type = ProviderType.PUBLIC_FEED
    override val capabilities = setOf(Capability.Notices)

    override suspend fun probe(schoolUrl: String): ProbeResult {
        val rssUrl = rssEndpoint(schoolUrl)
        val body = runCatching { http.get(rssUrl).bodyAsText() }.getOrNull() ?: return ProbeResult.Failed
        if (!body.contains("<rss", ignoreCase = true)) return ProbeResult.Failed
        if (runCatching { Xml.parse(body) }.isFailure) return ProbeResult.Failed
        return ProbeResult.Success(capabilities, schoolName = null)
    }

    override suspend fun notices(school: School, session: PortalSession?, date: LocalDate): List<Notice> {
        val body = http.get(rssEndpoint(school.portalUrl)).bodyAsText()
        return parseRss(body, date)
    }

    companion object {
        fun rssEndpoint(schoolUrl: String): String = schoolUrl.trimEnd('/') + "/rss"
    }
}

/**
 * RSS 2.0 → notices. Items without a pubDate get [todayFallback].
 * <category> maps to the notice level (All / Juniors / …).
 */
internal fun parseRss(rss: String, todayFallback: LocalDate?): List<Notice> {
    val root = Xml.parse(rss)
    return root.all("item").mapIndexedNotNull { index, item ->
        val title = item.text("title")
        if (title.isEmpty()) return@mapIndexedNotNull null
        Notice(
            id = (item.text("guid").ifEmpty { "item$index" }).substringAfterLast('/'),
            date = parseRssDate(item.text("pubDate")) ?: todayFallback ?: return@mapIndexedNotNull null,
            category = item.text("category").ifEmpty { "All" },
            title = title,
            body = stripHtml(item.text("description")),
        )
    }
}

/**
 * RSS bodies are HTML fragments in CDATA (verified against school.kiwi: line breaks
 * arrive as <br>, <br/> and stray </br>): br variants become line breaks, any other
 * tags are dropped, entities are decoded last so "&lt;b&gt;" stays literal text.
 */
internal fun stripHtml(html: String): String =
    html.replace(Regex("</?br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<[^>]*>"), "")
        .let(::unescape)
        .trim()

/** "Tue, 01 Dec 2026 00:00:00 +1300" → 2026-12-01. */
internal fun parseRssDate(raw: String): LocalDate? {
    val parts = raw.trim().split(' ', ',').filter { it.isNotBlank() }
    if (parts.size < 4) return null
    val day = parts[1].toIntOrNull() ?: return null
    val month = monthNumber(parts[2]) ?: return null
    val year = parts[3].toIntOrNull() ?: return null
    return runCatching { LocalDate(year, month, day) }.getOrNull()
}

private fun monthNumber(name: String): Int? = when (name.take(3).lowercase()) {
    "jan" -> 1; "feb" -> 2; "mar" -> 3; "apr" -> 4; "may" -> 5; "jun" -> 6
    "jul" -> 7; "aug" -> 8; "sep" -> 9; "oct" -> 10; "nov" -> 11; "dec" -> 12
    else -> null
}
