package com.shizq.bika.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import com.shizq.bika.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val DetailBikaAccent = ComposeColor(0xFFE9548A)
private val DetailJmAccent = ComposeColor(0xFFFF8A3D)
private val DetailPixivAccent = ComposeColor(0xFF0E9BF0)
private val ReaderBackground = Color(0xFF0E0E10)

@Composable
fun NativeDetailScreen(
    item: UnifiedSearchItem,
    onBack: () -> Unit,
    viewModel: NativeDetailViewModel = hiltViewModel(),
) {
    LaunchedEffect(item.source, item.id) {
        viewModel.load(item)
    }
    BackHandler {
        if (viewModel.reader == NativeReaderState.Closed) onBack() else viewModel.closeReader()
    }
    when (val reader = viewModel.reader) {
        NativeReaderState.Closed -> {
            when (val detail = viewModel.state) {
                NativeDetailState.Loading -> DetailMessage(
                    title = "正在加载作品详情…",
                    loading = true,
                    onBack = onBack,
                )
                is NativeDetailState.Error -> DetailMessage(
                    title = "详情加载失败",
                    message = detail.message,
                    onBack = onBack,
                    onRetry = { viewModel.load(item) },
                )
                is NativeDetailState.Jm -> {
                    val d = detail.detail
                    DetailContent(
                        sourceLabel = "JMComic3",
                        title = d.title,
                        author = d.authors.joinToString(" / ").ifBlank { "未知作者" },
                        meta = "共 ${d.totalPhotos} 页",
                        tags = d.tags,
                        description = d.description,
                        coverUrl = null,
                        iconRes = R.drawable.ic_source_jm,
                        accent = DetailJmAccent,
                        actionLabel = "原生漫画阅读 · 开始取页",
                        onAction = { viewModel.openReader(item) },
                        onBack = onBack,
                    )
                }
                is NativeDetailState.Pixiv -> {
                    val d = detail.detail
                    DetailContent(
                        sourceLabel = "Pixiv Viewer",
                        title = d.title,
                        author = d.author,
                        meta = listOfNotNull(d.mediaKind, "共 ${d.pageCount} 页").joinToString(" · "),
                        tags = d.tags,
                        description = d.description,
                        coverUrl = d.coverUrl,
                        iconRes = R.drawable.ic_source_pixiv,
                        accent = DetailPixivAccent,
                        actionLabel = if (d.mediaKind == "漫画") {
                            "原生漫画阅读 · 共 ${d.pageUrls.size} 页"
                        } else {
                            "原画廊模式 · 查看 ${d.pageUrls.size} 页"
                        },
                        onAction = { viewModel.openReader(item) },
                        onBack = onBack,
                    )
                }
            }
        }
        NativeReaderState.Loading -> ReaderStatus(
            title = "正在取回漫画页面…",
            subtitle = "JMComic3",
            onBack = viewModel::closeReader,
        )
        is NativeReaderState.Error -> ReaderStatus(
            title = "无法打开原生阅读",
            subtitle = reader.message,
            onBack = viewModel::closeReader,
            showSpinner = false,
        )
        is NativeReaderState.Manga -> UnifiedMangaReader(
            title = reader.title,
            pages = reader.pages,
            progressKey = reader.progressKey,
            onBack = viewModel::closeReader,
        )
        is NativeReaderState.Illustration -> PixivNativeReader(
            title = reader.title,
            urls = reader.urls,
            onBack = viewModel::closeReader,
        )
    }
}

private fun v23ActionLabel(count: Int): String =
    if (count > 0) "原生阅读 · 共 $count 页" else "暂无可读页面"

@Composable
private fun DetailTopBar(
    sourceLabel: String,
    iconRes: Int,
    accent: ComposeColor,
    onBack: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(52.dp)
                .padding(start = 4.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_back),
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
            Image(
                painter = painterResource(iconRes),
                contentDescription = sourceLabel,
                modifier = Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "$sourceLabel · 原生详情",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun DetailContent(
    sourceLabel: String,
    title: String,
    author: String,
    meta: String,
    tags: List<String>,
    description: String,
    coverUrl: String?,
    iconRes: Int,
    accent: ComposeColor,
    actionLabel: String,
    onAction: () -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { DetailTopBar(sourceLabel, iconRes, accent, onBack) },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    Button(
                        onClick = onAction,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                    ) {
                        Text(actionLabel, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(270.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(92.dp).clip(RoundedCornerShape(24.dp)).background(accent.copy(alpha = 0.01f)),
                )
                if (!coverUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = coverUrl,
                        contentDescription = title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                Surface(shape = RoundedCornerShape(8.dp), color = accent.copy(alpha = 0.15f)) {
                    Text(
                        sourceLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "作者：$author",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (meta.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        meta,
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (tags.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        tags.take(14).forEach { tag ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    "#$tag",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    "简介",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    description.ifBlank { "暂无简介" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(18.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Text(
                        "这一页由 Kotlin 原生界面展示，元数据直接来自来源接口；只有阅读器取页失败时才会提供回原网页的备用入口。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailMessage(
    title: String,
    message: String? = null,
    loading: Boolean = false,
    onBack: () -> Unit,
    onRetry: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(52.dp).padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_back), "返回", tint = MaterialTheme.colorScheme.onSurface)
            }
            Text("作品详情", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (loading) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(14.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (!message.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (onRetry != null) {
                Spacer(Modifier.height(10.dp))
                Button(onClick = onRetry) { Text("重试") }
            }
        }
    }
}

@Composable
private fun ReaderTopBar(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
) {
    Surface(color = ReaderBackground, contentColor = Color.White) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(56.dp)
                .padding(start = 4.dp, end = 14.dp),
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
                    color = Color(0xFFA8A8B0),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ReaderStatus(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    showSpinner: Boolean = true,
) {
    Column(modifier = Modifier.fillMaxSize().background(ReaderBackground)) {
        ReaderTopBar(title = title, subtitle = subtitle, onBack = onBack)
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (showSpinner) {
                    CircularProgressIndicator(color = Color.White)
                    Spacer(Modifier.height(14.dp))
                }
                Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(subtitle, color = Color(0xFFA8A8B0), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(14.dp))
                TextButton(onClick = onBack) { Text("返回详情", color = Color(0xFFFFB74D)) }
            }
        }
    }
}

@Composable
private fun PixivNativeReader(
    title: String,
    urls: List<String>,
    onBack: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { urls.size })
    Column(modifier = Modifier.fillMaxSize().background(ReaderBackground)) {
        ReaderTopBar(
            title = title,
            subtitle = "Pixiv · 原画廊模式 · ${pagerState.currentPage + 1} / ${urls.size}",
            onBack = onBack,
        )
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) { page ->
            AsyncImage(
                model = urls[page],
                contentDescription = "第 ${page + 1} 页",
                modifier = Modifier.fillMaxSize().padding(4.dp),
                contentScale = ContentScale.Fit,
            )
        }
    }
}
