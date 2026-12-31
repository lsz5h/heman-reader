package com.shizq.bika.ui

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** User-visible Sanyuanse version; the upstream versionName stays 1.11.28 for package compatibility. */
const val SANYUANSE_VERSION = "v0.13.0-beta.1"

const val SANYUANSE_GITHUB_RELEASES_URL = "https://github.com/lsz5h/sanyuanse/releases"

private const val GITHUB_RELEASES_API =
    "https://api.github.com/repos/lsz5h/sanyuanse/releases?per_page=50"

internal enum class UnifiedReleaseStage(val rank: Int) {
    ALPHA(0),
    BETA(1),
    RC(2),
    STABLE(3),
}

internal data class UnifiedSemver(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val stage: UnifiedReleaseStage = UnifiedReleaseStage.STABLE,
    val stageNumber: Int = 0,
) : Comparable<UnifiedSemver> {
    override fun compareTo(other: UnifiedSemver): Int =
        compareValuesBy(
            this,
            other,
            { it.major },
            { it.minor },
            { it.patch },
            { it.stage.rank },
            { it.stageNumber },
        )
}

private val SANYUAN_VERSION_PATTERN = Regex(
    """^v?(\d+)\.(\d+)\.(\d+)(?:-(alpha|beta|rc)(?:\.(\d+))?)?$""",
    RegexOption.IGNORE_CASE,
)

/**
 * Parses release tags such as v0.13.0-beta.1 and 0.13.0. Within the same
 * major.minor.patch, alpha < beta < rc < stable; numbered pre-releases sort
 * numerically, so beta.2 < beta.10 < the final v0.13.0.
 */
internal fun parseSanyuanVersion(raw: String): UnifiedSemver? {
    val match = SANYUAN_VERSION_PATTERN.matchEntire(raw.trim()) ?: return null
    val stage = when (match.groupValues[4].lowercase()) {
        "alpha" -> UnifiedReleaseStage.ALPHA
        "beta" -> UnifiedReleaseStage.BETA
        "rc" -> UnifiedReleaseStage.RC
        else -> UnifiedReleaseStage.STABLE
    }
    return UnifiedSemver(
        major = match.groupValues[1].toIntOrNull() ?: return null,
        minor = match.groupValues[2].toIntOrNull() ?: return null,
        patch = match.groupValues[3].toIntOrNull() ?: return null,
        stage = stage,
        stageNumber = match.groupValues[5].toIntOrNull() ?: 0,
    )
}

data class UnifiedUpdateAsset(
    val name: String,
    val url: String,
    val size: Long,
)

data class UnifiedUpdateRelease(
    val tag: String,
    val title: String,
    val url: String,
    val notes: String,
    val assets: List<UnifiedUpdateAsset>,
)

data class UnifiedUpdateCheck(
    val currentVersion: String,
    val latest: UnifiedUpdateRelease?,
    val updateAvailable: Boolean,
    val asset: UnifiedUpdateAsset?,
    val deviceAbi: String?,
)

/**
 * Tiny GitHub Releases client for the in-app update card. It only reads the
 * public release list — no token, no auto-install, no silent download. The
 * user is sent to GitHub (release page or the matching ABI's APK asset).
 */
internal class GitHubUpdateChecker(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build(),
) {
    suspend fun check(): UnifiedUpdateCheck = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(GITHUB_RELEASES_API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Sanyuanse/$SANYUANSE_VERSION (Android)")
            .get()
            .build()
        val body = http.newCall(request).execute().use { response ->
            val text = response.body.string()
            if (!response.isSuccessful) {
                val detail = apiMessage(text)
                throw IOException("GitHub API 返回 HTTP ${response.code}" + (detail?.let { "：$it" } ?: ""))
            }
            text
        }
        val array = Json.parseToJsonElement(body) as? JsonArray ?: throw IOException("GitHub Release 返回格式异常")
        val releases = array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            if (obj["draft"]?.jsonPrimitive?.contentOrNull == "true") return@mapNotNull null
            val tag = obj["tag_name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val version = parseSanyuanVersion(tag) ?: return@mapNotNull null
            val assets = (obj["assets"] as? JsonArray).orEmpty().mapNotNull { assetElement ->
                val asset = assetElement as? JsonObject ?: return@mapNotNull null
                val name = asset["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val url = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                UnifiedUpdateAsset(
                    name = name,
                    url = url,
                    size = asset["size"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
                )
            }
            version to UnifiedUpdateRelease(
                tag = tag,
                title = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                url = obj["html_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: SANYUANSE_GITHUB_RELEASES_URL,
                notes = obj["body"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                assets = assets,
            )
        }
        val latestPair = releases.maxByOrNull { it.first }
        val current = parseSanyuanVersion(SANYUANSE_VERSION) ?: UnifiedSemver(0, 0, 0)
        val updateAvailable = latestPair != null && latestPair.first > current
        val abi = supportedDeviceAbi()
        val latest = latestPair?.second
        UnifiedUpdateCheck(
            currentVersion = SANYUANSE_VERSION,
            latest = latest,
            updateAvailable = updateAvailable,
            asset = if (updateAvailable && latest != null) selectAsset(latest.assets, abi) else null,
            deviceAbi = abi,
        )
    }

    private fun apiMessage(body: String): String? = runCatching {
        Json.parseToJsonElement(body).jsonObject["message"]?.jsonPrimitive?.contentOrNull
    }.getOrNull()?.takeIf { it.isNotBlank() }?.take(160)

    private fun supportedDeviceAbi(): String? {
        val supported = Build.SUPPORTED_ABIS.orEmpty()
        return supported.firstOrNull { abi ->
            abi == "arm64-v8a" || abi == "armeabi-v7a" || abi == "x86_64"
        }
    }

    private fun selectAsset(assets: List<UnifiedUpdateAsset>, abi: String?): UnifiedUpdateAsset? {
        val apkAssets = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (abi != null) {
            apkAssets.firstOrNull { it.name.endsWith("-$abi.apk", ignoreCase = true) }?.let { return it }
        }
        return apkAssets.firstOrNull { it.name.contains("universal", ignoreCase = true) }
    }
}

@Composable
fun UnifiedUpdateCard() {
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val checker = remember { GitHubUpdateChecker() }
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<UnifiedUpdateCheck?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun open(url: String) {
        runCatching { uriHandler.openUri(url) }
    }

    fun check() {
        if (checking) return
        checking = true
        error = null
        result = null
        scope.launch {
            try {
                result = checker.check()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message?.takeIf { it.isNotBlank() }?.take(180) ?: "无法连接 GitHub，请稍后重试"
            } finally {
                checking = false
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("应用更新", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "当前 $SANYUANSE_VERSION · 检查 GitHub Releases",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = { check() }, enabled = !checking) {
                    if (checking) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        when {
                            checking -> "检查中…"
                            result != null || error != null -> "重新检查"
                            else -> "检查更新"
                        },
                    )
                }
            }

            if (result == null && error == null && !checking) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "从 GitHub Releases 检查新版本；由你在浏览器确认下载，不会自动安装。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            error?.let { message ->
                Spacer(Modifier.height(8.dp))
                Text(
                    "检查更新失败：$message",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { check() }) { Text("重试") }
                    TextButton(onClick = { open(SANYUANSE_GITHUB_RELEASES_URL) }) { Text("在浏览器打开 GitHub Releases") }
                }
            }

            result?.let { checked ->
                val latest = checked.latest
                Spacer(Modifier.height(8.dp))
                if (checked.updateAvailable && latest != null) {
                    Text(
                        "发现新版本 ${latest.tag}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (latest.title.isNotBlank() && latest.title != latest.tag) {
                        Spacer(Modifier.height(2.dp))
                        Text(latest.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val excerpt = releaseNotesExcerpt(latest.notes)
                    if (excerpt.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            excerpt,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "当前 ${checked.currentVersion} → ${latest.tag} · 设备 ABI：${checked.deviceAbi ?: "未知"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { open(latest.url) }) { Text("打开发布页") }
                        checked.asset?.let { asset ->
                            Spacer(Modifier.width(4.dp))
                            TextButton(onClick = { open(asset.url) }) {
                                Text("下载 ${checked.deviceAbi ?: "对应"} APK")
                            }
                        }
                    }
                    if (checked.asset == null) {
                        Text(
                            "这一版没有找到与当前设备架构匹配的 APK 直链，请到发布页手动选择对应文件。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else if (latest != null) {
                    Text(
                        "已是最新版本（${checked.currentVersion}）",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "GitHub 最新：${latest.tag}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { open(latest.url) }) { Text("查看本次 Release") }
                } else {
                    Text(
                        "GitHub 上暂时没有可比较的 Release。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { open(SANYUANSE_GITHUB_RELEASES_URL) }) { Text("打开发布页") }
                }
            }
        }
    }
}

private fun releaseNotesExcerpt(notes: String): String =
    notes.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("```") }
        .take(6)
        .joinToString("\n")
        .take(420)
