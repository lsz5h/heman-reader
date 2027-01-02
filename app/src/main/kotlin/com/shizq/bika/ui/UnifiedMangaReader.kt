@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.shizq.bika.ui

import android.content.Context
import android.os.BatteryManager
import android.text.format.DateFormat
import android.util.LruCache
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.shizq.bika.R
import com.shizq.bika.core.ui.composition.LocalWindow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Reader modes exposed by the unified JM / Pixiv-manga reader. */
internal enum class MangaReaderMode(
    val key: String,
    val label: String,
    val hint: String,
) {
    WEBTOON("webtoon", "条漫", "竖向连续 · 页面无缝衔接"),
    LTR("ltr", "单页 · 从左到右", "横向翻页，适合普通分镜"),
    RTL("rtl", "单页 · 从右到左", "横向翻页，适合日漫顺序"),
    VERTICAL_PAGER("vertical_pager", "单页 · 从上到下", "一页一页纵向翻看"),
    ;

    val isWebtoon: Boolean get() = this == WEBTOON
    val isVerticalPager: Boolean get() = this == VERTICAL_PAGER

    companion object {
        fun fromKey(key: String): MangaReaderMode = entries.firstOrNull { it.key == key } ?: WEBTOON
    }
}

/**
 * In-memory decoded-page cache shared by the continuous and paged renderers.
 * In-flight requests are deduplicated, so prefetching the next page does not
 * decode it twice, and evicted pages can be fetched again transparently.
 */
private object MangaPageRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val inFlight = HashMap<String, Deferred<ImageBitmap>>()
    private val maxBytes: Int = (Runtime.getRuntime().maxMemory() / 4L)
        .coerceAtMost(96L * 1024L * 1024L)
        .coerceAtLeast(16L * 1024L * 1024L)
        .toInt()
    private val cache = object : LruCache<String, ImageBitmap>(maxBytes) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            (value.width.toLong() * value.height.toLong() * 4L)
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt()
    }

    private fun keyOf(page: MangaPage): String =
        "${page.jmAlbumId.orEmpty()}|${page.jmScrambleId.orEmpty()}|${page.page}|${page.url}|${page.localPath.orEmpty()}"

    private fun decode(page: MangaPage): ImageBitmap {
        page.localPath?.let { localPath ->
            return JmPageLoader.loadLocal(
                localPath = localPath,
                albumId = page.jmAlbumId,
                scrambleId = page.jmScrambleId,
                pageUrl = page.url,
            )
        }
        val albumId = page.jmAlbumId
        val scrambleId = page.jmScrambleId
        return if (albumId != null && scrambleId != null) {
            JmPageLoader.load(albumId, scrambleId, JmPage(page.page, page.url))
        } else {
            JmPageLoader.loadPlain(page.url, page.imageReferer)
        }
    }

    suspend fun load(page: MangaPage): ImageBitmap {
        val key = keyOf(page)
        cache.get(key)?.let { return it }
        val deferred = synchronized(lock) {
            inFlight[key] ?: scope.async(start = CoroutineStart.LAZY) {
                try {
                    val bitmap = decode(page)
                    cache.put(key, bitmap)
                    bitmap
                } finally {
                    synchronized(lock) { inFlight.remove(key) }
                }
            }.also { created ->
                inFlight[key] = created
                created.start()
            }
        }
        return deferred.await()
    }

    fun prefetch(page: MangaPage) {
        scope.launch {
            runCatching { load(page) }
        }
    }
}

@Composable
internal fun UnifiedMangaReader(
    title: String,
    pages: List<MangaPage>,
    progressKey: String,
    onBack: () -> Unit,
    onReloadPages: (suspend () -> Boolean)? = null,
    sourceLabelOverride: String? = null,
    onDownloadChapter: (() -> Unit)? = null,
    onNextChapter: ((skipRead: Boolean) -> Unit)? = null,
) {
    val total = pages.size
    val context = LocalContext.current
    val density = LocalDensity.current
    val window = LocalWindow.current
    val scope = rememberCoroutineScope()
    val sourceLabel = sourceLabelOverride ?: when {
        progressKey.startsWith("jm:") -> "JMComic3"
        progressKey.startsWith("bika:") -> "哔咔 BIKA"
        progressKey.startsWith("pixiv:") -> "Pixiv Viewer"
        progressKey.startsWith("offline:") -> "离线阅读"
        else -> "统一阅读器"
    }

    val startIndex = remember(progressKey, total) {
        if (total <= 0) 0 else (UnifiedRouting.readerProgress(progressKey) - 1).coerceIn(0, total - 1)
    }
    var currentPage by rememberSaveable(progressKey) { mutableIntStateOf(startIndex + 1) }
    var modeKey by rememberSaveable { mutableStateOf(UnifiedRouting.readerModeFor(progressKey)) }
    val mode = MangaReaderMode.fromKey(modeKey)
    var perWorkMode by rememberSaveable(progressKey) {
        mutableStateOf(UnifiedRouting.hasReaderModeOverride(progressKey))
    }
    var showControls by rememberSaveable { mutableStateOf(true) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showJump by rememberSaveable { mutableStateOf(false) }
    var autoScroll by rememberSaveable { mutableStateOf(false) }
    var autoSpeed by rememberSaveable { mutableIntStateOf(UnifiedRouting.readerAutoSpeed) }
    var eyeDim by rememberSaveable { mutableFloatStateOf(UnifiedRouting.readerDim) }
    var backgroundKey by rememberSaveable { mutableStateOf(UnifiedRouting.readerBackground.name) }
    val background = UnifiedReaderBackground.entries.firstOrNull { it.name == backgroundKey } ?: UnifiedReaderBackground.BLACK
    var tapZoneKey by rememberSaveable { mutableStateOf(UnifiedRouting.readerTapZone.name) }
    val tapZone = UnifiedReaderTapZone.entries.firstOrNull { it.name == tapZoneKey } ?: UnifiedReaderTapZone.DEFAULT
    var volumeKeys by rememberSaveable { mutableStateOf(UnifiedRouting.readerVolumeKeys) }
    var invertVolumeKeys by rememberSaveable { mutableStateOf(UnifiedRouting.readerInvertVolumeKeys) }
    var showPageNumber by rememberSaveable { mutableStateOf(UnifiedRouting.readerShowPageNumber) }
    var keepScreenOn by rememberSaveable { mutableStateOf(UnifiedRouting.readerKeepScreenOn) }
    var webtoonGap by rememberSaveable { mutableIntStateOf(UnifiedRouting.readerWebtoonGap) }
    var webtoonSidePadding by rememberSaveable { mutableIntStateOf(UnifiedRouting.readerWebtoonSidePadding) }
    var cropBorders by rememberSaveable { mutableStateOf(UnifiedRouting.readerCropBorders) }
    var doublePage by rememberSaveable { mutableStateOf(UnifiedRouting.readerDoublePage) }
    var autoMode by rememberSaveable { mutableStateOf(UnifiedRouting.readerAutoMode) }
    var doubleTapZoom by rememberSaveable { mutableStateOf(UnifiedRouting.readerDoubleTapZoom) }
    var eink by rememberSaveable { mutableStateOf(UnifiedRouting.readerEink) }
    var presets by remember { mutableStateOf(UnifiedRouting.readerPresets()) }
    var zoomingPage by remember { mutableStateOf<MangaPage?>(null) }
    var autoNextChapter by rememberSaveable { mutableStateOf(UnifiedRouting.readerAutoNextChapter) }
    var skipRead by rememberSaveable { mutableStateOf(UnifiedRouting.readerSkipRead) }
    var reloadingPages by remember(progressKey) { mutableStateOf(false) }
    var lastPageReloadAt by remember(progressKey) { mutableLongStateOf(0L) }

    fun changeMode(selected: MangaReaderMode) {
        modeKey = selected.key
        if (perWorkMode) {
            UnifiedRouting.setReaderModeOverride(progressKey, selected.key)
        } else {
            UnifiedRouting.setReaderMode(selected.key)
        }
        if (!selected.isWebtoon) autoScroll = false
    }

    fun changePerWorkMode(enabled: Boolean) {
        perWorkMode = enabled
        if (enabled) {
            UnifiedRouting.setReaderModeOverride(progressKey, modeKey)
        } else {
            UnifiedRouting.clearReaderModeOverride(progressKey)
            val globalMode = UnifiedRouting.readerMode
            if (globalMode != modeKey) {
                modeKey = globalMode
                if (!MangaReaderMode.fromKey(globalMode).isWebtoon) autoScroll = false
            }
        }
    }

    fun changeAutoScroll(enabled: Boolean) {
        if (enabled && !mode.isWebtoon) {
            modeKey = MangaReaderMode.WEBTOON.key
            UnifiedRouting.setReaderMode(MangaReaderMode.WEBTOON.key)
        }
        autoScroll = enabled
    }

    fun changeAutoSpeed(speed: Int) {
        autoSpeed = speed.coerceIn(1, 10)
        UnifiedRouting.setReaderAutoSpeed(autoSpeed)
    }

    fun changeEyeDim(value: Float) {
        eyeDim = value.coerceIn(0f, 0.6f)
        UnifiedRouting.setReaderDim(eyeDim)
    }

    fun changeBackground(value: UnifiedReaderBackground) {
        backgroundKey = value.name
        UnifiedRouting.setUnifiedReaderBackground(value)
    }

    fun changeTapZone(value: UnifiedReaderTapZone) {
        tapZoneKey = value.name
        UnifiedRouting.setUnifiedReaderTapZone(value)
    }

    fun changeVolumeKeys(enabled: Boolean) {
        volumeKeys = enabled
        UnifiedRouting.setReaderVolumeKeys(enabled)
    }

    fun changeInvertVolumeKeys(enabled: Boolean) {
        invertVolumeKeys = enabled
        UnifiedRouting.setReaderInvertVolumeKeys(enabled)
    }

    fun changeShowPageNumber(enabled: Boolean) {
        showPageNumber = enabled
        UnifiedRouting.setReaderShowPageNumber(enabled)
    }

    fun changeKeepScreenOn(enabled: Boolean) {
        keepScreenOn = enabled
        UnifiedRouting.setReaderKeepScreenOn(enabled)
    }

    fun changeWebtoonGap(value: Int) {
        webtoonGap = value.coerceIn(0, 24)
        UnifiedRouting.setReaderWebtoonGap(webtoonGap)
    }

    fun changeWebtoonSidePadding(value: Int) {
        webtoonSidePadding = value.coerceIn(0, 32)
        UnifiedRouting.setReaderWebtoonSidePadding(webtoonSidePadding)
    }

    fun changeCropBorders(enabled: Boolean) {
        cropBorders = enabled
        UnifiedRouting.setReaderCropBorders(enabled)
    }

    fun changeDoublePage(enabled: Boolean) {
        doublePage = enabled
        UnifiedRouting.setReaderDoublePage(enabled)
    }

    fun changeAutoMode(enabled: Boolean) {
        autoMode = enabled
        UnifiedRouting.setReaderAutoMode(enabled)
    }

    fun changeDoubleTapZoom(enabled: Boolean) {
        doubleTapZoom = enabled
        UnifiedRouting.setReaderDoubleTapZoom(enabled)
    }

    fun changeEink(enabled: Boolean) {
        eink = enabled
        UnifiedRouting.setReaderEink(enabled)
    }

    fun changeAutoNextChapter(enabled: Boolean) {
        autoNextChapter = enabled
        UnifiedRouting.setReaderAutoNextChapter(enabled)
    }

    fun changeSkipRead(enabled: Boolean) {
        skipRead = enabled
        UnifiedRouting.setReaderSkipRead(enabled)
    }

    fun snapshotPreset(): ReaderPreset = ReaderPreset(
        mode = modeKey,
        autoSpeed = autoSpeed,
        eyeDim = eyeDim,
        background = backgroundKey,
        tapZone = tapZoneKey,
        volumeKeys = volumeKeys,
        invertVolumeKeys = invertVolumeKeys,
        showPageNumber = showPageNumber,
        keepScreenOn = keepScreenOn,
        webtoonGap = webtoonGap,
        webtoonSidePadding = webtoonSidePadding,
        cropBorders = cropBorders,
        doublePage = doublePage,
        autoMode = autoMode,
        doubleTapZoom = doubleTapZoom,
        eink = eink,
    )

    fun savePreset(slot: Int) {
        UnifiedRouting.saveReaderPreset(slot, snapshotPreset())
        presets = UnifiedRouting.readerPresets()
        Toast.makeText(context, "已保存到预设 ${slot + 1}", Toast.LENGTH_SHORT).show()
    }

    fun deletePreset(slot: Int) {
        UnifiedRouting.deleteReaderPreset(slot)
        presets = UnifiedRouting.readerPresets()
    }

    fun applyPreset(preset: ReaderPreset) {
        autoScroll = false
        if (perWorkMode) changePerWorkMode(false)
        changeMode(MangaReaderMode.fromKey(preset.mode))
        changeAutoSpeed(preset.autoSpeed)
        changeEyeDim(preset.eyeDim)
        changeBackground(
            UnifiedReaderBackground.entries.firstOrNull { it.name == preset.background }
                ?: UnifiedReaderBackground.BLACK,
        )
        changeTapZone(
            UnifiedReaderTapZone.entries.firstOrNull { it.name == preset.tapZone }
                ?: UnifiedReaderTapZone.DEFAULT,
        )
        changeVolumeKeys(preset.volumeKeys)
        changeInvertVolumeKeys(preset.invertVolumeKeys)
        changeShowPageNumber(preset.showPageNumber)
        changeKeepScreenOn(preset.keepScreenOn)
        changeWebtoonGap(preset.webtoonGap)
        changeWebtoonSidePadding(preset.webtoonSidePadding)
        changeCropBorders(preset.cropBorders)
        changeDoublePage(preset.doublePage)
        changeAutoMode(preset.autoMode)
        changeDoubleTapZoom(preset.doubleTapZoom)
        changeEink(preset.eink)
    }

    fun resetReaderDefaults() {
        perWorkMode = false
        UnifiedRouting.clearReaderModeOverride(progressKey)
        changeMode(MangaReaderMode.WEBTOON)
        autoScroll = false
        changeAutoSpeed(5)
        changeEyeDim(0f)
        changeBackground(UnifiedReaderBackground.BLACK)
        changeTapZone(UnifiedReaderTapZone.DEFAULT)
        changeVolumeKeys(false)
        changeInvertVolumeKeys(false)
        changeShowPageNumber(true)
        changeKeepScreenOn(true)
        changeWebtoonGap(0)
        changeWebtoonSidePadding(0)
        changeCropBorders(false)
        changeDoublePage(false)
        changeAutoMode(false)
        changeDoubleTapZoom(true)
        changeEink(false)
        changeAutoNextChapter(false)
        changeSkipRead(false)
    }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = startIndex)
    val spreadMode = doublePage && (mode == MangaReaderMode.LTR || mode == MangaReaderMode.RTL)
    val pagerPageCount = when {
        total <= 0 -> 0
        spreadMode -> (total + 1) / 2
        else -> total
    }
    val pagerStart = if (pagerPageCount <= 0) {
        0
    } else if (spreadMode) {
        (startIndex / 2).coerceIn(0, pagerPageCount - 1)
    } else {
        startIndex.coerceIn(0, pagerPageCount - 1)
    }
    val pagerState = rememberPagerState(initialPage = pagerStart) { pagerPageCount }

    // Keep the chapter's total page count alongside its saved page so the
    // "skip read chapters" check does not depend on the single per-work row
    // in watch history (which moves to whichever chapter was opened last).
    LaunchedEffect(total, progressKey) {
        if (total > 0) UnifiedRouting.setReaderTotalPages(progressKey, total)
    }

    // Opt-in layout detection: a very tall first page means webtoon; otherwise
    // a work that currently follows the global webtoon default switches to RTL
    // (the usual manga direction) while respecting an explicit per-work mode.
    LaunchedEffect(pages, autoMode, perWorkMode, progressKey) {
        if (!autoMode || perWorkMode || pages.isEmpty()) return@LaunchedEffect
        if (UnifiedRouting.hasReaderModeOverride(progressKey)) return@LaunchedEffect
        val first = try {
            MangaPageRepository.load(pages.first())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return@LaunchedEffect
        val ratio = first.height.toFloat() / first.width.coerceAtLeast(1)
        val detected = when {
            ratio >= 1.8f -> MangaReaderMode.WEBTOON.key
            modeKey == MangaReaderMode.WEBTOON.key -> MangaReaderMode.RTL.key
            else -> modeKey
        }
        if (detected != modeKey) {
            modeKey = detected
            UnifiedRouting.setReaderMode(detected)
            if (detected != MangaReaderMode.WEBTOON.key) autoScroll = false
        }
    }

    // Optionally keep the screen awake; immersive bars follow the controls.
    DisposableEffect(window, keepScreenOn) {
        if (keepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    DisposableEffect(window, showControls) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (showControls) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }

    // Remember the last page for this work (JM album / Pixiv manga id).
    LaunchedEffect(progressKey, currentPage, total) {
        if (total > 0) {
            val safePage = currentPage.coerceIn(1, total)
            UnifiedRouting.setReaderProgress(progressKey, safePage)
            UnifiedRouting.updateWatchHistoryProgress(progressKey, safePage, total)
        }
    }

    // Follow the active layout's real position. Pager and LazyColumn keep their
    // own state, so switching modes resumes from the current page.
    LaunchedEffect(modeKey, total, doublePage) {
        if (total <= 0) return@LaunchedEffect
        if (mode.isWebtoon) {
            val wanted = (currentPage - 1).coerceIn(0, total - 1)
            if (listState.firstVisibleItemIndex != wanted) listState.scrollToItem(wanted)
            snapshotFlow { listState.firstVisibleItemIndex }.collect { index ->
                val page = (index + 1).coerceIn(1, total)
                if (page != currentPage) currentPage = page
            }
        } else {
            val spread = spreadMode
            val wanted = if (spread) {
                ((currentPage - 1).coerceIn(0, total - 1)) / 2
            } else {
                (currentPage - 1).coerceIn(0, total - 1)
            }
            val target = wanted.coerceIn(0, (pagerPageCount - 1).coerceAtLeast(0))
            if (pagerState.currentPage != target) pagerState.scrollToPage(target)
            snapshotFlow { pagerState.currentPage }.collect { index ->
                val page = if (spread) {
                    (index * 2 + 1).coerceAtMost(total)
                } else {
                    (index + 1).coerceIn(1, total)
                }
                if (page != currentPage) currentPage = page
            }
        }
    }

    // Immersive reading follows the reading direction: moving forward hides
    // the chrome, while flipping back (or scrolling up in webtoon mode) brings
    // the settings/exit bars back so the user never gets stuck without them.
    LaunchedEffect(modeKey, total) {
        if (total <= 0) return@LaunchedEffect
        if (mode.isWebtoon) {
            var previousIndex = listState.firstVisibleItemIndex
            var previousOffset = listState.firstVisibleItemScrollOffset
            snapshotFlow {
                Triple(
                    listState.firstVisibleItemIndex,
                    listState.firstVisibleItemScrollOffset,
                    listState.isScrollInProgress,
                )
            }.collect { (index, offset, scrolling) ->
                if (scrolling) {
                    when (readerScrollDirection(previousIndex, previousOffset, index, offset)) {
                        1 -> showControls = false
                        -1 -> showControls = true
                    }
                }
                previousIndex = index
                previousOffset = offset
            }
        } else {
            snapshotFlow {
                Triple(
                    pagerState.targetPage,
                    pagerState.settledPage,
                    pagerState.isScrollInProgress,
                )
            }.collect { (target, settled, scrolling) ->
                if (scrolling) {
                    when {
                        target < settled -> showControls = true
                        target > settled -> showControls = false
                    }
                }
            }
        }
    }

    // Warm the current neighbourhood like Bika's native reader (prev/current/next).
    LaunchedEffect(currentPage, modeKey, total, pages) {
        if (total <= 0) return@LaunchedEffect
        val center = (currentPage - 1).coerceIn(0, total - 1)
        val offsets = when {
            mode.isWebtoon -> listOf(-1, 0, 1, 2)
            spreadMode -> listOf(-2, -1, 0, 1, 2)
            else -> listOf(-1, 0, 1)
        }
        offsets.forEach { offset ->
            val index = center + offset
            if (index in pages.indices) MangaPageRepository.prefetch(pages[index])
        }
    }

    // Bika-style auto-scroll is available in the continuous webtoon layout.
    LaunchedEffect(autoScroll, modeKey, autoSpeed, total, autoNextChapter, skipRead) {
        if (autoScroll && mode.isWebtoon && total > 1) {
            val stepPx = with(density) { (autoSpeed * 0.48f).dp.toPx() }
            while (isActive && autoScroll && listState.canScrollForward) {
                listState.scrollBy(stepPx)
                delay(24)
            }
            if (autoScroll && !listState.canScrollForward) {
                autoScroll = false
                val next = onNextChapter
                if (autoNextChapter && next != null) {
                    Toast.makeText(context, "正在进入下一章…", Toast.LENGTH_SHORT).show()
                    next(skipRead)
                } else {
                    Toast.makeText(context, "已经到最后一页，自动滚动已暂停", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun seekToPage(requested: Int) {
        if (total <= 0) return
        val requestedPage = requested.coerceIn(1, total)
        val target = if (spreadMode) ((requestedPage - 1) / 2) * 2 + 1 else requestedPage
        val index = if (spreadMode) (target - 1) / 2 else target - 1
        currentPage = target
        scope.launch {
            if (mode.isWebtoon) {
                if (abs(index - listState.firstVisibleItemIndex) <= 1) {
                    listState.animateScrollToItem(index)
                } else {
                    listState.scrollToItem(index)
                }
            } else {
                if (abs(index - pagerState.currentPage) <= 1) {
                    pagerState.animateScrollToPage(index)
                } else {
                    pagerState.scrollToPage(index)
                }
            }
        }
    }

    fun stepPage(delta: Int) {
        val step = if (spreadMode) delta * 2 else delta
        val target = currentPage + step
        if (target !in 1..total) {
            val next = onNextChapter
            if (target > total && autoNextChapter && next != null) {
                Toast.makeText(context, "正在进入下一章…", Toast.LENGTH_SHORT).show()
                next(skipRead)
                return
            }
            Toast.makeText(
                context,
                if (target < 1) "已经是第一页了" else "已经是最后一页了",
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        if (delta < 0) showControls = true
        seekToPage(target)
    }

    // Hardware volume keys are intercepted by MainActivity and routed to the
    // active reader. While a sheet/dialog is open they are released again.
    DisposableEffect(
        volumeKeys,
        invertVolumeKeys,
        showSettings,
        showJump,
        progressKey,
        total,
        modeKey,
        currentPage,
        doublePage,
    ) {
        UnifiedReaderVolumeKeys.handler = if (volumeKeys && !showSettings && !showJump) {
            { keyCode ->
                val delta = when (keyCode) {
                    KeyEvent.KEYCODE_VOLUME_UP -> if (invertVolumeKeys) -1 else 1
                    KeyEvent.KEYCODE_VOLUME_DOWN -> if (invertVolumeKeys) 1 else -1
                    else -> 0
                }
                if (delta != 0) stepPage(delta)
                delta != 0
            }
        } else {
            null
        }
        onDispose { UnifiedReaderVolumeKeys.handler = null }
    }

    fun triggerPageReload() {
        val reload = onReloadPages ?: return
        if (!UnifiedConnectivity.isOnline(context)) {
            Toast.makeText(context, UnifiedConnectivity.OFFLINE_MESSAGE, Toast.LENGTH_SHORT).show()
            return
        }
        if (reloadingPages) return
        val now = System.currentTimeMillis()
        if (now - lastPageReloadAt < 15_000L) return
        lastPageReloadAt = now
        reloadingPages = true
        Toast.makeText(context, "图片加载失败，正在换线重取本章…", Toast.LENGTH_SHORT).show()
        scope.launch {
            try {
                reload()
            } finally {
                reloadingPages = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(background.argb)),
    ) {
        // This is the parent of the scroll/pager content, not a sibling overlay:
        // drags keep reaching the list/pager, taps are observed here as well.
        // Top/bottom controls are later siblings and consume their own taps.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(modeKey, tapZoneKey, total, doublePage, doubleTapZoom) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (doubleTapZoom && !mode.isWebtoon && !spreadMode &&
                                currentPage in 1..total
                            ) {
                                zoomingPage = pages.getOrNull(currentPage - 1)
                            }
                        },
                        onTap = { offset ->
                            if (total > 0) {
                                val fraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                if (tapZone == UnifiedReaderTapZone.MENU_ONLY) {
                                    showControls = !showControls
                                } else {
                                    val nextOnRight = (mode != MangaReaderMode.RTL) xor
                                        (tapZone == UnifiedReaderTapZone.INVERTED)
                                    when {
                                        fraction < 0.32f -> stepPage(if (nextOnRight) -1 else 1)
                                        fraction > 0.68f -> stepPage(if (nextOnRight) 1 else -1)
                                        else -> showControls = !showControls
                                    }
                                }
                            } else {
                                showControls = !showControls
                            }
                        },
                    )
                },
        ) {
            if (total <= 0) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("没有取到可显示的页面", color = Color.White)
                }
            } else {
                when (mode) {
                    MangaReaderMode.WEBTOON -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = webtoonSidePadding.dp),
                            verticalArrangement = Arrangement.spacedBy(webtoonGap.dp),
                        ) {
                            items(pages, key = { "${it.page}-${it.url}" }) { page ->
                                MangaPageContent(
                                    page = page,
                                    webtoon = true,
                                    cropBorders = cropBorders,
                                    eink = eink,
                                    onFailedAfterRetry = { triggerPageReload() },
                                )
                            }
                        }
                    }

                    MangaReaderMode.VERTICAL_PAGER -> {
                        VerticalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                            key = { pages[it].page },
                        ) { index ->
                            MangaPageContent(
                                page = pages[index],
                                webtoon = false,
                                cropBorders = cropBorders,
                                eink = eink,
                                onFailedAfterRetry = { triggerPageReload() },
                            )
                        }
                    }

                    MangaReaderMode.LTR, MangaReaderMode.RTL -> {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                            reverseLayout = mode == MangaReaderMode.RTL,
                            key = { index ->
                                if (spreadMode) "spread-$index" else pages.getOrNull(index)?.page ?: index
                            },
                        ) { index ->
                            if (spreadMode) {
                                val firstIndex = index * 2
                                val first = pages.getOrNull(firstIndex)
                                val second = pages.getOrNull(firstIndex + 1)
                                val ordered = if (mode == MangaReaderMode.RTL) {
                                    listOfNotNull(second, first)
                                } else {
                                    listOfNotNull(first, second)
                                }
                                Row(modifier = Modifier.fillMaxSize()) {
                                    ordered.forEach { page ->
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight(),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            MangaPageContent(
                                                page = page,
                                                webtoon = false,
                                                cropBorders = cropBorders,
                                                eink = eink,
                                                onFailedAfterRetry = { triggerPageReload() },
                                            )
                                        }
                                    }
                                }
                            } else {
                                MangaPageContent(
                                    page = pages[index],
                                    webtoon = false,
                                    cropBorders = cropBorders,
                                    eink = eink,
                                    onFailedAfterRetry = { triggerPageReload() },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bika-style eye-care veil: purely visual and doesn't intercept gestures.
        if (eyeDim > 0.001f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = eyeDim)),
            )
        }

        if (total > 0 && !showControls) {
            UnifiedReaderStatusCapsule(
                onClick = { showControls = true },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 6.dp, end = 8.dp),
            )
        }

        if (autoScroll && mode.isWebtoon) {
            AutoScrollControl(
                speed = autoSpeed,
                onPause = { autoScroll = false },
                onSlower = {
                    if (autoSpeed > 1) {
                        autoSpeed -= 1
                        UnifiedRouting.setReaderAutoSpeed(autoSpeed)
                    }
                },
                onFaster = {
                    if (autoSpeed < 10) {
                        autoSpeed += 1
                        UnifiedRouting.setReaderAutoSpeed(autoSpeed)
                    }
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp),
            )
        }

        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn() + slideInVertically { -it / 3 },
            exit = fadeOut() + slideOutVertically { -it / 3 },
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            ReaderControlTopBar(
                title = title,
                subtitle = "$sourceLabel · ${mode.label}",
                onBack = onBack,
            )
        }

        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn() + slideInVertically { it / 3 },
            exit = fadeOut() + slideOutVertically { it / 3 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            ReaderControlBottomBar(
                currentPage = currentPage,
                totalPages = total,
                mode = mode,
                onSeek = ::seekToPage,
                onPrevious = { stepPage(-1) },
                onNext = { stepPage(1) },
                showPageNumber = showPageNumber,
                onJump = {
                    if (total > 1) showJump = true
                    else Toast.makeText(context, "这个作品只有一页", Toast.LENGTH_SHORT).show()
                },
                onSettings = { showSettings = true },
            )
        }

        zoomingPage?.let { page ->
            ZoomablePageOverlay(
                page = page,
                cropBorders = cropBorders,
                eink = eink,
                onClose = { zoomingPage = null },
            )
        }
    }

    if (showJump) {
        ReaderJumpDialog(
            currentPage = currentPage,
            totalPages = total,
            pages = pages,
            eink = eink,
            onDismiss = { showJump = false },
            onJump = { page ->
                showJump = false
                seekToPage(page)
            },
        )
    }

    if (showSettings) {
        ModalBottomSheet(onDismissRequest = { showSettings = false }) {
            ReaderSettingsSheet(
                mode = mode,
                autoScroll = autoScroll,
                autoSpeed = autoSpeed,
                eyeDim = eyeDim,
                background = background,
                tapZone = tapZone,
                volumeKeys = volumeKeys,
                invertVolumeKeys = invertVolumeKeys,
                showPageNumber = showPageNumber,
                keepScreenOn = keepScreenOn,
                webtoonGap = webtoonGap,
                webtoonSidePadding = webtoonSidePadding,
                perWorkMode = perWorkMode,
                cropBorders = cropBorders,
                doublePage = doublePage,
                autoMode = autoMode,
                doubleTapZoom = doubleTapZoom,
                eink = eink,
                presets = presets,
                onModeChange = { selected -> changeMode(selected) },
                onPerWorkModeChange = { enabled -> changePerWorkMode(enabled) },
                onCropBordersChange = { enabled -> changeCropBorders(enabled) },
                onDoublePageChange = { enabled -> changeDoublePage(enabled) },
                onAutoModeChange = { enabled -> changeAutoMode(enabled) },
                onDoubleTapZoomChange = { enabled -> changeDoubleTapZoom(enabled) },
                onEinkChange = { enabled -> changeEink(enabled) },
                onSavePreset = { slot -> savePreset(slot) },
                onApplyPreset = { preset -> applyPreset(preset) },
                onDeletePreset = { slot -> deletePreset(slot) },
                onDownloadChapter = onDownloadChapter,
                autoNextChapter = autoNextChapter,
                skipRead = skipRead,
                hasNextChapter = onNextChapter != null,
                onAutoNextChapterChange = { enabled -> changeAutoNextChapter(enabled) },
                onSkipReadChange = { enabled -> changeSkipRead(enabled) },
                onOpenZoom = if (!mode.isWebtoon && total > 0) {
                    {
                        zoomingPage = pages.getOrNull((currentPage - 1).coerceIn(0, total - 1))
                        showSettings = false
                    }
                } else {
                    null
                },
                onAutoScrollChange = { enabled -> changeAutoScroll(enabled) },
                onAutoSpeedChange = { speed -> changeAutoSpeed(speed) },
                onEyeDimChange = { value -> changeEyeDim(value) },
                onBackgroundChange = { value -> changeBackground(value) },
                onTapZoneChange = { value -> changeTapZone(value) },
                onVolumeKeysChange = { enabled -> changeVolumeKeys(enabled) },
                onInvertVolumeKeysChange = { enabled -> changeInvertVolumeKeys(enabled) },
                onShowPageNumberChange = { enabled -> changeShowPageNumber(enabled) },
                onKeepScreenOnChange = { enabled -> changeKeepScreenOn(enabled) },
                onWebtoonGapChange = { value -> changeWebtoonGap(value) },
                onWebtoonSidePaddingChange = { value -> changeWebtoonSidePadding(value) },
                onReset = { resetReaderDefaults() },
            )
        }
    }
}

@Composable
private fun UnifiedReaderStatusCapsule(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val info by produceState(initialValue = readReaderStatusInfo(context), context) {
        while (true) {
            value = readReaderStatusInfo(context)
            delay(15_000)
        }
    }
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = Color(0x8C000000),
        contentColor = Color.White,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                info.time,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.92f),
                fontWeight = FontWeight.Medium,
            )
            if (info.batteryPct in 0..100) {
                Spacer(Modifier.width(6.dp))
                Text(
                    "${info.batteryPct}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.86f),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

private data class ReaderStatusInfo(val time: String, val batteryPct: Int)

private fun readReaderStatusInfo(context: Context): ReaderStatusInfo {
    val time = DateFormat.format("HH:mm", System.currentTimeMillis()).toString()
    val battery = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    val pct = battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
    return ReaderStatusInfo(time = time, batteryPct = pct)
}

/**
 * Compares two samples of the webtoon list's leading edge. The index has
 * priority; within one item the scroll offset grows while moving forward.
 * Returns -1 when the user moved back, 1 when moving forward, 0 otherwise.
 */
internal fun readerScrollDirection(
    previousIndex: Int,
    previousOffset: Int,
    index: Int,
    offset: Int,
): Int = when {
    index < previousIndex || (index == previousIndex && offset < previousOffset) -> -1
    index > previousIndex || (index == previousIndex && offset > previousOffset) -> 1
    else -> 0
}

@Composable
private fun ReaderControlTopBar(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
) {
    Surface(
        modifier = Modifier.pointerInput(Unit) { detectTapGestures(onTap = {}) },
        color = Color(0xE60A0C10),
        contentColor = Color.White,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(58.dp)
                .padding(start = 4.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(46.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_back),
                    contentDescription = "返回详情",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFB7B7C0),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ReaderControlBottomBar(
    currentPage: Int,
    totalPages: Int,
    mode: MangaReaderMode,
    showPageNumber: Boolean,
    onSeek: (Int) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onJump: () -> Unit,
    onSettings: () -> Unit,
) {
    var scrubbing by remember { mutableStateOf<Float?>(null) }
    val sliderValue = scrubbing ?: currentPage.toFloat()
    Surface(
        modifier = Modifier.pointerInput(Unit) { detectTapGestures(onTap = {}) },
        color = Color(0xEB0A0C10),
        contentColor = Color.White,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showPageNumber) {
                    Text(
                        "$currentPage / $totalPages",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    mode.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFB7B7C0),
                )
            }
            Slider(
                value = sliderValue.coerceIn(1f, totalPages.coerceAtLeast(1).toFloat()),
                onValueChange = { scrubbing = it },
                onValueChangeFinished = {
                    val target = scrubbing?.roundToInt()
                    scrubbing = null
                    if (target != null) onSeek(target)
                },
                valueRange = 1f..totalPages.coerceAtLeast(2).toFloat(),
                enabled = totalPages > 1,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReaderActionIcon(
                    icon = Icons.Rounded.SkipPrevious,
                    label = "上一页",
                    enabled = currentPage > 1,
                    onClick = onPrevious,
                )
                ReaderActionIcon(
                    icon = Icons.Rounded.Menu,
                    label = "跳页",
                    enabled = totalPages > 1,
                    onClick = onJump,
                )
                ReaderActionIcon(
                    icon = Icons.Rounded.SkipNext,
                    label = "下一页",
                    enabled = currentPage < totalPages,
                    onClick = onNext,
                )
                IconButton(onClick = onSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "阅读设置")
                }
            }
        }
    }
}

@Composable
private fun ReaderActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (enabled) Color.White else Color(0x55FFFFFF),
        )
    }
}

@Composable
private fun AutoScrollControl(
    speed: Int,
    onPause: () -> Unit,
    onSlower: () -> Unit,
    onFaster: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.pointerInput(Unit) { detectTapGestures(onTap = {}) },
        shape = RoundedCornerShape(10.dp),
        color = Color(0xC70A0C10),
        contentColor = Color.White,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPause, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Rounded.Pause, contentDescription = "暂停自动滚动", modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onSlower, enabled = speed > 1, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Rounded.Remove,
                    contentDescription = "减速",
                    modifier = Modifier.size(18.dp),
                    tint = if (speed > 1) Color.White else Color(0x55FFFFFF),
                )
            }
            Text(
                "$speed",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(18.dp),
            )
            IconButton(onClick = onFaster, enabled = speed < 10, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = "加速",
                    modifier = Modifier.size(18.dp),
                    tint = if (speed < 10) Color.White else Color(0x55FFFFFF),
                )
            }
        }
    }
}

@Composable
private fun MangaPageContent(
    page: MangaPage,
    webtoon: Boolean,
    cropBorders: Boolean,
    eink: Boolean,
    onFailedAfterRetry: () -> Unit,
) {
    val context = LocalContext.current
    var bitmap by remember(page.url) { mutableStateOf<ImageBitmap?>(null) }
    var error by remember(page.url) { mutableStateOf<String?>(null) }
    var attempt by remember(page.url) { mutableIntStateOf(0) }
    var autoRetried by remember(page.url) { mutableStateOf(false) }
    LaunchedEffect(error) {
        if (error != null) {
            if (!autoRetried) {
                autoRetried = true
                delay(600)
                attempt += 1
            } else {
                onFailedAfterRetry()
            }
        }
    }
    LaunchedEffect(page.url, attempt, cropBorders) {
        bitmap = null
        error = null
        try {
            val loaded = MangaPageRepository.load(page)
            bitmap = if (cropBorders) {
                try {
                    cropWhiteBorders(loaded)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    loaded
                }
            } else {
                loaded
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = networkErrorMessage(
                online = UnifiedConnectivity.isOnline(context),
                raw = e.message,
                fallback = "图片加载失败",
            )
        }
    }
    val image = bitmap
    val grayscale = remember(eink) {
        if (eink) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null
    }
    val placeholderModifier = if (webtoon) Modifier.fillMaxWidth() else Modifier.fillMaxSize()
    when {
        image != null -> if (webtoon) {
            Image(
                bitmap = image,
                contentDescription = "第 ${page.page} 页",
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(image.width.toFloat() / image.height.toFloat()),
                contentScale = ContentScale.FillWidth,
                colorFilter = grayscale,
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = image,
                    contentDescription = "第 ${page.page} 页",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                    colorFilter = grayscale,
                )
            }
        }

        error != null -> Column(
            modifier = placeholderModifier
                .then(if (webtoon) Modifier.height(260.dp) else Modifier)
                .background(Color(0xFF15161A)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("第 ${page.page} 页加载失败", color = Color.White, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                error ?: "",
                color = Color(0xFFA8A8B0),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { attempt += 1 }) {
                Text("重试", color = Color(0xFFFFB74D))
            }
        }

        else -> Column(
            modifier = placeholderModifier
                .then(if (webtoon) Modifier.height(380.dp) else Modifier)
                .background(Color(0xFF101216)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
            Spacer(Modifier.height(12.dp))
            Text("第 ${page.page} 页加载中…", color = Color(0xFFA8A8B0), style = MaterialTheme.typography.labelSmall)
        }
    }
}

private enum class ReaderZoomFit(val label: String, val scale: ContentScale) {
    FIT("适应屏幕", ContentScale.Fit),
    WIDTH("适应宽度", ContentScale.FillWidth),
    HEIGHT("适应高度", ContentScale.FillHeight),
}

/**
 * Full-screen paged zoom view. Double-tap in the paged reader opens this at
 * 2x; pinch changes 1x..5x and dragging pans the enlarged page. A separate
 * overlay keeps the gestures from fighting the pager underneath.
 */
@Composable
private fun ZoomablePageOverlay(
    page: MangaPage,
    cropBorders: Boolean,
    eink: Boolean,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    var bitmap by remember(page.url) { mutableStateOf<ImageBitmap?>(null) }
    var error by remember(page.url) { mutableStateOf<String?>(null) }
    var scale by remember(page.url) { mutableFloatStateOf(2f) }
    var translateX by remember(page.url) { mutableFloatStateOf(0f) }
    var translateY by remember(page.url) { mutableFloatStateOf(0f) }
    var fitKey by rememberSaveable { mutableStateOf(ReaderZoomFit.FIT.name) }
    val fit = ReaderZoomFit.entries.firstOrNull { it.name == fitKey } ?: ReaderZoomFit.FIT
    LaunchedEffect(page.url, cropBorders) {
        bitmap = null
        error = null
        try {
            val loaded = MangaPageRepository.load(page)
            bitmap = if (cropBorders) {
                try {
                    cropWhiteBorders(loaded)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    loaded
                }
            } else {
                loaded
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = networkErrorMessage(
                online = UnifiedConnectivity.isOnline(context),
                raw = e.message,
                fallback = "图片加载失败",
            )
        }
    }
    val grayscale = remember(eink) {
        if (eink) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clipToBounds(),
    ) {
        when {
            bitmap != null -> Image(
                bitmap = bitmap!!,
                contentDescription = "第 ${page.page} 页（放大查看）",
                contentScale = fit.scale,
                colorFilter = grayscale,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = translateX
                        translationY = translateY
                    }
                    .pointerInput(page.url, fit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val next = (scale * zoom).coerceIn(1f, 5f)
                            if (next > 1.001f) {
                                scale = next
                                val maxX = size.width * (next - 1f) / 2f
                                val maxY = size.height * (next - 1f) / 2f
                                translateX = (translateX + pan.x).coerceIn(-maxX, maxX)
                                translateY = (translateY + pan.y).coerceIn(-maxY, maxY)
                            } else {
                                scale = 1f
                                translateX = 0f
                                translateY = 0f
                            }
                        }
                    },
            )
            error != null -> Text(
                error ?: "图片加载失败",
                color = Color.White,
                modifier = Modifier.align(Alignment.Center),
            )
            else -> CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "第 ${page.page} 页",
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
            )
            Spacer(Modifier.weight(1f))
            ReaderZoomFit.entries.forEach { mode ->
                TextButton(
                    onClick = {
                        fitKey = mode.name
                        scale = 1f
                        translateX = 0f
                        translateY = 0f
                    },
                ) {
                    Text(
                        mode.label,
                        color = if (mode == fit) Color(0xFFFFB74D) else Color.White,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            TextButton(onClick = onClose) {
                Text("关闭", color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun ReaderJumpThumbnail(
    page: MangaPage,
    selected: Boolean,
    eink: Boolean,
    onClick: () -> Unit,
) {
    var bitmap by remember(page.url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(page.url) {
        bitmap = try {
            MangaPageRepository.load(page)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    val grayscale = remember(eink) {
        if (eink) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null
    }
    Box(
        modifier = Modifier
            .width(54.dp)
            .height(74.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(
                width = if (selected) 2.dp else 0.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = RoundedCornerShape(4.dp),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = "第 ${page.page} 页缩略图",
                contentScale = ContentScale.Crop,
                colorFilter = grayscale,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Text(
            "${page.page}",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(vertical = 1.dp),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ReaderJumpDialog(
    currentPage: Int,
    totalPages: Int,
    pages: List<MangaPage>,
    eink: Boolean,
    onDismiss: () -> Unit,
    onJump: (Int) -> Unit,
) {
    var input by remember { mutableStateOf(currentPage.toString()) }
    var invalid by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("跳转到页") },
        text = {
            Column {
                Text(
                    "当前第 $currentPage 页，共 $totalPages 页",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (pages.size > 1) {
                    Spacer(Modifier.height(10.dp))
                    val samples = remember(pages.size) {
                        if (pages.size <= 5) {
                            pages.indices.toList()
                        } else {
                            (0 until 5).map { slot ->
                                (slot * (pages.size - 1) / 4f).roundToInt()
                            }.distinct()
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        samples.forEach { index ->
                            val thumbPage = pages[index]
                            ReaderJumpThumbnail(
                                page = thumbPage,
                                selected = (index + 1) == currentPage,
                                eink = eink,
                                onClick = { onJump(index + 1) },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                } else {
                    Spacer(Modifier.height(10.dp))
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { raw ->
                        input = raw.filter { it.isDigit() }.take(6)
                        invalid = false
                    },
                    label = { Text("页码") },
                    singleLine = true,
                    isError = invalid,
                    supportingText = if (invalid) {
                        { Text("请输入 1–$totalPages 之间的页码") }
                    } else {
                        null
                    },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val page = input.toIntOrNull()
                if (page != null && page in 1..totalPages) onJump(page) else invalid = true
            }) { Text("跳转") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun ReaderModeOption(
    option: MangaReaderMode,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(6.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    option.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    option.hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selected) {
                Text(
                    "使用中",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun ReaderChoiceRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(6.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selected) {
                Text(
                    "使用中",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
internal fun ReaderToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ReaderSliderRow(
    title: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.weight(1f))
            Text(
                valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onChange,
            valueRange = valueRange,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun UnifiedReaderBackgroundChips(
    selected: UnifiedReaderBackground,
    onSelect: (UnifiedReaderBackground) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        UnifiedReaderBackground.entries.forEach { option ->
            val isSelected = option == selected
            Surface(
                onClick = { onSelect(option) },
                shape = RoundedCornerShape(50),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(Color(option.argb))
                            .border(1.dp, Color(0x33000000), CircleShape),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        option.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReaderAutoScrollControls(
    mode: MangaReaderMode,
    autoScroll: Boolean,
    autoSpeed: Int,
    onAutoScrollChange: (Boolean) -> Unit,
    onAutoSpeedChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("自动滚动", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                if (mode.isWebtoon) "条漫专属；到末尾自动暂停。" else "仅条漫支持；打开时切回条漫。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = autoScroll, onCheckedChange = onAutoScrollChange)
    }
    if (autoScroll || mode.isWebtoon) {
        ReaderSliderRow(
            title = "速度",
            valueText = "$autoSpeed",
            value = autoSpeed.toFloat(),
            valueRange = 1f..10f,
            onChange = { onAutoSpeedChange(it.roundToInt()) },
        )
    }
}

@Composable
private fun ReaderSectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun ReaderTapZonePreview(
    tapZone: UnifiedReaderTapZone,
    mode: MangaReaderMode,
) {
    val (left, center, right) = when (tapZone) {
        UnifiedReaderTapZone.MENU_ONLY -> Triple("显示控制栏", "隐藏控制栏", "显示控制栏")
        UnifiedReaderTapZone.DEFAULT -> if (mode == MangaReaderMode.RTL) {
            Triple("下一页", "菜单", "上一页")
        } else {
            Triple("上一页", "菜单", "下一页")
        }
        UnifiedReaderTapZone.INVERTED -> if (mode == MangaReaderMode.RTL) {
            Triple("上一页", "菜单", "下一页")
        } else {
            Triple("下一页", "菜单", "上一页")
        }
    }
    Column(modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)) {
        Text(
            "点按区域预览",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            listOf(left, center, right).forEachIndexed { index, label ->
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp),
                    shape = RoundedCornerShape(6.dp),
                    color = if (index == 1) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderPresetRow(
    slot: Int,
    preset: ReaderPreset?,
    onSave: () -> Unit,
    onApply: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("预设 ${slot + 1}", style = MaterialTheme.typography.labelLarge)
                Text(
                    preset?.summary() ?: "尚未保存",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (preset != null) {
                TextButton(onClick = onApply) { Text("套用") }
                TextButton(onClick = onSave) { Text("覆盖") }
                TextButton(onClick = onDelete) { Text("删除") }
            } else {
                TextButton(onClick = onSave) { Text("保存当前") }
            }
        }
    }
}

@Composable
private fun ReaderSettingsSheet(
    mode: MangaReaderMode,
    autoScroll: Boolean,
    autoSpeed: Int,
    eyeDim: Float,
    background: UnifiedReaderBackground,
    tapZone: UnifiedReaderTapZone,
    volumeKeys: Boolean,
    invertVolumeKeys: Boolean,
    showPageNumber: Boolean,
    keepScreenOn: Boolean,
    webtoonGap: Int,
    webtoonSidePadding: Int,
    perWorkMode: Boolean,
    cropBorders: Boolean,
    doublePage: Boolean,
    autoMode: Boolean,
    doubleTapZoom: Boolean,
    eink: Boolean,
    presets: List<ReaderPreset?>,
    onModeChange: (MangaReaderMode) -> Unit,
    onPerWorkModeChange: (Boolean) -> Unit,
    onCropBordersChange: (Boolean) -> Unit,
    onDoublePageChange: (Boolean) -> Unit,
    onAutoModeChange: (Boolean) -> Unit,
    onDoubleTapZoomChange: (Boolean) -> Unit,
    onEinkChange: (Boolean) -> Unit,
    onSavePreset: (Int) -> Unit,
    onApplyPreset: (ReaderPreset) -> Unit,
    onDeletePreset: (Int) -> Unit,
    onDownloadChapter: (() -> Unit)? = null,
    autoNextChapter: Boolean,
    skipRead: Boolean,
    hasNextChapter: Boolean,
    onAutoNextChapterChange: (Boolean) -> Unit,
    onSkipReadChange: (Boolean) -> Unit,
    onOpenZoom: (() -> Unit)? = null,
    onAutoScrollChange: (Boolean) -> Unit,
    onAutoSpeedChange: (Int) -> Unit,
    onEyeDimChange: (Float) -> Unit,
    onBackgroundChange: (UnifiedReaderBackground) -> Unit,
    onTapZoneChange: (UnifiedReaderTapZone) -> Unit,
    onVolumeKeysChange: (Boolean) -> Unit,
    onInvertVolumeKeysChange: (Boolean) -> Unit,
    onShowPageNumberChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onWebtoonGapChange: (Int) -> Unit,
    onWebtoonSidePaddingChange: (Int) -> Unit,
    onReset: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
    ) {
        Text(
            "阅读设置",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(16.dp))
        ReaderSectionTitle("阅读方式")
        Spacer(Modifier.height(8.dp))
        MangaReaderMode.entries.forEach { option ->
            ReaderModeOption(
                option = option,
                selected = option == mode,
                onClick = { onModeChange(option) },
            )
        }
        ReaderToggleRow(
            title = "本作品单独设置阅读方式",
            subtitle = "只记住这本作品的阅读方式；关闭后跟随全局设置。",
            checked = perWorkMode,
            onCheckedChange = onPerWorkModeChange,
        )
        ReaderToggleRow(
            title = "自动识别条漫 / 页漫",
            subtitle = "按首张图片比例判断；开启本作品单独设置时不覆盖。",
            checked = autoMode,
            onCheckedChange = onAutoModeChange,
        )
        if (mode == MangaReaderMode.LTR || mode == MangaReaderMode.RTL) {
            ReaderToggleRow(
                title = "双页显示",
                subtitle = "仅横向单页模式；按两页一组显示，RTL 保持从右到左顺序。",
                checked = doublePage,
                onCheckedChange = onDoublePageChange,
            )
        }
        Spacer(Modifier.height(14.dp))
        ReaderSectionTitle("自动阅读")
        Spacer(Modifier.height(4.dp))
        ReaderAutoScrollControls(
            mode = mode,
            autoScroll = autoScroll,
            autoSpeed = autoSpeed,
            onAutoScrollChange = onAutoScrollChange,
            onAutoSpeedChange = onAutoSpeedChange,
        )
        Spacer(Modifier.height(18.dp))
        ReaderSectionTitle("背景与亮度")
        Spacer(Modifier.height(6.dp))
        UnifiedReaderBackgroundChips(
            selected = background,
            onSelect = onBackgroundChange,
        )
        ReaderSliderRow(
            title = "屏幕压暗",
            valueText = "${(eyeDim * 100).roundToInt()}%",
            value = eyeDim,
            valueRange = 0f..0.6f,
            onChange = onEyeDimChange,
        )
        Spacer(Modifier.height(14.dp))
        ReaderSectionTitle("显示")
        Spacer(Modifier.height(4.dp))
        ReaderToggleRow(
            title = "显示页码",
            subtitle = "隐藏控制栏中的页码，进度条仍保留。",
            checked = showPageNumber,
            onCheckedChange = onShowPageNumberChange,
        )
        ReaderToggleRow(
            title = "保持屏幕常亮",
            subtitle = "阅读时不让屏幕自动熄灭。",
            checked = keepScreenOn,
            onCheckedChange = onKeepScreenOnChange,
        )
        ReaderToggleRow(
            title = "自动裁白边",
            subtitle = "裁掉页面四周的白色空白；纯白/纯色页面不会处理。",
            checked = cropBorders,
            onCheckedChange = onCropBordersChange,
        )
        ReaderToggleRow(
            title = "墨水屏模式",
            subtitle = "页面转为灰度，减少彩色干扰；背景颜色仍可单独选择。",
            checked = eink,
            onCheckedChange = onEinkChange,
        )
        if (mode.isWebtoon) {
            Spacer(Modifier.height(14.dp))
            ReaderSectionTitle("条漫排版")
            Spacer(Modifier.height(6.dp))
            ReaderSliderRow(
                title = "页间距",
                valueText = "${webtoonGap}dp",
                value = webtoonGap.toFloat(),
                valueRange = 0f..24f,
                onChange = { onWebtoonGapChange(it.roundToInt()) },
            )
            ReaderSliderRow(
                title = "左右留白",
                valueText = "${webtoonSidePadding}dp",
                value = webtoonSidePadding.toFloat(),
                valueRange = 0f..32f,
                onChange = { onWebtoonSidePaddingChange(it.roundToInt()) },
            )
        }
        Spacer(Modifier.height(14.dp))
        ReaderSectionTitle("手势与翻页")
        Spacer(Modifier.height(4.dp))
        if (!mode.isWebtoon) {
            ReaderToggleRow(
                title = "双击放大",
                subtitle = "在单页模式双击进入放大视图，支持双指缩放、拖动和适应方式切换。",
                checked = doubleTapZoom,
                onCheckedChange = onDoubleTapZoomChange,
            )
            if (onOpenZoom != null) {
                TextButton(onClick = onOpenZoom) {
                    Text("立即放大当前页")
                }
            }
        }
        ReaderTapZonePreview(tapZone = tapZone, mode = mode)
        UnifiedReaderTapZone.entries.forEach { zone ->
            ReaderChoiceRow(
                title = zone.label,
                subtitle = zone.hint,
                selected = zone == tapZone,
                onClick = { onTapZoneChange(zone) },
            )
        }
        Spacer(Modifier.height(6.dp))
        ReaderToggleRow(
            title = "音量键翻页",
            subtitle = "音量上下一页、音量下上一页；设置面板关闭后生效。",
            checked = volumeKeys,
            onCheckedChange = onVolumeKeysChange,
        )
        if (volumeKeys) {
            ReaderToggleRow(
                title = "反转音量键",
                subtitle = "交换音量上/下的翻页方向。",
                checked = invertVolumeKeys,
                onCheckedChange = onInvertVolumeKeysChange,
            )
        }
        Spacer(Modifier.height(14.dp))
        if (hasNextChapter) {
            ReaderSectionTitle("章节")
            Spacer(Modifier.height(4.dp))
            ReaderToggleRow(
                title = "自动进入下一章",
                subtitle = "在最后一页继续下一页，或条漫自动滚动到底时，进入下一章。",
                checked = autoNextChapter,
                onCheckedChange = onAutoNextChapterChange,
            )
            ReaderToggleRow(
                title = "跳过已读章节",
                subtitle = "自动进入下一章时，跳过已读到最后一页的章节。",
                checked = skipRead,
                onCheckedChange = onSkipReadChange,
            )
            Spacer(Modifier.height(10.dp))
        }
        if (onDownloadChapter != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("下载当前章", style = MaterialTheme.typography.labelLarge)
                    Text(
                        "把本章加入离线下载队列，之后可暂停或继续。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onDownloadChapter) { Text("下载") }
            }
            Spacer(Modifier.height(8.dp))
        }
        ReaderSectionTitle("阅读预设")
        Spacer(Modifier.height(4.dp))
        Text(
            "保存当前的面板设置，换作品时一键套用；不会改动阅读进度。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        presets.forEachIndexed { slot, preset ->
            ReaderPresetRow(
                slot = slot,
                preset = preset,
                onSave = { onSavePreset(slot) },
                onApply = { preset?.let(onApplyPreset) },
                onDelete = { onDeletePreset(slot) },
            )
        }
        Spacer(Modifier.height(10.dp))
        TextButton(onClick = onReset) {
            Text("恢复默认阅读设置")
        }
    }
}
