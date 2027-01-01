@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.shizq.bika.ui

import android.content.Context
import android.os.BatteryManager
import android.text.format.DateFormat
import android.util.LruCache
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.ViewColumn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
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

private val UnifiedReaderBg = Color(0xFF08090B)

/** Reader modes exposed by the unified JM / Pixiv-manga reader. */
private enum class MangaReaderMode(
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
) {
    val total = pages.size
    val context = LocalContext.current
    val density = LocalDensity.current
    val window = LocalWindow.current
    val scope = rememberCoroutineScope()
    val sourceLabel = sourceLabelOverride ?: when {
        progressKey.startsWith("jm:") -> "JMComic3"
        progressKey.startsWith("bika:") -> "哔咔 BIKA"
        progressKey.startsWith("pixiv:") -> "Pixiv 漫画"
        progressKey.startsWith("offline:") -> "离线阅读"
        else -> "统一阅读器"
    }

    val startIndex = remember(progressKey, total) {
        if (total <= 0) 0 else (UnifiedRouting.readerProgress(progressKey) - 1).coerceIn(0, total - 1)
    }
    var currentPage by rememberSaveable(progressKey) { mutableIntStateOf(startIndex + 1) }
    var modeKey by rememberSaveable { mutableStateOf(UnifiedRouting.readerMode) }
    val mode = MangaReaderMode.fromKey(modeKey)
    var showControls by rememberSaveable { mutableStateOf(true) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showJump by rememberSaveable { mutableStateOf(false) }
    var autoScroll by rememberSaveable { mutableStateOf(false) }
    var autoSpeed by rememberSaveable { mutableIntStateOf(UnifiedRouting.readerAutoSpeed) }
    var eyeDim by rememberSaveable { mutableFloatStateOf(UnifiedRouting.readerDim) }
    var reloadingPages by remember(progressKey) { mutableStateOf(false) }
    var lastPageReloadAt by remember(progressKey) { mutableLongStateOf(0L) }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = startIndex)
    val pagerState = rememberPagerState(initialPage = startIndex) { total }

    // Keep the screen awake and hide system bars while the reader is immersive.
    DisposableEffect(window) {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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
    LaunchedEffect(modeKey, total) {
        if (total <= 0) return@LaunchedEffect
        val wanted = (currentPage - 1).coerceIn(0, total - 1)
        if (mode.isWebtoon) {
            if (listState.firstVisibleItemIndex != wanted) listState.scrollToItem(wanted)
            snapshotFlow { listState.firstVisibleItemIndex }.collect { index ->
                val page = (index + 1).coerceIn(1, total)
                if (page != currentPage) currentPage = page
            }
        } else {
            if (pagerState.currentPage != wanted) pagerState.scrollToPage(wanted)
            snapshotFlow { pagerState.currentPage }.collect { index ->
                val page = (index + 1).coerceIn(1, total)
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
        val offsets = if (mode.isWebtoon) listOf(-1, 0, 1, 2) else listOf(-1, 0, 1)
        offsets.forEach { offset ->
            val index = center + offset
            if (index in pages.indices) MangaPageRepository.prefetch(pages[index])
        }
    }

    // Bika-style auto-scroll is available in the continuous webtoon layout.
    LaunchedEffect(autoScroll, modeKey, autoSpeed, total) {
        if (autoScroll && mode.isWebtoon && total > 1) {
            val stepPx = with(density) { (autoSpeed * 0.48f).dp.toPx() }
            while (isActive && autoScroll && listState.canScrollForward) {
                listState.scrollBy(stepPx)
                delay(24)
            }
            if (autoScroll && !listState.canScrollForward) {
                autoScroll = false
                Toast.makeText(context, "已经到最后一页，自动滚动已暂停", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun seekToPage(requested: Int) {
        if (total <= 0) return
        val target = requested.coerceIn(1, total)
        val index = target - 1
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
        val target = currentPage + delta
        if (target !in 1..total) {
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

    fun triggerPageReload() {
        val reload = onReloadPages ?: return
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
            .background(UnifiedReaderBg),
    ) {
        // This is the parent of the scroll/pager content, not a sibling overlay:
        // drags keep reaching the list/pager, taps are observed here as well.
        // Top/bottom controls are later siblings and consume their own taps.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(modeKey, total) {
                    detectTapGestures { offset ->
                        if (total > 0) {
                            val fraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            val nextOnRight = mode != MangaReaderMode.RTL
                            when {
                                fraction < 0.32f -> stepPage(if (nextOnRight) -1 else 1)
                                fraction > 0.68f -> stepPage(if (nextOnRight) 1 else -1)
                                else -> showControls = !showControls
                            }
                        } else {
                            showControls = !showControls
                        }
                    }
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
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Top,
                        ) {
                            items(pages, key = { "${it.page}-${it.url}" }) { page ->
                                MangaPageContent(
                                    page = page,
                                    webtoon = true,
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
                                onFailedAfterRetry = { triggerPageReload() },
                            )
                        }
                    }

                    MangaReaderMode.LTR, MangaReaderMode.RTL -> {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                            reverseLayout = mode == MangaReaderMode.RTL,
                            key = { pages[it].page },
                        ) { index ->
                            MangaPageContent(
                                page = pages[index],
                                webtoon = false,
                                onFailedAfterRetry = { triggerPageReload() },
                            )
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
                onMode = { showSettings = true },
                onJump = {
                    if (total > 1) showJump = true
                    else Toast.makeText(context, "这个作品只有一页", Toast.LENGTH_SHORT).show()
                },
                onSettings = { showSettings = true },
            )
        }
    }

    if (showJump) {
        ReaderJumpDialog(
            currentPage = currentPage,
            totalPages = total,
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
                onModeChange = { selected ->
                    modeKey = selected.key
                    UnifiedRouting.setReaderMode(selected.key)
                    if (!selected.isWebtoon) autoScroll = false
                },
                onAutoScrollChange = { enabled ->
                    if (enabled && !mode.isWebtoon) {
                        modeKey = MangaReaderMode.WEBTOON.key
                        UnifiedRouting.setReaderMode(MangaReaderMode.WEBTOON.key)
                    }
                    autoScroll = enabled
                },
                onAutoSpeedChange = { speed ->
                    autoSpeed = speed.coerceIn(1, 10)
                    UnifiedRouting.setReaderAutoSpeed(autoSpeed)
                },
                onEyeDimChange = { value ->
                    eyeDim = value.coerceIn(0f, 0.6f)
                    UnifiedRouting.setReaderDim(eyeDim)
                },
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
    onSeek: (Int) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onMode: () -> Unit,
    onJump: () -> Unit,
    onSettings: () -> Unit,
) {
    var scrubbing by remember { mutableStateOf<Float?>(null) }
    val sliderValue = scrubbing ?: currentPage.toFloat()
    val modeIcon = when (mode) {
        MangaReaderMode.WEBTOON -> Icons.Rounded.Smartphone
        MangaReaderMode.LTR, MangaReaderMode.RTL -> Icons.Rounded.ViewCarousel
        MangaReaderMode.VERTICAL_PAGER -> Icons.Rounded.ViewColumn
    }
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
                Text(
                    "$currentPage / $totalPages",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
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
                IconButton(onClick = onMode) {
                    Icon(modeIcon, contentDescription = "阅读模式：${mode.label}")
                }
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
    onFailedAfterRetry: () -> Unit,
) {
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
    LaunchedEffect(page.url, attempt) {
        bitmap = null
        error = null
        try {
            bitmap = MangaPageRepository.load(page)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "图片加载失败"
        }
    }
    val image = bitmap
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

@Composable
private fun ReaderJumpDialog(
    currentPage: Int,
    totalPages: Int,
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
                Spacer(Modifier.height(10.dp))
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
private fun ReaderSettingsSheet(
    mode: MangaReaderMode,
    autoScroll: Boolean,
    autoSpeed: Int,
    eyeDim: Float,
    onModeChange: (MangaReaderMode) -> Unit,
    onAutoScrollChange: (Boolean) -> Unit,
    onAutoSpeedChange: (Int) -> Unit,
    onEyeDimChange: (Float) -> Unit,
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
        Spacer(Modifier.height(4.dp))
        Text(
            "JM 与 Pixiv 漫画共用；进度会按作品自动记住。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(18.dp))
        Text("阅读模式", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        MangaReaderMode.entries.forEach { option ->
            val selected = option == mode
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onModeChange(option) },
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
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("自动滚动", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    if (mode.isWebtoon) "打开后自动向上滑动；到末尾自动暂停。"
                    else "仅条漫模式支持；打开时会切回条漫。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = autoScroll, onCheckedChange = onAutoScrollChange)
        }
        if (autoScroll || mode.isWebtoon) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("速度", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = autoSpeed.toFloat(),
                    onValueChange = { onAutoSpeedChange(it.roundToInt()) },
                    valueRange = 1f..10f,
                    steps = 8,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                Text("$autoSpeed", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(24.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("护眼遮罩", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(
            "像 Bika 的护眼蒙层一样只压暗页面，不拦截点击和滑动。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Slider(
                value = eyeDim,
                onValueChange = onEyeDimChange,
                valueRange = 0f..0.6f,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${(eyeDim * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.width(46.dp),
                textAlign = TextAlign.End,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "阅读时常亮屏幕、沉浸显示由应用保持；点屏幕中间可显示/隐藏控制栏，点左右两侧翻页。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
