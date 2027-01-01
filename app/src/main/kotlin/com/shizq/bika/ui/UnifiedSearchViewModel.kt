package com.shizq.bika.ui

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
import jakarta.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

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
    /** Set when reopening from local watch history so Bika selects the last chapter. */
    val resumeChapterOrder: Int? = null,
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
)

data class UnifiedSearchUiState(
    val query: String = "",
    val recentSearches: List<String> = emptyList(),
    val searchedQuery: String? = null,
    /** Primary keyword selected for each source, shown before a native handoff. */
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
    private val bika: BikaDataSource,
    private val userPreferences: UserPreferencesDataSource,
) : ViewModel() {
    var state by mutableStateOf(UnifiedSearchUiState())
        private set

    /** Kept here so source selection and each source's grid position survive detail/reader overlays. */
    var selectedSource by mutableStateOf(UnifiedSource.BIKA)
        private set
    private val gridStates = mutableMapOf<UnifiedSource, LazyGridState>()

    private val jmClient = JmSearchClient()
    private val pixivClient = PixivSearchClient()
    private var activePlan: SearchQueryPlan? = null
    private var searchJobs: List<Job> = emptyList()
    private val loadMoreJobs = mutableMapOf<UnifiedSource, Job>()

    init {
        state = state.copy(recentSearches = UnifiedRouting.recentSearches())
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
        if (value.isBlank() && state.searchedQuery != null) {
            cancelSearch()
            state = UnifiedSearchUiState(query = value, recentSearches = state.recentSearches)
        } else {
            state = state.copy(query = value)
        }
    }

    fun submit() = search(state.query, force = false)

    /** Used by tapping an entry in search history. */
    fun submitQuery(query: String) {
        state = state.copy(query = query)
        search(query, force = false)
    }

    /** Pick a type-ahead candidate by id, including short or ambiguous aliases. */
    fun submitCandidate(candidateId: String) {
        val plan = SearchKeywordPlanner.planById(candidateId) ?: return
        beginSearch(plan, force = false)
    }

    fun clearHistory() {
        UnifiedRouting.clearSearchHistory()
        state = state.copy(recentSearches = emptyList())
    }

    fun retry() {
        val q = state.searchedQuery ?: state.query
        if (q.isNotBlank()) search(q, force = true)
    }

    fun retrySource(source: UnifiedSource) {
        val query = state.searchedQuery ?: return
        val plan = activePlan ?: SearchKeywordPlanner.plan(query)
        loadMoreJobs.remove(source)?.cancel()
        // Re-run one source only, leaving the other two sections untouched.
        when (source) {
            UnifiedSource.BIKA -> {
                state = state.copy(bika = SourceSearchState(loading = true))
                viewModelScope.launch { runBika(plan) }
            }
            UnifiedSource.JM -> {
                state = state.copy(jm = SourceSearchState(loading = true))
                viewModelScope.launch { runJm(plan) }
            }
            UnifiedSource.PIXIV -> {
                state = state.copy(pixiv = SourceSearchState(loading = true))
                viewModelScope.launch { runPixiv(plan) }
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
        val plan = activePlan
        // Never switch language/variant between pages: continue with the exact
        // query that produced this source's current results.
        val sourceQuery = current.appliedQuery ?: plan?.queriesFor(source)?.firstOrNull() ?: query
        loadMoreJobs[source]?.cancel()
        state = state.withSourceState(source, current.copy(loadingMore = true, loadMoreError = null))
        loadMoreJobs[source] = viewModelScope.launch {
            val next = try {
                fetchPage(source, sourceQuery, requestedPage)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.message?.takeIf { it.isNotBlank() }?.take(180) ?: "加载下一段失败，请稍后重试"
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
                    total = if (next.totalKnown) next.total else merged.size,
                    totalKnown = next.totalKnown,
                    hasMore = next.hasMore,
                    nextPage = next.nextPage,
                    appliedQuery = sourceQuery,
                ),
            )
        }
    }

    fun clear() {
        cancelSearch()
        state = UnifiedSearchUiState(recentSearches = state.recentSearches)
    }

    private fun cancelSearch() {
        searchJobs.forEach { it.cancel() }
        searchJobs = emptyList()
        loadMoreJobs.values.forEach { it.cancel() }
        loadMoreJobs.clear()
        activePlan = null
    }

    private fun search(rawQuery: String, force: Boolean) {
        if (rawQuery.isBlank()) return
        val plan = SearchKeywordPlanner.plan(rawQuery)
        beginSearch(plan, force)
    }

    private fun beginSearch(plan: SearchQueryPlan, force: Boolean) {
        val query = plan.canonicalQuery
        if (query.isEmpty()) return
        if (!force && state.searchedQuery == query && !state.isSearching && state.bika.error == null &&
            state.jm.error == null && state.pixiv.error == null
        ) {
            if (state.query != query) state = state.copy(query = query)
            return
        }
        cancelSearch()
        val isNewQuery = state.searchedQuery != query
        val recentSearches = UnifiedRouting.addSearchQuery(query)
        activePlan = plan
        val sourceQueries = UnifiedSource.entries.associateWith { source -> plan.primaryFor(source) }
        state = UnifiedSearchUiState(
            query = query,
            recentSearches = recentSearches,
            searchedQuery = query,
            sourceQueries = sourceQueries,
            bika = SourceSearchState(loading = true),
            jm = SourceSearchState(loading = true),
            pixiv = SourceSearchState(loading = true),
        )
        if (isNewQuery) resetScrollPositions()
        searchJobs = listOf(
            viewModelScope.launch { runBika(plan) },
            viewModelScope.launch { runJm(plan) },
            viewModelScope.launch { runPixiv(plan) },
        )
    }

    private suspend fun runBika(plan: SearchQueryPlan) {
        val next = searchSource { fetchFirstPage(UnifiedSource.BIKA, plan) }
        if (state.searchedQuery == plan.canonicalQuery) state = state.copy(bika = next)
    }

    private suspend fun runJm(plan: SearchQueryPlan) {
        val next = searchSource { fetchFirstPage(UnifiedSource.JM, plan) }
        if (state.searchedQuery == plan.canonicalQuery) state = state.copy(jm = next)
    }

    private suspend fun runPixiv(plan: SearchQueryPlan) {
        val next = searchSource { fetchFirstPage(UnifiedSource.PIXIV, plan) }
        if (state.searchedQuery == plan.canonicalQuery) state = state.copy(pixiv = next)
    }

    /**
     * Load page 1 using the source's primary localized query. Only when that
     * page is empty do we try the next alias variant; whichever variant succeeds
     * is stored in [SourceSearchState.appliedQuery] for retries/pagination.
     */
    private suspend fun fetchFirstPage(source: UnifiedSource, plan: SearchQueryPlan): SourceSearchState {
        val variants = plan.queriesFor(source)
        var lastEmpty: SourceSearchState? = null
        var lastError: Exception? = null
        for ((index, variant) in variants.withIndex()) {
            try {
                val page = fetchPage(source, variant, 1).copy(appliedQuery = variant)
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

    private suspend fun fetchPage(source: UnifiedSource, query: String, page: Int): SourceSearchState =
        when (source) {
            UnifiedSource.BIKA -> fetchBikaPage(query, page)
            UnifiedSource.JM -> fetchJmPage(query, page)
            UnifiedSource.PIXIV -> fetchPixivPage(query, page)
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
            SourceSearchState(
                loading = false,
                error = e.message?.takeIf { it.isNotBlank() }?.take(180) ?: "请求失败，请稍后重试",
            )
        }
    }
}
