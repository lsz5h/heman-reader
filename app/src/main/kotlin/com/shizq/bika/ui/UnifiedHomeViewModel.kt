package com.shizq.bika.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shizq.bika.core.datastore.UserCredentialsDataSource
import com.shizq.bika.core.datastore.UserPreferencesDataSource
import com.shizq.bika.core.model.ComicSummary
import com.shizq.bika.core.network.BikaDataSource
import dagger.hilt.android.lifecycle.HiltViewModel
import jakarta.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class UnifiedHomeSection(
    val title: String,
    val source: UnifiedSource,
    val items: List<UnifiedSearchItem>,
)

data class UnifiedHomeUiState(
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val loaded: Boolean = false,
    val hero: List<UnifiedSearchItem> = emptyList(),
    val sections: List<UnifiedHomeSection> = emptyList(),
    val error: String? = null,
    val notice: String? = null,
)

/** Bound one slow source so pull-to-refresh cannot hang behind a 30s request. */
private const val HOME_SOURCE_TIMEOUT_MS = 10_000L

/** Bika has two fallback endpoints; let them race instead of waiting twice. */
private const val HOME_BIKA_TIMEOUT_MS = 8_000L

/** Give the preferred weekly leaderboard a short head start while also firing random. */
private const val HOME_BIKA_RANKED_GRACE_MS = 2_000L

/** Source call with a hard ceiling; returns null instead of hanging refresh. */
internal suspend fun <T> loadHomeSource(
    timeoutMs: Long,
    block: suspend () -> T,
): T? = withTimeoutOrNull(timeoutMs) { loadSourceOrNull(block) }

/**
 * Ktor reports its request timeout as a CancellationException. Only treat that
 * as a source failure while our coroutine is still active; a real parent
 * cancellation must keep propagating.
 */
internal suspend fun <T> loadSourceOrNull(block: suspend () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    if (!currentCoroutineContext().isActive) throw e
    null
} catch (_: Exception) {
    null
}

/**
 * Merge fresh per-source results into the previous feed. A failed or empty
 * source keeps its old shelf on refresh; new shelves replace their old copy.
 */
internal fun mergeHomeSections(
    incoming: Map<UnifiedSource, UnifiedHomeSection?>,
    previous: List<UnifiedHomeSection>,
    preserveMissing: Boolean,
): List<UnifiedHomeSection> = listOf(
    UnifiedSource.PIXIV,
    UnifiedSource.JM,
    UnifiedSource.BIKA,
).mapNotNull { source ->
    val fresh = incoming[source]
    when {
        fresh != null && fresh.items.isNotEmpty() -> fresh
        preserveMissing -> previous.firstOrNull { it.source == source }
        else -> null
    }
}

internal fun buildHomeHero(
    sections: List<UnifiedHomeSection>,
    limit: Int = 8,
): List<UnifiedSearchItem> = buildList {
    if (limit <= 0) return@buildList
    val queues = sections.map { it.items.toMutableList() }
    while (size < limit && queues.any { it.isNotEmpty() }) {
        queues.forEach { queue ->
            if (queue.isNotEmpty() && size < limit) add(queue.removeAt(0))
        }
    }
}

/**
 * Native home feed: a small cross-source hero selection plus one public
 * ranking/recommendation shelf per source. All three requests are independent;
 * a failed source only hides its own shelf.
 */
@HiltViewModel
class UnifiedHomeViewModel @Inject constructor(
    private val bika: BikaDataSource,
    private val userPreferences: UserPreferencesDataSource,
    private val userCredentials: UserCredentialsDataSource,
) : ViewModel() {
    var state by mutableStateOf(UnifiedHomeUiState())
        private set

    private var loadJob: Job? = null
    private var loadedWithBikaLogin: Boolean? = null
    private val jmClient = JmSearchClient()
    private val pixivClient = PixivSearchClient()

    fun load(force: Boolean = false) {
        loadInternal(force = force, refreshing = false, preserveExistingOnFailure = false)
    }

    /** Called when Home is first composed or the Bika login state changes. */
    fun ensureLoaded(isBikaLoggedIn: Boolean) {
        if (loadJob?.isActive == true) return
        if (!state.loaded || loadedWithBikaLogin != isBikaLoggedIn) {
            loadInternal(
                force = state.loaded,
                refreshing = false,
                preserveExistingOnFailure = false,
            )
        }
    }

    /** Pull-to-refresh: keep the current feed visible until the new pages arrive. */
    fun refresh() {
        if (loadJob?.isActive == true) return
        loadInternal(force = true, refreshing = true, preserveExistingOnFailure = true)
    }

    private fun loadInternal(
        force: Boolean,
        refreshing: Boolean,
        preserveExistingOnFailure: Boolean,
    ) {
        if (loadJob?.isActive == true) return
        if (!force && state.loaded) return
        loadJob = viewModelScope.launch {
            state = state.copy(
                loading = !state.loaded,
                refreshing = refreshing,
                error = null,
                notice = null,
            )
            try {
                val blockedTags = runCatching {
                    userPreferences.userData.first().filter.blockedTags
                        .map { it.trim().lowercase() }
                        .filter { it.isNotEmpty() }
                        .toSet()
                }.getOrDefault(emptySet())
                val bikaToken = runCatching {
                    userCredentials.userData.first().token
                }.getOrNull()

                val bikaJob = async {
                    loadBikaSection(
                        isLoggedIn = !bikaToken.isNullOrBlank(),
                        blockedTags = blockedTags,
                    )
                }
                val jmJob = async { loadJmSection() }
                val pixivJob = async { loadPixivSection() }

                val incoming = mapOf(
                    UnifiedSource.PIXIV to pixivJob.await(),
                    UnifiedSource.JM to jmJob.await(),
                    UnifiedSource.BIKA to bikaJob.await(),
                )
                val sections = mergeHomeSections(
                    incoming = incoming,
                    previous = state.sections,
                    preserveMissing = preserveExistingOnFailure,
                )
                val hero = buildHomeHero(sections)
                val failedNames = incoming.filterValues { it == null }.keys.map { sourceLabel(it) }
                val notice = if (preserveExistingOnFailure && failedNames.isNotEmpty()) {
                    val prefix = failedNames.joinToString("、")
                    if (sections.isNotEmpty()) {
                        "${prefix}刷新失败或超时，已保留原有内容"
                    } else {
                        "${prefix}刷新失败或超时"
                    }
                } else {
                    null
                }
                loadedWithBikaLogin = !bikaToken.isNullOrBlank()
                state = state.copy(
                    loading = false,
                    refreshing = false,
                    loaded = true,
                    hero = hero,
                    sections = sections,
                    error = if (sections.isEmpty()) "推荐内容暂时没有加载出来" else null,
                    notice = notice,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                state = state.copy(
                    loaded = true,
                    error = if (state.sections.isEmpty()) "推荐内容暂时没有加载出来" else state.error,
                    notice = if (state.sections.isNotEmpty() && preserveExistingOnFailure) {
                        "刷新失败，已保留原有内容"
                    } else {
                        null
                    },
                )
            } finally {
                if (state.loading || state.refreshing) {
                    state = state.copy(loading = false, refreshing = false)
                }
            }
        }
    }

    private suspend fun loadJmSection(): UnifiedHomeSection? =
        loadHomeSource(HOME_SOURCE_TIMEOUT_MS) {
            jmClient.randomRecommend().take(20)
        }?.let { items ->
            UnifiedHomeSection("JMComic3 · 随机推荐", UnifiedSource.JM, items)
        }

    private suspend fun loadPixivSection(): UnifiedHomeSection? =
        loadHomeSource(HOME_SOURCE_TIMEOUT_MS) {
            pixivClient.ranking().take(20)
        }?.let { items ->
            UnifiedHomeSection("Pixiv · 日榜", UnifiedSource.PIXIV, items)
        }

    /**
     * Run Bika's weekly and random endpoints at the same time. Weekly is
     * preferred when it is ready quickly; a slow weekly call no longer blocks
     * a healthy random fallback or lasts past [HOME_BIKA_TIMEOUT_MS].
     */
    private suspend fun loadBikaSection(
        isLoggedIn: Boolean,
        blockedTags: Set<String>,
    ): UnifiedHomeSection? {
        if (!isLoggedIn) {
            return UnifiedHomeSection("哔咔 BIKA", UnifiedSource.BIKA, emptyList())
        }
        fun mapComics(comics: List<ComicSummary>): List<UnifiedSearchItem> =
            comics.filter { comic ->
                blockedTags.isEmpty() ||
                    comic.tags.none { it.trim().lowercase() in blockedTags }
            }.map { comic ->
                UnifiedSearchItem(
                    source = UnifiedSource.BIKA,
                    id = comic.id,
                    title = comic.title.ifBlank { "未命名作品" },
                    author = comic.author.ifBlank { "未知作者" },
                    coverUrl = comic.image.originalImageUrl
                        .takeIf { it.isNotBlank() && !it.endsWith("static/") },
                    category = comic.categories.firstOrNull(),
                    chineseTeam = comic.chineseTeam,
                )
            }

        return withTimeoutOrNull(HOME_BIKA_TIMEOUT_MS) {
            coroutineScope {
                val ranked = async {
                    loadSourceOrNull { mapComics(bika.getLeaderboard("D7").comics).take(20) }
                }
                val random = async {
                    loadSourceOrNull { mapComics(bika.getRandomComics().comics).take(20) }
                }
                try {
                    val quickRanked = withTimeoutOrNull(HOME_BIKA_RANKED_GRACE_MS) {
                        ranked.await()
                    }
                    if (!quickRanked.isNullOrEmpty()) {
                        random.cancel()
                        return@coroutineScope UnifiedHomeSection(
                            "哔咔 · 周榜",
                            UnifiedSource.BIKA,
                            quickRanked,
                        )
                    }
                    val randomItems = random.await()
                    if (!randomItems.isNullOrEmpty()) {
                        ranked.cancel()
                        return@coroutineScope UnifiedHomeSection(
                            "哔咔 · 随机推荐",
                            UnifiedSource.BIKA,
                            randomItems,
                        )
                    }
                    val rankedItems = ranked.await()
                    when {
                        !rankedItems.isNullOrEmpty() -> UnifiedHomeSection(
                            "哔咔 · 周榜",
                            UnifiedSource.BIKA,
                            rankedItems,
                        )
                        // Both transports failed/timed out: let the caller show a
                        // partial-refresh notice. An empty successful response is
                        // still a successful (but empty) source.
                        rankedItems == null && randomItems == null -> null
                        else -> UnifiedHomeSection("哔咔 · 周榜", UnifiedSource.BIKA, emptyList())
                    }
                } finally {
                    ranked.cancel()
                    random.cancel()
                }
            }
        }
    }

    private fun sourceLabel(source: UnifiedSource): String = when (source) {
        UnifiedSource.BIKA -> "哔咔 BIKA"
        UnifiedSource.JM -> "JMComic3"
        UnifiedSource.PIXIV -> "Pixiv"
    }
}
