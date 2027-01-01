package com.shizq.bika.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun UnifiedOfflineReaderScreen(
    task: UnifiedDownloadTask,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val pages = remember(task.key, task.pages) {
        task.pages
            .filter { !it.localPath.isNullOrBlank() }
            .sortedBy { it.page }
            .map { page ->
                MangaPage(
                    page = page.page,
                    url = page.sourceUrl,
                    jmAlbumId = page.jmAlbumId,
                    jmScrambleId = page.jmScrambleId,
                    imageReferer = page.referer,
                    localPath = page.localPath,
                )
            }
    }
    if (pages.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("没有可读取的离线页面", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onBack) { Text("返回下载列表") }
        }
        return
    }
    val title = listOfNotNull(task.title, task.chapterTitle)
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(" · ")
    val sourceLabel = when (task.source) {
        UnifiedSource.BIKA -> "哔咔 BIKA"
        UnifiedSource.JM -> "JMComic3"
        UnifiedSource.PIXIV -> "Pixiv Viewer"
    }
    UnifiedMangaReader(
        title = title.ifBlank { "离线阅读" },
        pages = pages,
        progressKey = "offline:${task.key}",
        onBack = onBack,
        sourceLabelOverride = "$sourceLabel · 离线",
    )
}
