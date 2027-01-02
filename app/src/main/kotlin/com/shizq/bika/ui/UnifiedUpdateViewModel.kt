package com.shizq.bika.ui

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import jakarta.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

data class UnifiedUpdateDownloadState(
    val releaseTag: String? = null,
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadedFile: String? = null,
    val waitingForPermission: Boolean = false,
    val installStarted: Boolean = false,
    val error: String? = null,
)

/**
 * In-app GitHub release download and installer bridge for the update card.
 * The download is streamed to the app's external files directory (covered by
 * the existing FileProvider), verified against the GitHub asset size/digest
 * when available, and handed to the system package installer after completion.
 */
@HiltViewModel
class UnifiedUpdateViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
) : ViewModel() {
    var state by mutableStateOf(UnifiedUpdateDownloadState())
        private set

    private var downloadJob: Job? = null
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.MINUTES)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    init {
        UnifiedUpdatePending.read(context)?.let { pending ->
            if (pending.file.exists()) {
                val total = pending.totalBytes.takeIf { it > 0L } ?: pending.file.length()
                state = UnifiedUpdateDownloadState(
                    releaseTag = pending.tag,
                    progress = 1f,
                    downloadedBytes = pending.file.length(),
                    totalBytes = total,
                    downloadedFile = pending.file.absolutePath,
                    waitingForPermission = pending.awaitingPermission && pending.autoInstall,
                    installStarted = !pending.autoInstall && !pending.awaitingPermission,
                )
            }
        }
    }

    fun startDownload(checked: UnifiedUpdateCheck) {
        if (state.downloading) return
        val latest = checked.latest
        val asset = checked.asset
        if (!checked.updateAvailable || latest == null || asset == null) {
            state = UnifiedUpdateDownloadState(error = "这一版没有找到与当前设备匹配的 APK 文件，请到发布页手动选择。")
            return
        }
        if (!isTrustedUpdateAssetUrl(asset.url)) {
            state = UnifiedUpdateDownloadState(
                releaseTag = latest.tag,
                error = "更新包地址不是受信任的 GitHub 下载地址，已拒绝下载。",
            )
            return
        }

        downloadJob = viewModelScope.launch {
            state = UnifiedUpdateDownloadState(
                releaseTag = latest.tag,
                downloading = true,
                totalBytes = asset.size.coerceAtLeast(0L),
            )
            try {
                val file = withContext(Dispatchers.IO) { download(asset, latest.tag) }
                ensureActive()
                val total = if (asset.size > 0) asset.size else file.length()
                UnifiedUpdatePending.recordDownloaded(
                    context = context,
                    tag = latest.tag,
                    file = file,
                    totalBytes = total,
                    awaitingPermission = !UnifiedUpdatePending.canRequestInstall(context),
                )
                state = state.copy(
                    downloading = false,
                    progress = 1f,
                    downloadedBytes = file.length(),
                    totalBytes = total,
                    downloadedFile = file.absolutePath,
                    error = null,
                )
                installDownloaded()
            } catch (e: CancellationException) {
                state = UnifiedUpdateDownloadState()
                throw e
            } catch (e: Exception) {
                state = state.copy(
                    downloading = false,
                    downloadedFile = null,
                    error = networkErrorMessage(
                        online = UnifiedConnectivity.isOnline(context),
                        raw = e.message,
                        fallback = "下载更新包失败，请重试。",
                    ),
                )
            }
        }
    }

    /** Open the installer, or first ask for the Android 8+ unknown-apps permission. */
    fun installDownloaded() {
        val path = state.downloadedFile ?: return
        val file = File(path)
        if (!file.exists()) {
            UnifiedUpdatePending.clear(context)
            state = state.copy(downloadedFile = null, error = "安装包已不存在，请重新下载。")
            return
        }
        state = state.copy(error = null)
        if (!UnifiedUpdatePending.canRequestInstall(context)) {
            UnifiedUpdatePending.markAwaitingPermission(context, true)
            state = state.copy(waitingForPermission = true, installStarted = false)
            if (!UnifiedUpdatePending.openUnknownSourcesSettings(context)) {
                state = state.copy(error = "无法打开“安装未知应用”设置，请手动前往系统设置。")
            }
            return
        }
        UnifiedUpdatePending.markAwaitingPermission(context, false)
        if (UnifiedUpdatePending.launchInstaller(context, file)) {
            UnifiedUpdatePending.markAutoInstallHandled(context)
            state = state.copy(waitingForPermission = false, installStarted = true, error = null)
        } else {
            state = state.copy(
                installStarted = false,
                error = "无法调起系统安装器，请重试。",
            )
        }
    }

    /** Sync the card with the persisted pending-install record after a resume. */
    fun onHostResumed() {
        val pending = UnifiedUpdatePending.read(context) ?: return
        if (state.downloadedFile == pending.file.absolutePath) {
            state = state.copy(
                waitingForPermission = pending.awaitingPermission && pending.autoInstall,
                installStarted = !pending.autoInstall && !pending.awaitingPermission,
            )
        }
    }

    private suspend fun download(asset: UnifiedUpdateAsset, tag: String): File =
        withContext(Dispatchers.IO) {
            val target = targetFile(tag)
            val part = File(target.parentFile, target.name + ".part")
            target.delete()
            part.delete()
            try {
                val request = Request.Builder()
                    .url(asset.url)
                    .header("User-Agent", "Sanyuanse/$SANYUANSE_VERSION (Android)")
                    .header("Accept", "application/octet-stream")
                    .get()
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("下载失败：HTTP ${response.code}")
                    val body = response.body
                    val expected = when {
                        asset.size > 0 -> asset.size
                        body.contentLength() > 0 -> body.contentLength()
                        else -> 0L
                    }
                    withContext(Dispatchers.Main.immediate) {
                        state = state.copy(totalBytes = expected)
                    }
                    body.byteStream().use { input ->
                        part.outputStream().use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var downloaded = 0L
                            var lastPercent = -1
                            var lastReportAt = 0L
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                val percent = if (expected > 0) {
                                    ((downloaded * 100) / expected).toInt().coerceIn(0, 100)
                                } else {
                                    -1
                                }
                                val now = SystemClock.elapsedRealtime()
                                if (percent != lastPercent || now - lastReportAt >= 200L) {
                                    lastPercent = percent
                                    lastReportAt = now
                                    val progress = if (expected > 0) {
                                        (downloaded.toFloat() / expected).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    withContext(Dispatchers.Main.immediate) {
                                        state = state.copy(
                                            progress = progress,
                                            downloadedBytes = downloaded,
                                            totalBytes = expected,
                                        )
                                    }
                                }
                            }
                            output.flush()
                        }
                    }
                }
                if (asset.size > 0 && part.length() != asset.size) {
                    throw IOException("下载文件大小不一致（期望 ${asset.size} 字节，实际 ${part.length()} 字节）")
                }
                verifyDigest(part, asset.digest)
                if (target.exists()) target.delete()
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
                target
            } catch (e: Exception) {
                part.delete()
                throw e
            }
        }

    private fun targetFile(tag: String): File {
        val dir = context.getExternalFilesDir(null) ?: context.cacheDir
        if (!dir.exists()) dir.mkdirs()
        val safeName = tag.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(dir, "sanyuanse-update-$safeName.apk")
    }

    private fun verifyDigest(file: File, digest: String?) {
        val spec = digest?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (spec.isEmpty()) return
        if (!spec.startsWith("sha256:")) return
        val expected = spec.removePrefix("sha256:")
        val actual = sha256Hex(file)
        if (expected.length != 64 || actual != expected) {
            throw IOException("更新包 SHA-256 校验失败，已删除下载文件，请重试。")
        }
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
    }
}
