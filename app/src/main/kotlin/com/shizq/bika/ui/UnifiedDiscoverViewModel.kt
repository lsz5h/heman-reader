package com.shizq.bika.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shizq.bika.core.datastore.UserPreferencesDataSource
import com.shizq.bika.core.model.Channel
import com.shizq.bika.core.model.ComicSummary
import com.shizq.bika.core.model.DefaultChannels
import com.shizq.bika.core.model.SortOrder
import com.shizq.bika.core.network.BikaDataSource
import dagger.hilt.android.lifecycle.HiltViewModel
import jakarta.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

private const val DISCOVER_TIMEOUT_MS = 15_000L
private const val BIKA_COLLECTION_ID = "collection"
private const val BIKA_RECENT_ID = "recent"
private const val BIKA_RANDOM_ID = "random"
private const val BIKA_TOPIC_PREFIX = "topic:"
private const val JM_CATEGORY_PREFIX = "category:"
private const val JM_TAG_PREFIX = "tag:"
private const val PIXIV_TAG_PREFIX = "tag:"

enum class DiscoverSection(val label: String) {
    RANKING("榜单"),
    CHANNELS("频道"),
}

data class DiscoverOption(
    val id: String,
    val label: String,
)

internal val bikaRankingOptions = listOf(
    DiscoverOption("H24", "日榜"),
    DiscoverOption("D7", "周榜"),
    DiscoverOption("D30", "月榜"),
)

internal val jmRankingOptions = listOf(
    DiscoverOption("mp_w", "周排行"),
    DiscoverOption("mv_m", "月排行"),
    DiscoverOption("mv", "总排行"),
)

internal val pixivRankingOptions = listOf(
    DiscoverOption("day", "日榜"),
    DiscoverOption("week", "周榜"),
    DiscoverOption("month", "月榜"),
    DiscoverOption("day_male", "男性向"),
)

/** Bika's built-in channel grid, minus screens that belong elsewhere or are offline. */
internal fun buildBikaChannelOptions(
    channels: List<Channel> = DefaultChannels.all,
): List<DiscoverOption> = channels.mapNotNull { channel ->
    when (channel.iconKey) {
        "ic_bika" -> DiscoverOption(BIKA_COLLECTION_ID, channel.label)
        "ic_cat_recent" -> DiscoverOption(BIKA_RECENT_ID, channel.label)
        "ic_cat_random" -> DiscoverOption(BIKA_RANDOM_ID, channel.label)
        "ic_cat_ranking", "ic_cat_message_board" -> null
        else -> DiscoverOption(BIKA_TOPIC_PREFIX + channel.label, channel.label)
    }
}.distinctBy { it.id }

internal val jmFallbackChannelOptions = listOf(
    DiscoverOption(JM_CATEGORY_PREFIX, "最新A漫"),
    DiscoverOption(JM_CATEGORY_PREFIX + "doujin", "同人"),
    DiscoverOption(JM_CATEGORY_PREFIX + "single", "单本"),
    DiscoverOption(JM_CATEGORY_PREFIX + "short", "短篇"),
    DiscoverOption(JM_CATEGORY_PREFIX + "another", "其他类"),
    DiscoverOption(JM_CATEGORY_PREFIX + "hanman", "韩漫"),
)

private val pixivFallbackTags = listOf(
    "初音ミク",
    "ブルーアーカイブ",
    "原神",
    "Fate/stay night",
    "葬送のフリーレン",
)

internal val pixivFallbackChannelOptions = pixivFallbackTags.map { tag ->
    DiscoverOption(PIXIV_TAG_PREFIX + tag, "#$tag")
}

data class DiscoverSourceUiState(
    val rankingOptions: List<DiscoverOption> = emptyList(),
    val selectedRankingId: String? = null,
    val rankingItems: List<UnifiedSearchItem> = emptyList(),
    val rankingLoading: Boolean = false,
    val rankingLoaded: Boolean = false,
    val rankingError: String? = null,
    val channelOptions: List<DiscoverOption> = emptyList(),
    val selectedChannelId: String? = null,
    val channelItems: List<UnifiedSearchItem> = emptyList(),
    val channelLoading: Boolean = false,
    val channelLoaded: Boolean = false,
    val channelConfigLoading: Boolean = false,
    val channelConfigLoaded: Boolean = false,
    val channelConfigError: String? = null,
    val channelError: String? = null,
    val needsLogin: Boolean = false,
)

data class UnifiedDiscoverUiState(
    val source: UnifiedSource = UnifiedSource.BIKA,
    val section: DiscoverSection = DiscoverSection.RANKING,
    val bika: DiscoverSourceUiState = bikaSourceInitial(),
    val jm: DiscoverSourceUiState = DiscoverSourceUiState(
        rankingOptions = jmRankingOptions,
        selectedRankingId = "mp_w",
        channelOptions = jmFallbackChannelOptions,
        selectedChannelId = JM_CATEGORY_PREFIX,
    ),
    val pixiv: DiscoverSourceUiState = DiscoverSourceUiState(
        rankingOptions = pixivRankingOptions,
        selectedRankingId = "week",
        channelOptions = pixivFallbackChannelOptions,
        selectedChannelId = pixivFallbackChannelOptions.first().id,
    ),
)

private fun bikaSourceInitial(): DiscoverSourceUiState = DiscoverSourceUiState(
    rankingOptions = bikaRankingOptions,
    selectedRankingId = "D7",
    channelOptions = buildBikaChannelOptions(),
    selectedChannelId = BIKA_COLLECTION_ID,
)

/**
 * Independent per-source discovery state. Ranking and channel loads use
 * request tokens so a slow old request can never overwrite a newer selection.
 */
@HiltViewModel
class UnifiedDiscoverViewModel @Inject constructor(
    private val bika: BikaDataSource,
    private val userPreferences: UserPreferencesDataSource,
) : ViewModel() {
    var state by mutableStateOf(UnifiedDiscoverUiState())
        private set

    private val jmClient = JmSearchClient()
    private val pixivClient = PixivSearchClient()
    private val rankingJobs = mutableMapOf<UnifiedSource, Job>()
    private val channelJobs = mutableMapOf<UnifiedSource, Job>()
    private val rankingRequestIds = mutableMapOf<UnifiedSource, Long>()
    private val channelRequestIds = mutableMapOf<UnifiedSource, Long>()
    private var requestSequence = 0L
    private var lastBikaLogin: Boolean? = null

    fun ensureLoaded(isBikaLoggedIn: Boolean) {
        val previous = lastBikaLogin
        lastBikaLogin = isBikaLoggedIn
        if (previous != isBikaLoggedIn) {
            if (!isBikaLoggedIn) {
                rankingJobs.remove(UnifiedSource.BIKA)?.cancel()
                channelJobs.remove(UnifiedSource.BIKA)?.cancel()
                updateSource(UnifiedSource.BIKA) {
                    it.copy(
                        rankingItems = emptyList(),
                        rankingLoading = false,
                        rankingLoaded = false,
                        rankingError = null,
                        channelItems = emptyList(),
                        channelLoading = false,
                        channelLoaded = false,
                        channelError = null,
                        channelConfigLoading = false,
                        needsLogin = true,
                    )
                }
            } else {
                updateSource(UnifiedSource.BIKA) {
                    it.copy(
                        needsLogin = false,
                        rankingError = null,
                        channelError = null,
                    )
                }
            }
        }
        ensureCurrentLoaded()
    }

    fun selectSource(source: UnifiedSource) {
        if (state.source == source) return
        state = state.copy(source = source)
        ensureCurrentLoaded()
    }

    fun selectSection(section: DiscoverSection) {
        if (state.section == section) return
        state = state.copy(section = section)
        ensureCurrentLoaded()
    }

    fun selectRanking(id: String) {
        val source = state.source
        val current = sourceState(source)
        if (current.selectedRankingId == id &&
            (current.rankingLoading || current.rankingLoaded)
        ) {
            return
        }
        updateSource(source) {
            it.copy(
                selectedRankingId = id,
                rankingItems = emptyList(),
                rankingLoading = false,
                rankingLoaded = false,
                rankingError = null,
            )
        }
        startRankingLoad(source)
    }

    fun selectChannel(id: String) {
        val source = state.source
        val current = sourceState(source)
        if (current.selectedChannelId == id &&
            (current.channelLoading || current.channelLoaded)
        ) {
            return
        }
        updateSource(source) {
            it.copy(
                selectedChannelId = id,
                channelItems = emptyList(),
                channelLoading = false,
                channelLoaded = false,
                channelError = null,
            )
        }
        startChannelLoad(source)
    }

    fun retryCurrent() {
        val source = state.source
        if (source == UnifiedSource.BIKA && lastBikaLogin != true) {
            updateSource(source) { it.copy(needsLogin = true) }
            return
        }
        when (state.section) {
            DiscoverSection.RANKING -> {
                updateSource(source) {
                    it.copy(
                        rankingLoading = false,
                        rankingLoaded = false,
                        rankingError = null,
                    )
                }
                startRankingLoad(source)
            }
            DiscoverSection.CHANNELS -> {
                val current = sourceState(source)
                val reloadConfig = source != UnifiedSource.BIKA &&
                    current.channelConfigLoaded &&
                    current.channelConfigError != null
                updateSource(source) {
                    it.copy(
                        channelLoading = false,
                        channelLoaded = false,
                        channelError = null,
                        channelConfigLoading = false,
                        channelConfigLoaded = if (reloadConfig) false else it.channelConfigLoaded,
                        channelConfigError = null,
                    )
                }
                startChannelLoad(source)
            }
        }
    }

    private fun ensureCurrentLoaded() {
        val source = state.source
        if (source == UnifiedSource.BIKA && lastBikaLogin != true) return
        val current = sourceState(source)
        when (state.section) {
            DiscoverSection.RANKING -> {
                if (!current.rankingLoaded && !current.rankingLoading) {
                    startRankingLoad(source)
                }
            }
            DiscoverSection.CHANNELS -> {
                if (!current.channelLoaded && !current.channelLoading) {
                    startChannelLoad(source)
                }
            }
        }
    }

    private fun startRankingLoad(source: UnifiedSource) {
        if (source == UnifiedSource.BIKA && lastBikaLogin != true) {
            updateSource(source) {
                it.copy(needsLogin = true, rankingLoading = false)
            }
            return
        }
        val selectedId = sourceState(source).selectedRankingId ?: return
        rankingJobs.remove(source)?.cancel()
        val requestId = ++requestSequence
        rankingRequestIds[source] = requestId
        updateSource(source) {
            it.copy(
                rankingLoading = true,
                rankingLoaded = false,
                rankingError = null,
            )
        }
        rankingJobs[source] = viewModelScope.launch {
            try {
                val items = loadWithTimeout { fetchRanking(source, selectedId) }
                if (rankingRequestIds[source] != requestId) return@launch
                updateSource(source) { current ->
                    if (current.selectedRankingId != selectedId) current
                    else current.copy(
                        rankingItems = items,
                        rankingLoading = false,
                        rankingLoaded = true,
                        rankingError = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (rankingRequestIds[source] == requestId) {
                    updateSource(source) { current ->
                        if (current.selectedRankingId != selectedId) current
                        else current.copy(
                            rankingLoading = false,
                            rankingLoaded = false,
                            rankingError = friendlyError(e),
                        )
                    }
                }
            }
        }
    }

    private fun startChannelLoad(source: UnifiedSource) {
        if (source == UnifiedSource.BIKA && lastBikaLogin != true) {
            updateSource(source) {
                it.copy(needsLogin = true, channelLoading = false)
            }
            return
        }
        val ui = sourceState(source)
        val needsConfig = source != UnifiedSource.BIKA && !ui.channelConfigLoaded
        val selectedBefore = ui.selectedChannelId ?: ui.channelOptions.firstOrNull()?.id
        if (selectedBefore == null && !needsConfig) {
            updateSource(source) {
                it.copy(
                    channelLoading = false,
                    channelLoaded = false,
                    channelError = "暂无可选频道",
                )
            }
            return
        }
        channelJobs.remove(source)?.cancel()
        val requestId = ++requestSequence
        channelRequestIds[source] = requestId
        updateSource(source) {
            it.copy(
                channelLoading = true,
                channelLoaded = false,
                channelError = null,
                channelConfigLoading = needsConfig,
                channelConfigError = if (needsConfig) null else it.channelConfigError,
            )
        }
        channelJobs[source] = viewModelScope.launch {
            try {
                var selectedId = selectedBefore
                if (needsConfig) {
                    val options = try {
                        loadWithTimeout { fetchChannelOptions(source) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    if (channelRequestIds[source] != requestId) return@launch
                    if (!options.isNullOrEmpty()) {
                        val preserved = selectedId?.takeIf { id ->
                            options.any { it.id == id }
                        }
                        selectedId = preserved ?: options.first().id
                        updateSource(source) { current ->
                            current.copy(
                                channelOptions = options,
                                selectedChannelId = selectedId,
                                channelConfigLoading = false,
                                channelConfigLoaded = true,
                                channelConfigError = null,
                            )
                        }
                    } else {
                        val fallback = sourceState(source).channelOptions
                        if (fallback.isEmpty()) {
                            updateSource(source) {
                                it.copy(
                                    channelLoading = false,
                                    channelConfigLoading = false,
                                    channelConfigLoaded = true,
                                    channelError = "无法获取频道列表，请稍后重试",
                                )
                            }
                            return@launch
                        }
                        selectedId = selectedId?.takeIf { id ->
                            fallback.any { it.id == id }
                        } ?: fallback.first().id
                        updateSource(source) {
                            it.copy(
                                selectedChannelId = selectedId,
                                channelConfigLoading = false,
                                channelConfigLoaded = true,
                                channelConfigError = "频道列表更新失败，正在使用内置频道",
                            )
                        }
                    }
                }
                val finalId = selectedId ?: run {
                    val fallback = sourceState(source).channelOptions.firstOrNull()?.id
                    if (fallback == null) {
                        updateSource(source) {
                            it.copy(
                                channelLoading = false,
                                channelConfigLoading = false,
                                channelError = "暂无可选频道",
                            )
                        }
                        return@launch
                    }
                    fallback
                }
                if (sourceState(source).selectedChannelId != finalId) {
                    updateSource(source) { it.copy(selectedChannelId = finalId) }
                }
                val items = loadWithTimeout { fetchChannelItems(source, finalId) }
                if (channelRequestIds[source] != requestId) return@launch
                updateSource(source) { current ->
                    if (current.selectedChannelId != finalId) current
                    else current.copy(
                        channelItems = items,
                        channelLoading = false,
                        channelLoaded = true,
                        channelError = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (channelRequestIds[source] == requestId) {
                    updateSource(source) {
                        it.copy(
                            channelLoading = false,
                            channelConfigLoading = false,
                            channelError = friendlyError(e),
                        )
                    }
                }
            }
        }
    }

    private suspend fun fetchRanking(
        source: UnifiedSource,
        rankingId: String,
    ): List<UnifiedSearchItem> = when (source) {
        UnifiedSource.BIKA -> {
            requireBikaLogin()
            mapBikaComics(
                comics = bika.getLeaderboard(rankingId).comics,
                filter = readBikaFilter(),
            )
        }
        UnifiedSource.JM -> jmClient.discover(sort = rankingId)
        UnifiedSource.PIXIV -> pixivClient.ranking(mode = rankingId)
    }

    private suspend fun fetchChannelItems(
        source: UnifiedSource,
        optionId: String,
    ): List<UnifiedSearchItem> = when (source) {
        UnifiedSource.BIKA -> {
            requireBikaLogin()
            val comics = when {
                optionId == BIKA_COLLECTION_ID -> {
                    bika.getCollections().collections.firstOrNull()?.comics.orEmpty()
                }
                optionId == BIKA_RECENT_ID -> {
                    bika.searchComics(
                        sort = SortOrder.NEWEST,
                        page = 1,
                    ).comics.docs
                }
                optionId == BIKA_RANDOM_ID -> bika.getRandomComics().comics
                optionId.startsWith(BIKA_TOPIC_PREFIX) -> {
                    bika.searchComics(
                        topic = optionId.removePrefix(BIKA_TOPIC_PREFIX),
                        sort = SortOrder.NEWEST,
                        page = 1,
                    ).comics.docs
                }
                else -> emptyList()
            }
            mapBikaComics(comics = comics, filter = readBikaFilter())
        }
        UnifiedSource.JM -> {
            if (optionId.startsWith(JM_TAG_PREFIX)) {
                jmClient.search(optionId.removePrefix(JM_TAG_PREFIX), page = 1).items
            } else {
                jmClient.discover(
                    sort = "",
                    categorySlug = optionId.removePrefix(JM_CATEGORY_PREFIX),
                )
            }
        }
        UnifiedSource.PIXIV -> {
            val tag = optionId.removePrefix(PIXIV_TAG_PREFIX)
            pixivClient.search(tag, page = 1).items
        }
    }

    private suspend fun fetchChannelOptions(source: UnifiedSource): List<DiscoverOption>? =
        when (source) {
            UnifiedSource.BIKA -> buildBikaChannelOptions()
            UnifiedSource.JM -> {
                val categories = optionalLoad { jmClient.categories() }
                val tags = optionalLoad { jmClient.hotTags() }
                if (categories.isNullOrEmpty() && tags.isNullOrEmpty()) {
                    null
                } else {
                    val categoryOptions = categories
                        ?.takeIf { it.isNotEmpty() }
                        ?.map { DiscoverOption(JM_CATEGORY_PREFIX + it.slug, it.name) }
                        ?: jmFallbackChannelOptions.filter { it.id.startsWith(JM_CATEGORY_PREFIX) }
                    val tagOptions = tags.orEmpty().map {
                        DiscoverOption(JM_TAG_PREFIX + it, "#$it")
                    }
                    (categoryOptions + tagOptions).distinctBy { it.id }
                }
            }
            UnifiedSource.PIXIV -> {
                val tags = optionalLoad { pixivClient.trendingTags() }
                if (tags.isNullOrEmpty()) {
                    null
                } else {
                    tags.map { DiscoverOption(PIXIV_TAG_PREFIX + it, "#$it") }
                }
            }
        }

    private suspend fun <T> optionalLoad(block: suspend () -> T): T? = try {
        loadWithTimeout(block)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /**
     * Ktor can surface its own request timeout as CancellationException. It is
     * a source failure while this coroutine is still active; real parent
     * cancellation keeps propagating.
     */
    private suspend fun <T> loadWithTimeout(block: suspend () -> T): T {
        val result = withTimeoutOrNull(DISCOVER_TIMEOUT_MS) {
            try {
                block()
            } catch (e: CancellationException) {
                if (!currentCoroutineContext().isActive) throw e
                throw IOException("来源响应超时，请稍后重试", e)
            }
        }
        return result ?: throw IOException("来源响应超时，请稍后重试")
    }

    private fun requireBikaLogin() {
        if (lastBikaLogin != true) throw IOException("请先登录哔咔 BIKA")
    }

    private suspend fun readBikaFilter(): BikaContentFilter = try {
        val filter = userPreferences.userData.first().filter
        BikaContentFilter(
            blockedTags = filter.blockedTags
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() }
                .toSet(),
            blockedTopics = filter.globalBlockedTopics
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet(),
            blockTopicsEnabled = filter.globalTopicBlockEnabled,
        )
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        BikaContentFilter()
    }

    private fun mapBikaComics(
        comics: List<ComicSummary>,
        filter: BikaContentFilter,
    ): List<UnifiedSearchItem> = comics
        .filter { comic ->
            filter.blockedTags.isEmpty() ||
                comic.tags.none { it.trim().lowercase() in filter.blockedTags }
        }
        .filter { comic ->
            !filter.blockTopicsEnabled ||
                comic.categories.none { it.trim() in filter.blockedTopics }
        }
        .map { comic ->
            UnifiedSearchItem(
                source = UnifiedSource.BIKA,
                id = comic.id,
                title = comic.title.ifBlank { "未命名作品" },
                author = comic.author.ifBlank { "未知作者" },
                coverUrl = comic.image.originalImageUrl
                    .takeIf { it.isNotBlank() && !it.endsWith("static/") },
                category = comic.categories.firstOrNull(),
                tags = comic.tags.take(16),
                chineseTeam = comic.chineseTeam,
            )
        }

    private fun friendlyError(error: Exception): String =
        error.message?.trim()?.takeIf { it.isNotEmpty() }?.take(160)
            ?: "加载失败，请稍后重试"

    private fun sourceState(source: UnifiedSource): DiscoverSourceUiState = when (source) {
        UnifiedSource.BIKA -> state.bika
        UnifiedSource.JM -> state.jm
        UnifiedSource.PIXIV -> state.pixiv
    }

    private fun updateSource(
        source: UnifiedSource,
        transform: (DiscoverSourceUiState) -> DiscoverSourceUiState,
    ) {
        state = when (source) {
            UnifiedSource.BIKA -> state.copy(bika = transform(state.bika))
            UnifiedSource.JM -> state.copy(jm = transform(state.jm))
            UnifiedSource.PIXIV -> state.copy(pixiv = transform(state.pixiv))
        }
    }

    private data class BikaContentFilter(
        val blockedTags: Set<String> = emptySet(),
        val blockedTopics: Set<String> = emptySet(),
        val blockTopicsEnabled: Boolean = false,
    )
}
