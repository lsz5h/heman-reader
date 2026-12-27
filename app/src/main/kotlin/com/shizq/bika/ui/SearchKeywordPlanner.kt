package com.shizq.bika.ui

import java.text.Normalizer
import java.util.Locale

/**
 * One user intent resolved into source-specific query variants.
 * The first variant is the primary query; later variants are only tried when
 * the primary returns an empty first page. Pagination always reuses the
 * variant that produced the current source's results.
 */
data class SearchQueryPlan(
    val canonicalQuery: String,
    private val sourceQueries: Map<UnifiedSource, List<String>> = emptyMap(),
) {
    fun queriesFor(source: UnifiedSource): List<String> =
        sourceQueries[source]?.takeIf { it.isNotEmpty() } ?: listOf(canonicalQuery)

    fun primaryFor(source: UnifiedSource): String = queriesFor(source).first()
}

/**
 * Offline, conservative search-alias table (v0.11.2).
 *
 * The unified UI shows one canonical Chinese label. Each source is queried in
 * the language/tag form it actually indexes: Bika/JMComic3 mostly use Chinese
 * translated titles, while Pixiv is tag-driven and usually expects Japanese.
 * Only confirmed aliases live here; unknown free-text queries pass through
 * unchanged. No machine translation or network call happens in this planner.
 */
object SearchKeywordPlanner {
    private data class AliasEntry(
        val canonical: String,
        val keys: List<String>,
        val queries: Map<UnifiedSource, List<String>>,
    )

    private val whitespace = Regex("\\s+")

    private val aliasEntries = listOf(
        AliasEntry(
            canonical = "原神",
            keys = listOf("原神", "genshin impact", "genshin"),
            queries = mapOf(
                UnifiedSource.BIKA to listOf("原神", "Genshin Impact"),
                UnifiedSource.JM to listOf("原神", "Genshin Impact"),
                UnifiedSource.PIXIV to listOf("原神", "Genshin Impact"),
            ),
        ),
        AliasEntry(
            canonical = "初音未来",
            keys = listOf("初音未来", "初音未來", "初音ミク", "hatsune miku", "miku hatsune"),
            queries = mapOf(
                UnifiedSource.BIKA to listOf("初音未来", "初音ミク"),
                UnifiedSource.JM to listOf("初音未来", "初音ミク"),
                UnifiedSource.PIXIV to listOf("初音ミク", "初音未来", "Hatsune Miku"),
            ),
        ),
        AliasEntry(
            canonical = "蔚蓝档案",
            keys = listOf("蔚蓝档案", "蔚藍檔案", "ブルーアーカイブ", "ブルアカ", "blue archive"),
            queries = mapOf(
                UnifiedSource.BIKA to listOf("蔚蓝档案", "Blue Archive"),
                UnifiedSource.JM to listOf("蔚蓝档案", "Blue Archive"),
                UnifiedSource.PIXIV to listOf("ブルーアーカイブ", "ブルアカ", "Blue Archive", "蔚蓝档案"),
            ),
        ),
        AliasEntry(
            canonical = "Fate/stay night",
            keys = listOf("fate/stay night", "fate stay night", "fsn"),
            queries = mapOf(
                UnifiedSource.BIKA to listOf("Fate/stay night", "Fate"),
                UnifiedSource.JM to listOf("Fate/stay night", "Fate"),
                UnifiedSource.PIXIV to listOf("Fate/stay night", "Fate"),
            ),
        ),
        AliasEntry(
            canonical = "葬送的芙莉莲",
            keys = listOf("葬送的芙莉莲", "葬送的芙莉蓮", "葬送のフリーレン", "frieren", "frieren beyond journey's end"),
            queries = mapOf(
                UnifiedSource.BIKA to listOf("葬送的芙莉莲", "葬送のフリーレン"),
                UnifiedSource.JM to listOf("葬送的芙莉莲", "葬送のフリーレン"),
                UnifiedSource.PIXIV to listOf("葬送のフリーレン", "Frieren", "葬送的芙莉莲"),
            ),
        ),
        AliasEntry(
            canonical = "同人",
            keys = listOf("同人", "同人誌", "doujin"),
            queries = mapOf(
                UnifiedSource.BIKA to listOf("同人"),
                UnifiedSource.JM to listOf("同人"),
                UnifiedSource.PIXIV to listOf("同人"),
            ),
        ),
    )

    private val lookup: Map<String, AliasEntry> = buildMap {
        aliasEntries.forEach { alias ->
            (listOf(alias.canonical) + alias.keys).forEach { key -> put(normalize(key), alias) }
        }
    }

    /** Unified Chinese/standard labels shown on the Search page. */
    val suggestedLabels: List<String> = listOf(
        "原神",
        "初音未来",
        "蔚蓝档案",
        "Fate/stay night",
        "葬送的芙莉莲",
        "同人",
    )

    internal fun normalize(raw: String): String =
        Normalizer.normalize(raw, Normalizer.Form.NFKC)
            .trim()
            .replace(whitespace, " ")
            .lowercase(Locale.ROOT)

    fun plan(raw: String): SearchQueryPlan {
        val trimmed = raw.trim().replace(whitespace, " ")
        if (trimmed.isEmpty()) return SearchQueryPlan(canonicalQuery = "")
        val entry = lookup[normalize(trimmed)]
            ?: return SearchQueryPlan(canonicalQuery = trimmed)
        return SearchQueryPlan(canonicalQuery = entry.canonical, sourceQueries = entry.queries)
    }
}
