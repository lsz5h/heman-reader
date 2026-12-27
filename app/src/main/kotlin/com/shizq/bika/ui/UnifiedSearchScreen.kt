package com.shizq.bika.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import com.shizq.bika.R

private val SearchBikaAccent = ComposeColor(0xFFE9548A)
private val SearchJmAccent = ComposeColor(0xFFFF8A3D)
private val SearchPixivAccent = ComposeColor(0xFF0E9BF0)

private data class SearchSourceStyle(
    val label: String,
    val iconRes: Int,
    val accent: ComposeColor,
)

private fun styleOf(source: UnifiedSource): SearchSourceStyle = when (source) {
    UnifiedSource.BIKA -> SearchSourceStyle("哔咔", R.drawable.ic_bika, SearchBikaAccent)
    UnifiedSource.JM -> SearchSourceStyle("JMComic3", R.drawable.ic_source_jm, SearchJmAccent)
    UnifiedSource.PIXIV -> SearchSourceStyle("Pixiv", R.drawable.ic_source_pixiv, SearchPixivAccent)
}

private fun stateOf(state: UnifiedSearchUiState, source: UnifiedSource): SourceSearchState = when (source) {
    UnifiedSource.BIKA -> state.bika
    UnifiedSource.JM -> state.jm
    UnifiedSource.PIXIV -> state.pixiv
}

/**
 * v0.3b: native unified search. All three sources are queried by Kotlin
 * clients and rendered with one result-card component. No handoff jump is
 * needed to see search results; clicking a card opens its source detail.
 */
@Composable
fun UnifiedSearchScreen(
    isBikaLoggedIn: Boolean,
    onOpenResult: (UnifiedSearchItem) -> Unit,
    onOpenBika: () -> Unit,
    onOpenWebSearch: (UnifiedSource, String) -> Unit,
    viewModel: UnifiedSearchViewModel = hiltViewModel(),
) {
    val state = viewModel.state
    val query = state.query.trim()
    var selectedSourceName by rememberSaveable { mutableStateOf(UnifiedSource.BIKA.name) }
    val selectedSource = UnifiedSource.entries.firstOrNull { it.name == selectedSourceName } ?: UnifiedSource.BIKA
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        Column(modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp)) {
            Text(
                text = "搜索",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "三个来源同时搜，按分类横向切换结果",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("搜索漫画、插画、作者…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = viewModel::clear) {
                            Icon(Icons.Filled.Close, contentDescription = "清空")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = ComposeColor.Transparent,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { viewModel.submit() }),
            )
            Spacer(Modifier.height(6.dp))
        }

        if (state.searchedQuery == null) {
            SearchIntro(
                recentSearches = state.recentSearches,
                onPickHistory = viewModel::submitQuery,
                onClearHistory = viewModel::clearHistory,
            )
        } else {
            SearchResults(
                state = state,
                query = query,
                selectedSource = selectedSource,
                onSelectSource = { selectedSourceName = it.name },
                isBikaLoggedIn = isBikaLoggedIn,
                onOpenResult = onOpenResult,
                onOpenBika = onOpenBika,
                onOpenWebSearch = onOpenWebSearch,
                onRetryAll = viewModel::retry,
                onRetrySource = viewModel::retrySource,
                onLoadMore = viewModel::loadMore,
            )
        }
    }
}

@Composable
private fun SearchIntro(
    recentSearches: List<String>,
    onPickHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 8.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "同一个关键词，三份答案",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "哔咔、JMComic3 和 Pixiv 会同时搜索，结果按来源标签横向切换；每个来源独立显示加载、数量或错误，慢的来源不会压住其他结果。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "试试这些关键词",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("原神", "初音ミク", "蔚蓝档案", "Fate", "葬送的芙莉莲", "韩漫", "同人").forEach { keyword ->
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onPickHistory(keyword) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        keyword,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                        maxLines = 1,
                    )
                }
            }
        }
        if (recentSearches.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "最近搜索",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                TextButton(onClick = onClearHistory) { Text("清空历史") }
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    recentSearches.take(8).forEach { recent ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPickHistory(recent) }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                recent,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "再次搜索",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "怎么用",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "在顶部输入漫画名、插画关键词或作者名，按键盘上的搜索键即可。三个来源并发搜索，用上方横向标签切换查看；点任意结果会进入同一个原生详情页模板，返回仍回到这里的搜索结果。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SearchResults(
    state: UnifiedSearchUiState,
    query: String,
    selectedSource: UnifiedSource,
    onSelectSource: (UnifiedSource) -> Unit,
    isBikaLoggedIn: Boolean,
    onOpenResult: (UnifiedSearchItem) -> Unit,
    onOpenBika: () -> Unit,
    onOpenWebSearch: (UnifiedSource, String) -> Unit,
    onRetryAll: () -> Unit,
    onRetrySource: (UnifiedSource) -> Unit,
    onLoadMore: (UnifiedSource) -> Unit,
) {
    val sourceState = stateOf(state, selectedSource)
    val style = styleOf(selectedSource)
    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "“${state.searchedQuery ?: query}”",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when {
                            sourceState.loading -> "${style.label} 正在搜索…"
                            sourceState.error != null -> "${style.label} · 暂时不可用"
                            sourceState.totalKnown && sourceState.total > 0 ->
                                "${style.label} · 找到 ${sourceState.total} 个作品，已载入 ${sourceState.items.size} 个"
                            sourceState.items.isNotEmpty() ->
                                "${style.label} · 已载入 ${sourceState.items.size} 个作品" +
                                    if (sourceState.hasMore) " · 还有更多" else ""
                            else -> "${style.label} · 找到 ${sourceState.total} 个作品"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!sourceState.loading) {
                    TextButton(onClick = {
                        if (sourceState.error != null) onRetrySource(selectedSource) else onRetryAll()
                    }) {
                        Text(if (sourceState.error != null) "重试此源" else "全部重试")
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UnifiedSource.entries.forEach { source ->
                    SourceResultTab(
                        source = source,
                        state = stateOf(state, source),
                        selected = source == selectedSource,
                        onClick = { onSelectSource(source) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        when {
            sourceState.loading -> Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                SourceLoadingRow(style)
            }
            sourceState.error != null -> Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                SourceErrorCard(
                    style = style,
                    message = sourceState.error,
                    canOpenBika = selectedSource == UnifiedSource.BIKA && !isBikaLoggedIn,
                    canUseWebSearch = selectedSource == UnifiedSource.JM || selectedSource == UnifiedSource.PIXIV,
                    onRetry = { onRetrySource(selectedSource) },
                    onOpenBika = onOpenBika,
                    onOpenWebSearch = { onOpenWebSearch(selectedSource, state.searchedQuery ?: query) },
                )
            }
            sourceState.items.isEmpty() && !sourceState.hasMore -> Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                SourceEmptyRow(style)
            }
            else -> {
                val gridState = rememberLazyGridState()
                LaunchedEffect(selectedSource, state.searchedQuery) {
                    gridState.scrollToItem(0)
                }
                val shouldLoadMore by remember(gridState) {
                    derivedStateOf {
                        val info = gridState.layoutInfo
                        val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                        info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 5
                    }
                }
                LaunchedEffect(
                    shouldLoadMore,
                    selectedSource,
                    state.searchedQuery,
                    sourceState.loadingMore,
                    sourceState.hasMore,
                    sourceState.loadMoreError == null,
                    sourceState.items.size,
                ) {
                    if (shouldLoadMore && sourceState.items.isNotEmpty() && sourceState.hasMore &&
                        !sourceState.loadingMore && sourceState.loadMoreError == null
                    ) {
                        onLoadMore(selectedSource)
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 152.dp),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(items = sourceState.items, key = { "${selectedSource.name}-${it.id}" }) { item ->
                        UnifiedResultCard(item = item, onClick = { onOpenResult(item) })
                    }
                    item(
                        span = { GridItemSpan(maxLineSpan) },
                        key = "load-more-footer-${selectedSource.name}",
                    ) {
                        SearchLoadMoreFooter(
                            state = sourceState,
                            style = style,
                            onLoadMore = { onLoadMore(selectedSource) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchLoadMoreFooter(
    state: SourceSearchState,
    style: SearchSourceStyle,
    onLoadMore: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when {
            state.loadingMore -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = style.accent)
                Spacer(Modifier.width(8.dp))
                Text(
                    "正在加载下一段…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            state.loadMoreError != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "下一段加载失败：${state.loadMoreError}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                TextButton(onClick = onLoadMore) { Text("重试加载更多") }
            }
            state.hasMore -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (state.totalKnown) {
                        "已载入 ${state.items.size} / ${state.total} 条，继续下滑会自动加载下一段"
                    } else {
                        "已载入 ${state.items.size} 条，还有更多结果"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onLoadMore) {
                    Text("加载更多", color = style.accent, fontWeight = FontWeight.SemiBold)
                }
            }
            else -> Text(
                "已加载全部 ${state.items.size} 条结果",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SourceResultTab(
    source: UnifiedSource,
    state: SourceSearchState,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = styleOf(source)
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) style.accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (selected) BorderStroke(1.5.dp, style.accent) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        tonalElevation = if (selected) 1.dp else 0.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(style.iconRes),
                contentDescription = style.label,
                modifier = Modifier.size(21.dp).clip(RoundedCornerShape(6.dp)),
            )
            Spacer(Modifier.width(5.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    style.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = when {
                        state.loading -> "搜索中…"
                        state.error != null -> "出错 · 查看"
                        state.totalKnown && state.total > 0 -> "${state.total} 条"
                        state.items.isNotEmpty() -> "${state.items.size} 条"
                        else -> "0 条"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.error != null) MaterialTheme.colorScheme.error
                    else if (selected) style.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SourceLoadingRow(style: SearchSourceStyle) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = style.accent)
            Spacer(Modifier.width(10.dp))
            Text(
                "正在获取 ${style.label} 的原生搜索结果…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SourceEmptyRow(style: SearchSourceStyle) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Text(
            "没有在 ${style.label} 找到匹配的作品，可以换个关键词。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(14.dp),
        )
    }
}

@Composable
private fun SourceErrorCard(
    style: SearchSourceStyle,
    message: String,
    canOpenBika: Boolean,
    canUseWebSearch: Boolean,
    onRetry: () -> Unit,
    onOpenBika: () -> Unit,
    onOpenWebSearch: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Column(modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(
                "${style.label} 这次没有搜成",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onRetry) { Text("重试") }
                if (canOpenBika) {
                    TextButton(onClick = onOpenBika) { Text("去哔咔登录") }
                }
                if (canUseWebSearch) {
                    TextButton(onClick = onOpenWebSearch) { Text("改用网页搜索") }
                }
            }
        }
    }
}

@Composable
private fun UnifiedResultCard(item: UnifiedSearchItem, onClick: () -> Unit) {
    val style = styleOf(item.source)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.74f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(style.accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(style.iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)),
                )
                if (!item.coverUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = item.coverUrl,
                        contentDescription = item.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
                Surface(
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = ComposeColor(0xCC0E0E10),
                    contentColor = ComposeColor.White,
                ) {
                    Text(
                        style.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.heightIn(min = 40.dp),
            )
            Spacer(Modifier.height(3.dp))
            Text(
                item.author,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val secondary = item.category ?: item.mediaKind
            if (!secondary.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Surface(shape = RoundedCornerShape(8.dp), color = style.accent.copy(alpha = 0.12f)) {
                    Text(
                        secondary,
                        style = MaterialTheme.typography.labelSmall,
                        color = style.accent,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
