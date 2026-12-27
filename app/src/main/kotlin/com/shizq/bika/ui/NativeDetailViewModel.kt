package com.shizq.bika.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import jakarta.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

sealed interface NativeDetailState {
    data object Loading : NativeDetailState
    data class Jm(val detail: JmAlbumDetail) : NativeDetailState
    data class Pixiv(val detail: PixivDetail) : NativeDetailState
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
)

@HiltViewModel
class NativeDetailViewModel @Inject constructor() : ViewModel() {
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
            state = try {
                when (item.source) {
                    UnifiedSource.JM -> NativeDetailState.Jm(jmClient.album(item.id))
                    UnifiedSource.PIXIV -> NativeDetailState.Pixiv(pixivClient.illustDetail(item.id))
                    UnifiedSource.BIKA -> NativeDetailState.Error("哔咔使用原生详情页")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                NativeDetailState.Error(e.message?.takeIf { it.isNotBlank() } ?: "详情加载失败")
            }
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
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        NativeReaderState.Error(e.message?.takeIf { it.isNotBlank() } ?: "取页失败")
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

    fun closeReader() {
        readerJob?.cancel()
        reader = NativeReaderState.Closed
    }
}
