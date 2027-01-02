package com.shizq.bika.ui

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.shizq.bika.core.datastore.UserPreferencesDataSource
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest

@EntryPoint
@InstallIn(SingletonComponent::class)
interface UnifiedDownloadSettingsEntryPoint {
    fun userPreferences(): UserPreferencesDataSource
}

enum class UnifiedDownloadStatus { PENDING, DOWNLOADING, PAUSED, COMPLETED, FAILED }

data class UnifiedDownloadPage(
    val page: Int,
    val sourceUrl: String,
    val localPath: String? = null,
    val jmAlbumId: String? = null,
    val jmScrambleId: String? = null,
    val referer: String = "",
)

data class UnifiedDownloadRequest(
    val source: UnifiedSource,
    val workId: String,
    val title: String,
    val author: String,
    val coverUrl: String? = null,
    val mediaKind: String? = null,
    val chapterOrder: Int? = null,
    val chapterTitle: String? = null,
    val pages: List<UnifiedDownloadPage>,
) {
    val key: String get() = downloadKey(source, workId, chapterOrder)
}

data class UnifiedDownloadTask(
    val key: String,
    val source: UnifiedSource,
    val workId: String,
    val title: String,
    val author: String,
    val coverUrl: String? = null,
    val mediaKind: String? = null,
    val chapterOrder: Int? = null,
    val chapterTitle: String? = null,
    val createdAt: Long,
    val pages: List<UnifiedDownloadPage>,
    val status: UnifiedDownloadStatus = UnifiedDownloadStatus.PENDING,
    val error: String? = null,
) {
    val downloadedPages: Int get() = pages.count { it.localPath != null }
    val progress: Float
        get() = if (pages.isEmpty()) 0f else downloadedPages.toFloat() / pages.size
    val isComplete: Boolean
        get() = status == UnifiedDownloadStatus.COMPLETED && pages.isNotEmpty() &&
            pages.all { it.localPath != null }
}

internal fun UnifiedDownloadRequest.toTask(now: Long): UnifiedDownloadTask = UnifiedDownloadTask(
    key = key,
    source = source,
    workId = workId,
    title = title.ifBlank { "未命名作品" },
    author = author,
    coverUrl = coverUrl,
    mediaKind = mediaKind,
    chapterOrder = chapterOrder,
    chapterTitle = chapterTitle,
    createdAt = now,
    pages = pages.sortedBy { it.page },
    status = UnifiedDownloadStatus.PENDING,
    error = null,
)

internal fun downloadKey(source: UnifiedSource, workId: String, chapterOrder: Int?): String =
    "${source.name}:$workId" + (chapterOrder?.let { ":$it" } ?: "")

private fun nullableString(obj: JSONObject, key: String): String? =
    if (!obj.has(key) || obj.isNull(key)) null
    else obj.optString(key).trim().takeIf { it.isNotEmpty() }

internal fun encodeDownloadTasks(tasks: List<UnifiedDownloadTask>): String {
    val array = JSONArray()
    tasks.forEach { task ->
        val pages = JSONArray()
        task.pages.forEach { page ->
            val pageObj = JSONObject()
                .put("page", page.page)
                .put("sourceUrl", page.sourceUrl)
                .put("referer", page.referer)
            fun putNullable(key: String, value: Any?) {
                if (value == null || (value is String && value.isBlank())) pageObj.put(key, JSONObject.NULL)
                else pageObj.put(key, value)
            }
            putNullable("localPath", page.localPath)
            putNullable("jmAlbumId", page.jmAlbumId)
            putNullable("jmScrambleId", page.jmScrambleId)
            pages.put(pageObj)
        }
        val obj = JSONObject()
            .put("key", task.key)
            .put("source", task.source.name)
            .put("workId", task.workId)
            .put("title", task.title)
            .put("author", task.author)
            .put("createdAt", task.createdAt)
            .put("status", task.status.name)
            .put("pages", pages)
        fun putNullable(key: String, value: Any?) {
            if (value == null || (value is String && value.isBlank())) obj.put(key, JSONObject.NULL)
            else obj.put(key, value)
        }
        putNullable("coverUrl", task.coverUrl)
        putNullable("mediaKind", task.mediaKind)
        putNullable("chapterOrder", task.chapterOrder)
        putNullable("chapterTitle", task.chapterTitle)
        putNullable("error", task.error)
        array.put(obj)
    }
    return array.toString()
}

internal fun decodeDownloadTasks(raw: String?): List<UnifiedDownloadTask> {
    if (raw.isNullOrBlank()) return emptyList()
    return try {
        val array = JSONArray(raw)
        val result = mutableListOf<UnifiedDownloadTask>()
        for (index in 0 until array.length()) {
            val obj = array.optJSONObject(index) ?: continue
            val source = runCatching { UnifiedSource.valueOf(obj.optString("source")) }.getOrNull()
                ?: continue
            val workId = obj.optString("workId").takeIf { it.isNotBlank() } ?: continue
            val chapterOrder = if (obj.has("chapterOrder") && !obj.isNull("chapterOrder")) {
                obj.optInt("chapterOrder").takeIf { it >= 0 }
            } else {
                null
            }
            val key = obj.optString("key").takeIf { it.isNotBlank() }
                ?: downloadKey(source, workId, chapterOrder)
            val pagesArray = obj.optJSONArray("pages") ?: continue
            val pages = mutableListOf<UnifiedDownloadPage>()
            for (pageIndex in 0 until pagesArray.length()) {
                val pageObj = pagesArray.optJSONObject(pageIndex) ?: continue
                val sourceUrl = pageObj.optString("sourceUrl").trim()
                if (sourceUrl.isEmpty()) continue
                pages += UnifiedDownloadPage(
                    page = pageObj.optInt("page", pages.size + 1).coerceAtLeast(1),
                    sourceUrl = sourceUrl,
                    localPath = nullableString(pageObj, "localPath"),
                    jmAlbumId = nullableString(pageObj, "jmAlbumId"),
                    jmScrambleId = nullableString(pageObj, "jmScrambleId"),
                    referer = pageObj.optString("referer", ""),
                )
            }
            if (pages.isEmpty()) continue
            result += UnifiedDownloadTask(
                key = key,
                source = source,
                workId = workId,
                title = obj.optString("title", "未命名作品").ifBlank { "未命名作品" },
                author = obj.optString("author", ""),
                coverUrl = nullableString(obj, "coverUrl"),
                mediaKind = nullableString(obj, "mediaKind"),
                chapterOrder = chapterOrder,
                chapterTitle = nullableString(obj, "chapterTitle"),
                createdAt = obj.optLong("createdAt", 0L),
                pages = pages.sortedBy { it.page },
                status = runCatching {
                    UnifiedDownloadStatus.valueOf(obj.optString("status", "PENDING"))
                }.getOrDefault(UnifiedDownloadStatus.PENDING),
                error = nullableString(obj, "error"),
            )
        }
        result.sortedByDescending { it.createdAt }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun sha256(value: String): String =
    MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> (byte.toInt() and 0xff).toString(16).padStart(2, '0') }

private fun downloadDirectory(context: Context, key: String): File =
    File(context.filesDir, "unified_downloads/${sha256(key)}")

/**
 * Local-first downloader for unified search details. Files are stored in the
 * app-private `files/unified_downloads` directory; only metadata is persisted,
 * and a task is completed only after every page has a local file.
 *
 * Downloads continue while the app process is alive. If Android kills the
 * process, pending tasks are resumed when the app starts again.
 */
object UnifiedDownloads {
    private const val PREFS = "unified_local_downloads"
    private const val KEY_TASKS = "tasks"

    @Volatile
    private var prefs: SharedPreferences? = null
    @Volatile
    private var appContext: Context? = null
    @Volatile
    private var scope: CoroutineScope? = null

    private val activeJobs = mutableMapOf<String, Job>()
    private val waitQueue = ArrayDeque<String>()
    private var activeCount = 0
    @Volatile
    private var maxConcurrent = 3
    @Volatile
    private var wifiOnly = false
    var tasks by mutableStateOf<List<UnifiedDownloadTask>>(emptyList())
        private set

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val application = context.applicationContext
            appContext = application
            prefs = application.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            val restored = decodeDownloadTasks(prefs?.getString(KEY_TASKS, null)).map { task ->
                val pages = task.pages.map { page ->
                    if (page.localPath != null && !File(page.localPath).isFile) page.copy(localPath = null)
                    else page
                }
                val interrupted = task.status == UnifiedDownloadStatus.PENDING ||
                    task.status == UnifiedDownloadStatus.DOWNLOADING
                when {
                    task.status == UnifiedDownloadStatus.COMPLETED && pages.any { it.localPath == null } ->
                        task.copy(
                            pages = pages,
                            status = UnifiedDownloadStatus.FAILED,
                            error = "部分离线文件丢失，可重新下载",
                        )
                    interrupted -> task.copy(
                        pages = pages,
                        status = UnifiedDownloadStatus.PENDING,
                        error = null,
                    )
                    else -> task.copy(pages = pages)
                }
            }
            tasks = restored
            persist()
            observeDownloadSettings(application)
            restored.filter { it.status == UnifiedDownloadStatus.PENDING }
                .forEach { startTask(it.key) }
        }
    }

    @Synchronized
    fun enqueue(request: UnifiedDownloadRequest): Boolean {
        if (request.pages.isEmpty() || scope == null) return false
        if (tasks.any { it.key == request.key }) return false
        val task = request.toTask(System.currentTimeMillis())
        tasks = listOf(task) + tasks
        persist()
        startTask(task.key)
        return true
    }

    @Synchronized
    fun retry(key: String) {
        val task = tasks.firstOrNull { it.key == key } ?: return
        if (task.status == UnifiedDownloadStatus.COMPLETED ||
            activeJobs.containsKey(key) || waitQueue.contains(key)
        ) return
        tasks = tasks.map {
            if (it.key == key) it.copy(status = UnifiedDownloadStatus.PENDING, error = null) else it
        }
        persist()
        startTask(key)
    }

    /** Moves a waiting task to the front of the queue without preempting active work. */
    @Synchronized
    fun prioritize(key: String) {
        val task = tasks.firstOrNull { it.key == key } ?: return
        if (task.status != UnifiedDownloadStatus.PENDING) return
        tasks = listOf(task) + tasks.filterNot { it.key == key }
        if (waitQueue.remove(key)) waitQueue.addFirst(key)
        persist()
        drainQueue()
    }

    @Synchronized
    fun cancel(key: String) {
        val task = tasks.firstOrNull { it.key == key } ?: return
        if (task.status == UnifiedDownloadStatus.COMPLETED) return
        waitQueue.remove(key)
        activeJobs.remove(key)?.cancel()
        tasks = tasks.map {
            if (it.key == key) it.copy(status = UnifiedDownloadStatus.FAILED, error = "已取消") else it
        }
        persist()
        drainQueue()
    }

    /** Stops the active job but keeps downloaded pages so it can resume later. */
    @Synchronized
    fun pause(key: String) {
        val task = tasks.firstOrNull { it.key == key } ?: return
        if (task.status != UnifiedDownloadStatus.PENDING &&
            task.status != UnifiedDownloadStatus.DOWNLOADING
        ) return
        waitQueue.remove(key)
        tasks = tasks.map {
            if (it.key == key) it.copy(status = UnifiedDownloadStatus.PAUSED, error = null) else it
        }
        activeJobs.remove(key)?.cancel()
        persist()
        drainQueue()
    }

    @Synchronized
    fun delete(key: String) {
        val context = appContext ?: return
        waitQueue.remove(key)
        activeJobs.remove(key)?.cancel()
        tasks = tasks.filterNot { it.key == key }
        persist()
        val directory = downloadDirectory(context, key)
        scope?.launch(Dispatchers.IO) { runCatching { directory.deleteRecursively() } }
        drainQueue()
    }

    private fun persist() {
        prefs?.edit()?.putString(KEY_TASKS, encodeDownloadTasks(tasks))?.apply()
    }

    private fun observeDownloadSettings(application: Context) {
        val app = application as? Application ?: return
        val flow = runCatching {
            EntryPointAccessors.fromApplication(
                app,
                UnifiedDownloadSettingsEntryPoint::class.java,
            ).userPreferences().userData
        }.getOrNull() ?: return
        scope?.launch {
            flow.collect { preferences ->
                maxConcurrent = preferences.download.maxConcurrentDownloads.coerceIn(1, 5)
                wifiOnly = preferences.download.overWifiOnly
                drainQueue()
            }
        }
    }

    private fun networkAllowedForDownload(context: Context): Boolean {
        if (!wifiOnly) return true
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun startTask(key: String) {
        val task = tasks.firstOrNull { it.key == key } ?: return
        if (task.status == UnifiedDownloadStatus.COMPLETED) return
        if (activeJobs.containsKey(key) || waitQueue.contains(key)) return
        waitQueue.addLast(key)
        drainQueue()
    }

    private fun drainQueue() {
        val currentScope = scope ?: return
        val limit = maxConcurrent.coerceAtLeast(1)
        while (activeCount < limit && waitQueue.isNotEmpty()) {
            val key = waitQueue.removeFirst()
            if (activeJobs.containsKey(key)) continue
            val task = tasks.firstOrNull { it.key == key } ?: continue
            if (task.status == UnifiedDownloadStatus.COMPLETED) continue
            activeCount++
            val job = currentScope.launch(start = CoroutineStart.LAZY) {
                val self = coroutineContext[Job]
                try {
                    downloadTask(key)
                } catch (e: CancellationException) {
                    if (activeJobs[key] === self &&
                        tasks.any {
                            it.key == key &&
                                it.status != UnifiedDownloadStatus.COMPLETED &&
                                it.status != UnifiedDownloadStatus.PAUSED
                        }
                    ) {
                        updateTask(key) { it.copy(status = UnifiedDownloadStatus.FAILED, error = "已取消") }
                    }
                    throw e
                } catch (e: Exception) {
                    if (activeJobs[key] === self) {
                        val ctx = appContext
                        val offline = ctx != null && !UnifiedConnectivity.isOnline(ctx)
                        updateTask(key) {
                            it.copy(
                                status = UnifiedDownloadStatus.FAILED,
                                error = if (offline) {
                                    UnifiedConnectivity.OFFLINE_MESSAGE
                                } else {
                                    e.message?.takeIf { message -> message.isNotBlank() }
                                        ?.take(160) ?: "下载失败"
                                },
                            )
                        }
                    }
                } finally {
                    if (activeJobs[key] === self) activeJobs.remove(key)
                    activeCount = (activeCount - 1).coerceAtLeast(0)
                    drainQueue()
                }
            }
            activeJobs[key] = job
            job.start()
        }
    }

    private suspend fun downloadTask(key: String) {
        val context = appContext ?: throw IllegalStateException("下载存储未初始化")
        val task = tasks.firstOrNull { it.key == key } ?: return
        if (!networkAllowedForDownload(context)) {
            throw IOException("仅 Wi‑Fi 下载已开启，请连接 Wi‑Fi 后重试")
        }
        updateTask(key) { it.copy(status = UnifiedDownloadStatus.DOWNLOADING, error = null) }
        val directory = downloadDirectory(context, key)
        withContext(Dispatchers.IO) {
            if (!directory.exists() && !directory.mkdirs()) {
                throw IOException("无法创建下载目录")
            }
        }
        val pages = task.pages
        for ((index, page) in pages.withIndex()) {
            val latest = tasks.firstOrNull { it.key == key } ?: return
            val existingPath = latest.pages.getOrNull(index)?.localPath
            if (existingPath != null && File(existingPath).let { it.isFile && it.length() > 0L }) continue
            val target = File(directory, "page_${(index + 1).toString().padStart(4, '0')}.img")
            val part = File(directory, "${target.name}.part")
            withContext(Dispatchers.IO) {
                val bytes = fetchImageBytes(page)
                if (part.exists()) part.delete()
                part.writeBytes(bytes)
                if (target.exists()) target.delete()
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
            }
            updateTask(key) { current ->
                if (current.pages.size != pages.size) current
                else current.copy(
                    pages = current.pages.mapIndexed { pageIndex, item ->
                        if (pageIndex == index) item.copy(localPath = target.absolutePath) else item
                    },
                    error = null,
                )
            }
        }
        if (tasks.none { it.key == key }) return
        updateTask(key) {
            it.copy(status = UnifiedDownloadStatus.COMPLETED, error = null)
        }
    }

    private fun fetchImageBytes(page: UnifiedDownloadPage): ByteArray {
        return try {
            UnifiedImageFetch.fetch(page.sourceUrl, page.referer)
        } catch (e: IOException) {
            throw IOException("第 ${page.page} 页：${e.message ?: "图片下载失败"}", e)
        }
    }

    private fun updateTask(key: String, transform: (UnifiedDownloadTask) -> UnifiedDownloadTask) {
        tasks = tasks.map { task -> if (task.key == key) transform(task) else task }
        persist()
    }
}
