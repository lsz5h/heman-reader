package com.shizq.bika.ui

import org.json.JSONArray
import org.json.JSONObject

/**
 * One locally stored watch-history row for a work. The row is updated by
 * detail loads (opened/viewed) and by the unified manga reader (page progress).
 * It is never uploaded anywhere.
 */
data class UnifiedHistoryEntry(
    val source: UnifiedSource,
    val id: String,
    val title: String,
    val author: String,
    val coverUrl: String? = null,
    val category: String? = null,
    val mediaKind: String? = null,
    val lastViewedAt: Long,
    val progressKey: String? = null,
    val chapterOrder: Int? = null,
    val chapterTitle: String? = null,
    val currentPage: Int? = null,
    val totalPages: Int? = null,
) {
    val workKey: String get() = "${source.name}:$id"

    fun toSearchItem(): UnifiedSearchItem = UnifiedSearchItem(
        source = source,
        id = id,
        title = title,
        author = author,
        coverUrl = coverUrl,
        category = category,
        mediaKind = mediaKind,
        resumeChapterOrder = chapterOrder,
    )

    fun progressText(): String {
        val page = currentPage
        val total = totalPages
        val pagePart = when {
            page != null && total != null && total > 0 -> "看到 $page / $total 页"
            page != null && page > 1 -> "上次读到第 $page 页"
            else -> null
        }
        return listOfNotNull(chapterTitle?.takeIf { it.isNotBlank() }, pagePart).joinToString(" · ")
    }
}

internal fun encodeUnifiedHistory(entries: List<UnifiedHistoryEntry>): String {
    val array = JSONArray()
    entries.forEach { entry ->
        val obj = JSONObject()
            .put("source", entry.source.name)
            .put("id", entry.id)
            .put("title", entry.title)
            .put("author", entry.author)
            .put("lastViewedAt", entry.lastViewedAt)
        fun putNullable(key: String, value: Any?) {
            if (value == null || (value is String && value.isBlank())) obj.put(key, JSONObject.NULL)
            else obj.put(key, value)
        }
        putNullable("coverUrl", entry.coverUrl)
        putNullable("category", entry.category)
        putNullable("mediaKind", entry.mediaKind)
        putNullable("progressKey", entry.progressKey)
        putNullable("chapterOrder", entry.chapterOrder)
        putNullable("chapterTitle", entry.chapterTitle)
        putNullable("currentPage", entry.currentPage)
        putNullable("totalPages", entry.totalPages)
        array.put(obj)
    }
    return array.toString()
}

internal fun decodeUnifiedHistory(raw: String?): List<UnifiedHistoryEntry> {
    if (raw.isNullOrBlank()) return emptyList()
    return try {
        val array = JSONArray(raw)
        val entries = mutableListOf<UnifiedHistoryEntry>()
        for (index in 0 until array.length()) {
            val obj = array.optJSONObject(index) ?: continue
            val source = runCatching { UnifiedSource.valueOf(obj.optString("source")) }.getOrNull() ?: continue
            val id = obj.optString("id")
            if (id.isBlank()) continue
            fun nullableString(key: String): String? =
                if (!obj.has(key) || obj.isNull(key)) null else obj.optString(key).takeIf { it.isNotBlank() }
            fun nullableInt(key: String): Int? =
                if (!obj.has(key) || obj.isNull(key)) null else obj.optInt(key, -1).takeIf { it >= 0 }
            entries += UnifiedHistoryEntry(
                source = source,
                id = id,
                title = obj.optString("title", "未命名作品").ifBlank { "未命名作品" },
                author = obj.optString("author", ""),
                coverUrl = nullableString("coverUrl"),
                category = nullableString("category"),
                mediaKind = nullableString("mediaKind"),
                lastViewedAt = obj.optLong("lastViewedAt", 0L),
                progressKey = nullableString("progressKey"),
                chapterOrder = nullableInt("chapterOrder"),
                chapterTitle = nullableString("chapterTitle"),
                currentPage = nullableInt("currentPage"),
                totalPages = nullableInt("totalPages"),
            )
        }
        entries.sortedByDescending { it.lastViewedAt }
    } catch (_: Exception) {
        emptyList()
    }
}
