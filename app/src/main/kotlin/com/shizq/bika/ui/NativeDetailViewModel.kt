package com.shizq.bika.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shizq.bika.core.data.model.Chapter
import com.shizq.bika.core.data.repository.ChapterRepository
import com.shizq.bika.core.network.BikaDataSource
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import jakarta.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

sealed interface NativeDetailState {
    data object Loading : NativeDetailState
    data class Jm(val detail: JmAlbumDetail) : NativeDetailState
    data class Pixiv(val detail: PixivDetail) : NativeDetailState
    data class Bika(
        val detail: BikaUnifiedDetail,
        val chapters: List<BikaUnifiedChapter>,
    ) : NativeDetailState
    data class Error(val message: String) : NativeDetailState
}

sealed interface NativeReaderState {
    data object Closed : NativeReaderState
    data object Loading : NativeReaderState
    /** Shared reader model for every comic/manga source (JM, Pixiv manga). */
    data class Manga(
        val title: String,
        val pages: List<MangaPage>,
        /** Stable key for saved reading progress, e.g. jm:123456 or pixiv:987654. */
        val progressKey: String,
        /** Non-null only for JM; lets reader reload the chapter via another API host. */
        val jmAlbumId: String? = null,
        /** Non-null for Bika chapters; lets the reader refetch pages after a line switch. */
        val bikaComicId: String? = null,
        val bikaChapterOrder: Int? = null,
    ) : NativeReaderState
    /** Pixiv single illustrations / multi-page illustrations keep the gallery-style viewer. */
    data class Illustration(val title: String, val urls: List<String>) : NativeReaderState
    data class Error(val message: String) : NativeReaderState
}

data class MangaPage(
    val page: Int,
    val url: String,
    val jmAlbumId: String? = null,
    val jmScrambleId: String? = null,
    /** Empty string omits the Referer header (Bika CDN); Pixiv keeps its default. */
    val imageReferer: String = "https://www.pixiv.net/",
    /** Absolute path to a UnifiedDownloads page file; used for offline reading. */
    val localPath: String? = null,
)

data class BikaUnifiedDetail(
    val id: String,
    val title: String,
    val author: String,
    val description: String,
    val coverUrl: String?,
    val tags: List<String>,
    val categories: List<String>,
    val chapterCount: Int,
    val pagesCount: Int,
    val finished: Boolean,
    val chineseTeam: String,
)

data class BikaUnifiedChapter(
    val id: String,
    val order: Int,
    val title: String,
    val updatedAt: String,
)

/**
 * Picks the next chapter after [currentOrder]. With [skipRead], a chapter is
 * skipped only when its own total page count is known and its saved page
 * progress reached that total. Progress is looked up by chapter key rather
 * than through the single per-work watch-history row.
 */
internal fun nextBikaChapterForReader(
    chapters: List<BikaUnifiedChapter>,
    currentOrder: Int,
    comicId: String,
    skipRead: Boolean,
    progressOf: (String) -> Int,
    totalPagesOf: (String) -> Int,
): BikaUnifiedChapter? {
    val sorted = chapters.sortedBy { it.order }
    val currentIndex = sorted.indexOfFirst { it.order == currentOrder }
    if (currentIndex < 0) return null
    var index = currentIndex + 1
    while (index < sorted.size) {
        val chapter = sorted[index]
        if (!skipRead) return chapter
        val key = "bika:$comicId:${chapter.order}"
        val total = totalPagesOf(key)
        if (total <= 0 || progressOf(key) < total) return chapter
        index += 1
    }
    return null
}

@HiltViewModel
class NativeDetailViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bika: BikaDataSource,
    private val chapterRepository: ChapterRepository,
) : ViewModel() {
    var state by mutableStateOf<NativeDetailState>(NativeDetailState.Loading)
        private set
    var reader by mutableStateOf<NativeReaderState>(NativeReaderState.Closed)
        private set

    private val jmClient = JmSearchClient()
    private val pixivClient = PixivSearchClient()
    private var loadJob: Job? = null
    private var readerJob: Job? = null

    fun load(item: UnifiedSearchItem) {
        loadJob?.cancel()
        readerJob?.cancel()
        reader = NativeReaderState.Closed
        state = NativeDetailState.Loading
        loadJob = viewModelScope.launch {
            val loaded = try {
                when (item.source) {
                    UnifiedSource.JM -> NativeDetailState.Jm(jmClient.album(item.id))
                    UnifiedSource.PIXIV -> NativeDetailState.Pixiv(pixivClient.illustDetail(item.id))
                    UnifiedSource.BIKA -> loadBika(item.id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                NativeDetailState.Error(
                    networkErrorMessage(
                        online = UnifiedConnectivity.isOnline(context),
                        raw = e.message,
                        fallback = "详情加载失败",
                    ),
                )
            }
            state = loaded
            if (loaded !is NativeDetailState.Error) recordHistoryOpened(item, loaded)
        }
    }

    /** Keeps the local watch-history row fresh whenever a native detail is viewed. */
    private fun recordHistoryOpened(item: UnifiedSearchItem, loaded: NativeDetailState) {
        when (loaded) {
            is NativeDetailState.Jm -> UnifiedRouting.recordWatchOpen(
                item = item,
                title = loaded.detail.title,
                author = loaded.detail.authors.joinToString(" / ").ifBlank { item.author },
                progressKey = "jm:${item.id}",
            )
            is NativeDetailState.Pixiv -> UnifiedRouting.recordWatchOpen(
                item = item,
                title = loaded.detail.title,
                author = loaded.detail.author.ifBlank { item.author },
                coverUrl = loaded.detail.coverUrl ?: item.coverUrl,
                mediaKind = loaded.detail.mediaKind ?: item.mediaKind,
                progressKey = "pixiv:${item.id}",
            )
            is NativeDetailState.Bika -> UnifiedRouting.recordWatchOpen(
                item = item,
                title = loaded.detail.title,
                author = loaded.detail.author,
                coverUrl = loaded.detail.coverUrl ?: item.coverUrl,
                // Opening the detail must not erase the last chapter/page saved for resume.
                progressKey = null,
            )
            else -> Unit
        }
    }

    fun openReader(item: UnifiedSearchItem) {
        when (val current = state) {
            is NativeDetailState.Jm -> {
                readerJob?.cancel()
                reader = NativeReaderState.Loading
                readerJob = viewModelScope.launch {
                    reader = try {
                        val data = jmClient.pages(item.id)
                        NativeReaderState.Manga(
                            title = data.title,
                            pages = data.pages.map { page ->
                                MangaPage(
                                    page = page.page,
                                    url = page.url,
                                    jmAlbumId = data.id,
                                    jmScrambleId = data.scrambleId,
                                )
                            },
                            progressKey = "jm:${item.id}",
                            jmAlbumId = item.id,
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        NativeReaderState.Error(
                            networkErrorMessage(
                                online = UnifiedConnectivity.isOnline(context),
                                raw = e.message,
                                fallback = "取页失败",
                            ),
                        )
                    }
                }
            }
            is NativeDetailState.Pixiv -> {
                reader = if (current.detail.pageUrls.isEmpty()) {
                    NativeReaderState.Error("这个作品暂时没有可取回的图片")
                } else {
                    if (current.detail.mediaKind == "漫画") {
                        NativeReaderState.Manga(
                            title = current.detail.title,
                            pages = current.detail.pageUrls.mapIndexed { index, url ->
                                MangaPage(page = index + 1, url = url)
                            },
                            progressKey = "pixiv:${item.id}",
                        )
                    } else {
                        NativeReaderState.Illustration(current.detail.title, current.detail.pageUrls)
                    }
                }
            }
            else -> Unit
        }
    }

    /**
     * Refetches the current JM chapter from a different API host while the
     * reader keeps its current page. Image CDN URLs can differ per host, so
     * this is the native equivalent of the user manually switching routes.
     */
    suspend fun reloadJmPages(albumId: String): Boolean {
        val current = reader as? NativeReaderState.Manga ?: return false
        if (current.jmAlbumId != albumId) return false
        return try {
            val data = jmClient.pages(albumId, avoidHost = jmClient.lastPageHost(albumId))
            val refreshed = data.pages.map { page ->
                MangaPage(
                    page = page.page,
                    url = page.url,
                    jmAlbumId = data.id,
                    jmScrambleId = data.scrambleId,
                )
            }
            if (refreshed.isEmpty()) return false
            val latest = reader as? NativeReaderState.Manga
            if (latest != null && latest.jmAlbumId == albumId) {
                reader = latest.copy(
                    title = data.title.ifBlank { latest.title },
                    pages = refreshed,
                )
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Refetches the current Bika chapter after an image/line failure. The
     * unified reader keeps its current page, just like the JM host reload.
     */
    suspend fun reloadBikaPages(comicId: String, chapterOrder: Int): Boolean {
        val current = reader as? NativeReaderState.Manga ?: return false
        if (current.bikaComicId != comicId || current.bikaChapterOrder != chapterOrder) return false
        return try {
            val allPages = mutableListOf<MangaPage>()
            var apiPage = 1
            var totalApiPages = 1
            while (apiPage <= totalApiPages && apiPage <= 200) {
                val response = bika.getChapterPages(comicId, chapterOrder, apiPage)
                val pageData = response.imagePages
                totalApiPages = pageData.pages.coerceAtLeast(1)
                val mapped = pageData.docs
                    .map { it.media.originalImageUrl }
                    .filter { it.startsWith("http") }
                    .mapIndexed { index, url ->
                        MangaPage(
                            page = allPages.size + index + 1,
                            url = url,
                            imageReferer = "",
                        )
                    }
                allPages += mapped
                if (pageData.docs.isEmpty() || mapped.isEmpty()) break
                apiPage += 1
            }
            if (allPages.isEmpty()) return false
            val latest = reader as? NativeReaderState.Manga
            if (latest != null && latest.bikaComicId == comicId && latest.bikaChapterOrder == chapterOrder) {
                reader = latest.copy(pages = allPages)
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Bika chapter pages go through the same unified reader as JM/Pixiv.
     * The detail is fetched through Bika's authenticated native data source;
     * only the presentation layer is unified here.
     */
    fun openBikaChapter(comicId: String, comicTitle: String, chapter: BikaUnifiedChapter) {
        readerJob?.cancel()
        reader = NativeReaderState.Loading
        UnifiedRouting.recordWatchOpen(
            item = UnifiedSearchItem(
                source = UnifiedSource.BIKA,
                id = comicId,
                title = comicTitle,
                author = "",
            ),
            title = comicTitle,
            progressKey = "bika:$comicId:${chapter.order}",
            chapterOrder = chapter.order,
            chapterTitle = chapter.title,
        )
        readerJob = viewModelScope.launch {
            reader = try {
                val allPages = mutableListOf<MangaPage>()
                var apiPage = 1
                var totalApiPages = 1
                while (apiPage <= totalApiPages && apiPage <= 200) {
                    val response = bika.getChapterPages(comicId, chapter.order, apiPage)
                    val pageData = response.imagePages
                    totalApiPages = pageData.pages.coerceAtLeast(1)
                    val mapped = pageData.docs
                        .map { it.media.originalImageUrl }
                        .filter { it.startsWith("http") }
                        .mapIndexed { index, url ->
                            MangaPage(
                                page = allPages.size + index + 1,
                                url = url,
                                imageReferer = "",
                            )
                        }
                    allPages += mapped
                    if (pageData.docs.isEmpty() || mapped.isEmpty()) break
                    apiPage += 1
                }
                if (allPages.isEmpty()) throw IllegalStateException("这一话没有取到可显示的页面")
                NativeReaderState.Manga(
                    title = listOf(comicTitle, chapter.title).filter { it.isNotBlank() }.joinToString(" · "),
                    pages = allPages,
                    progressKey = "bika:$comicId:${chapter.order}",
                    bikaComicId = comicId,
                    bikaChapterOrder = chapter.order,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                NativeReaderState.Error(
                    networkErrorMessage(
                        online = UnifiedConnectivity.isOnline(context),
                        raw = e.message,
                        fallback = "取页失败",
                    ),
                )
            }
        }
    }

    /**
     * Opens the next Bika chapter in reading order. When [skipRead] is true,
     * chapters whose last saved page reached the chapter total are skipped.
     */
    fun openNextBikaChapter(skipRead: Boolean): Boolean {
        val current = reader as? NativeReaderState.Manga ?: return false
        val comicId = current.bikaComicId ?: return false
        val order = current.bikaChapterOrder ?: return false
        val detail = state as? NativeDetailState.Bika ?: return false
        val next = nextBikaChapterForReader(
            chapters = detail.chapters,
            currentOrder = order,
            comicId = comicId,
            skipRead = skipRead,
            progressOf = UnifiedRouting::readerProgress,
            totalPagesOf = UnifiedRouting::readerTotalPages,
        ) ?: return false
        openBikaChapter(comicId, detail.detail.title, next)
        return true
    }

    /**
     * Resolve the current work/chapter into a durable page request. The actual
     * image transfer is handled by UnifiedDownloads so it can be observed from
     * "我的 → 下载" and reused for offline reading.
     */
    suspend fun enqueueDownload(
        item: UnifiedSearchItem,
        selectedChapterOrder: Int? = null,
        useOriginal: Boolean = false,
    ): String {
        return try {
            val request = when (val current = state) {
                is NativeDetailState.Jm -> {
                    val data = jmClient.pages(item.id)
                    val pages = data.pages.map { page ->
                        UnifiedDownloadPage(
                            page = page.page,
                            sourceUrl = page.url,
                            jmAlbumId = data.id,
                            jmScrambleId = data.scrambleId,
                            referer = "https://www.cdnbtd.net/",
                        )
                    }
                    if (pages.isEmpty()) return "这个作品暂时没有可下载的页面"
                    UnifiedDownloadRequest(
                        source = UnifiedSource.JM,
                        workId = item.id,
                        title = current.detail.title,
                        author = current.detail.authors.joinToString(" / ").ifBlank { item.author },
                        coverUrl = item.coverUrl,
                        mediaKind = "漫画",
                        pages = pages,
                    )
                }
                is NativeDetailState.Pixiv -> {
                    val urls = if (useOriginal && current.detail.pageOriginalUrls.isNotEmpty()) {
                        current.detail.pageOriginalUrls
                    } else {
                        current.detail.pageUrls
                    }
                    if (urls.isEmpty()) return "这个作品暂时没有可下载的图片"
                    UnifiedDownloadRequest(
                        source = UnifiedSource.PIXIV,
                        workId = item.id,
                        title = current.detail.title,
                        author = current.detail.author.ifBlank { item.author },
                        coverUrl = current.detail.coverUrl ?: item.coverUrl,
                        mediaKind = current.detail.mediaKind,
                        pages = urls.mapIndexed { index, url ->
                            UnifiedDownloadPage(
                                page = index + 1,
                                sourceUrl = url,
                                referer = "https://www.pixiv.net/",
                            )
                        },
                    )
                }
                is NativeDetailState.Bika -> {
                    val chapter = current.chapters.firstOrNull { it.order == selectedChapterOrder }
                        ?: current.chapters.firstOrNull { it.order == 1 }
                        ?: current.chapters.firstOrNull()
                        ?: return "这部作品暂时没有可下载的章节"
                    val pages = mutableListOf<UnifiedDownloadPage>()
                    var apiPage = 1
                    var totalApiPages = 1
                    while (apiPage <= totalApiPages && apiPage <= 200) {
                        val response = bika.getChapterPages(item.id, chapter.order, apiPage)
                        val pageData = response.imagePages
                        totalApiPages = pageData.pages.coerceAtLeast(1)
                        val mapped = pageData.docs
                            .map { it.media.originalImageUrl }
                            .filter { it.startsWith("http") }
                            .mapIndexed { index, url ->
                                UnifiedDownloadPage(
                                    page = pages.size + index + 1,
                                    sourceUrl = url,
                                    referer = "",
                                )
                            }
                        pages += mapped
                        if (pageData.docs.isEmpty() || mapped.isEmpty()) break
                        apiPage += 1
                    }
                    if (pages.isEmpty()) return "这一话没有可下载的页面"
                    UnifiedDownloadRequest(
                        source = UnifiedSource.BIKA,
                        workId = item.id,
                        title = current.detail.title,
                        author = current.detail.author,
                        coverUrl = current.detail.coverUrl ?: item.coverUrl,
                        mediaKind = null,
                        chapterOrder = chapter.order,
                        chapterTitle = chapter.title,
                        pages = pages,
                    )
                }
                else -> return "详情尚未加载完成"
            }
            if (UnifiedDownloads.enqueue(request)) "已加入下载队列"
            else "已经在下载列表中"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            networkErrorMessage(
                online = UnifiedConnectivity.isOnline(context),
                raw = e.message,
                fallback = "下载准备失败",
            )
        }
    }

    fun closeReader() {
        readerJob?.cancel()
        reader = NativeReaderState.Closed
    }

    private suspend fun loadBika(id: String): NativeDetailState = coroutineScope {
        val detailDeferred = async { bika.getComicDetails(id) }
        val chaptersDeferred = async {
            runCatching { chapterRepository.getAllChapters(id) }.getOrDefault(emptyList())
        }
        val raw = detailDeferred.await().comic
        val chapters = chaptersDeferred.await().map(Chapter::toUnifiedBikaChapter)
        val cover = raw.thumb.originalImageUrl.takeIf { it.isNotBlank() && !it.endsWith("static/") }
        NativeDetailState.Bika(
            detail = BikaUnifiedDetail(
                id = raw.id.ifBlank { id },
                title = raw.title.ifBlank { "未命名作品" },
                author = raw.author.ifBlank { "未知作者" },
                description = raw.description
                    .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                    .replace(Regex("<[^>]+>"), "")
                    .replace("&nbsp;", " ")
                    .replace("&amp;", "&")
                    .trim(),
                coverUrl = cover,
                tags = raw.tags,
                categories = raw.categories,
                chapterCount = if (chapters.isNotEmpty()) chapters.size else raw.epsCount,
                pagesCount = raw.pagesCount,
                finished = raw.finished,
                chineseTeam = raw.chineseTeam,
            ),
            chapters = chapters,
        )
    }
}

private fun Chapter.toUnifiedBikaChapter(): BikaUnifiedChapter =
    BikaUnifiedChapter(id = id, order = order, title = title, updatedAt = updatedAt)
