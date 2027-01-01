package com.shizq.bika.ui

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

internal const val SEARCH_KIND_CODE = "code"

/**
 * A raw work-code input resolved into source-specific ids.
 *
 * Rules agreed for the unified search:
 *  - bare digits: try JM and Pixiv with the same id
 *  - 24-character hex: Bika id (all-digit 24-char strings are also Bika ids)
 *  - jm:/pixiv:/bika: prefixes and the common jm123 / JM 123 spellings
 *  - common album/artwork URLs from 18comic/JMComic, Pixiv and Picacomic/Bika
 */
data class WorkCodeQuery(
    val raw: String,
    val display: String,
    val targets: Map<UnifiedSource, String>,
)

internal object WorkCodeSearch {
    private const val DIGITS = "\\d+"
    private val digitsOnly = Regex("^$DIGITS$")
    private val hex24 = Regex("^[0-9a-fA-F]{24}$")
    private val jmPrefix = Regex("^(?:jm|jmcomic)(?:[:：\\s-]+|(?=\\d))($DIGITS)$", RegexOption.IGNORE_CASE)
    private val pixivPrefix = Regex("^pixiv(?:[:：\\s-]+|(?=\\d))($DIGITS)$", RegexOption.IGNORE_CASE)
    private val bikaPrefix = Regex("^bika(?:[:：\\s-]+|(?=[0-9a-fA-F]))([0-9a-fA-F]{24})$", RegexOption.IGNORE_CASE)
    private val schemeStrip = Regex("^(jm|pixiv|bika)://", RegexOption.IGNORE_CASE)

    fun parse(raw: String): WorkCodeQuery? {
        val clean = raw.trim()
        if (clean.isEmpty()) return null
        val lower = clean.lowercase(Locale.ROOT)
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return parseUrl(clean)
        }

        val prefixed = clean.replace(schemeStrip, "$1:")
        jmPrefix.matchEntire(prefixed)?.let { match ->
            val id = match.groupValues[1]
            return build("JM $id", linkedMapOf(UnifiedSource.JM to id))
        }
        pixivPrefix.matchEntire(prefixed)?.let { match ->
            val id = match.groupValues[1]
            return build("Pixiv $id", linkedMapOf(UnifiedSource.PIXIV to id))
        }
        bikaPrefix.matchEntire(prefixed)?.let { match ->
            val id = match.groupValues[1]
            return build("Bika $id", linkedMapOf(UnifiedSource.BIKA to id))
        }

        if (digitsOnly.matches(prefixed)) {
            if (prefixed.length == 24) {
                // A 24-char all-numeric value is the Mongo ObjectId shape used by Bika.
                return build("Bika $prefixed", linkedMapOf(UnifiedSource.BIKA to prefixed))
            }
            return build(
                prefixed,
                linkedMapOf(UnifiedSource.JM to prefixed, UnifiedSource.PIXIV to prefixed),
            )
        }
        if (hex24.matches(prefixed)) {
            return build("Bika $prefixed", linkedMapOf(UnifiedSource.BIKA to prefixed))
        }
        return null
    }

    /** Build a search chip that only targets the parsed source(s). */
    fun chipFor(query: WorkCodeQuery): SearchChip {
        val sources = query.targets.keys
        val plan = SearchQueryPlan(
            canonicalQuery = query.display,
            sourceQueries = query.targets.mapValues { (_, id) -> listOf(id) },
            kind = SEARCH_KIND_CODE,
        )
        return SearchChip(
            key = SearchKeywordPlanner.chipKey(
                display = query.display,
                kind = SEARCH_KIND_CODE,
                excluded = false,
                sourceScope = sources,
            ),
            display = query.display,
            kind = SEARCH_KIND_CODE,
            plan = plan,
            excluded = false,
            sourceScope = sources,
        )
    }

    private fun build(display: String, targets: Map<UnifiedSource, String>): WorkCodeQuery =
        WorkCodeQuery(raw = display, display = display, targets = targets)

    private fun parseUrl(raw: String): WorkCodeQuery? {
        val uri = runCatching { URI(raw) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        val pathSegments = uri.path.orEmpty().split('/').filter { it.isNotBlank() }
        val query = parseQuery(uri.rawQuery)

        return when {
            host.contains("18comic") || host.contains("jmcomic") || host.contains("jm18") -> {
                val id = pathSegments.numberAfter(setOf("album", "photo", "comic", "gallery"))
                    ?: listOf("id", "aid", "album_id", "comic_id")
                        .firstNotNullOfOrNull { key -> query[key]?.takeIf(::isNumeric) }
                    ?: return null
                build("JM $id", linkedMapOf(UnifiedSource.JM to id))
            }

            host == "pixiv.net" || host.endsWith(".pixiv.net") -> {
                val id = pathSegments.numberAfter(setOf("artworks", "artwork", "illust", "illusts", "i"))
                    ?: listOf("illust_id", "artwork_id")
                        .firstNotNullOfOrNull { key -> query[key]?.takeIf(::isNumeric) }
                    ?: return null
                build("Pixiv $id", linkedMapOf(UnifiedSource.PIXIV to id))
            }

            host.contains("picacomic") || host.contains("bikacomic") || host.contains("bika") -> {
                val id = pathSegments.firstOrNull { hex24.matches(it) }
                    ?: query.values.firstOrNull { hex24.matches(it) }
                    ?: return null
                build("Bika $id", linkedMapOf(UnifiedSource.BIKA to id))
            }

            else -> null
        }
    }

    private fun isNumeric(value: String): Boolean = digitsOnly.matches(value)

    private fun List<String>.numberAfter(names: Set<String>): String? {
        for (index in indices) {
            if (this[index].lowercase(Locale.ROOT) in names) {
                val next = getOrNull(index + 1) ?: continue
                if (isNumeric(next)) return next
            }
        }
        return null
    }

    private fun parseQuery(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split('&')
            .mapNotNull { part ->
                if (part.isBlank()) return@mapNotNull null
                val key = decode(part.substringBefore('=')).lowercase(Locale.ROOT)
                val value = decode(part.substringAfter('=', ""))
                if (key.isBlank() || value.isBlank()) null else key to value
            }
            .toMap()
    }

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, StandardCharsets.UTF_8.name()) }.getOrDefault(value)
}
