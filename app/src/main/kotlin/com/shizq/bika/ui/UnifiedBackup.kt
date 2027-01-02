package com.shizq.bika.ui

import org.json.JSONArray
import org.json.JSONObject

/**
 * Local, file-based backup of the app's own data: local favorites, watch
 * history, saved searches, reader/content preferences and progress.
 *
 * Account sessions, route selections and downloaded image files are not part
 * of the backup and are never touched by a restore.
 */
internal object UnifiedBackup {
    private const val FORMAT = "sanyuanse-backup"
    private const val VERSION = 1
    private const val MAX_CHARS = 4_000_000

    data class Plan internal constructor(
        internal val payload: JSONObject,
        val favorites: Int,
        val history: Int,
        val savedSearches: Int,
        val settings: Int,
    ) {
        val summary: String
            get() = "收藏 $favorites 条 · 历史 $history 条 · 保存搜索 $savedSearches 个 · 设置 $settings 项"
    }

    fun export(): String {
        val routing = JSONObject()
        UnifiedRouting.backupEntries().forEach { (key, raw) ->
            encodeValue(raw)?.let { routing.put(key, it) }
        }
        val summary = JSONObject()
            .put("favorites", UnifiedFavorites.favorites.size)
            .put("history", UnifiedRouting.watchHistory().size)
            .put("savedSearches", UnifiedRouting.savedSearches().size)
            .put("settings", routing.length())
        return JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("createdAt", System.currentTimeMillis())
            .put("routing", routing)
            .put("favorites", encodeFavorites(UnifiedFavorites.favorites))
            .put("summary", summary)
            .toString()
    }

    fun parse(text: String): Plan {
        if (text.length > MAX_CHARS) error("备份文件过大")
        val root = runCatching { JSONObject(text) }.getOrElse { error("备份文件格式无效") }
        if (root.optString("format") != FORMAT) error("不是三原色备份文件")
        if (root.optInt("version") != VERSION) error("备份版本不受支持")
        val routing = root.optJSONObject("routing") ?: JSONObject()
        val favorites = decodeFavorites(root.optString("favorites", "[]"))
        val summary = root.optJSONObject("summary")
        return Plan(
            payload = root,
            favorites = favorites.size,
            history = summary?.optInt("history", 0) ?: 0,
            savedSearches = summary?.optInt("savedSearches", 0) ?: 0,
            settings = summary?.optInt("settings", routing.length()) ?: routing.length(),
        )
    }

    /** Applies a parsed plan and returns a short restoration summary. */
    fun apply(plan: Plan): String {
        val root = plan.payload
        val routing = root.optJSONObject("routing") ?: JSONObject()
        val entries = LinkedHashMap<String, Any>()
        val keys = routing.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            decodeValue(routing.optJSONObject(key))?.let { entries[key] = it }
        }
        val favorites = decodeFavorites(root.optString("favorites", "[]"))
        UnifiedRouting.restoreBackupEntries(entries)
        UnifiedFavorites.replaceAll(favorites)
        return "已恢复：收藏 ${favorites.size} 条 · 历史 ${UnifiedRouting.watchHistory().size} 条 · 保存搜索 ${UnifiedRouting.savedSearches().size} 个"
    }

    private fun encodeValue(raw: Any): JSONObject? = when (raw) {
        is String -> JSONObject().put("type", "string").put("value", raw)
        is Int -> JSONObject().put("type", "int").put("value", raw)
        is Long -> JSONObject().put("type", "long").put("value", raw)
        is Float -> JSONObject().put("type", "float").put("value", raw.toDouble())
        is Boolean -> JSONObject().put("type", "boolean").put("value", raw)
        is Set<*> -> JSONObject()
            .put("type", "string_set")
            .put("value", JSONArray(raw.filterIsInstance<String>().sorted()))
        else -> null
    }

    private fun decodeValue(obj: JSONObject?): Any? {
        if (obj == null) return null
        return when (obj.optString("type")) {
            "string" -> obj.optString("value")
            "int" -> obj.optInt("value")
            "long" -> obj.optLong("value")
            "float" -> obj.optDouble("value", 0.0).toFloat()
            "boolean" -> obj.optBoolean("value")
            "string_set" -> {
                val array = obj.optJSONArray("value") ?: return emptySet<String>()
                val set = LinkedHashSet<String>()
                for (index in 0 until array.length()) {
                    array.optString(index).takeIf { it.isNotEmpty() }?.let(set::add)
                }
                set
            }
            else -> null
        }
    }
}
