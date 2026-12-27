package com.shizq.bika.ui

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
                text = "三个来源，一次同时搜索",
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
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SourceStatusPill("哔咔 · 原生", R.drawable.ic_bika, SearchBikaAccent)
                SourceStatusPill("JMComic3 · 原生", R.drawable.ic_source_jm, SearchJmAccent)
                SourceStatusPill("Pixiv · 原生", R.drawable.ic_source_pixiv, SearchPixivAccent)
            }
            Spacer(Modifier.height(8.dp))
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
                isBikaLoggedIn = isBikaLoggedIn,
                onOpenResult = onOpenResult,
                onOpenBika = onOpenBika,
                onOpenWebSearch = onOpenWebSearch,
                onRetryAll = viewModel::retry,
                onRetrySource = viewModel::retrySource,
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
                    text = "哔咔、JMComic3 和 Pixiv 的结果会在这一页同时出现，统一用原生卡片展示。哪一个源慢或失败都不会拖住另外两个。",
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
                    "在顶部输入漫画名、插画关键词或作者名，按键盘上的搜索键即可。点任意结果会直接打开该来源的详情页；搜索结果本身始终留在这个原生页面。",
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
    isBikaLoggedIn: Boolean,
    onOpenResult: (UnifiedSearchItem) -> Unit,
    onOpenBika: () -> Unit,
    onOpenWebSearch: (UnifiedSource, String) -> Unit,
    onRetryAll: () -> Unit,
    onRetrySource: (UnifiedSource) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (state.isSearching) "正在同时搜索三个来源…" else "三源搜索 · 共 ${state.resultCount} 条结果",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                if (!state.isSearching) {
                    TextButton(onClick = onRetryAll) { Text("全部重试") }
                }
            }
        }

        UnifiedSource.entries.forEach { source ->
            val sourceState = stateOf(state, source)
            val style = styleOf(source)
            item(key = "header-${source.name}") {
                SourceSectionHeader(source = source, state = sourceState)
            }
            when {
                sourceState.loading -> item(key = "loading-${source.name}") {
                    SourceLoadingRow(style = style)
                }
                sourceState.error != null -> item(key = "error-${source.name}") {
                    SourceErrorCard(
                        style = style,
                        message = sourceState.error,
                        canOpenBika = source == UnifiedSource.BIKA && !isBikaLoggedIn,
                        canUseWebSearch = source == UnifiedSource.JM || source == UnifiedSource.PIXIV,
                        onRetry = { onRetrySource(source) },
                        onOpenBika = onOpenBika,
                        onOpenWebSearch = { onOpenWebSearch(source, state.searchedQuery ?: query) },
                    )
                }
                sourceState.items.isEmpty() -> item(key = "empty-${source.name}") {
                    SourceEmptyRow(style = style)
                }
                else -> items(items = sourceState.items, key = { "${source.name}-${it.id}" }) { item ->
                    UnifiedResultCard(item = item, onClick = { onOpenResult(item) })
                }
            }
            item(key = "spacer-${source.name}") { Spacer(Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun SourceSectionHeader(source: UnifiedSource, state: SourceSearchState) {
    val style = styleOf(source)
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(style.iconRes),
            contentDescription = style.label,
            modifier = Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = style.label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.width(8.dp))
        when {
            state.loading -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = style.accent,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "搜索中",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            state.error != null -> Text(
                "暂时不可用",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
            else -> Text(
                "找到 ${state.total} 个",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
private fun SourceStatusPill(label: String, iconRes: Int, accent: ComposeColor) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.12f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun UnifiedResultCard(item: UnifiedSearchItem, onClick: () -> Unit) {
    val style = styleOf(item.source)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp,
    ) {
        Row(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .width(74.dp)
                    .height(102.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(style.accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(style.iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(11.dp))
                        .background(style.accent.copy(alpha = 0.01f)),
                )
                if (!item.coverUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = item.coverUrl,
                        contentDescription = item.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f).padding(top = 2.dp, bottom = 2.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = item.author,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(shape = RoundedCornerShape(7.dp), color = style.accent.copy(alpha = 0.14f)) {
                        Text(
                            style.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = style.accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    val secondary = item.category ?: item.mediaKind
                    if (!secondary.isNullOrBlank()) {
                        Text(
                            secondary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = "打开详情 →",
                    style = MaterialTheme.typography.labelSmall,
                    color = style.accent,
                )
            }
        }
    }
}
