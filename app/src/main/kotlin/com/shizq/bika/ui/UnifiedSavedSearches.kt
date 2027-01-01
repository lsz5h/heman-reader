package com.shizq.bika.ui

import org.json.JSONArray
import org.json.JSONObject

/** A named, locally stored group of include/exclude search chips. */
data class SavedSearch(
    val id: String,
    val name: String,
    val chips: List<SearchChip>,
    val createdAt: Long,
) {
    val display: String get() = SearchIntent(chips).display
    val includedCount: Int get() = chips.count { !it.excluded }
    val excludedCount: Int get() = chips.count { it.excluded }
}

private fun encodeSearchQueries(plan: SearchQueryPlan): JSONObject {
    val obj = JSONObject()
    plan.sourceQueries.forEach { (source, values) ->
        if (values.isNotEmpty()) obj.put(source.name, JSONArray(values))
    }
    return obj
}

internal fun encodeSavedSearches(searches: List<SavedSearch>): String {
    val array = JSONArray()
    searches.filter { saved -> saved.chips.any { !it.excluded } }.forEach { saved ->
        val obj = JSONObject()
            .put("id", saved.id)
            .put("name", saved.name)
            .put("createdAt", saved.createdAt)
        val chips = JSONArray()
        saved.chips.forEach { chip ->
            val chipObj = JSONObject()
                .put("display", chip.display)
                .put("kind", chip.kind ?: JSONObject.NULL)
                .put("excluded", chip.excluded)
                .put("field", chip.field ?: JSONObject.NULL)
                .put(
                    "sourceScope",
                    JSONArray(
                        chip.sourceScope
                            ?.sortedBy { it.ordinal }
                            ?.map { it.name }
                            ?: emptyList<String>(),
                    ),
                )
                .put("canonicalQuery", chip.plan.canonicalQuery)
                .put("queries", encodeSearchQueries(chip.plan))
                .put("matchKeys", JSONArray(chip.plan.matchKeys.toList()))
            chips.put(chipObj)
        }
        obj.put("chips", chips)
        array.put(obj)
    }
    return array.toString()
}

internal fun decodeSavedSearches(raw: String?): List<SavedSearch> {
    if (raw.isNullOrBlank()) return emptyList()
    return try {
        val array = JSONArray(raw)
        val result = mutableListOf<SavedSearch>()
        for (index in 0 until array.length()) {
            val obj = array.optJSONObject(index) ?: continue
            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
            val rawChips = obj.optJSONArray("chips") ?: JSONArray()
            val chips = mutableListOf<SearchChip>()
            for (chipIndex in 0 until rawChips.length()) {
                val chipObj = rawChips.optJSONObject(chipIndex) ?: continue
                val display = chipObj.optString("display").trim().takeIf { it.isNotBlank() } ?: continue
                val kind = if (chipObj.has("kind") && !chipObj.isNull("kind")) {
                    chipObj.optString("kind").trim().takeIf { it.isNotBlank() }
                } else {
                    null
                }
                val excluded = chipObj.optBoolean("excluded", false)
                val field = if (chipObj.has("field") && !chipObj.isNull("field")) {
                    chipObj.optString("field").trim().takeIf { it.isNotBlank() }
                } else {
                    null
                }
                val scopeArray = chipObj.optJSONArray("sourceScope")
                val sourceScope = if (scopeArray == null || scopeArray.length() == 0) {
                    null
                } else {
                    (0 until scopeArray.length()).mapNotNull { s ->
                        runCatching {
                            UnifiedSource.valueOf(scopeArray.optString(s))
                        }.getOrNull()
                    }.toSet().takeIf { it.isNotEmpty() }
                }
                val canonical = chipObj.optString("canonicalQuery").trim()
                    .takeIf { it.isNotBlank() } ?: display
                val queriesObj = chipObj.optJSONObject("queries")
                val queries = buildMap {
                    UnifiedSource.entries.forEach { source ->
                        val values = queriesObj?.optJSONArray(source.name) ?: return@forEach
                        val clean = (0 until values.length()).mapNotNull { valueIndex ->
                            values.optString(valueIndex).trim().takeIf { it.isNotEmpty() }
                        }.distinct()
                        if (clean.isNotEmpty()) put(source, clean)
                    }
                }
                val matchKeysArray = chipObj.optJSONArray("matchKeys")
                val matchKeys = if (matchKeysArray == null) {
                    emptySet()
                } else {
                    (0 until matchKeysArray.length()).mapNotNull { keyIndex ->
                        matchKeysArray.optString(keyIndex).takeIf { it.isNotEmpty() }
                    }.toSet()
                }
                val plan = SearchQueryPlan(
                    canonicalQuery = canonical,
                    sourceQueries = queries,
                    kind = kind,
                    matchKeys = matchKeys,
                )
                // Older saved searches predate semantic/field chips. "中文" was
                // stored as the dictionary tag 中文文字, so re-plan known
                // semantic labels instead of preserving the stale tag queries.
                val semantic = if (field == null) {
                    SearchKeywordPlanner.scopedSemanticChipFor(display, excluded)
                } else {
                    null
                }
                chips += semantic ?: SearchChip(
                    key = SearchKeywordPlanner.chipKey(
                        display = display,
                        kind = kind,
                        excluded = excluded,
                        field = field,
                        sourceScope = sourceScope,
                    ),
                    display = display,
                    kind = kind,
                    plan = plan,
                    excluded = excluded,
                    field = field,
                    sourceScope = sourceScope,
                )
            }
            if (chips.none { !it.excluded }) continue
            val createdAt = obj.optLong("createdAt", 0L)
            val name = obj.optString("name").trim().takeIf { it.isNotBlank() }
                ?: SearchIntent(chips).display
            result += SavedSearch(
                id = id,
                name = name.take(80),
                chips = chips,
                createdAt = createdAt,
            )
        }
        result.sortedByDescending { it.createdAt }
    } catch (_: Exception) {
        emptyList()
    }
}
