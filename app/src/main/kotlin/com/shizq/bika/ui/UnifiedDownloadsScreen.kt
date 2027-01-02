package com.shizq.bika.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shizq.bika.R

@Composable
internal fun UnifiedDownloadsScreen(
    onBack: () -> Unit,
    onOpenOffline: (UnifiedDownloadTask) -> Unit,
) {
    var filterSource by remember { mutableStateOf<UnifiedSource?>(null) }
    val tasks = UnifiedDownloads.tasks
    val selectedFilter = filterSource
    val visible = if (selectedFilter == null) tasks else tasks.filter { it.source == selectedFilter }
    val completed = tasks.count { it.isComplete }
    val subtitle = when {
        tasks.isEmpty() -> "还没有下载"
        selectedFilter == null -> "共 ${tasks.size} 项 · 已完成 $completed 项"
        else -> "${sourceFilterLabel(selectedFilter)} · ${visible.size} 项"
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        UnifiedLocalTopBar(
            title = "本地下载",
            subtitle = subtitle,
            iconRes = R.drawable.ic_arrow_down,
            onBack = onBack,
        )
        if (tasks.isEmpty()) {
            EmptyLocalState(
                title = "还没有下载内容",
                message = "在作品详情页点击「下载」，页面会保存到本机；完成后可在这里离线阅读。",
            )
        } else {
            LocalSourceFilterRow(selected = filterSource, onSelect = { filterSource = it })
            if (visible.isEmpty()) {
                EmptyLocalState(
                    title = "这个来源还没有下载",
                    message = "切换来源筛选，或在作品详情页下载这个来源的内容。",
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(visible, key = { it.key }) { task ->
                        DownloadRow(
                            task = task,
                            onOpenOffline = { onOpenOffline(task) },
                            onDelete = { UnifiedDownloads.delete(task.key) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadRow(
    task: UnifiedDownloadTask,
    onOpenOffline: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .clickable(enabled = task.isComplete, onClick = onOpenOffline),
        shape = RoundedCornerShape(7.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            LocalCover(
                url = task.coverUrl,
                contentDescription = task.title,
                modifier = Modifier.size(width = 62.dp, height = 84.dp),
            )
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    task.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!task.chapterTitle.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        task.chapterTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SourceBadge(task.source)
                    if (!task.mediaKind.isNullOrBlank()) {
                        Spacer(Modifier.width(7.dp))
                        Text(
                            task.mediaKind,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    downloadStatusText(task),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (task.status == UnifiedDownloadStatus.FAILED) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (task.status == UnifiedDownloadStatus.PENDING ||
                    task.status == UnifiedDownloadStatus.DOWNLOADING ||
                    task.status == UnifiedDownloadStatus.PAUSED
                ) {
                    Spacer(Modifier.height(5.dp))
                    LinearProgressIndicator(
                        progress = { task.progress },
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                    )
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when (task.status) {
                        UnifiedDownloadStatus.COMPLETED -> {
                            if (task.isComplete) {
                                TextButton(
                                    onClick = onOpenOffline,
                                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                                ) { Text("离线阅读") }
                            }
                        }
                        UnifiedDownloadStatus.FAILED -> {
                            TextButton(
                                onClick = { UnifiedDownloads.retry(task.key) },
                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                            ) { Text("重试") }
                        }
                        UnifiedDownloadStatus.PAUSED -> {
                            TextButton(
                                onClick = { UnifiedDownloads.retry(task.key) },
                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                            ) { Text("继续") }
                            TextButton(
                                onClick = { UnifiedDownloads.cancel(task.key) },
                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                            ) { Text("取消") }
                        }
                        UnifiedDownloadStatus.PENDING -> {
                            TextButton(
                                onClick = { UnifiedDownloads.prioritize(task.key) },
                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                            ) { Text("优先") }
                            TextButton(
                                onClick = { UnifiedDownloads.pause(task.key) },
                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                            ) { Text("暂停") }
                            TextButton(
                                onClick = { UnifiedDownloads.cancel(task.key) },
                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                            ) { Text("取消") }
                        }
                        UnifiedDownloadStatus.DOWNLOADING -> {
                            TextButton(
                                onClick = { UnifiedDownloads.pause(task.key) },
                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                            ) { Text("暂停") }
                            TextButton(
                                onClick = { UnifiedDownloads.cancel(task.key) },
                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                            ) { Text("取消") }
                        }
                    }
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = "删除下载 ${task.title}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

private fun downloadStatusText(task: UnifiedDownloadTask): String = when (task.status) {
    UnifiedDownloadStatus.PENDING -> "等待下载"
    UnifiedDownloadStatus.DOWNLOADING -> "下载中 ${task.downloadedPages} / ${task.pages.size}"
    UnifiedDownloadStatus.PAUSED -> "已暂停 · ${task.downloadedPages} / ${task.pages.size}"
    UnifiedDownloadStatus.COMPLETED -> "已完成 · ${task.pages.size} 页"
    UnifiedDownloadStatus.FAILED -> "下载失败：${task.error ?: "未知原因"}"
}
