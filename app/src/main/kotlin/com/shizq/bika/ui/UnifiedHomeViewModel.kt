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
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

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
)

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
            )
            val blockedTags = runCatching {
                userPreferences.userData.first().filter.blockedTags
                    .map { it.trim().lowercase() }
                    .filter { it.isNotEmpty() }
                    .toSet()
            }.getOrDefault(emptySet())
            val bikaToken = runCatching {
                userCredentials.userData.first().token
            }.getOrNull()

            val bikaJob = async<Pair<String, List<UnifiedSearchItem>>> {
                if (bikaToken.isNullOrBlank()) return@async "" to emptyList()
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
                        )
                    }
                val ranked = runCatching {
                    mapComics(bika.getLeaderboard("D7").comics).take(20)
                }.getOrNull().orEmpty()
                if (ranked.isNotEmpty()) {
                    "哔咔 · 周榜" to ranked
                } else {
                    val random = runCatching {
                        mapComics(bika.getRandomComics().comics).take(20)
                    }.getOrNull().orEmpty()
                    if (random.isNotEmpty()) "哔咔 · 随机推荐" to random else "" to emptyList()
                }
            }
            val jmJob = async {
                runCatching { jmClient.randomRecommend().take(20) }
                    .getOrNull().orEmpty()
            }
            val pixivJob = async {
                runCatching { pixivClient.ranking().take(20) }
                    .getOrNull().orEmpty()
            }

            val nextSections = buildList {
                val pixiv = pixivJob.await()
                if (pixiv.isNotEmpty()) add(UnifiedHomeSection("Pixiv · 日榜", UnifiedSource.PIXIV, pixiv))
                val jm = jmJob.await()
                if (jm.isNotEmpty()) add(UnifiedHomeSection("JMComic3 · 随机推荐", UnifiedSource.JM, jm))
                val (bikaTitle, bikaItems) = bikaJob.await()
                if (bikaItems.isNotEmpty()) add(UnifiedHomeSection(bikaTitle, UnifiedSource.BIKA, bikaItems))
            }
            val preserveOld = preserveExistingOnFailure && nextSections.isEmpty() && state.sections.isNotEmpty()
            val sections = if (preserveOld) state.sections else nextSections
            val hero = if (preserveOld) state.hero else buildList {
                val queues = sections.map { it.items.toMutableList() }
                while (size < 8 && queues.any { it.isNotEmpty() }) {
                    queues.forEach { queue ->
                        if (queue.isNotEmpty() && size < 8) add(queue.removeAt(0))
                    }
                }
            }
            loadedWithBikaLogin = !bikaToken.isNullOrBlank()
            state = state.copy(
                loading = false,
                refreshing = false,
                loaded = true,
                hero = hero,
                sections = sections,
                error = if (sections.isEmpty()) "推荐内容暂时没有加载出来" else null,
            )
        }
    }
}
