package com.shizq.bika.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.shizq.bika.R

private val DiscoverBikaAccent = Color(0xFFE9548A)
private val DiscoverJmAccent = Color(0xFFFF8A3D)
private val DiscoverPixivAccent = Color(0xFF0E9BF0)

private data class DiscoverSourceStyle(
    val label: String,
    val iconRes: Int,
    val accent: Color,
)

private fun discoverStyle(source: UnifiedSource): DiscoverSourceStyle = when (source) {
    UnifiedSource.BIKA -> DiscoverSourceStyle("哔咔 BIKA", R.drawable.ic_bika, DiscoverBikaAccent)
    UnifiedSource.JM -> DiscoverSourceStyle("JMComic3", R.drawable.ic_source_jm, DiscoverJmAccent)
    UnifiedSource.PIXIV -> DiscoverSourceStyle("Pixiv Viewer", R.drawable.ic_source_pixiv, DiscoverPixivAccent)
}

private fun discoverHint(source: UnifiedSource, section: DiscoverSection): String = when (source) {
    UnifiedSource.BIKA -> when (section) {
        DiscoverSection.RANKING -> "日榜 · 周榜 · 月榜"
        DiscoverSection.CHANNELS -> "推荐、最近更新、随机与 Bika 频道"
    }
    UnifiedSource.JM -> when (section) {
        DiscoverSection.RANKING -> "周排行 · 月排行 · 总排行"
        DiscoverSection.CHANNELS -> "分类与热门标签"
    }
    UnifiedSource.PIXIV -> when (section) {
        DiscoverSection.RANKING -> "日榜 · 周榜 · 月榜 · 男性向"
        DiscoverSection.CHANNELS -> "热门标签"
    }
}

/**
 * App-level discovery destination. All three sources use the same source tabs,
 * ranking / channel switch and result grid; source-specific data stays behind
 * the ViewModel.
 */
@Composable
fun UnifiedDiscoverScreen(
    isBikaLoggedIn: Boolean,
    onOpenResult: (UnifiedSearchItem) -> Unit,
    onOpenBikaLogin: () -> Unit,
    viewModel: UnifiedDiscoverViewModel = hiltViewModel(),
) {
    val state = viewModel.state
    val sourceState = when (state.source) {
        UnifiedSource.BIKA -> state.bika
        UnifiedSource.JM -> state.jm
        UnifiedSource.PIXIV -> state.pixiv
    }
    val style = discoverStyle(state.source)
    LaunchedEffect(isBikaLoggedIn) { viewModel.ensureLoaded(isBikaLoggedIn) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        DiscoverHeader()
        DiscoverSourceTabs(
            selectedSource = state.source,
            onSelect = viewModel::selectSource,
        )
        DiscoverSectionTabs(
            selectedSection = state.section,
            accent = style.accent,
            onSelect = viewModel::selectSection,
        )
        Text(
            discoverHint(state.source, state.section),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 3.dp),
        )
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            when {
                state.source == UnifiedSource.BIKA && sourceState.needsLogin -> {
                    DiscoverLoginPrompt(onOpenBikaLogin)
                }
                state.section == DiscoverSection.RANKING -> {
                    DiscoverRankingContent(
                        source = state.source,
                        sourceState = sourceState,
                        accent = style.accent,
                        onSelectOption = viewModel::selectRanking,
                        onOpenResult = onOpenResult,
                        onRetry = viewModel::retryCurrent,
                    )
                }
                else -> {
                    DiscoverChannelContent(
                        source = state.source,
                        sourceState = sourceState,
                        accent = style.accent,
                        onSelectOption = viewModel::selectChannel,
                        onOpenResult = onOpenResult,
                        onRetry = viewModel::retryCurrent,
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoverHeader() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 4.dp),
    ) {
        Text(
            "发现",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            "三源统一 · 榜单与频道",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DiscoverSourceTabs(
    selectedSource: UnifiedSource,
    onSelect: (UnifiedSource) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        UnifiedSource.entries.forEach { source ->
            val style = discoverStyle(source)
            val selected = source == selectedSource
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .semantics { this.selected = selected }
                    .clickable { onSelect(source) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(style.iconRes),
                        contentDescription = style.label,
                        modifier = Modifier.size(17.dp).clip(RoundedCornerShape(3.dp)),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        style.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) style.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .width(28.dp)
                        .height(2.dp)
                        .background(
                            if (selected) style.accent else Color.Transparent,
                            RoundedCornerShape(1.dp),
                        ),
                )
            }
        }
    }
}

@Composable
private fun DiscoverSectionTabs(
    selectedSection: DiscoverSection,
    accent: Color,
    onSelect: (DiscoverSection) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        DiscoverSection.entries.forEach { section ->
            val selected = section == selectedSection
            Column(
                modifier = Modifier
                    .semantics { this.selected = selected }
                    .clickable { onSelect(section) }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                Text(
                    section.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .width(20.dp)
                        .height(2.dp)
                        .background(
                            if (selected) accent else Color.Transparent,
                            RoundedCornerShape(1.dp),
                        ),
                )
            }
        }
    }
}

@Composable
private fun DiscoverRankingContent(
    source: UnifiedSource,
    sourceState: DiscoverSourceUiState,
    accent: Color,
    onSelectOption: (String) -> Unit,
    onOpenResult: (UnifiedSearchItem) -> Unit,
    onRetry: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        DiscoverOptionRow(
            rowKey = "$source-ranking-options",
            options = sourceState.rankingOptions,
            selectedId = sourceState.selectedRankingId,
            accent = accent,
            onSelect = onSelectOption,
        )
        when {
            sourceState.rankingError != null -> {
                DiscoverMessage(
                    message = sourceState.rankingError,
                    actionLabel = "重试",
                    onAction = onRetry,
                )
            }
            sourceState.rankingLoading || !sourceState.rankingLoaded -> {
                DiscoverMessage(message = "正在加载榜单…", loading = true)
            }
            sourceState.rankingItems.isEmpty() -> {
                DiscoverMessage(message = "这个榜单暂时没有内容")
            }
            else -> {
                DiscoverGrid(
                    items = sourceState.rankingItems,
                    gridKey = "$source-ranking-${sourceState.selectedRankingId}",
                    onOpenResult = onOpenResult,
                )
            }
        }
    }
}

@Composable
private fun DiscoverChannelContent(
    source: UnifiedSource,
    sourceState: DiscoverSourceUiState,
    accent: Color,
    onSelectOption: (String) -> Unit,
    onOpenResult: (UnifiedSearchItem) -> Unit,
    onRetry: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (sourceState.channelOptions.isNotEmpty()) {
            DiscoverOptionRow(
                rowKey = "$source-channel-options",
                options = sourceState.channelOptions,
                selectedId = sourceState.selectedChannelId,
                accent = accent,
                onSelect = onSelectOption,
            )
        }
        if (sourceState.channelConfigError != null && sourceState.channelOptions.isNotEmpty()) {
            Text(
                sourceState.channelConfigError,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 3.dp),
            )
        }
        when {
            sourceState.channelError != null -> {
                DiscoverMessage(
                    message = sourceState.channelError,
                    actionLabel = "重试",
                    onAction = onRetry,
                )
            }
            sourceState.channelConfigLoading && sourceState.channelOptions.isEmpty() -> {
                DiscoverMessage(message = "正在加载频道…", loading = true)
            }
            sourceState.channelLoading || !sourceState.channelLoaded -> {
                DiscoverMessage(message = "正在加载频道内容…", loading = true)
            }
            sourceState.channelOptions.isEmpty() -> {
                DiscoverMessage(message = "暂无可选频道")
            }
            sourceState.channelItems.isEmpty() -> {
                DiscoverMessage(message = "这个频道暂时没有内容")
            }
            else -> {
                DiscoverGrid(
                    items = sourceState.channelItems,
                    gridKey = "$source-channel-${sourceState.selectedChannelId}",
                    onOpenResult = onOpenResult,
                )
            }
        }
    }
}

@Composable
private fun DiscoverOptionRow(
    rowKey: String,
    options: List<DiscoverOption>,
    selectedId: String?,
    accent: Color,
    onSelect: (String) -> Unit,
) {
    key(rowKey) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { option ->
                val selected = option.id == selectedId
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { onSelect(option.id) },
                    shape = RoundedCornerShape(4.dp),
                    color = if (selected) accent.copy(alpha = 0.14f)
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Text(
                        option.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoverGrid(
    items: List<UnifiedSearchItem>,
    gridKey: String,
    onOpenResult: (UnifiedSearchItem) -> Unit,
) {
    key(gridKey) {
        val gridState = rememberLazyGridState()
        LazyVerticalGrid(
            columns = GridCells.Adaptive(148.dp),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(
                items = items.distinctBy { it.source to it.id },
                key = { index, item -> "${item.source.name}-${item.id}-$index" },
            ) { _, item ->
                UnifiedResultCard(item = item, onClick = { onOpenResult(item) })
            }
        }
    }
}

@Composable
private fun DiscoverMessage(
    message: String,
    loading: Boolean = false,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(10.dp))
            }
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) {
                    Text(actionLabel, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun DiscoverLoginPrompt(onOpenBikaLogin: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(R.drawable.ic_bika),
                contentDescription = null,
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(8.dp)),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "登录哔咔后查看榜单与频道",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Bika 的日/周/月榜、推荐和频道内容需要账号登录；JM 与 Pixiv 不受影响。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onOpenBikaLogin) {
                Text("去登录")
            }
        }
    }
}
