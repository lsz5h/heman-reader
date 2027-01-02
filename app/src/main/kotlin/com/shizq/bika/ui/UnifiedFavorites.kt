package com.shizq.bika.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** One locally saved favorite, independent of any source-side favorite list. */
data class UnifiedFavoriteEntry(
    val source: UnifiedSource,
    val id: String,
    val title: String,
    val author: String,
    val coverUrl: String? = null,
    val category: String? = null,
    val mediaKind: String? = null,
    val addedAt: Long,
    /** Last Bika snapshot seen by the home update feed, not a reading position. */
    val lastKnownEpisodes: Int? = null,
    val lastKnownUpdatedAt: String? = null,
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
    )
}

internal fun encodeFavorites(entries: List<UnifiedFavoriteEntry>): String {
    val array = JSONArray()
    entries.forEach { entry ->
        val obj = JSONObject()
            .put("source", entry.source.name)
            .put("id", entry.id)
            .put("title", entry.title)
            .put("author", entry.author)
            .put("addedAt", entry.addedAt)
        fun putNullable(key: String, value: Any?) {
            if (value == null || (value is String && value.isBlank())) obj.put(key, JSONObject.NULL)
            else obj.put(key, value)
        }
        putNullable("coverUrl", entry.coverUrl)
        putNullable("category", entry.category)
        putNullable("mediaKind", entry.mediaKind)
        putNullable("lastKnownEpisodes", entry.lastKnownEpisodes)
        putNullable("lastKnownUpdatedAt", entry.lastKnownUpdatedAt)
        array.put(obj)
    }
    return array.toString()
}

internal fun decodeFavorites(raw: String?): List<UnifiedFavoriteEntry> {
    if (raw.isNullOrBlank()) return emptyList()
    return try {
        val array = JSONArray(raw)
        val result = mutableListOf<UnifiedFavoriteEntry>()
        for (index in 0 until array.length()) {
            val obj = array.optJSONObject(index) ?: continue
            val source = runCatching { UnifiedSource.valueOf(obj.optString("source")) }.getOrNull()
                ?: continue
            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
            fun nullableString(key: String): String? =
                if (!obj.has(key) || obj.isNull(key)) null
                else obj.optString(key).trim().takeIf { it.isNotEmpty() }
            val lastKnownEpisodes = if (obj.has("lastKnownEpisodes") && !obj.isNull("lastKnownEpisodes")) {
                obj.optInt("lastKnownEpisodes")
            } else {
                null
            }
            result += UnifiedFavoriteEntry(
                source = source,
                id = id,
                title = obj.optString("title", "未命名作品").ifBlank { "未命名作品" },
                author = obj.optString("author", ""),
                coverUrl = nullableString("coverUrl"),
                category = nullableString("category"),
                mediaKind = nullableString("mediaKind"),
                addedAt = obj.optLong("addedAt", 0L),
                lastKnownEpisodes = lastKnownEpisodes,
                lastKnownUpdatedAt = nullableString("lastKnownUpdatedAt"),
            )
        }
        result.sortedByDescending { it.addedAt }
    } catch (_: Exception) {
        emptyList()
    }
}

/**
 * App-private favorite list. It does not call Bika's favourite API and stays
 * independent from source accounts, so the same work can be kept locally
 * even when a source session is logged out.
 */
object UnifiedFavorites {
    private const val PREFS = "unified_local_favorites"
    private const val KEY_ENTRIES = "entries"

    @Volatile
    private var prefs: SharedPreferences? = null

    var favorites by mutableStateOf<List<UnifiedFavoriteEntry>>(emptyList())
        private set

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs = p
            favorites = decodeFavorites(p.getString(KEY_ENTRIES, null))
        }
    }

    fun isFavorite(source: UnifiedSource, id: String): Boolean =
        favorites.any { it.source == source && it.id == id }

    @Synchronized
    fun toggle(
        item: UnifiedSearchItem,
        title: String = item.title,
        author: String = item.author,
        coverUrl: String? = item.coverUrl,
        category: String? = item.category,
        mediaKind: String? = item.mediaKind,
    ): Boolean {
        val existing = favorites.firstOrNull { it.source == item.source && it.id == item.id }
        if (existing != null) {
            remove(item.source, item.id)
            return false
        }
        val entry = UnifiedFavoriteEntry(
            source = item.source,
            id = item.id,
            title = title.ifBlank { item.title.ifBlank { "未命名作品" } },
            author = author.ifBlank { item.author },
            coverUrl = coverUrl ?: item.coverUrl,
            category = category ?: item.category,
            mediaKind = mediaKind ?: item.mediaKind,
            addedAt = System.currentTimeMillis(),
        )
        favorites = (listOf(entry) + favorites).take(500)
        persist()
        return true
    }

    @Synchronized
    fun remove(source: UnifiedSource, id: String) {
        favorites = favorites.filterNot { it.source == source && it.id == id }
        persist()
    }

    @Synchronized
    fun clear() {
        if (favorites.isEmpty()) return
        favorites = emptyList()
        persist()
    }

    /**
     * Stores the latest Bika chapter count/update timestamp for a favorite and
     * returns how many chapters appeared since the previous check. The first
     * check records a baseline and reports zero new chapters.
     */
    @Synchronized
    fun recordBikaSnapshot(id: String, episodes: Int, updatedAt: String): Int {
        val index = favorites.indexOfFirst { it.source == UnifiedSource.BIKA && it.id == id }
        if (index < 0) return 0
        val old = favorites[index]
        val newChapters = old.lastKnownEpisodes?.let { previous ->
            (episodes - previous).coerceAtLeast(0)
        } ?: 0
        if (old.lastKnownEpisodes == episodes && old.lastKnownUpdatedAt == updatedAt) {
            return newChapters
        }
        val next = favorites.toMutableList()
        next[index] = old.copy(
            lastKnownEpisodes = episodes,
            lastKnownUpdatedAt = updatedAt.takeIf { it.isNotBlank() },
        )
        favorites = next
        persist()
        return newChapters
    }

    /** Used by local backup restore; replaces the whole private list. */
    @Synchronized
    fun replaceAll(entries: List<UnifiedFavoriteEntry>) {
        favorites = entries.take(500)
        persist()
    }

    private fun persist() {
        prefs?.edit()?.putString(KEY_ENTRIES, encodeFavorites(favorites))?.apply()
    }
}
