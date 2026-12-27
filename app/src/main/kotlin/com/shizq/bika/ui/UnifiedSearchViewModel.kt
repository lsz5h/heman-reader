package com.shizq.bika.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shizq.bika.core.model.SortOrder
import com.shizq.bika.core.datastore.UserPreferencesDataSource
import com.shizq.bika.core.network.BikaDataSource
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
)

data class UnifiedSearchUiState(
    val query: String = "",
    val recentSearches: List<String> = emptyList(),
    val searchedQuery: String? = null,
    val bika: SourceSearchState = SourceSearchState(),
    val jm: SourceSearchState = SourceSearchState(),
    val pixiv: SourceSearchState = SourceSearchState(),
) {
    val isSearching: Boolean
        get() = searchedQuery != null && (bika.loading || jm.loading || pixiv.loading)

    val resultCount: Int
        get() = bika.items.size + jm.items.size + pixiv.items.size
}

/**
 * v0.3b search orchestrator.
 *
 * The three sources are independent native requests running concurrently.
 * A slow/failing source never blocks the other two: each section updates as
 * soon as its own request completes. JM is queried with its own request
 * signing + AES envelope; Pixiv uses the same public HibiAPI endpoint family
 * as the bundled viewer. No WebView is involved in producing results.
 */
@HiltViewModel
class UnifiedSearchViewModel @Inject constructor(
    private val bika: BikaDataSource,
    private val userPreferences: UserPreferencesDataSource,
) : ViewModel() {
    var state by mutableStateOf(UnifiedSearchUiState())
        private set

    private val jmClient = JmSearchClient()
    private val pixivClient = PixivSearchClient()
    private var searchJobs: List<Job> = emptyList()

    init {
        state = state.copy(recentSearches = UnifiedRouting.recentSearches())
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
        // Re-run one source only, leaving the other two sections untouched.
        when (source) {
            UnifiedSource.BIKA -> {
                state = state.copy(bika = SourceSearchState(loading = true))
                viewModelScope.launch { runBika(query) }
            }
            UnifiedSource.JM -> {
                state = state.copy(jm = SourceSearchState(loading = true))
                viewModelScope.launch { runJm(query) }
            }
            UnifiedSource.PIXIV -> {
                state = state.copy(pixiv = SourceSearchState(loading = true))
                viewModelScope.launch { runPixiv(query) }
            }
        }
    }

    fun clear() {
        cancelSearch()
        state = UnifiedSearchUiState(recentSearches = state.recentSearches)
    }

    private fun cancelSearch() {
        searchJobs.forEach { it.cancel() }
        searchJobs = emptyList()
    }

    private fun search(rawQuery: String, force: Boolean) {
        val query = rawQuery.trim()
        if (query.isEmpty()) return
        if (!force && state.searchedQuery == query && !state.isSearching && state.bika.error == null &&
            state.jm.error == null && state.pixiv.error == null
        ) return
        cancelSearch()
        val recentSearches = UnifiedRouting.addSearchQuery(query)
        state = UnifiedSearchUiState(
            query = rawQuery,
            recentSearches = recentSearches,
            searchedQuery = query,
            bika = SourceSearchState(loading = true),
            jm = SourceSearchState(loading = true),
            pixiv = SourceSearchState(loading = true),
        )
        searchJobs = listOf(
            viewModelScope.launch { runBika(query) },
            viewModelScope.launch { runJm(query) },
            viewModelScope.launch { runPixiv(query) },
        )
    }

    private suspend fun runBika(query: String) {
        val next = searchSource {
            val blockedTags = userPreferences.userData.first().filter.blockedTags
                .map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
            val response = bika.advancedSearch(
                content = query,
                categories = emptyList(),
                sort = SortOrder.MOST_LIKED,
                page = 1,
            )
            SourceSearchState(
                loading = false,
                items = response.comics.docs.filter { comic ->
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
                }.take(UnifiedRouting.searchResultLimit),
                total = response.comics.total,
            )
        }
        if (state.searchedQuery == query) state = state.copy(bika = next)
    }

    private suspend fun runJm(query: String) {
        val next = searchSource {
            val page = jmClient.search(query)
            SourceSearchState(
                loading = false,
                items = page.items.take(UnifiedRouting.searchResultLimit),
                total = page.total,
            )
        }
        if (state.searchedQuery == query) state = state.copy(jm = next)
    }

    private suspend fun runPixiv(query: String) {
        val next = searchSource {
            val page = pixivClient.search(query)
            SourceSearchState(
                loading = false,
                items = page.items.take(UnifiedRouting.searchResultLimit),
                total = page.total,
            )
        }
        if (state.searchedQuery == query) state = state.copy(pixiv = next)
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
