package com.shizq.bika.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.UUID

enum class UnifiedCacheMode(val label: String) {
    AUTO("自动缓存"),
    WIFI_ONLY("仅 Wi‑Fi"),
    OFF("不缓存"),
}

/**
 * Small app-local preference store for the unified shell.
 * It owns only unified-shell choices and mirrors routing choices into the
 * corresponding source's native client / WebView localStorage when changed.
 */
object UnifiedRouting {
    private const val PREFS = "unified_native_settings"
    private const val KEY_JM_HOST = "jm_preferred_host"
    private const val KEY_PIXIV_BASE = "pixiv_preferred_base"
    private const val KEY_SEARCH_HISTORY = "search_history"
    private const val KEY_SAVED_SEARCHES = "saved_searches"
    private const val KEY_READER_MODE = "reader_mode"
    private const val KEY_READER_DIM = "reader_dim"
    private const val KEY_READER_AUTO_SPEED = "reader_auto_speed"
    private const val KEY_READER_PROGRESS_PREFIX = "reader_progress_"
    private const val KEY_PIXIV_SHOW_R18 = "pixiv_show_r18"
    private const val KEY_PIXIV_SHOW_R18G = "pixiv_show_r18g"
    private const val KEY_PIXIV_SHOW_AI = "pixiv_show_ai"
    private const val KEY_PIXIV_BLOCK_TAGS = "pixiv_block_tags"
    private const val KEY_PIXIV_BLOCK_UIDS = "pixiv_block_uids"
    private const val KEY_WATCH_HISTORY = "unified_watch_history"
    private const val KEY_THEME_ACCENT = "theme_accent"
    private const val KEY_BIKA_AUTO_LOGIN = "bika_auto_login_allowed"
    private const val KEY_CACHE_MODE = "cache_mode"
    private val DefaultAccentArgb = 0xFF356DFF.toInt()

    @Volatile
    var selectedJmHost: String? = null
        private set
    @Volatile
    var selectedPixivBase: String? = null
        private set
    /** Unified native manga reader preferences (shared by JM and Pixiv manga). */
    @Volatile
    var readerMode: String = "webtoon"
        private set
    /** 0f..0.6f black eye-care veil over the reader pages. */
    @Volatile
    var readerDim: Float = 0f
        private set
    /** 1..10, used only by the continuous vertical webtoon auto-scroll. */
    @Volatile
    var readerAutoSpeed: Int = 5
        private set
    /** Pixiv content preferences mirrored to the bundled viewer's localStorage keys. */
    @Volatile var pixivShowR18: Boolean = false
        private set
    @Volatile var pixivShowR18g: Boolean = false
        private set
    @Volatile var pixivShowAi: Boolean = true
        private set
    @Volatile var pixivBlockedTags: Set<String> = emptySet()
        private set
    @Volatile var pixivBlockedUids: Set<String> = emptySet()
        private set
    /** App-level accent color; read by MainActivity's theme and updated in settings. */
    var accentArgb by mutableIntStateOf(DefaultAccentArgb)
        private set
    /** True only after a successful manual/current Bika session, not after explicit logout. */
    @Volatile
    var bikaAutoLoginAllowed: Boolean = false
        private set
    /** Global media cache policy; see UnifiedCachePolicy for enforcement. */
    var cacheMode by mutableStateOf(UnifiedCacheMode.AUTO)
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
            readerMode = p.getString(KEY_READER_MODE, "webtoon") ?: "webtoon"
            readerDim = p.getFloat(KEY_READER_DIM, 0f).coerceIn(0f, 0.6f)
            readerAutoSpeed = p.getInt(KEY_READER_AUTO_SPEED, 5).coerceIn(1, 10)
            pixivShowR18 = p.getBoolean(KEY_PIXIV_SHOW_R18, false)
            pixivShowR18g = p.getBoolean(KEY_PIXIV_SHOW_R18G, false)
            pixivShowAi = p.getBoolean(KEY_PIXIV_SHOW_AI, true)
            pixivBlockedTags = parsePrefSet(p.getString(KEY_PIXIV_BLOCK_TAGS, "").orEmpty())
            pixivBlockedUids = parsePrefSet(p.getString(KEY_PIXIV_BLOCK_UIDS, "").orEmpty())
            accentArgb = p.getInt(KEY_THEME_ACCENT, DefaultAccentArgb)
            bikaAutoLoginAllowed = p.getBoolean(KEY_BIKA_AUTO_LOGIN, false)
            cacheMode = runCatching {
                UnifiedCacheMode.valueOf(p.getString(KEY_CACHE_MODE, UnifiedCacheMode.AUTO.name) ?: UnifiedCacheMode.AUTO.name)
            }.getOrDefault(UnifiedCacheMode.AUTO)
        }
    }

    fun setThemeAccent(argb: Int) {
        accentArgb = argb
        prefs?.edit()?.putInt(KEY_THEME_ACCENT, argb)?.apply()
    }

    fun setBikaAutoLoginAllowed(enabled: Boolean) {
        bikaAutoLoginAllowed = enabled
        prefs?.edit()?.putBoolean(KEY_BIKA_AUTO_LOGIN, enabled)?.apply()
    }

    fun updateCacheMode(mode: UnifiedCacheMode) {
        cacheMode = mode
        prefs?.edit()?.putString(KEY_CACHE_MODE, mode.name)?.apply()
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

    fun recentSearches(): List<String> {
        return prefs?.getString(KEY_SEARCH_HISTORY, null)
            ?.split('\n')
            ?.map { SearchKeywordPlanner.plan(it).canonicalQuery }
            ?.filter { it.isNotEmpty() }
            ?.distinct()
            ?: emptyList()
    }

    fun addSearchQuery(raw: String): List<String> {
        // Old history may contain a Japanese/English alias from earlier builds;
        // normalize it to the same canonical label so the chip row stays in one language.
        val query = SearchKeywordPlanner.plan(raw.replace('\n', ' ')).canonicalQuery.take(80)
        if (query.isEmpty()) return recentSearches()
        val next = (listOf(query) + recentSearches().filterNot { it.equals(query, ignoreCase = true) }).take(20)
        prefs?.edit()?.putString(KEY_SEARCH_HISTORY, next.joinToString("\n"))?.apply()
        return next
    }

    fun clearSearchHistory() {
        prefs?.edit()?.remove(KEY_SEARCH_HISTORY)?.apply()
    }

    @Synchronized
    fun savedSearches(): List<SavedSearch> =
        decodeSavedSearches(prefs?.getString(KEY_SAVED_SEARCHES, null))

    /**
     * Save the current include/exclude chips under a name. Saving the same name
     * again updates that entry instead of creating a duplicate.
     */
    @Synchronized
    fun saveSearch(name: String, chips: List<SearchChip>): List<SavedSearch> {
        if (chips.none { !it.excluded }) return savedSearches()
        val current = savedSearches()
        val cleanName = name.trim().take(80)
            .ifBlank { SearchIntent(chips).display.take(80) }
        val existing = current.firstOrNull { it.name == cleanName }
        val saved = SavedSearch(
            id = existing?.id ?: UUID.randomUUID().toString(),
            name = cleanName,
            chips = chips,
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
        )
        val next = (listOf(saved) + current.filterNot { it.id == saved.id }).take(30)
        prefs?.edit()?.putString(KEY_SAVED_SEARCHES, encodeSavedSearches(next))?.apply()
        return next
    }

    @Synchronized
    fun deleteSavedSearch(id: String): List<SavedSearch> {
        val next = savedSearches().filterNot { it.id == id }
        prefs?.edit()?.putString(KEY_SAVED_SEARCHES, encodeSavedSearches(next))?.apply()
        return next
    }

    fun setReaderMode(mode: String) {
        readerMode = mode
        prefs?.edit()?.putString(KEY_READER_MODE, mode)?.apply()
    }

    fun setReaderDim(value: Float) {
        val safe = value.coerceIn(0f, 0.6f)
        readerDim = safe
        prefs?.edit()?.putFloat(KEY_READER_DIM, safe)?.apply()
    }

    fun setReaderAutoSpeed(value: Int) {
        val safe = value.coerceIn(1, 10)
        readerAutoSpeed = safe
        prefs?.edit()?.putInt(KEY_READER_AUTO_SPEED, safe)?.apply()
    }

    /** Last read page (1-based) for a source-specific work. */
    fun readerProgress(key: String): Int {
        return prefs?.getInt(KEY_READER_PROGRESS_PREFIX + key, 1) ?: 1
    }

    fun setReaderProgress(key: String, page: Int) {
        prefs?.edit()?.putInt(KEY_READER_PROGRESS_PREFIX + key, page.coerceAtLeast(1))?.apply()
    }

    // ---------------------------------------------------------------------
    // Local unified watch history (works across Bika / JM / Pixiv).
    // ---------------------------------------------------------------------
    @Synchronized
    fun watchHistory(): List<UnifiedHistoryEntry> =
        decodeUnifiedHistory(prefs?.getString(KEY_WATCH_HISTORY, null))

    @Synchronized
    private fun saveWatchHistory(entries: List<UnifiedHistoryEntry>) {
        prefs?.edit()?.putString(KEY_WATCH_HISTORY, encodeUnifiedHistory(entries.take(100)))?.apply()
    }

    /**
     * Called when a native detail opens. An existing row for the same work is
     * moved to the top and keeps its saved chapter/page unless a genuinely new
     * chapter/progress key is supplied.
     */
    @Synchronized
    fun recordWatchOpen(
        item: UnifiedSearchItem,
        title: String = item.title,
        author: String = item.author,
        coverUrl: String? = item.coverUrl,
        category: String? = item.category,
        mediaKind: String? = item.mediaKind,
        progressKey: String? = null,
        chapterOrder: Int? = null,
        chapterTitle: String? = null,
    ) {
        val current = watchHistory()
        val existing = current.firstOrNull { it.source == item.source && it.id == item.id }
        val effectiveProgressKey = progressKey ?: existing?.progressKey
        val keepExistingProgress = existing != null &&
            (progressKey == null || existing.progressKey == progressKey)
        val chapterProgressKey = progressKey?.startsWith("bika:") == true
        val savedPage = effectiveProgressKey?.let { readerProgress(it) }?.takeIf { it > 1 }
        val entry = UnifiedHistoryEntry(
            source = item.source,
            id = item.id,
            title = title.ifBlank { existing?.title ?: item.title },
            author = author.ifBlank { existing?.author ?: item.author },
            coverUrl = coverUrl ?: existing?.coverUrl ?: item.coverUrl,
            category = category ?: existing?.category ?: item.category,
            mediaKind = mediaKind ?: existing?.mediaKind ?: item.mediaKind,
            lastViewedAt = System.currentTimeMillis(),
            progressKey = effectiveProgressKey,
            chapterOrder = if (chapterProgressKey) chapterOrder ?: existing?.chapterOrder else existing?.chapterOrder,
            chapterTitle = if (chapterProgressKey) chapterTitle ?: existing?.chapterTitle else existing?.chapterTitle,
            currentPage = if (keepExistingProgress) existing?.currentPage ?: savedPage else savedPage,
            totalPages = if (keepExistingProgress) existing?.totalPages else null,
        )
        saveWatchHistory(listOf(entry) + current.filterNot { it.source == item.source && it.id == item.id })
    }

    /** Updates page progress in the matching history row (no-op if none exists). */
    @Synchronized
    fun updateWatchHistoryProgress(progressKey: String, currentPage: Int, totalPages: Int) {
        val current = watchHistory()
        val index = current.indexOfFirst { it.progressKey == progressKey }
        if (index < 0) return
        val updated = current[index].copy(
            currentPage = currentPage.coerceAtLeast(1),
            totalPages = totalPages.coerceAtLeast(1),
            lastViewedAt = System.currentTimeMillis(),
        )
        saveWatchHistory(listOf(updated) + current.filterIndexed { i, _ -> i != index })
    }

    @Synchronized
    fun removeWatchHistory(source: UnifiedSource, id: String) {
        saveWatchHistory(watchHistory().filterNot { it.source == source && it.id == id })
    }

    @Synchronized
    fun clearWatchHistory() {
        prefs?.edit()?.remove(KEY_WATCH_HISTORY)?.apply()
    }

    fun setPixivFilters(showR18: Boolean, showR18g: Boolean, showAi: Boolean) {
        pixivShowR18 = showR18
        pixivShowR18g = showR18g
        pixivShowAi = showAi
        prefs?.edit()
            ?.putBoolean(KEY_PIXIV_SHOW_R18, showR18)
            ?.putBoolean(KEY_PIXIV_SHOW_R18G, showR18g)
            ?.putBoolean(KEY_PIXIV_SHOW_AI, showAi)
            ?.apply()
    }

    fun setPixivBlockedTags(tags: Set<String>) {
        val clean = tags.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        pixivBlockedTags = clean
        prefs?.edit()?.putString(KEY_PIXIV_BLOCK_TAGS, clean.sorted().joinToString(","))?.apply()
    }

    fun setPixivBlockedUids(uids: Set<String>) {
        val clean = uids.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        pixivBlockedUids = clean
        prefs?.edit()?.putString(KEY_PIXIV_BLOCK_UIDS, clean.sorted().joinToString(","))?.apply()
    }

    private fun parsePrefSet(raw: String): Set<String> =
        raw.split(',', '\n', '，').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
}
