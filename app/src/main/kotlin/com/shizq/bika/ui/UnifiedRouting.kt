package com.shizq.bika.ui

import android.content.Context
import android.content.SharedPreferences

/**
 * Small app-local preference store for the unified shell.
 * It owns only unified-shell choices and mirrors routing choices into the
 * corresponding source's native client / WebView localStorage when changed.
 */
object UnifiedRouting {
    private const val PREFS = "unified_native_settings"
    private const val KEY_JM_HOST = "jm_preferred_host"
    private const val KEY_PIXIV_BASE = "pixiv_preferred_base"
    private const val KEY_SEARCH_LIMIT = "search_result_limit"
    private const val KEY_SEARCH_HISTORY = "search_history"

    @Volatile
    var selectedJmHost: String? = null
        private set
    @Volatile
    var selectedPixivBase: String? = null
        private set
    @Volatile
    var searchResultLimit: Int = 30
        private set

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs = p
            selectedJmHost = p.getString(KEY_JM_HOST, null)
            selectedPixivBase = p.getString(KEY_PIXIV_BASE, null)
            searchResultLimit = p.getInt(KEY_SEARCH_LIMIT, 30).coerceIn(10, 30)
        }
    }

    fun setSelectedJmHost(host: String?) {
        selectedJmHost = host
        prefs?.edit()?.apply {
            if (host == null) remove(KEY_JM_HOST) else putString(KEY_JM_HOST, host)
        }?.apply()
    }

    fun setSelectedPixivBase(base: String?) {
        selectedPixivBase = base
        prefs?.edit()?.apply {
            if (base == null) remove(KEY_PIXIV_BASE) else putString(KEY_PIXIV_BASE, base)
        }?.apply()
    }

    fun setSearchResultLimit(limit: Int) {
        val safe = limit.coerceIn(10, 30)
        searchResultLimit = safe
        prefs?.edit()?.putInt(KEY_SEARCH_LIMIT, safe)?.apply()
    }

    fun recentSearches(): List<String> {
        return prefs?.getString(KEY_SEARCH_HISTORY, null)
            ?.split('\n')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.distinct()
            ?: emptyList()
    }

    fun addSearchQuery(raw: String): List<String> {
        val query = raw.trim().replace('\n', ' ').take(80)
        if (query.isEmpty()) return recentSearches()
        val next = (listOf(query) + recentSearches().filterNot { it.equals(query, ignoreCase = true) }).take(20)
        prefs?.edit()?.putString(KEY_SEARCH_HISTORY, next.joinToString("\n"))?.apply()
        return next
    }

    fun clearSearchHistory() {
        prefs?.edit()?.remove(KEY_SEARCH_HISTORY)?.apply()
    }
}
