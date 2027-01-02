package com.shizq.bika.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shizq.bika.core.model.SortOrder
import com.shizq.bika.core.datastore.UserPreferencesDataSource
import com.shizq.bika.core.network.BikaDataSource
import com.shizq.bika.core.network.model.nextPageKey
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import jakarta.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

private const val FILTER_AUTO_PAGES = 5
private const val JM_TAG_FILTER_PAGES = 16
private const val JM_SEARCH_PAGE_SIZE = 80

/** All sources rendered by the native unified search page. */
enum class UnifiedSource { BIKA, JM, PIXIV }

/** One normalized result card, regardless of which source produced it. */
data class UnifiedSearchItem(
    val source: UnifiedSource,
    val id: String,
    val title: String,
    val author: String,
    val coverUrl: String? = null,
    /** JM search has no image field; its cover is built from id + update_at. */
    val coverVersion: String? = null,
    val category: String? = null,
    val mediaKind: String? = null,
    /** Pixiv content-preference metadata used by the native source filter. */
    val authorId: String? = null,
    val isR18: Boolean = false,
    val isR18g: Boolean = false,
    val isAiGenerated: Boolean = false,
    val tags: List<String> = emptyList(),
    val description: String? = null,
    /** Set when reopening from local watch history so Bika selects the last chapter. */
    val resumeChapterOrder: Int? = null,
    /** Bika's translator/team metadata, kept separate from tags. */
    val chineseTeam: String = "",
)

data class SourceSearchState(
    val loading: Boolean = false,
    val items: List<UnifiedSearchItem> = emptyList(),
    val total: Int = 0,
    val error: String? = null,
    /** v0.11: true while the next result segment is being fetched. */
    val loadingMore: Boolean = false,
    /** Error from loading a later segment; the already loaded items stay on screen. */
    val loadMoreError: String? = null,
    /** More server pages may exist after the currently loaded segment. */
    val hasMore: Boolean = false,
    /** Page number to request next (1-based). */
    val nextPage: Int = 1,
    /** Bika/JM expose a real total; Pixiv's public search nodes do not. */
    val totalKnown: Boolean = true,
    /** Actual source-language query that produced the current page/first result. */
    val appliedQuery: String? = null,
    /** Raw items fetched before local keyword/field filters removed them. */
    val filteredOutCount: Int = 0,
    /** Every selected chip is scoped to other sources, so nothing is queried here. */
    val scopeExcluded: Boolean = false,
)

data class UnifiedSearchUiState(
    val query: String = "",
    val recentSearches: List<String> = emptyList(),
    val savedSearches: List<SavedSearch> = emptyList(),
    val searchedQuery: String? = null,
    val chips: List<SearchChip> = emptyList(),
    /** Server query actually used for each source after chip adaptation. */
    val sourceQueries: Map<UnifiedSource, String> = emptyMap(),
    val bika: SourceSearchState = SourceSearchState(),
    val jm: SourceSearchState = SourceSearchState(),
    val pixiv: SourceSearchState = SourceSearchState(),
) {
    val isSearching: Boolean
        get() = searchedQuery != null && (bika.loading || jm.loading || pixiv.loading)

    val resultCount: Int
        get() = bika.items.size + jm.items.size + pixiv.items.size
}

/** One reversible detail-tag action shown as a snackbar on the search page. */
data class SearchUndo(
    val id: Long,
    val message: String,
    val previousChips: List<SearchChip>,
    val previousSource: UnifiedSource,
)

private fun UnifiedSearchUiState.sourceStateOf(source: UnifiedSource): SourceSearchState = when (source) {
    UnifiedSource.BIKA -> bika
    UnifiedSource.JM -> jm
    UnifiedSource.PIXIV -> pixiv
}

private fun UnifiedSearchUiState.withSourceState(source: UnifiedSource, next: SourceSearchState): UnifiedSearchUiState =
    when (source) {
        UnifiedSource.BIKA -> copy(bika = next)
        UnifiedSource.JM -> copy(jm = next)
        UnifiedSource.PIXIV -> copy(pixiv = next)
    }

/**
 * Native unified search orchestrator.
 *
 * The three sources are independent native requests running concurrently.
 * Since v0.11 every source is loaded in server pages ("segments") instead of
 * being truncated to the first N cards: scrolling near the end of the grid —
 * or tapping the footer button — fetches only the next segment. A failure in
 * one segment leaves the already loaded cards intact and can be retried.
 * No WebView is involved in producing results.
 */
@HiltViewModel
class UnifiedSearchViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bika: BikaDataSource,
    private val userPreferences: UserPreferencesDataSource,
) : ViewModel() {
    var state by mutableStateOf(UnifiedSearchUiState())
        private set

    var pendingUndo by mutableStateOf<SearchUndo?>(null)
        private set
    private var undoSequence = 0L

    /** Kept here so source selection and each source's grid position survive detail/reader overlays. */
    var selectedSource by mutableStateOf(UnifiedSource.BIKA)
        private set
    private val gridStates = mutableMapOf<UnifiedSource, LazyGridState>()

    private val jmClient = JmSearchClient()
    private val pixivClient = PixivSearchClient()
    private var activeIntent: SearchIntent? = null
    private val jmTagIdCache = mutableMapOf<String, Set<String>>()
    private var searchJobs: List<Job> = emptyList()
    private val loadMoreJobs = mutableMapOf<UnifiedSource, Job>()

    init {
        state = state.copy(
            recentSearches = UnifiedRouting.recentSearches(),
            savedSearches = UnifiedRouting.savedSearches(),
        )
    }

    fun selectSource(source: UnifiedSource) {
        selectedSource = source
    }

    fun gridStateFor(source: UnifiedSource): LazyGridState =
        gridStates.getOrPut(source) { LazyGridState() }

    private fun resetScrollPositions() {
        gridStates.values.forEach { it.requestScrollToItem(0) }
    }

    fun onQueryChange(value: String) {
        if (value.isBlank() && state.chips.isEmpty() && state.searchedQuery != null) {
            cancelSearch()
            state = UnifiedSearchUiState(
                query = value,
                recentSearches = state.recentSearches,
                savedSearches = state.savedSearches,
            )
        } else {
            state = state.copy(query = value)
        }
    }

    fun clearInput() = onQueryChange("")

    fun submit() {
        pendingUndo = null
        val raw = state.query.trim()
        if (raw.isEmpty()) {
            if (state.chips.isNotEmpty()) beginSearch(SearchIntent(state.chips), force = false)
            return
        }
        if (submitWorkCode(raw)) return
        val chips = appendChips(state.chips, chipsFromQuery(raw))
        if (chips.isEmpty()) return
        beginSearch(SearchIntent(chips), force = false)
    }

    /** Used by tapping an entry in search history or a suggested chip. */
    fun submitQuery(query: String) {
        pendingUndo = null
        val clean = query.trim()
        if (clean.isEmpty()) return
        if (submitWorkCode(clean)) return
        val chips = chipsFromQuery(clean)
        if (chips.isEmpty()) return
        beginSearch(SearchIntent(chips), force = false)
    }

    private fun submitWorkCode(raw: String): Boolean {
        val code = WorkCodeSearch.parse(raw) ?: return false
        beginSearch(SearchIntent(listOf(WorkCodeSearch.chipFor(code))), force = false)
        return true
    }

    /** Pick a type-ahead candidate and append it to the active chip set. */
    fun submitCandidate(candidateId: String) {
        pendingUndo = null
        val chip = SearchKeywordPlanner.chipForCandidate(candidateId) ?: return
        val chips = appendChips(state.chips, listOf(chip))
        beginSearch(SearchIntent(chips), force = false)
    }

    /** Open a detail-page tag as a fresh search, defaulting to that source tab. */
    fun submitTag(raw: String, source: UnifiedSource? = null) {
        submitChip(SearchKeywordPlanner.chipForTag(raw), source)
    }

    /** Open a detail-page creator/translation-team as a fresh search. */
    fun submitCreator(raw: String, kind: String, source: UnifiedSource? = null) {
        submitChip(chipForCreator(raw, kind, source), source)
    }

    private fun submitChip(chip: SearchChip?, source: UnifiedSource?) {
        if (chip == null) return
        val previousChips = state.chips
        val previousSource = selectedSource
        if (source != null) selectedSource = source
        pendingUndo = if (previousChips.isNotEmpty() &&
            !(previousChips.size == 1 && sameTerm(previousChips.first(), chip) &&
                !previousChips.first().excluded)
        ) {
            SearchUndo(
                id = ++undoSequence,
                message = "已开始新搜索：${chip.display}",
                previousChips = previousChips,
                previousSource = previousSource,
            )
        } else {
            null
        }
        beginSearch(SearchIntent(listOf(chip)), force = false)
    }

    /**
     * Add a detail tag to the current include chips. The detail sheet only
     * enables this action when a search already exists; returning false keeps
     * the detail page open and lets the caller explain why.
     */
    fun addTag(raw: String, source: UnifiedSource? = null): Boolean {
        return addChip(SearchKeywordPlanner.chipForTag(raw), source)
    }

    fun addCreator(raw: String, kind: String, source: UnifiedSource? = null): Boolean {
        return addChip(chipForCreator(raw, kind, source), source)
    }

    private fun addChip(chip: SearchChip?, source: UnifiedSource?): Boolean {
        if (state.chips.none { !it.excluded }) return false
        if (state.chips.any { it.kind == SEARCH_KIND_CODE }) return false
        if (chip == null) return false
        val included = chip.withExcluded(false)
        val existing = state.chips.firstOrNull { sameTerm(it, chip) }
        val previousChips = state.chips
        val previousSource = selectedSource
        if (source != null) selectedSource = source
        if (existing != null && !existing.excluded) {
            pendingUndo = null
            return true
        }
        val next = if (existing != null) {
            previousChips.map { current -> if (sameTerm(current, chip)) included else current }
        } else {
            previousChips + included
        }
        pendingUndo = SearchUndo(
            id = ++undoSequence,
            message = "已添加筛选：${chip.display}",
            previousChips = previousChips,
            previousSource = previousSource,
        )
        beginSearch(SearchIntent(next), force = false)
        return true
    }

    /** Exclude a detail tag from the current search, keeping at least one include chip. */
    fun excludeTag(raw: String, source: UnifiedSource? = null): Boolean {
        return excludeChip(SearchKeywordPlanner.chipForTag(raw), source)
    }

    fun excludeCreator(raw: String, kind: String, source: UnifiedSource? = null): Boolean {
        return excludeChip(chipForCreator(raw, kind, source), source)
    }

    private fun excludeChip(chip: SearchChip?, source: UnifiedSource?): Boolean {
        if (state.chips.none { !it.excluded }) return false
        if (state.chips.any { it.kind == SEARCH_KIND_CODE }) return false
        if (chip == null) return false
        val existing = state.chips.firstOrNull { sameTerm(it, chip) }
        val previousChips = state.chips
        val previousSource = selectedSource
        if (source != null) selectedSource = source
        if (existing?.excluded == true) {
            pendingUndo = null
            return true
        }
        val excluded = chip.withExcluded(true)
        val next = previousChips.filterNot { sameTerm(it, chip) } + excluded
        if (next.none { !it.excluded }) return false
        pendingUndo = SearchUndo(
            id = ++undoSequence,
            message = "已排除：${chip.display}",
            previousChips = previousChips,
            previousSource = previousSource,
        )
        beginSearch(SearchIntent(next), force = false)
        return true
    }

    fun removeChip(key: String) {
        val remaining = state.chips.filterNot { it.key == key }
        pendingUndo = null
        if (remaining.none { !it.excluded }) {
            cancelSearch()
            state = UnifiedSearchUiState(
                recentSearches = state.recentSearches,
                savedSearches = state.savedSearches,
            )
        } else {
            beginSearch(SearchIntent(remaining), force = false)
        }
    }

    private fun sameTerm(a: SearchChip, b: SearchChip): Boolean =
        a.kind == b.kind &&
            a.field == b.field &&
            a.sourceScope == b.sourceScope &&
            SearchKeywordPlanner.normalize(a.display) == SearchKeywordPlanner.normalize(b.display)

    private fun chipForCreator(
        raw: String,
        kind: String,
        source: UnifiedSource?,
    ): SearchChip? = when (kind) {
        SEARCH_KIND_AUTHOR -> SearchKeywordPlanner.chipForAuthor(raw, source)
        SEARCH_KIND_TEAM -> SearchKeywordPlanner.chipForTeam(raw, source)
        else -> null
    }

    fun clearHistory() {
        UnifiedRouting.clearSearchHistory()
        state = state.copy(recentSearches = emptyList())
    }

    fun saveCurrentSearch(name: String): Boolean {
        if (state.chips.none { !it.excluded }) return false
        val saved = UnifiedRouting.saveSearch(name, state.chips)
        state = state.copy(savedSearches = saved)
        return true
    }

    fun deleteSavedSearch(id: String) {
        state = state.copy(savedSearches = UnifiedRouting.deleteSavedSearch(id))
    }

    fun openSavedSearch(id: String) {
        val saved = state.savedSearches.firstOrNull { it.id == id } ?: return
        pendingUndo = null
        beginSearch(SearchIntent(saved.chips), force = false)
    }

    /** Restore the search state that existed before a detail-tag action. */
    fun undoPendingAction() {
        val undo = pendingUndo ?: return
        pendingUndo = null
        selectedSource = undo.previousSource
        if (undo.previousChips.none { !it.excluded }) {
            cancelSearch()
            state = UnifiedSearchUiState(
                recentSearches = state.recentSearches,
                savedSearches = state.savedSearches,
            )
        } else {
            beginSearch(SearchIntent(undo.previousChips), force = false)
        }
    }

    fun consumeUndo(id: Long) {
        if (pendingUndo?.id == id) pendingUndo = null
    }

    fun retry() {
        val intent = activeIntent ?: intentFromCurrentState() ?: return
        beginSearch(intent, force = true)
    }

    fun retrySource(source: UnifiedSource) {
        val intent = activeIntent ?: intentFromCurrentState() ?: return
        loadMoreJobs.remove(source)?.cancel()
        // Re-run one source only, leaving the other two sections untouched.
        when (source) {
            UnifiedSource.BIKA -> {
                state = state.copy(bika = SourceSearchState(loading = true))
                viewModelScope.launch { runBika(intent) }
            }
            UnifiedSource.JM -> {
                state = state.copy(jm = SourceSearchState(loading = true))
                viewModelScope.launch { runJm(intent) }
            }
            UnifiedSource.PIXIV -> {
                state = state.copy(pixiv = SourceSearchState(loading = true))
                viewModelScope.launch { runPixiv(intent) }
            }
        }
    }

    /**
     * Fetch only the next page for one source. The first page and all earlier
     * pages stay in [SourceSearchState.items]; ids are de-duplicated because
     * live search rankings can shift between page requests.
     */
    fun loadMore(source: UnifiedSource) {
        val query = state.searchedQuery ?: return
        val current = state.sourceStateOf(source)
        if (current.loading || current.loadingMore || !current.hasMore) return
        val requestedPage = current.nextPage
        val intent = activeIntent ?: return
        val usesClientFilter = intent.usesClientFilter(source)
        // Never switch language/variant between pages: continue with the exact
        // query that produced this source's current results.
        val sourceQuery = current.appliedQuery ?: intent.serverQueryFor(source)
        loadMoreJobs[source]?.cancel()
        state = state.withSourceState(source, current.copy(loadingMore = true, loadMoreError = null))
        loadMoreJobs[source] = viewModelScope.launch {
            val next = try {
                if (usesClientFilter) {
                    fetchFilteredRange(source, sourceQuery, requestedPage, intent)
                } else {
                    fetchPage(source, sourceQuery, requestedPage)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = networkErrorMessage(
                    online = UnifiedConnectivity.isOnline(context),
                    raw = e.message,
                    fallback = "加载下一段失败，请稍后重试",
                    offlineText = UnifiedConnectivity.OFFLINE_KEEP_MESSAGE,
                )
                if (state.searchedQuery == query) {
                    val latest = state.sourceStateOf(source)
                    if (latest.loadingMore && latest.nextPage == requestedPage) {
                        state = state.withSourceState(
                            source,
                            latest.copy(loadingMore = false, loadMoreError = message),
                        )
                    }
                }
                return@launch
            }
            if (state.searchedQuery != query) return@launch
            val latest = state.sourceStateOf(source)
            if (!latest.loadingMore || latest.nextPage != requestedPage) return@launch
            val seen = latest.items.mapTo(HashSet()) { it.id }
            val merged = latest.items + next.items.filterNot { it.id in seen }
            state = state.withSourceState(
                source,
                latest.copy(
                    loadingMore = false,
                    loadMoreError = null,
                    items = merged,
                    total = if (next.totalKnown && !usesClientFilter) next.total else merged.size,
                    totalKnown = !usesClientFilter && next.totalKnown,
                    hasMore = next.hasMore,
                    nextPage = next.nextPage,
                    appliedQuery = sourceQuery,
                ),
            )
        }
    }

    fun clear() {
        cancelSearch()
        pendingUndo = null
        state = UnifiedSearchUiState(
            recentSearches = state.recentSearches,
            savedSearches = state.savedSearches,
        )
    }

    /** Adds or removes the existing Chinese-language chip without losing other filters. */
    fun setChineseOnly(enabled: Boolean) {
        val hasIncluded = state.chips.any {
            it.kind == SEARCH_KIND_LANGUAGE && !it.excluded
        }
        if (enabled == hasIncluded) return
        val base = state.chips.filterNot { it.kind == SEARCH_KIND_LANGUAGE }
        val next = if (enabled) base + chipsFromQuery("中文") else base
        if (next.isEmpty()) {
            clear()
            return
        }
        beginSearch(SearchIntent(next), force = false)
    }

    private fun cancelSearch() {
        searchJobs.forEach { it.cancel() }
        searchJobs = emptyList()
        loadMoreJobs.values.forEach { it.cancel() }
        loadMoreJobs.clear()
        activeIntent = null
    }

    private fun intentFromCurrentState(): SearchIntent? =
        state.chips.takeIf { it.isNotEmpty() }?.let(::SearchIntent)
            ?: state.searchedQuery
                ?.let { SearchKeywordPlanner.chipForQuery(it) }
                ?.let { SearchIntent(listOf(it)) }

    private fun appendChips(existing: List<SearchChip>, additions: List<SearchChip>): List<SearchChip> {
        val result = existing.toMutableList()
        additions.forEach { addition ->
            val index = result.indexOfFirst { sameTerm(it, addition) }
            if (index < 0) {
                result += addition
            } else if (result[index].excluded && !addition.excluded) {
                // Typing a keyword that was previously excluded makes it an include chip.
                result[index] = addition.withExcluded(false)
            }
        }
        return result
    }

    /**
     * Known dictionary titles stay one chip (e.g. "Fate/stay night"); unknown
     * space-separated text becomes multiple AND chips instead of being sent as
     * one inconsistent phrase to the three sources.
     */
    private fun chipsFromQuery(raw: String): List<SearchChip> {
        val clean = raw.trim()
        if (clean.isEmpty()) return emptyList()
        val plan = SearchKeywordPlanner.plan(clean)
        if (plan.kind != null) {
            return listOfNotNull(SearchKeywordPlanner.chipForQuery(clean))
        }
        val tokens = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.size <= 1) return listOfNotNull(SearchKeywordPlanner.chipForQuery(clean))
        return tokens.mapNotNull { SearchKeywordPlanner.chipForQuery(it) }.distinctBy { it.key }
    }

    private fun beginSearch(intent: SearchIntent, force: Boolean) {
        if (intent.chips.isEmpty() || !intent.isValid) return
        val query = intent.display
        if (query.isEmpty()) return
        if (!force && state.searchedQuery == query && !state.isSearching && state.bika.error == null &&
            state.jm.error == null && state.pixiv.error == null
        ) {
            if (state.query.isNotEmpty() || state.chips != intent.chips) {
                state = state.copy(query = "", chips = intent.chips)
            }
            return
        }
        cancelSearch()
        val isNewQuery = state.searchedQuery != query
        intent.workCodeTargets?.let { targets ->
            if (selectedSource !in targets) {
                selectedSource = targets.minByOrNull { it.ordinal } ?: selectedSource
            }
        }
        val recentSearches = if (intent.chips.size == 1 && intent.includedChips.size == 1) {
            UnifiedRouting.addSearchQuery(intent.includedChips.first().display)
        } else {
            state.recentSearches
        }
        activeIntent = intent
        val sourceQueries = UnifiedSource.entries.associateWith { source -> intent.serverQueryFor(source) }
        state = UnifiedSearchUiState(
            query = "",
            recentSearches = recentSearches,
            savedSearches = state.savedSearches,
            searchedQuery = query,
            chips = intent.chips,
            sourceQueries = sourceQueries,
            bika = SourceSearchState(loading = true),
            jm = SourceSearchState(loading = true),
            pixiv = SourceSearchState(loading = true),
        )
        if (isNewQuery) resetScrollPositions()
        searchJobs = listOf(
            viewModelScope.launch { runBika(intent) },
            viewModelScope.launch { runJm(intent) },
            viewModelScope.launch { runPixiv(intent) },
        )
    }

    private suspend fun runBika(intent: SearchIntent) {
        val next = searchSource { fetchFirstPage(UnifiedSource.BIKA, intent) }
        if (state.searchedQuery == intent.display) {
            state = state.copy(bika = next)
            focusCodeSourceIfFound(intent, UnifiedSource.BIKA, next)
        }
    }

    private suspend fun runJm(intent: SearchIntent) {
        val next = searchSource { fetchFirstPage(UnifiedSource.JM, intent) }
        if (state.searchedQuery == intent.display) {
            state = state.copy(jm = next)
            focusCodeSourceIfFound(intent, UnifiedSource.JM, next)
        }
    }

    private suspend fun runPixiv(intent: SearchIntent) {
        val next = searchSource { fetchFirstPage(UnifiedSource.PIXIV, intent) }
        if (state.searchedQuery == intent.display) {
            state = state.copy(pixiv = next)
            focusCodeSourceIfFound(intent, UnifiedSource.PIXIV, next)
        }
    }

    /**
     * Bare numeric codes query JM and Pixiv at once. Do not leave the user
     * staring at an empty/error default tab while the other source already
     * has the work; switch to the first source that returns a result.
     */
    private fun focusCodeSourceIfFound(
        intent: SearchIntent,
        source: UnifiedSource,
        next: SourceSearchState,
    ) {
        if (next.items.isEmpty()) return
        val targets = intent.workCodeTargets ?: return
        if (source !in targets || selectedSource == source) return
        if (selectedSource !in targets) return
        if (state.sourceStateOf(selectedSource).items.isNotEmpty()) return
        selectedSource = source
    }

    /**
     * Load page 1 using the source's primary localized query. Only when that
     * page is empty do we try the next alias variant; whichever variant succeeds
     * is stored in [SourceSearchState.appliedQuery] for retries/pagination.
     */
    private suspend fun fetchFirstPage(source: UnifiedSource, intent: SearchIntent): SourceSearchState {
        val workCodeId = intent.workCodeIdFor(source)
        if (workCodeId != null) {
            val item = fetchWorkCode(source, workCodeId)
            return SourceSearchState(
                loading = false,
                items = listOf(item),
                total = 1,
                hasMore = false,
                nextPage = 2,
                totalKnown = true,
                appliedQuery = workCodeId,
            )
        }
        val variants = intent.variantsFor(source)
        if (variants.isEmpty()) {
            return SourceSearchState(loading = false, scopeExcluded = true, totalKnown = false)
        }
        var lastEmpty: SourceSearchState? = null
        var lastError: Exception? = null
        for ((index, variant) in variants.withIndex()) {
            try {
                val page = if (intent.usesClientFilter(source)) {
                    fetchFilteredRange(source, variant, 1, intent)
                } else {
                    fetchPage(source, variant, 1).copy(appliedQuery = variant)
                }
                if (page.items.isNotEmpty()) return page
                lastEmpty = page
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
            if (index == variants.lastIndex) break
        }
        return lastEmpty ?: throw (lastError ?: IllegalStateException("搜索服务暂时不可用"))
    }

    /**
     * JM/Bika only accept one server query. Load a small window of that query
     * and keep only items that also satisfy all extra chips. Stop at the first
     * non-empty page, or after [FILTER_AUTO_PAGES] empty pages.
     */
    private suspend fun fetchFilteredRange(
        source: UnifiedSource,
        query: String,
        startPage: Int,
        intent: SearchIntent,
    ): SourceSearchState {
        val includeTagQueries = intent.tagFiltersFor(source)
            .map { it.plan.primaryFor(UnifiedSource.JM) }
            .distinct()
        val excludeTagQueries = intent.excludeTagFiltersFor(source)
            .map { it.plan.primaryFor(UnifiedSource.JM) }
            .distinct()
        val tagIdMap = if (source == UnifiedSource.JM &&
            (includeTagQueries.isNotEmpty() || excludeTagQueries.isNotEmpty())
        ) {
            coroutineScope {
                (includeTagQueries + excludeTagQueries).distinct()
                    .map { tagQuery -> tagQuery to async { fetchJmTagIds(tagQuery) } }
                    .toMap()
                    .mapValues { (_, deferred) -> deferred.await() }
            }
        } else {
            emptyMap()
        }
        val includeTagIdSets = includeTagQueries.map { tagIdMap[it].orEmpty() }
        val excludeTagIdSets = excludeTagQueries.map { tagIdMap[it].orEmpty() }
        if (includeTagIdSets.any { it.isEmpty() }) {
            return SourceSearchState(
                loading = false,
                items = emptyList(),
                total = 0,
                hasMore = false,
                nextPage = startPage,
                totalKnown = false,
                appliedQuery = query,
            )
        }
        var merged: SourceSearchState? = null
        var page = startPage
        var pagesLoaded = 0
        var rawItemsSeen = 0
        while (pagesLoaded < FILTER_AUTO_PAGES) {
            val raw = fetchPage(source, query, page).copy(appliedQuery = query)
            rawItemsSeen += raw.items.size
            val filtered = raw.copy(
                items = raw.items.filter { item ->
                    intent.matches(item, source) &&
                        includeTagIdSets.all { item.id in it } &&
                        excludeTagIdSets.none { item.id in it }
                },
                loading = false,
                loadingMore = false,
                error = null,
                loadMoreError = null,
                totalKnown = false,
            )
            if (merged == null) {
                merged = filtered
            } else {
                val seen = merged.items.mapTo(HashSet()) { it.id }
                merged = merged.copy(
                    items = merged.items + filtered.items.filterNot { it.id in seen },
                    hasMore = filtered.hasMore,
                    nextPage = filtered.nextPage,
                )
            }
            pagesLoaded++
            if (merged.items.isNotEmpty() || !merged.hasMore) break
            page = merged.nextPage
        }
        val result = merged ?: throw IllegalStateException("搜索服务暂时不可用")
        return result.copy(
            total = result.items.size,
            totalKnown = false,
            appliedQuery = query,
            filteredOutCount = rawItemsSeen,
            loading = false,
            loadingMore = false,
            error = null,
            loadMoreError = null,
        )
    }

    /**
     * JM's search payload has no tag list. Fetch a bounded tag result set and
     * use its IDs as the tag-chip membership test. The first page is fetched
     * first to know how many pages exist; remaining pages run concurrently.
     * Result sets are cached for the session so adding/removing chips does not
     * pay the same cost again.
     */
    private suspend fun fetchJmTagIds(query: String): Set<String> {
        jmTagIdCache[query]?.let { return it }
        val first = jmClient.search(query, 1)
        val totalPages = if (first.total <= 0) {
            1
        } else {
            ((first.total + JM_SEARCH_PAGE_SIZE - 1) / JM_SEARCH_PAGE_SIZE)
                .coerceAtMost(JM_TAG_FILTER_PAGES)
        }
        val ids = HashSet<String>()
        first.items.forEach { ids.add(it.id) }
        if (totalPages > 1) {
            val rest = coroutineScope {
                (2..totalPages).map { page ->
                    async {
                        try {
                            jmClient.search(query, page)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                    }
                }.awaitAll()
            }
            rest.filterNotNull().forEach { pageData ->
                pageData.items.forEach { ids.add(it.id) }
            }
        }
        jmTagIdCache[query] = ids
        return ids
    }

    private suspend fun fetchPage(source: UnifiedSource, query: String, page: Int): SourceSearchState =
        when (source) {
            UnifiedSource.BIKA -> fetchBikaPage(query, page)
            UnifiedSource.JM -> fetchJmPage(query, page)
            UnifiedSource.PIXIV -> fetchPixivPage(query, page)
        }

    private suspend fun fetchWorkCode(source: UnifiedSource, id: String): UnifiedSearchItem = try {
        when (source) {
            UnifiedSource.JM -> jmClient.codeItem(id)
            UnifiedSource.PIXIV -> pixivClient.codeItem(id)
            UnifiedSource.BIKA -> {
                val raw = bika.getComicDetails(id).comic
                UnifiedSearchItem(
                    source = UnifiedSource.BIKA,
                    id = raw.id.ifBlank { id },
                    title = raw.title.ifBlank { "未命名作品" },
                    author = raw.author.ifBlank { "未知作者" },
                    coverUrl = raw.thumb.originalImageUrl
                        .takeIf { it.isNotBlank() && !it.endsWith("static/") },
                    category = raw.categories.firstOrNull(),
                    tags = raw.tags,
                    description = raw.description
                        .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                        .replace(Regex("<[^>]+>"), "")
                        .replace("&nbsp;", " ")
                        .replace("&amp;", "&")
                        .trim(),
                    chineseTeam = raw.chineseTeam,
                )
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val label = when (source) {
            UnifiedSource.BIKA -> "哔咔 BIKA"
            UnifiedSource.JM -> "JMComic3"
            UnifiedSource.PIXIV -> "Pixiv"
        }
        throw IllegalStateException(
            "$label 未找到或无法读取代号 $id：${e.message?.takeIf { it.isNotBlank() }?.take(140) ?: "请求失败"}",
        )
    }

    private suspend fun fetchBikaPage(query: String, page: Int): SourceSearchState {
        val blockedTags = userPreferences.userData.first().filter.blockedTags
            .map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        val response = bika.advancedSearch(
            content = query,
            categories = emptyList(),
            sort = SortOrder.MOST_LIKED,
            page = page,
        )
        val comics = response.comics
        val next = comics.nextPageKey(page)
        return SourceSearchState(
            loading = false,
            items = comics.docs.filter { comic ->
                blockedTags.isEmpty() || comic.tags.none { it.trim().lowercase() in blockedTags }
            }.map { comic ->
                UnifiedSearchItem(
                    source = UnifiedSource.BIKA,
                    id = comic.id,
                    title = comic.title,
                    author = comic.author.ifBlank { "未知作者" },
                    coverUrl = comic.image.originalImageUrl.takeIf { it.isNotBlank() && !it.endsWith("static/") },
                    category = comic.categories.firstOrNull(),
                    tags = comic.tags,
                    chineseTeam = comic.chineseTeam,
                )
            },
            total = comics.total,
            hasMore = next != null,
            nextPage = next ?: (page + 1),
            totalKnown = true,
        )
    }

    private suspend fun fetchJmPage(query: String, page: Int): SourceSearchState {
        val pageData = jmClient.search(query, page)
        return SourceSearchState(
            loading = false,
            items = pageData.items,
            total = pageData.total,
            hasMore = pageData.hasMore,
            nextPage = page + 1,
            totalKnown = true,
        )
    }

    private suspend fun fetchPixivPage(query: String, page: Int): SourceSearchState {
        val pageData = pixivClient.search(query, page)
        return SourceSearchState(
            loading = false,
            items = pageData.items,
            total = pageData.items.size,
            hasMore = pageData.hasMore,
            nextPage = page + 1,
            totalKnown = false,
        )
    }

    private suspend fun searchSource(block: suspend () -> SourceSearchState): SourceSearchState {
        return try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val online = UnifiedConnectivity.isOnline(context)
            SourceSearchState(
                loading = false,
                error = networkErrorMessage(
                    online = online,
                    raw = e.message,
                    fallback = "请求失败，请稍后重试",
                ),
            )
        }
    }
}
