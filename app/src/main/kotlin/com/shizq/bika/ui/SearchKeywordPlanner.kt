package com.shizq.bika.ui

import android.content.Context
import android.util.Log
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

internal const val SEARCH_KIND_AUTHOR = "author"
internal const val SEARCH_KIND_TEAM = "team"
internal const val SEARCH_KIND_LANGUAGE = "language"
internal const val SEARCH_KIND_SEMANTIC = "semantic"
internal const val SEARCH_FIELD_AUTHOR = "author"
internal const val SEARCH_FIELD_TEAM = "team"
internal const val SEARCH_FIELD_LANGUAGE = "language"
internal const val SEARCH_FIELD_TEXT = "text"

/**
 * One user intent resolved into source-specific query variants.
 * The first variant is the primary query; later variants are only tried when
 * the primary returns an empty first page. Pagination always reuses the
 * variant that produced the current source's results.
 */
data class SearchQueryPlan(
    val canonicalQuery: String,
    val sourceQueries: Map<UnifiedSource, List<String>> = emptyMap(),
    val kind: String? = null,
    val matchKeys: Set<String> = emptySet(),
) {
    fun queriesFor(source: UnifiedSource): List<String> =
        sourceQueries[source]?.takeIf { it.isNotEmpty() } ?: listOf(canonicalQuery)

    fun primaryFor(source: UnifiedSource): String = queriesFor(source).first()

    /** True when the normalized title/tag/author text contains a known alias. */
    fun matchesText(text: String): Boolean {
        val key = SearchKeywordPlanner.normalize(text)
        if (key.isEmpty()) return false
        if (matchKeys.isNotEmpty() && matchKeys.any { it.isNotEmpty() && key.contains(it) }) {
            return true
        }
        return key.contains(SearchKeywordPlanner.normalize(canonicalQuery))
    }
}

/** One selected keyword chip in the multi-keyword search box. */
data class SearchChip(
    val key: String,
    val display: String,
    val kind: String? = null,
    val plan: SearchQueryPlan,
    val excluded: Boolean = false,
    /** Optional field restriction: author, team or full text metadata. */
    val field: String? = null,
    /** Null means all sources; otherwise this filter only applies to these sources. */
    val sourceScope: Set<UnifiedSource>? = null,
)

/** Action chosen from a detail-page tag's bottom sheet. */
enum class DetailTagAction { ADD_TO_CURRENT, EXCLUDE, NEW_SEARCH }

/** Return the same chip in include/exclude mode with a stable, distinct key. */
fun SearchChip.withExcluded(excluded: Boolean): SearchChip = copy(
    key = SearchKeywordPlanner.chipKey(display, kind, excluded, field, sourceScope),
    excluded = excluded,
)

/**
 * A group of chips to intersect, plus optional excluded chips. Included chips
 * must all match; excluded chips must not match. Pixiv can evaluate included
 * non-tag chips server-side; Bika/JM only accept one base query per request, so
 * the remaining chips (and every exclusion) are applied to returned items.
 */
data class SearchIntent(val chips: List<SearchChip>) {
    val includedChips: List<SearchChip> = chips.filterNot { it.excluded }
    val excludedChips: List<SearchChip> = chips.filter { it.excluded }
    val display: String = chips.joinToString(" ") { chip ->
        if (chip.excluded) "-${chip.display}" else chip.display
    }
    val main: SearchChip = includedChips.firstOrNull { isBaseKind(it.kind) }
        ?: includedChips.firstOrNull()
        ?: chips.first()
    val filters: List<SearchChip> = includedChips.filterNot { it.key == main.key }
    val tagFilters: List<SearchChip> = filters.filter { it.kind == "tag" }
    val excludeTagFilters: List<SearchChip> = excludedChips.filter { it.kind == "tag" }
    val isValid: Boolean get() = includedChips.isNotEmpty()

    /** Non-null only when the whole intent is one work-code chip. */
    val workCode: SearchChip?
        get() = includedChips.singleOrNull()?.takeIf { it.kind == SEARCH_KIND_CODE }

    val workCodeTargets: Set<UnifiedSource>?
        get() = workCode?.sourceScope

    fun workCodeIdFor(source: UnifiedSource): String? {
        val chip = workCode ?: return null
        if (!chip.appliesTo(source)) return null
        return chip.plan.queriesFor(source).firstOrNull()
    }

    fun filtersFor(source: UnifiedSource): List<SearchChip> =
        filters.filter { it.appliesTo(source) }

    fun excludedFiltersFor(source: UnifiedSource): List<SearchChip> =
        excludedChips.filter { it.appliesTo(source) }

    fun tagFiltersFor(source: UnifiedSource): List<SearchChip> =
        filtersFor(source).filter { it.kind == "tag" }

    fun excludeTagFiltersFor(source: UnifiedSource): List<SearchChip> =
        excludedFiltersFor(source).filter { it.kind == "tag" }

    private fun activeChipsFor(source: UnifiedSource): List<SearchChip> =
        includedChips.filter { it.appliesTo(source) }

    /**
     * A chip scoped to Bika/JM cannot act as Pixiv's base query. Use the first
     * applicable base chip, or the first applicable filter if there is no base.
     */
    private fun activeMainFor(source: UnifiedSource): SearchChip? {
        val active = activeChipsFor(source)
        return active.firstOrNull { isBaseKind(it.kind) } ?: active.firstOrNull()
    }

    fun appliesTo(source: UnifiedSource): Boolean = activeChipsFor(source).isNotEmpty()

    fun serverQueryFor(source: UnifiedSource): String {
        val activeMain = activeMainFor(source) ?: return ""
        return when (source) {
            UnifiedSource.PIXIV -> {
                val extras = activeChipsFor(source).filter {
                    it.key != activeMain.key && it.field == null
                }
                (listOf(activeMain) + extras).joinToString(" ") { it.plan.primaryFor(source) }
            }
            else -> activeMain.plan.primaryFor(source)
        }
    }

    fun variantsFor(source: UnifiedSource): List<String> {
        val active = activeChipsFor(source)
        if (active.isEmpty()) return emptyList()
        val activeMain = activeMainFor(source) ?: return emptyList()
        return when {
            source == UnifiedSource.PIXIV && active.any { it.key != activeMain.key && it.field == null } ->
                listOf(serverQueryFor(source))
            active.size == 1 -> activeMain.plan.queriesFor(source)
            source == UnifiedSource.PIXIV -> listOf(serverQueryFor(source))
            else -> activeMain.plan.queriesFor(source)
        }
    }

    fun usesClientFilter(source: UnifiedSource): Boolean = when (source) {
        // Ordinary Pixiv tag filters are sent to the API as additional words.
        // Structured field filters and exclusions stay local. Source-scoped
        // chips that do not belong to this source are ignored completely.
        UnifiedSource.PIXIV -> {
            excludedFiltersFor(source).isNotEmpty() ||
                activeChipsFor(source).any { it.field != null }
        }
        else -> {
            val activeMain = activeMainFor(source)
            filtersFor(source).isNotEmpty() || excludedFiltersFor(source).isNotEmpty() ||
                (activeMain?.field != null && activeMain.appliesTo(source))
        }
    }

    private fun metadataIncludedFiltersFor(source: UnifiedSource): List<SearchChip> = when (source) {
        // JM search payloads do not contain tags; tag chips are verified by
        // intersecting a separate tag result set in the ViewModel.
        UnifiedSource.JM -> localIncludedFor(source).filterNot { it.kind == "tag" }
        else -> localIncludedFor(source)
    }

    private fun metadataExcludedFiltersFor(source: UnifiedSource): List<SearchChip> = when (source) {
        // JM tag exclusions are verified by subtracting the tag's result IDs.
        UnifiedSource.JM -> excludedFiltersFor(source).filterNot { it.kind == "tag" }
        else -> excludedFiltersFor(source)
    }

    fun matches(item: UnifiedSearchItem, source: UnifiedSource): Boolean {
        if (!usesClientFilter(source)) return true
        if (!metadataIncludedFiltersFor(source).all { it.matchesItem(item) }) return false
        return metadataExcludedFiltersFor(source).none { it.matchesItem(item) }
    }

    /**
     * Additional chips plus a structured base chip. A lone 中文/author/team
     * chip is the server's main query, but it is still verified locally because
     * Bika/JM search is fuzzy and returns unrelated metadata for those words.
     */
    private fun localIncludedFor(source: UnifiedSource): List<SearchChip> {
        val extra = filtersFor(source)
        val activeMain = activeMainFor(source)
        return if (activeMain != null && activeMain.field != null &&
            extra.none { it.key == activeMain.key }
        ) {
            extra + activeMain
        } else {
            extra
        }
    }
}

private fun SearchChip.appliesTo(source: UnifiedSource): Boolean =
    sourceScope == null || source in sourceScope

private fun SearchChip.matchesItem(item: UnifiedSearchItem): Boolean {
    val text = when (field) {
        SEARCH_FIELD_AUTHOR -> item.author
        SEARCH_FIELD_TEAM -> item.chineseTeam
        else -> item.searchableText()
    }
    return plan.matchesText(text)
}

private fun isBaseKind(kind: String?): Boolean = when (kind?.lowercase(Locale.ROOT)) {
    "anime", "manga", "game", "character", "author" -> true
    else -> false
}

fun UnifiedSearchItem.searchableText(): String = buildString {
    append(title)
    append('\n')
    append(author)
    append('\n')
    append(category.orEmpty())
    append('\n')
    append(tags.joinToString("\n"))
    append('\n')
    append(chineseTeam)
    append('\n')
    append(description.orEmpty())
}

/** A type-ahead row shown under the search field. */
data class SearchCandidate(
    val id: String,
    val display: String,
    val subtitle: String?,
    val kind: String? = null,
    val fuzzy: Boolean = false,
)

/**
 * Offline multilingual search-alias dictionary.
 *
 * Two assets are indexed in order: the curated `assets/search_aliases.json`
 * (generated by `scripts/build_search_aliases.py` from public AniList
 * titles/synonyms and bangumi-data title translations, plus manual seeds),
 * then the optional `assets/search_extra.json` (Danbooru-derived tags,
 * characters, works and authors selected by usage in
 * `scripts/build_search_extra.py`). Base entries have priority when displays
 * or aliases overlap. This object only indexes them: lookup, prefix/substring
 * suggestions and ambiguity detection. Unknown free text passes through
 * unchanged; no network or machine translation happens here.
 */
object SearchKeywordPlanner {
    private const val ASSET_NAME = "search_aliases.json"
    private const val EXTRA_ASSET_NAME = "search_extra.json"
    private const val LOG_TAG = "SearchKeywordPlanner"
    private val whitespace = Regex("\\s+")
    private val wordSplit = Regex("[^\\p{L}\\p{N}]+")
    private val creatorSeparator = Regex("[、,，/／;；|｜\\n]+")

    private data class SemanticPreset(
        val kind: String,
        val field: String,
        val display: String,
        val aliases: List<String>,
        val sources: Set<UnifiedSource>? = null,
    )

    private val semanticPresets = listOf(
        SemanticPreset(
            kind = SEARCH_KIND_LANGUAGE,
            field = SEARCH_FIELD_LANGUAGE,
            display = "中文",
            aliases = listOf(
                "中文", "中文版", "中文翻译", "中文翻譯", "中译", "中譯",
                "中文文字", "中国翻译", "中國翻譯", "中国翻訳", "汉化", "漢化", "汉化组", "漢化組",
                "chinese", "translated", "translation",
            ),
            sources = setOf(UnifiedSource.BIKA, UnifiedSource.JM),
        ),
        SemanticPreset(
            kind = SEARCH_KIND_SEMANTIC,
            field = SEARCH_FIELD_TEXT,
            display = "无码",
            aliases = listOf("无码", "無碼", "无修正", "無修正", "无码版", "無碼版", "步兵", "uncensored"),
        ),
        SemanticPreset(
            kind = SEARCH_KIND_SEMANTIC,
            field = SEARCH_FIELD_TEXT,
            display = "全彩",
            aliases = listOf("全彩", "全彩色", "彩色版", "full color", "fullcolor"),
        ),
        SemanticPreset(
            kind = SEARCH_KIND_SEMANTIC,
            field = SEARCH_FIELD_TEXT,
            display = "长篇",
            aliases = listOf("长篇", "長篇"),
        ),
        SemanticPreset(
            kind = SEARCH_KIND_SEMANTIC,
            field = SEARCH_FIELD_TEXT,
            display = "短篇",
            aliases = listOf("短篇"),
        ),
    )

    private data class AliasEntry(
        val id: String,
        val display: String,
        val subtitle: String?,
        val canonicalKey: String,
        val lookupKeys: Set<String>,
        val searchTexts: List<String>,
        val searchKeys: List<String>,
        val kind: String?,
        val sourceQueries: Map<UnifiedSource, List<String>>,
    ) {
        fun toPlan(): SearchQueryPlan = SearchQueryPlan(display, sourceQueries, kind, lookupKeys)

        fun toCandidate(fuzzy: Boolean): SearchCandidate = SearchCandidate(
            id = id,
            display = display,
            subtitle = subtitle,
            kind = kind,
            fuzzy = fuzzy,
        )
    }

    @Volatile
    private var loaded: Boolean = false
    @Volatile
    private var entries: List<AliasEntry> = emptyList()
    @Volatile
    private var byId: Map<String, AliasEntry> = emptyMap()
    @Volatile
    private var canonicalIndex: Map<String, AliasEntry> = emptyMap()
    @Volatile
    private var aliasIndex: Map<String, List<AliasEntry>> = emptyMap()
    @Volatile
    private var suggestedList: List<String> = emptyList()

    /** Unified Chinese/standard labels shown on the Search page. */
    val suggestedLabels: List<String>
        get() = suggestedList

    /** Call once from Application.onCreate; idempotent and safe to call again. */
    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            try {
                val assets = context.applicationContext.assets
                val base = assets
                    .open(ASSET_NAME)
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                val extra = runCatching {
                    assets.open(EXTRA_ASSET_NAME)
                        .bufferedReader(Charsets.UTF_8)
                        .use { it.readText() }
                }.getOrNull()
                loadFromJson(listOfNotNull(base, extra))
            } catch (e: Exception) {
                Log.e(LOG_TAG, "Unable to load the search dictionary", e)
                loaded = true
            }
        }
    }

    /**
     * Parse an alias asset. `internal` so JVM unit tests can load the actual
     * asset text without an Android Context; also allows hot-reload in tools.
     */
    internal fun loadFromJson(json: String) {
        loadFromJson(listOf(json))
    }

    @Synchronized
    internal fun loadFromJson(jsons: List<String>) {
        val parsed = mutableListOf<AliasEntry>()
        val index = mutableMapOf<String, MutableList<AliasEntry>>()
        var firstRoot: JsonObject? = null

        for (json in jsons) {
            val root = Json.parseToJsonElement(json).jsonObject
            if (firstRoot == null) firstRoot = root
            val rawEntries = root["entries"]?.jsonArray ?: JsonArray(emptyList())

            for (element in rawEntries) {
                val obj = element as? JsonObject ?: continue
                val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
                val display = obj["display"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() } ?: continue
                val canonicalKey = lookupKey(display)
                if (canonicalKey.isEmpty()) continue

                val queriesObj = obj["queries"] as? JsonObject
                val queries = buildMap {
                    UnifiedSource.entries.forEach { source ->
                        val apiKey = when (source) {
                            UnifiedSource.BIKA -> "bika"
                            UnifiedSource.JM -> "jm"
                            UnifiedSource.PIXIV -> "pixiv"
                        }
                        val values = (queriesObj?.get(apiKey) as? JsonArray).orEmpty()
                            .mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
                            .distinct()
                        if (values.isNotEmpty()) put(source, values)
                    }
                }

                val titles = obj["titles"] as? JsonObject
                val keys = linkedSetOf(canonicalKey)
                fun addKeys(array: JsonArray?) {
                    array?.forEach { v ->
                        val k = lookupKey(v.jsonPrimitive.contentOrNull.orEmpty())
                        if (k.isNotEmpty()) keys.add(k)
                    }
                }
                titles?.values?.forEach { value -> addKeys(value as? JsonArray) }
                addKeys(obj["synonyms"] as? JsonArray)

                val ja = (titles?.get("ja") as? JsonArray).orEmpty()
                    .mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
                val en = (titles?.get("en") as? JsonArray).orEmpty()
                    .mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
                val subtitle = (ja.firstOrNull { lookupKey(it) != canonicalKey }
                    ?: en.firstOrNull { lookupKey(it) != canonicalKey })
                    ?.takeIf { it.isNotBlank() }
                val searchTexts = buildList {
                    add(display)
                    titles?.values?.forEach { value ->
                        (value as? JsonArray)?.forEach { v ->
                            v.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotEmpty)?.let(::add)
                        }
                    }
                    (obj["synonyms"] as? JsonArray)?.forEach { v ->
                        v.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotEmpty)?.let(::add)
                    }
                }.distinctBy { lookupKey(it) }

                val entry = AliasEntry(
                    id = id,
                    display = display,
                    subtitle = subtitle,
                    canonicalKey = canonicalKey,
                    lookupKeys = keys,
                    searchTexts = searchTexts,
                    searchKeys = searchTexts.map(::lookupKey),
                    kind = obj["type"]?.jsonPrimitive?.contentOrNull,
                    sourceQueries = queries,
                )
                parsed.add(entry)
                keys.forEach { key ->
                    index.getOrPut(key) { mutableListOf() }.add(entry)
                }
            }
        }

        // Curated entries come first; never let a later generic tag/character
        // replace an existing canonical work with the same display name.
        val canonical = LinkedHashMap<String, AliasEntry>()
        parsed.forEach { entry ->
            if (!canonical.containsKey(entry.canonicalKey)) {
                canonical[entry.canonicalKey] = entry
            }
        }
        entries = parsed
        byId = parsed.associateBy { it.id }
        canonicalIndex = canonical
        aliasIndex = index.mapValues { (_, list) -> list.distinctBy { it.id } }
        val rawSuggested = firstRoot?.get("suggested")?.jsonArray.orEmpty()
            .mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
        suggestedList = rawSuggested.filter { canonical.containsKey(lookupKey(it)) }
            .ifEmpty { parsed.take(6).map { it.display } }
        loaded = true
    }

    /**
     * Lookup key: compatibility-normalized, case-folded and punctuation/space
     * insensitive. "Fate/stay night", "fate stay night" and "FateStayNight"
     * therefore share an index key, while display text stays untouched.
     */
    internal fun normalize(raw: String): String = lookupKey(raw)

    private fun lookupKey(raw: String): String =
        Normalizer.normalize(raw, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .filter { it.isLetterOrDigit() }

    private fun cleanDisplay(raw: String): String = raw.trim().replace(whitespace, " ")

    /**
     * Auto-plan only for an exact canonical label or a uniquely matching alias
     * of at least three characters. Short/generic aliases and ambiguous ones
     * are left to the candidate chooser instead of guessing.
     */
    fun plan(raw: String): SearchQueryPlan {
        val trimmed = cleanDisplay(raw)
        if (trimmed.isEmpty()) return SearchQueryPlan(canonicalQuery = "")
        val key = lookupKey(trimmed)
        canonicalIndex[key]?.let { return it.toPlan() }
        if (key.length >= 3) {
            val matches = aliasIndex[key].orEmpty()
            if (matches.size == 1) return matches[0].toPlan()
        }
        return SearchQueryPlan(canonicalQuery = trimmed, matchKeys = setOf(key))
    }

    /** Resolve a candidate picked in the type-ahead list, even for short/ambiguous aliases. */
    fun planById(id: String): SearchQueryPlan? = byId[id]?.toPlan()

    /** Stable key for a chip; include and exclude entries never collide. */
    fun chipKey(
        display: String,
        kind: String?,
        excluded: Boolean,
        field: String? = null,
        sourceScope: Set<UnifiedSource>? = null,
    ): String {
        val scope = sourceScope
            ?.sortedBy { it.ordinal }
            ?.joinToString(",") { it.name }
            ?: "all"
        val fieldKey = field ?: "-"
        return "q:${kind ?: "raw"}:${normalize(display)}:$fieldKey:$scope:${if (excluded) "not" else "in"}"
    }

    private fun semanticPresetFor(raw: String): SemanticPreset? {
        val key = normalize(raw)
        if (key.isEmpty()) return null
        return semanticPresets.firstOrNull { preset ->
            preset.aliases.any { normalize(it) == key }
        }
    }

    /**
     * Re-plan only source-scoped aliases (currently the Chinese-language
     * wording). Unscoped semantic tags such as 全彩 keep their dictionary
     * queries, so saved tag chips must stay as they are.
     */
    internal fun scopedSemanticChipFor(raw: String, excluded: Boolean = false): SearchChip? =
        semanticPresetFor(raw)?.takeIf { it.sources != null }?.let { chipForQuery(raw, excluded) }

    /** Build a removable keyword chip from free text (used by Enter and detail tags). */
    fun chipForQuery(raw: String, excluded: Boolean = false): SearchChip? {
        val plan = plan(raw)
        if (plan.canonicalQuery.isEmpty()) return null
        val semantic = semanticPresetFor(raw)
        val finalKind = semantic?.kind ?: plan.kind
        val finalPlan = if (semantic == null) {
            plan
        } else {
            // Semantic aliases own their whole query plan. Without this an
            // English alias such as "chinese" can resolve to a dictionary tag
            // ("中文文字") and send unrelated tag queries to the sources.
            SearchQueryPlan(
                canonicalQuery = semantic.display,
                sourceQueries = if (semantic.sources != null) {
                    // Scoped presets (language) only exist on Bika/JM and use
                    // the canonical label as their server query.
                    semantic.sources.associateWith { listOf(semantic.display) }
                } else {
                    // Unscoped tag presets keep localized dictionary queries
                    // (for example 全彩 -> フルカラー on Pixiv).
                    plan.sourceQueries
                },
                kind = finalKind,
                matchKeys = (
                    plan.matchKeys +
                        semantic.aliases.map(::normalize).filter { it.isNotEmpty() }
                    ).toSet(),
            )
        }
        return SearchChip(
            key = chipKey(
                display = finalPlan.canonicalQuery,
                kind = finalKind,
                excluded = excluded,
                field = semantic?.field,
                sourceScope = semantic?.sources,
            ),
            display = finalPlan.canonicalQuery,
            kind = finalKind,
            plan = finalPlan,
            excluded = excluded,
            field = semantic?.field,
            sourceScope = semantic?.sources,
        )
    }

    /** Build a chip from an explicitly chosen type-ahead candidate. */
    fun chipForCandidate(id: String, excluded: Boolean = false): SearchChip? {
        val entry = byId[id] ?: return null
        return SearchChip(
            key = chipKey(entry.display, entry.kind, excluded),
            display = entry.display,
            kind = entry.kind,
            plan = entry.toPlan(),
            excluded = excluded,
        )
    }

    /**
     * Detail-page tags are always treated as tags, even when the same text is
     * also the title of a work (for example "日常"). The query plan is reused,
     * but the kind drives JM tag-intersection and the chip label.
     */
    fun chipForTag(raw: String, excluded: Boolean = false): SearchChip? {
        val basePlan = plan(raw)
        if (basePlan.canonicalQuery.isEmpty()) return null
        return SearchChip(
            key = chipKey(basePlan.canonicalQuery, "tag", excluded),
            display = basePlan.canonicalQuery,
            kind = "tag",
            plan = basePlan.copy(kind = "tag"),
            excluded = excluded,
        )
    }

    fun chipForAuthor(
        raw: String,
        source: UnifiedSource?,
        excluded: Boolean = false,
    ): SearchChip? = chipForCreator(raw, SEARCH_KIND_AUTHOR, source, excluded)

    fun chipForTeam(
        raw: String,
        source: UnifiedSource? = UnifiedSource.BIKA,
        excluded: Boolean = false,
    ): SearchChip? = chipForCreator(raw, SEARCH_KIND_TEAM, source ?: UnifiedSource.BIKA, excluded)

    private fun chipForCreator(
        raw: String,
        kind: String,
        source: UnifiedSource?,
        excluded: Boolean,
    ): SearchChip? {
        val clean = cleanDisplay(raw)
        if (clean.isEmpty()) return null
        val field = when (kind) {
            SEARCH_KIND_AUTHOR -> SEARCH_FIELD_AUTHOR
            SEARCH_KIND_TEAM -> SEARCH_FIELD_TEAM
            else -> return null
        }
        val scope = when {
            kind == SEARCH_KIND_TEAM -> setOf(source ?: UnifiedSource.BIKA)
            source != null -> setOf(source)
            else -> null
        }
        val plan = SearchQueryPlan(
            canonicalQuery = clean,
            kind = kind,
            matchKeys = setOf(normalize(clean)),
        )
        return SearchChip(
            key = chipKey(clean, kind, excluded, field, scope),
            display = clean,
            kind = kind,
            plan = plan,
            excluded = excluded,
            field = field,
            sourceScope = scope,
        )
    }

    /** True when the raw text matches several dictionary entries and must not be auto-guessed. */
    fun isAmbiguous(raw: String): Boolean {
        val key = lookupKey(cleanDisplay(raw))
        if (key.isEmpty() || canonicalIndex.containsKey(key)) return false
        return aliasIndex[key].orEmpty().size > 1
    }

    /**
     * Type-ahead candidates: exact canonical display, then canonical prefix,
     * then exact alias, alias prefix and substring; entries keep the
     * dictionary's popularity order inside each bucket. A single typed query
     * such as 鬼灭 matches 鬼灭之刃; 我推 matches the base work and its seasons.
     */
    fun candidates(raw: String, limit: Int = 6): List<SearchCandidate> {
        val trimmed = cleanDisplay(raw)
        val q = lookupKey(trimmed)
        if (q.isEmpty() || limit <= 0) return emptyList()
        val cjkQuery = hasWideScript(trimmed)
        val strong = ArrayList<Pair<Int, AliasEntry>>()
        entries.forEachIndexed { order, entry ->
            var best = Int.MAX_VALUE
            for (index in entry.searchTexts.indices) {
                val text = entry.searchTexts[index]
                val key = entry.searchKeys[index]
                val score = when {
                    key == q && entry.canonicalKey == q -> 0
                    entry.canonicalKey.startsWith(q) -> 1
                    key == q -> 2
                    key.startsWith(q) -> 3
                    cjkQuery && key.contains(q) -> 4
                    !cjkQuery && splitWords(text).any { it.startsWith(q) } -> 4
                    key.contains(q) && q.length >= 4 -> 5
                    else -> continue
                }
                if (score < best) best = score
            }
            if (best != Int.MAX_VALUE) {
                // bucket first, then dictionary order (popularity/manual seeds first)
                strong.add((best * 1_000_000 + order) to entry)
            }
        }
        strong.sortBy { it.first }
        val results = ArrayList<SearchCandidate>()
        for ((_, entry) in strong) {
            if (results.size >= limit) break
            results.add(entry.toCandidate(fuzzy = false))
        }
        if (results.isNotEmpty() || q.length < 3) return results

        // No strong suggestions for a typo: offer nearby dictionary entries as
        // candidates instead of sending the misspelled text straight to a source.
        val threshold = fuzzyThresholdForLength(q.length)
        val matchedIds = strong.mapTo(HashSet()) { it.second.id }
        val fuzzy = ArrayList<Pair<Int, AliasEntry>>()
        entries.forEachIndexed { order, entry ->
            if (entry.id in matchedIds) return@forEachIndexed
            var best = Int.MAX_VALUE
            for (key in entry.searchKeys) {
                if (abs(key.length - q.length) > threshold) continue
                val distance = editDistanceWithin(q, key, threshold)
                if (distance < best) best = distance
            }
            if (best <= threshold) fuzzy.add((best * 1_000_000 + order) to entry)
        }
        fuzzy.sortBy { it.first }
        for ((_, entry) in fuzzy) {
            if (results.size >= limit) break
            results.add(entry.toCandidate(fuzzy = true))
        }
        return results
    }

    /** Human label for the dictionary's `type` field. */
    fun kindLabel(kind: String?): String = when (kind?.lowercase(Locale.ROOT)) {
        "anime", "manga" -> "作品"
        "character" -> "角色"
        "tag" -> "标签"
        SEARCH_KIND_SEMANTIC -> "标签"
        SEARCH_KIND_AUTHOR -> "作者"
        SEARCH_KIND_TEAM -> "汉化组"
        SEARCH_KIND_LANGUAGE -> "语言"
        SEARCH_KIND_CODE -> "代号"
        "game" -> "游戏"
        else -> "候选"
    }

    private fun splitWords(text: String): List<String> =
        Normalizer.normalize(text, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .split(wordSplit)
            .filter { it.isNotEmpty() }

    private fun hasWideScript(text: String): Boolean = text.any { ch ->
        val c = ch.code
        c in 0x3040..0x30FF || c in 0x3400..0x9FFF || c in 0xAC00..0xD7AF || c in 0xF900..0xFAFF
    }

    internal fun splitCreators(raw: String): List<String> =
        raw.split(creatorSeparator)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
}

internal fun fuzzyThresholdForLength(length: Int): Int = when {
    length < 3 -> 0
    length <= 4 -> 1
    length <= 8 -> 2
    else -> 3
}

/**
 * Damerau-Levenshtein distance for short normalized keys, capped by [max]
 * (a larger result means "too far"). Adjacent transpositions count as one
 * edit so typos like `frierem` still find `frieren`.
 */
internal fun editDistanceWithin(a: String, b: String, max: Int): Int {
    if (abs(a.length - b.length) > max) return max + 1
    if (a == b) return 0
    var prevPrev = IntArray(b.length + 1)
    var prev = IntArray(b.length + 1) { it }
    var curr = IntArray(b.length + 1)
    for (i in 1..a.length) {
        curr[0] = i
        for (j in 1..b.length) {
            val substitution = if (a[i - 1] == b[j - 1]) 0 else 1
            var distance = minOf(
                prev[j] + 1,
                curr[j - 1] + 1,
                prev[j - 1] + substitution,
            )
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                distance = minOf(distance, prevPrev[j - 2] + 1)
            }
            curr[j] = distance
        }
        val recycled = prevPrev
        prevPrev = prev
        prev = curr
        curr = recycled
    }
    return prev[b.length]
}
