package com.shizq.bika.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shizq.bika.core.database.model.DownloadStatus
import com.shizq.bika.core.download.domain.DeleteDownloadTaskResult
import com.shizq.bika.core.download.domain.DeleteDownloadTaskUseCase
import com.shizq.bika.core.download.model.DownloadTask
import com.shizq.bika.core.download.repository.DownloadTaskRepository
import com.shizq.bika.core.download.storage.LocalComicStorage
import com.shizq.bika.core.network.image.ImageCacheManager
import dagger.hilt.android.lifecycle.HiltViewModel
import jakarta.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class BikaStorageItem(
    val taskId: String,
    val comicTitle: String,
    val episodeTitle: String,
    val status: String,
    val progress: String,
    val sizeBytes: Long,
)

data class UnifiedStorageItem(
    val key: String,
    val source: UnifiedSource,
    val title: String,
    val chapter: String?,
    val status: String,
    val progress: String,
    val sizeBytes: Long,
)

data class UnifiedStorageUiState(
    val loading: Boolean = true,
    val busy: Boolean = false,
    val coilCacheBytes: Long = 0L,
    val bikaItems: List<BikaStorageItem> = emptyList(),
    val unifiedItems: List<UnifiedStorageItem> = emptyList(),
    val message: String? = null,
) {
    val bikaBytes: Long get() = bikaItems.sumOf { it.sizeBytes }
    val unifiedBytes: Long get() = unifiedItems.sumOf { it.sizeBytes }
    val downloadsBytes: Long get() = bikaBytes + unifiedBytes
    val totalBytes: Long get() = coilCacheBytes + downloadsBytes
    val downloadCount: Int get() = bikaItems.size + unifiedItems.size
}

internal fun fileTreeSize(file: File?): Long {
    if (file == null || !file.exists()) return 0L
    if (file.isFile) return file.length()
    return file.listFiles()?.sumOf { fileTreeSize(it) } ?: 0L
}

internal fun unifiedDownloadSize(task: UnifiedDownloadTask): Long =
    task.pages.mapNotNull { page -> page.localPath?.takeIf { it.isNotBlank() }?.let(::File) }
        .sumOf { fileTreeSize(it) }

internal fun formatStorageSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIndex = 0
    while (value >= 1024.0 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex++
    }
    return if (unitIndex == 0) {
        "${bytes} B"
    } else {
        String.format(Locale.US, "%.1f %s", value, units[unitIndex])
    }
}

private fun DownloadTask.storageStatus(): String = when (status) {
    DownloadStatus.PENDING -> "等待中"
    DownloadStatus.WAITING_FOR_NETWORK -> "等待 Wi-Fi"
    DownloadStatus.DOWNLOADING -> "下载中"
    DownloadStatus.PAUSED -> "已暂停"
    DownloadStatus.COMPLETED -> "已完成"
    DownloadStatus.FAILED -> "下载失败"
    DownloadStatus.CANCELED -> "已取消"
}

private fun DownloadTask.storageProgress(): String = when (status) {
    DownloadStatus.COMPLETED -> if (totalPages > 0) "已完成 · $totalPages 页" else "已完成"
    DownloadStatus.DOWNLOADING ->
        if (totalPages > 0) "下载中 $downloadedPages / $totalPages" else "下载中"
    else -> storageStatus()
}

private fun UnifiedDownloadTask.storageStatus(): String = when (status) {
    UnifiedDownloadStatus.PENDING -> "等待中"
    UnifiedDownloadStatus.DOWNLOADING -> "下载中"
    UnifiedDownloadStatus.PAUSED -> "已暂停"
    UnifiedDownloadStatus.COMPLETED -> "已完成"
    UnifiedDownloadStatus.FAILED -> "下载失败"
}

private fun UnifiedDownloadTask.storageProgress(): String = when (status) {
    UnifiedDownloadStatus.COMPLETED -> "已完成 · $downloadedPages / ${pages.size} 页"
    UnifiedDownloadStatus.DOWNLOADING -> "下载中 $downloadedPages / ${pages.size}"
    else -> storageStatus()
}

@HiltViewModel
class UnifiedStorageViewModel @Inject constructor(
    private val downloadTaskRepository: DownloadTaskRepository,
    private val deleteDownloadTaskUseCase: DeleteDownloadTaskUseCase,
    private val imageCacheManager: ImageCacheManager,
    private val localComicStorage: LocalComicStorage,
) : ViewModel() {
    var state by mutableStateOf(UnifiedStorageUiState())
        private set

    private var bikaItems: List<BikaStorageItem> = emptyList()
    private var unifiedItems: List<UnifiedStorageItem> = emptyList()
    private var cacheBytes: Long = 0L

    init {
        viewModelScope.launch {
            downloadTaskRepository.observeAllTasks()
                .map { tasks -> tasks.map(::toBikaItem) }
                .flowOn(Dispatchers.IO)
                .collect { items ->
                    bikaItems = items
                    publish()
                }
        }
        viewModelScope.launch {
            snapshotFlow { UnifiedDownloads.tasks }
                .map { tasks ->
                    withContext(Dispatchers.IO) { tasks.map(::toUnifiedItem) }
                }
                .collect { items ->
                    unifiedItems = items
                    publish()
                }
        }
        refreshCacheSize()
    }

    private fun publish() {
        state = state.copy(
            loading = false,
            coilCacheBytes = cacheBytes,
            bikaItems = bikaItems,
            unifiedItems = unifiedItems,
        )
    }

    private fun toBikaItem(task: DownloadTask): BikaStorageItem {
        val directory = task.localPath.trim().takeIf { it.isNotEmpty() }?.let(::File)
            ?: runCatching {
                localComicStorage.resolveEpisodeDir(task.comicId, task.episodeOrder)
            }.getOrNull()
        return BikaStorageItem(
            taskId = task.id,
            comicTitle = task.comicTitle.ifBlank { "未命名作品" },
            episodeTitle = task.episodeTitle.ifBlank { "第 ${task.episodeOrder} 话" },
            status = task.storageStatus(),
            progress = task.storageProgress(),
            sizeBytes = fileTreeSize(directory),
        )
    }

    private fun toUnifiedItem(task: UnifiedDownloadTask): UnifiedStorageItem =
        UnifiedStorageItem(
            key = task.key,
            source = task.source,
            title = task.title.ifBlank { "未命名作品" },
            chapter = task.chapterTitle?.takeIf { it.isNotBlank() },
            status = task.storageStatus(),
            progress = task.storageProgress(),
            sizeBytes = unifiedDownloadSize(task),
        )

    fun refreshCacheSize() {
        viewModelScope.launch {
            cacheBytes = runCatching { imageCacheManager.diskCacheSize() }.getOrDefault(0L)
            publish()
        }
    }

    fun clearImageCache() {
        if (state.busy) return
        viewModelScope.launch {
            state = state.copy(busy = true, message = null)
            val result = runCatching { imageCacheManager.clear() }
            cacheBytes = runCatching { imageCacheManager.diskCacheSize() }
                .getOrElse { cacheBytes }
            publish()
            state = state.copy(
                busy = false,
                message = if (result.isSuccess) "图片缓存已清理" else "图片缓存清理失败，请稍后重试",
            )
        }
    }

    fun deleteBika(taskId: String) {
        if (state.busy) return
        viewModelScope.launch {
            state = state.copy(busy = true, message = null)
            val result = runCatching { deleteDownloadTaskUseCase(taskId) }
                .getOrElse { error ->
                    DeleteDownloadTaskResult.Failed(
                        DeleteDownloadTaskResult.Failed.Reason.FILE_DELETE_FAILED,
                        error.message ?: "删除失败",
                    )
                }
            state = state.copy(
                busy = false,
                message = when (result) {
                    DeleteDownloadTaskResult.Deleted -> "Bika 下载已删除"
                    DeleteDownloadTaskResult.NotFound -> "任务已不存在"
                    is DeleteDownloadTaskResult.Failed -> result.message.ifBlank { "删除失败，请稍后重试" }
                },
            )
        }
    }

    fun deleteAllBika() {
        if (state.busy) return
        viewModelScope.launch {
            val targets = bikaItems
            if (targets.isEmpty()) return@launch
            state = state.copy(busy = true, message = null)
            var deleted = 0
            var failed = 0
            targets.forEach { item ->
                when (runCatching { deleteDownloadTaskUseCase(item.taskId) }.getOrNull()) {
                    DeleteDownloadTaskResult.Deleted -> deleted++
                    else -> failed++
                }
            }
            state = state.copy(
                busy = false,
                message = if (failed == 0) {
                    "已删除 $deleted 个 Bika 下载"
                } else {
                    "已删除 $deleted 个 Bika 下载，$failed 个未能删除"
                },
            )
        }
    }

    fun deleteUnified(key: String) {
        if (state.busy) return
        UnifiedDownloads.delete(key)
        state = state.copy(message = "统一下载已删除")
    }

    fun deleteAllUnified() {
        if (state.busy) return
        val targets = unifiedItems
        if (targets.isEmpty()) return
        targets.forEach { UnifiedDownloads.delete(it.key) }
        state = state.copy(message = "已清理 ${targets.size} 个统一下载")
    }

    fun clearMessage() {
        if (state.message != null) state = state.copy(message = null)
    }
}

private sealed interface StorageConfirmation {
    data object ClearImageCache : StorageConfirmation
    data class DeleteBika(val taskId: String, val title: String) : StorageConfirmation
    data class DeleteUnified(val key: String, val title: String) : StorageConfirmation
    data class DeleteAllBika(val count: Int) : StorageConfirmation
    data class DeleteAllUnified(val count: Int) : StorageConfirmation
}

private data class ConfirmCopy(
    val title: String,
    val message: String,
    val confirmLabel: String,
)

private fun confirmationCopy(confirmation: StorageConfirmation): ConfirmCopy = when (confirmation) {
    StorageConfirmation.ClearImageCache -> ConfirmCopy(
        title = "清理图片缓存？",
        message = "将清空三源共用的图片缓存，下次看图会重新加载。收藏和离线下载不会受到影响。",
        confirmLabel = "清理缓存",
    )
    is StorageConfirmation.DeleteBika -> ConfirmCopy(
        title = "删除 Bika 下载？",
        message = "将删除「${confirmation.title}」的本地文件和下载记录。收藏不会受到影响。",
        confirmLabel = "删除",
    )
    is StorageConfirmation.DeleteUnified -> ConfirmCopy(
        title = "删除统一下载？",
        message = "将删除「${confirmation.title}」的本地文件和下载记录。收藏不会受到影响。",
        confirmLabel = "删除",
    )
    is StorageConfirmation.DeleteAllBika -> ConfirmCopy(
        title = "清理全部 Bika 下载？",
        message = "将删除 ${confirmation.count} 个 Bika 原生下载任务及其本地文件。收藏和统一下载不会受到影响。",
        confirmLabel = "清理全部",
    )
    is StorageConfirmation.DeleteAllUnified -> ConfirmCopy(
        title = "清理全部统一下载？",
        message = "将删除 ${confirmation.count} 个统一下载任务及其本地文件，包括进行中的任务。收藏和 Bika 原生下载不会受到影响。",
        confirmLabel = "清理全部",
    )
}

@Composable
fun UnifiedStorageScreen(
    onBack: () -> Unit,
    viewModel: UnifiedStorageViewModel = hiltViewModel(),
) {
    val state = viewModel.state
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var confirmation by remember { mutableStateOf<StorageConfirmation?>(null) }
    var pendingImport by remember { mutableStateOf<UnifiedBackup.Plan?>(null) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        val json = UnifiedBackup.export()
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(json.toByteArray(Charsets.UTF_8))
                        } ?: error("无法打开写入目标")
                    }
                }
                Toast.makeText(
                    context,
                    if (result.isSuccess) "备份已导出" else "导出失败：${result.exceptionOrNull()?.message ?: "未知错误"}",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }
    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        val text = context.contentResolver.openInputStream(uri)
                            ?.bufferedReader(Charsets.UTF_8)
                            ?.use { it.readText() }
                            ?: error("无法读取备份文件")
                        UnifiedBackup.parse(text)
                    }
                }
                result.fold(
                    onSuccess = { pendingImport = it },
                    onFailure = { Toast.makeText(context, "读取失败：${it.message ?: "未知错误"}", Toast.LENGTH_LONG).show() },
                )
            }
        }
    }

    LaunchedEffect(state.message) {
        state.message?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        topBar = { SettingsTopBar("存储与缓存", onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.busy) {
                item("storage-progress") {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
            item("storage-overview") {
                StorageOverview(state)
            }
            item("storage-cache-header") {
                StorageSectionTitle(
                    title = "图片缓存",
                    subtitle = "Coil · Bika、JM、Pixiv 三源共用",
                )
            }
            item("storage-cache") {
                StorageCacheCard(
                    bytes = state.coilCacheBytes,
                    enabled = !state.busy,
                    onClear = { confirmation = StorageConfirmation.ClearImageCache },
                )
            }
            item("storage-bika-header") {
                StorageSectionTitle(
                    title = "Bika 原生下载",
                    subtitle = "${state.bikaItems.size} 项 · ${formatStorageSize(state.bikaBytes)}",
                    actionLabel = if (state.bikaItems.isNotEmpty()) "清理全部" else null,
                    actionEnabled = !state.busy,
                    onAction = {
                        confirmation = StorageConfirmation.DeleteAllBika(state.bikaItems.size)
                    },
                )
            }
            if (state.bikaItems.isEmpty()) {
                item("storage-bika-empty") {
                    StorageEmptyCard("还没有 Bika 原生下载")
                }
            } else {
                items(
                    count = state.bikaItems.size,
                    key = { index -> "bika-${state.bikaItems[index].taskId}" },
                ) { index ->
                    val item = state.bikaItems[index]
                    StorageTaskCard(
                        badge = "BIKA",
                        badgeColor = Color(0xFFE9548A),
                        title = item.comicTitle,
                        subtitle = item.episodeTitle,
                        progress = item.progress,
                        size = formatStorageSize(item.sizeBytes),
                        enabled = !state.busy,
                        onDelete = {
                            confirmation = StorageConfirmation.DeleteBika(
                                taskId = item.taskId,
                                title = item.comicTitle,
                            )
                        },
                    )
                }
            }
            item("storage-unified-header") {
                StorageSectionTitle(
                    title = "统一下载",
                    subtitle = "${state.unifiedItems.size} 项 · ${formatStorageSize(state.unifiedBytes)}",
                    actionLabel = if (state.unifiedItems.isNotEmpty()) "清理全部" else null,
                    actionEnabled = !state.busy,
                    onAction = {
                        confirmation = StorageConfirmation.DeleteAllUnified(state.unifiedItems.size)
                    },
                )
            }
            if (state.unifiedItems.isEmpty()) {
                item("storage-unified-empty") {
                    StorageEmptyCard("还没有统一下载")
                }
            } else {
                items(
                    count = state.unifiedItems.size,
                    key = { index -> "unified-${state.unifiedItems[index].key}" },
                ) { index ->
                    val item = state.unifiedItems[index]
                    val accent = when (item.source) {
                        UnifiedSource.BIKA -> Color(0xFFE9548A)
                        UnifiedSource.JM -> Color(0xFFFF8A3D)
                        UnifiedSource.PIXIV -> Color(0xFF0E9BF0)
                    }
                    StorageTaskCard(
                        badge = when (item.source) {
                            UnifiedSource.BIKA -> "BIKA"
                            UnifiedSource.JM -> "JM"
                            UnifiedSource.PIXIV -> "Pixiv"
                        },
                        badgeColor = accent,
                        title = item.title,
                        subtitle = item.chapter,
                        progress = item.progress,
                        size = formatStorageSize(item.sizeBytes),
                        enabled = !state.busy,
                        onDelete = {
                            confirmation = StorageConfirmation.DeleteUnified(
                                key = item.key,
                                title = item.title,
                            )
                        },
                    )
                }
            }
            item("storage-backup-header") {
                StorageSectionTitle(
                    title = "本地备份",
                    subtitle = "收藏、历史、保存搜索与阅读设置",
                )
            }
            item("storage-backup") {
                StorageBackupCard(
                    enabled = !state.busy,
                    onExport = { exportBackupLauncher.launch("sanyuanse-backup.json") },
                    onImport = { importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                )
            }
        }
    }

    confirmation?.let { pending ->
        val copy = confirmationCopy(pending)
        AlertDialog(
            onDismissRequest = { if (!state.busy) confirmation = null },
            title = { Text(copy.title) },
            text = { Text(copy.message) },
            confirmButton = {
                TextButton(
                    enabled = !state.busy,
                    onClick = {
                        confirmation = null
                        when (pending) {
                            StorageConfirmation.ClearImageCache -> viewModel.clearImageCache()
                            is StorageConfirmation.DeleteBika -> viewModel.deleteBika(pending.taskId)
                            is StorageConfirmation.DeleteUnified -> viewModel.deleteUnified(pending.key)
                            is StorageConfirmation.DeleteAllBika -> viewModel.deleteAllBika()
                            is StorageConfirmation.DeleteAllUnified -> viewModel.deleteAllUnified()
                        }
                    },
                ) {
                    Text(copy.confirmLabel, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !state.busy,
                    onClick = { confirmation = null },
                ) {
                    Text("取消")
                }
            },
        )
    }

    pendingImport?.let { plan ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("恢复本地备份？") },
            text = {
                Text(
                    "${plan.summary}\n将覆盖本机收藏、历史、保存搜索和阅读设置；账号登录状态与已下载图片不受影响。",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingImport = null
                        val result = runCatching { UnifiedBackup.apply(plan) }
                        Toast.makeText(
                            context,
                            result.fold({ it }, { "恢复失败：${it.message ?: "未知错误"}" }),
                            Toast.LENGTH_LONG,
                        ).show()
                    },
                ) { Text("恢复") }
            },
            dismissButton = {
                TextButton(onClick = { pendingImport = null }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun StorageBackupCard(
    enabled: Boolean,
    onExport: () -> Unit,
    onImport: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                "导出收藏、历史、保存搜索和阅读设置（不含账号与已下载图片）。导入前会先预览并确认。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onExport, enabled = enabled) { Text("导出备份") }
                OutlinedButton(onClick = onImport, enabled = enabled) { Text("导入备份") }
            }
        }
    }
}

@Composable
private fun StorageOverview(state: UnifiedStorageUiState) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "空间概览",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "共 ${state.downloadCount} 项下载 · 缓存与离线内容",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    formatStorageSize(state.totalBytes),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StorageMetric(
                    label = "图片缓存",
                    value = formatStorageSize(state.coilCacheBytes),
                    modifier = Modifier.weight(1f),
                )
                StorageMetric(
                    label = "Bika 下载",
                    value = formatStorageSize(state.bikaBytes),
                    modifier = Modifier.weight(1f),
                )
                StorageMetric(
                    label = "统一下载",
                    value = formatStorageSize(state.unifiedBytes),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun StorageMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun StorageSectionTitle(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    actionEnabled: Boolean = true,
    onAction: () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (actionLabel != null) {
            TextButton(enabled = actionEnabled, onClick = onAction) {
                Text(actionLabel, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun StorageCacheCard(
    bytes: Long,
    enabled: Boolean,
    onClear: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    formatStorageSize(bytes),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "不影响收藏和离线下载",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(10.dp))
            OutlinedButton(enabled = enabled, onClick = onClear) {
                Text("清理")
            }
        }
    }
}

@Composable
private fun StorageEmptyCard(text: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(14.dp),
        )
    }
}

@Composable
private fun StorageTaskCard(
    badge: String,
    badgeColor: Color,
    title: String,
    subtitle: String?,
    progress: String,
    size: String,
    enabled: Boolean,
    onDelete: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = badgeColor.copy(alpha = 0.15f),
                    ) {
                        Text(
                            badge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Text(
                    "$progress · $size",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            TextButton(enabled = enabled, onClick = onDelete) {
                Text("删除")
            }
        }
    }
}
