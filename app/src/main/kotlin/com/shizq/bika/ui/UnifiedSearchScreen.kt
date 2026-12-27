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
    val candidateQuery = state.query.trim()
    val candidates = remember(candidateQuery, state.searchedQuery) {
        if (candidateQuery.isEmpty()) {
            emptyList()
        } else {
            SearchKeywordPlanner.candidates(candidateQuery, limit = 6)
                .filterNot { it.display.equals(candidateQuery, ignoreCase = true) }
        }
    }
    val showCandidates = candidateQuery.isNotEmpty() && candidates.isNotEmpty() &&
        (state.searchedQuery != candidateQuery || SearchKeywordPlanner.isAmbiguous(candidateQuery))
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp)) {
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
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = ComposeColor.Transparent,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { viewModel.submit() }),
            )
            Spacer(Modifier.height(2.dp))
            if (showCandidates) {
                SearchCandidatePanel(
                    candidates = candidates,
                    onPickCandidate = viewModel::submitCandidate,
                )
                Spacer(Modifier.height(4.dp))
            }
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
                onRetrySource = viewModel::retrySource,
                onLoadMore = viewModel::loadMore,
            )
        }
    }
}

@Composable
private fun SearchCandidatePanel(
    candidates: List<SearchCandidate>,
    onPickCandidate: (String) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.padding(vertical = 2.dp)) {
            candidates.forEach { candidate ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPickCandidate(candidate.id) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = candidate.display,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!candidate.subtitle.isNullOrBlank()) {
                            Text(
                                text = candidate.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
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
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        if (recentSearches.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "最近搜索",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onClearHistory) {
                    Text("清空", style = MaterialTheme.typography.labelMedium)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                recentSearches.take(12).forEach { recent ->
                    SearchSuggestionChip(recent, onClick = { onPickHistory(recent) })
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SearchKeywordPlanner.suggestedLabels.forEach { keyword ->
                SearchSuggestionChip(keyword, onClick = { onPickHistory(keyword) })
            }
        }
    }
}

@Composable
private fun SearchSuggestionChip(text: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(11.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(11.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            maxLines = 1,
        )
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
    onRetrySource: (UnifiedSource) -> Unit,
    onLoadMore: (UnifiedSource) -> Unit,
) {
    val sourceState = stateOf(state, selectedSource)
    val style = styleOf(selectedSource)
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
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
        when {
            sourceState.loading -> Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                SourceLoadingRow(style)
            }
            sourceState.error != null -> Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 4.dp),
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
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 4.dp),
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
                    columns = GridCells.Adaptive(minSize = 148.dp),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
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
                        "已载入 ${state.items.size} / ${state.total} · 下滑自动续载"
                    } else {
                        "已载入 ${state.items.size} 条 · 下滑自动续载"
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
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) style.accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (selected) BorderStroke(1.5.dp, style.accent) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        tonalElevation = if (selected) 1.dp else 0.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(style.iconRes),
                contentDescription = style.label,
                modifier = Modifier.size(18.dp).clip(RoundedCornerShape(5.dp)),
            )
            Spacer(Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    style.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = style.accent)
            Spacer(Modifier.width(10.dp))
            Text(
                "正在搜索 ${style.label}…",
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
            "${style.label} 没有找到结果，换个关键词试试。",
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
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
    ) {
        Column(modifier = Modifier.padding(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.70f)
                    .clip(RoundedCornerShape(12.dp))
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
            Spacer(Modifier.height(6.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.heightIn(min = 38.dp),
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
                Spacer(Modifier.height(4.dp))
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
