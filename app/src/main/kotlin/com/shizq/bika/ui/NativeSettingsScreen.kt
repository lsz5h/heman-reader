package com.shizq.bika.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.shizq.bika.R
import com.shizq.bika.core.model.theme.DarkThemeConfig
import com.shizq.bika.feature.settings.impl.DnsSettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun SettingsTopBar(title: String, onBack: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(54.dp)
                .padding(start = 4.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_back),
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
internal fun SettingsSection(title: String, hint: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (!hint.isNullOrBlank()) {
            Text(
                hint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsActionCard(
    title: String,
    subtitle: String,
    badge: String,
    badgeColor: Color,
    onClick: () -> Unit,
    actionText: String = "进入 →",
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    Surface(shape = RoundedCornerShape(7.dp), color = badgeColor.copy(alpha = 0.15f)) {
                        Text(
                            badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                actionText,
                style = MaterialTheme.typography.labelMedium,
                color = badgeColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

/**
 * One visual container for all three sources. Whatever controls a source has,
 * they live inside the same tonal card, accent bar and heading treatment.
 */
@Composable
private fun SourceSettingsCard(
    title: String,
    badge: String,
    subtitle: String,
    accent: Color,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(30.dp)
                        .background(accent, RoundedCornerShape(2.dp)),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(shape = RoundedCornerShape(7.dp), color = accent.copy(alpha = 0.15f)) {
                            Text(
                                badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SourceSettingsLinkRow(
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    actionText: String = "打开",
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        TextButton(onClick = onClick) {
            Text(actionText, color = accent, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun AccentColorPicker() {
    val selected = UnifiedRouting.accentArgb
    val current = ThemeAccentPresets.firstOrNull { it.argb == selected }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ThemeAccentPresets.forEach { preset ->
                val color = Color(preset.argb)
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(color)
                        .clickable { UnifiedRouting.setThemeAccent(preset.argb) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected == preset.argb) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = preset.name,
                            tint = if (color.luminance() > 0.55f) Color.Black else Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "主色：${current?.name ?: "自定义"}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

enum class SettingsCategory(val title: String) {
    MAIN("设置中心"),
    APPEARANCE("外观"),
    CONTENT_PRIVACY("内容与隐私"),
    CACHE_DOWNLOAD("缓存与下载"),
    NETWORK("线路与网络"),
    SOURCES("来源设置"),
    ABOUT_UPDATE("应用与关于"),
}

/**
 * Unified settings hub. The landing page only lists categories; global and
 * source-only controls live on separate pages, so nothing is presented as
 * one endless list of switches.
 */
@Composable
fun NativeSettingsCenter(
    category: SettingsCategory,
    onCategoryChange: (SettingsCategory) -> Unit,
    onBack: () -> Unit,
    onOpenRouting: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenUpdate: () -> Unit,
    onOpenJmSettings: () -> Unit,
    onOpenPixivSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onPixivPrefsChanged: () -> Unit = {},
    prefsViewModel: UnifiedPreferencesViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val global by prefsViewModel.globalSettings.collectAsState()
    val cacheMode = UnifiedRouting.cacheMode
    val update = UnifiedUpdateMonitor.result
    val jmHost = UnifiedRouting.selectedJmHost
    val pixivHost = UnifiedRouting.selectedPixivBase
        ?.let { runCatching { Uri.parse(it).host }.getOrNull() } ?: "自动"
    val themeLabel = when (global.darkThemeConfig) {
        DarkThemeConfig.ON -> "深色"
        DarkThemeConfig.OFF -> "浅色"
        else -> "跟随系统"
    }
    val fontLabel = when {
        global.fontScale < 0.95f -> "小"
        global.fontScale > 1.25f -> "特大"
        global.fontScale > 1.05f -> "大"
        else -> "标准"
    }
    val contentScroll = rememberScrollState()
    LaunchedEffect(category) {
        contentScroll.scrollTo(0)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        SettingsTopBar(category.title, onBack)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(contentScroll)
                .padding(horizontal = 16.dp),
        ) {
            when (category) {
                SettingsCategory.MAIN -> {
                    Text(
                        "按类别进入并修改；全局项三源共用，来源项只影响对应来源。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                    )
                    SettingsSection("通用")
                    SettingsActionCard(
                        title = "外观",
                        subtitle = "主题色、深浅模式、文字大小、返回动画\n当前：$themeLabel · ${fontLabel}字号",
                        badge = "全局",
                        badgeColor = MaterialTheme.colorScheme.primary,
                        onClick = { onCategoryChange(SettingsCategory.APPEARANCE) },
                        actionText = "进入 →",
                    )
                    SettingsActionCard(
                        title = "内容与隐私",
                        subtitle = "防截屏、Bika 屏蔽标签、Pixiv R-18/R-18G/AI/标签/画师过滤",
                        badge = "全局+来源",
                        badgeColor = MaterialTheme.colorScheme.primary,
                        onClick = { onCategoryChange(SettingsCategory.CONTENT_PRIVACY) },
                        actionText = "进入 →",
                    )
                    SettingsActionCard(
                        title = "缓存与下载",
                        subtitle = "全局缓存模式、统一存储与缓存、仅 Wi‑Fi 下载、并发下载\n包含 Coil、Bika 原生下载和统一下载 · 当前：${cacheMode.label}",
                        badge = "全局",
                        badgeColor = MaterialTheme.colorScheme.primary,
                        onClick = { onCategoryChange(SettingsCategory.CACHE_DOWNLOAD) },
                        actionText = "进入 →",
                    )
                    SettingsActionCard(
                        title = "线路与网络",
                        subtitle = "哔咔 BIKA DNS、JMComic3 主机、Pixiv HibiAPI 节点三源同级\n当前 JM：${jmHost ?: "自动"} · Pixiv：$pixivHost",
                        badge = "按来源",
                        badgeColor = MaterialTheme.colorScheme.primary,
                        onClick = { onCategoryChange(SettingsCategory.NETWORK) },
                        actionText = "进入 →",
                    )
                    SettingsSection("来源")
                    SettingsActionCard(
                        title = "来源设置",
                        subtitle = "哔咔 BIKA、JMComic3、Pixiv Viewer",
                        badge = "仅来源",
                        badgeColor = Color(0xFFE9548A),
                        onClick = { onCategoryChange(SettingsCategory.SOURCES) },
                        actionText = "进入 →",
                    )
                    SettingsSection("应用")
                    SettingsActionCard(
                        title = "应用与关于",
                        subtitle = "版本 $SANYUANSE_VERSION、检查更新、更新日志、反馈与支持、开源声明",
                        badge = "应用",
                        badgeColor = MaterialTheme.colorScheme.primary,
                        onClick = { onCategoryChange(SettingsCategory.ABOUT_UPDATE) },
                        actionText = "进入 →",
                    )
                }

                SettingsCategory.APPEARANCE -> {
                    SettingsSection("主题与外观", "全局生效")
                    AccentColorPicker()
                    SettingsChoiceRow(
                        title = "深浅模式",
                        subtitle = "原生界面立即生效；JM 与 Pixiv 网页来源同步写入并保留各自页面位置。",
                        options = listOf(
                            "跟随系统" to DarkThemeConfig.FOLLOW_SYSTEM,
                            "浅色" to DarkThemeConfig.OFF,
                            "深色" to DarkThemeConfig.ON,
                        ),
                        selected = global.darkThemeConfig,
                        onSelect = prefsViewModel::setDarkTheme,
                    )
                    SettingsChoiceRow(
                        title = "文字大小",
                        subtitle = "原生界面字号；网页来源不跟随此项。",
                        options = listOf(
                            "小" to 0.85f,
                            "标准" to 1.0f,
                            "大" to 1.15f,
                            "特大" to 1.3f,
                        ),
                        selected = global.fontScale,
                        onSelect = prefsViewModel::setFontScale,
                    )
                    PreferenceSwitchRow(
                        title = "返回页面过渡动画",
                        subtitle = "全局原生页面返回时使用滑动转场。",
                        checked = global.usePredictiveBack,
                        onCheckedChange = prefsViewModel::setUsePredictiveBack,
                    )
                }

                SettingsCategory.CONTENT_PRIVACY -> {
                    SettingsSection("隐私保护", "全局生效")
                    PreferenceSwitchRow(
                        title = "防截屏保护",
                        subtitle = "全局生效；禁止截屏并保护后台任务缩略图。",
                        checked = global.secureScreenEnabled,
                        onCheckedChange = prefsViewModel::setSecureScreenEnabled,
                    )
                    NativeContentPreferences(
                        prefsViewModel = prefsViewModel,
                        onPixivPrefsChanged = onPixivPrefsChanged,
                    )
                }

                SettingsCategory.CACHE_DOWNLOAD -> {
                    SettingsSection("缓存", "全局缓存模式")
                    SettingsChoiceRow(
                        title = "缓存模式",
                        subtitle = when (cacheMode) {
                            UnifiedCacheMode.AUTO -> "自动缓存封面、详情图和阅读页；三源共用同一策略。"
                            UnifiedCacheMode.WIFI_ONLY -> "仅 Wi‑Fi 下写入长期缓存；移动网络仍可在线看图。"
                            UnifiedCacheMode.OFF -> "不保留可复用的磁盘图片缓存；重复浏览会重新加载。"
                        },
                        options = UnifiedCacheMode.entries.map { it.label to it },
                        selected = cacheMode,
                        onSelect = { mode ->
                            UnifiedRouting.updateCacheMode(mode)
                            UnifiedCachePolicy.apply(context, force = true)
                        },
                    )
                    SettingsActionCard(
                        title = "存储与缓存",
                        subtitle = "图片缓存 · Bika 原生下载 · 统一下载",
                        badge = "全局",
                        badgeColor = MaterialTheme.colorScheme.primary,
                        onClick = onOpenStorage,
                        actionText = "打开",
                    )
                    SettingsSection("下载", "Bika 原生与统一下载")
                    PreferenceSwitchRow(
                        title = "仅 Wi‑Fi 下载",
                        subtitle = "同时用于 Bika 原生下载和搜索详情里的统一下载；统一详情下载未连 Wi‑Fi 时会失败并可在下载列表重试。",
                        checked = global.downloadOverWifiOnly,
                        onCheckedChange = prefsViewModel::setDownloadOverWifiOnly,
                    )
                    SettingsChoiceRow(
                        title = "最大并发下载数",
                        subtitle = "同时用于 Bika 原生下载和搜索详情里的统一下载。",
                        options = listOf(1, 2, 3, 5).map { "$it 个章节" to it },
                        selected = global.maxConcurrentDownloads,
                        onSelect = prefsViewModel::setMaxConcurrentDownloads,
                    )
                }

                SettingsCategory.NETWORK -> {
                    SettingsSection("各来源当前线路", "互不影响")
                    SourceSettingsCard(
                        title = "哔咔 BIKA",
                        badge = "DNS",
                        subtitle = "DNS 直连与分流",
                        accent = Color(0xFFE9548A),
                    ) {
                        Text(
                            "支持自动选线：按线路健康度选择 API / 图片直连 IP 对，坏线自动跳过并切换；也可在分流中心手动选择优先线路。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    SourceSettingsCard(
                        title = "JMComic3",
                        badge = "主机",
                        subtitle = "搜索与阅读主机",
                        accent = Color(0xFFFF8A3D),
                    ) {
                        Text(
                            "当前：${jmHost ?: "自动（健康选线）"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    SourceSettingsCard(
                        title = "Pixiv Viewer",
                        badge = "节点",
                        subtitle = "HibiAPI 节点 / 图片代理",
                        accent = Color(0xFF0E9BF0),
                    ) {
                        Text(
                            "当前：$pixivHost",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SettingsSection("调整线路", "自动 / 手动优先")
                    SettingsActionCard(
                        title = "线路与分流中心",
                        subtitle = "哔咔 BIKA DNS · JMComic3 主机 · Pixiv HibiAPI 节点\n三个来源同一套卡片，测速、选择与状态都在一起",
                        badge = "入口",
                        badgeColor = MaterialTheme.colorScheme.primary,
                        onClick = onOpenRouting,
                        actionText = "打开",
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "三个来源默认自动选线（按健康度优先，坏线短暂跳过），也可手动选择优先线路；各来源互不影响。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                SettingsCategory.SOURCES -> {
                    SettingsSection("来源")
                    SourceSettingsCard(
                        title = "哔咔 BIKA",
                        badge = "BIKA",
                        subtitle = "仅 Bika 账号与原生列表生效",
                        accent = Color(0xFFE9548A),
                    ) {
                        PreferenceSwitchRow(
                            title = "自动签到",
                            subtitle = "仅 Bika 账号生效。",
                            checked = global.autoCheckIn,
                            onCheckedChange = prefsViewModel::setAutoCheckIn,
                        )
                        PreferenceSwitchRow(
                            title = "连续下拉自动追加",
                            subtitle = "仅 Bika 原生列表生效。",
                            checked = global.continuousScrollEnabled,
                            onCheckedChange = prefsViewModel::setContinuousScrollEnabled,
                        )
                        PreferenceSwitchRow(
                            title = "调试日志",
                            subtitle = "仅 Bika 原生日志生效。",
                            checked = global.isLoggingEnabled,
                            onCheckedChange = prefsViewModel::setLoggingEnabled,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    SourceSettingsCard(
                        title = "JMComic3",
                        badge = "JM",
                        subtitle = "仅 JM 网页生效",
                        accent = Color(0xFFFF8A3D),
                    ) {
                        SourceSettingsLinkRow(
                            title = "JM 网页专属设置",
                            subtitle = "语言 · 图源 · 快速通道",
                            accent = Color(0xFFFF8A3D),
                            onClick = onOpenJmSettings,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    SourceSettingsCard(
                        title = "Pixiv Viewer",
                        badge = "Pixiv",
                        subtitle = "仅 Pixiv 网页生效",
                        accent = Color(0xFF0E9BF0),
                    ) {
                        SourceSettingsLinkRow(
                            title = "Pixiv 网页专属设置",
                            subtitle = "语言 · 列表布局 · 图片画质 · 直连/AppApi · RefreshToken",
                            accent = Color(0xFF0E9BF0),
                            onClick = onOpenPixivSettings,
                        )
                    }
                }

                SettingsCategory.ABOUT_UPDATE -> {
                    SettingsSection("应用更新", "GitHub Releases")
                    SettingsActionCard(
                        title = "应用更新",
                        subtitle = "当前 $SANYUANSE_VERSION · 启动时后台静默检查，进入后可手动检查并查看简短更新日志",
                        badge = "GitHub",
                        badgeColor = MaterialTheme.colorScheme.primary,
                        onClick = onOpenUpdate,
                        actionText = if (update?.updateAvailable == true && update.latest != null) {
                            "有新版本 ${update.latest.tag}"
                        } else {
                            "打开"
                        },
                    )
                    SettingsSection("反馈与支持", "GitHub Issues")
                    SettingsActionCard(
                        title = "问题反馈",
                        subtitle = "崩溃、显示异常、搜索 / 下载 / 更新问题",
                        badge = "Bug",
                        badgeColor = MaterialTheme.colorScheme.error,
                        onClick = {
                            runCatching {
                                uriHandler.openUri(
                                    "https://github.com/lsz5h/sanyuanse/issues/new?template=bug_report.yml",
                                )
                            }
                        },
                        actionText = "打开",
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingsActionCard(
                        title = "功能建议",
                        subtitle = "新功能与体验改进建议",
                        badge = "建议",
                        badgeColor = MaterialTheme.colorScheme.primary,
                        onClick = {
                            runCatching {
                                uriHandler.openUri(
                                    "https://github.com/lsz5h/sanyuanse/issues/new?template=feature_request.yml",
                                )
                            }
                        },
                        actionText = "打开",
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingsActionCard(
                        title = "复制诊断信息",
                        subtitle = "版本、设备、系统、ABI 与当前线路；不含账号、Cookie、历史或内容",
                        badge = "诊断",
                        badgeColor = MaterialTheme.colorScheme.primary,
                        onClick = {
                            val copied = runCatching {
                                val clipboard = context.getSystemService(ClipboardManager::class.java)
                                    ?: return@runCatching false
                                clipboard.setPrimaryClip(
                                    ClipData.newPlainText(
                                        "三原色诊断信息",
                                        UnifiedDiagnostics.build(context),
                                    ),
                                )
                                true
                            }.getOrDefault(false)
                            Toast.makeText(
                                context,
                                if (copied) "已复制诊断信息" else "复制失败，请重试",
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                        actionText = "复制",
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "提交前先看 README 的 FAQ；请勿在 Issue 中填写账号、密码、Token、Cookie、露骨内容或私人历史。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    SettingsSection("关于", "$SANYUANSE_VERSION 公开版")
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("三原色 · 三源合一", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "基于 BIKA 1.11.28 · Pixiv Viewer（web 1.25.5）· 本地准备的 JMComic3 2.0.26 Web 资源\n个人爱好 · 非官方 · 非商业 · DeepSeek 人机协作开发。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    SettingsActionCard(
                        title = "关于与开源声明",
                        subtitle = "制作基础、第三方许可与来源链接",
                        badge = "必读",
                        badgeColor = MaterialTheme.colorScheme.primary,
                        onClick = onOpenAbout,
                        actionText = "打开",
                    )
                }
            }
            Spacer(Modifier.height(26.dp))
        }
    }
}

@Composable
private fun <T> SettingsChoiceRow(
    title: String,
    subtitle: String,
    options: List<Pair<String, T>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(7.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (label, value) ->
                val isSelected = value == selected
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSelect(value) },
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun UnifiedUpdateScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        SettingsTopBar("应用更新", onBack)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            UnifiedUpdateCard()
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun NativeContentPreferences(
    prefsViewModel: UnifiedPreferencesViewModel,
    onPixivPrefsChanged: () -> Unit,
) {
    val blockedTags by prefsViewModel.bikaBlockedTags.collectAsState()
    var blockedInput by remember { mutableStateOf("") }
    var showR18 by remember { mutableStateOf(UnifiedRouting.pixivShowR18) }
    var showR18g by remember { mutableStateOf(UnifiedRouting.pixivShowR18g) }
    var showAi by remember { mutableStateOf(UnifiedRouting.pixivShowAi) }
    var tagsInput by remember {
        mutableStateOf(UnifiedRouting.pixivBlockedTags.sorted().joinToString(", "))
    }
    var uidsInput by remember {
        mutableStateOf(UnifiedRouting.pixivBlockedUids.sorted().joinToString(", "))
    }
    var restrictedWarning by remember { mutableStateOf<String?>(null) }

    fun updatePixiv(
        r18: Boolean = showR18,
        r18g: Boolean = showR18g,
        ai: Boolean = showAi,
    ) {
        showR18 = r18
        showR18g = r18g
        showAi = ai
        UnifiedRouting.setPixivFilters(showR18 = r18, showR18g = r18g, showAi = ai)
        onPixivPrefsChanged()
    }

    SettingsSection("作品偏好 · 哔咔", "仅 Bika 生效")
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (blockedTags.isEmpty()) {
                Text(
                    "还没有屏蔽标签",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                blockedTags.sorted().chunked(3).forEach { rowTags ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        rowTags.forEach { tag ->
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { prefsViewModel.removeBikaBlockedTag(tag) },
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0x22E9548A),
                            ) {
                                Text(
                                    "#$tag  ×",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFE9548A),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                )
                            }
                        }
                        repeat(3 - rowTags.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    "点一下标签即可移除屏蔽。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = blockedInput,
                    onValueChange = { blockedInput = it },
                    modifier = Modifier.weight(1f),
                    label = { Text("添加要屏蔽的标签") },
                    singleLine = true,
                )
                Spacer(Modifier.width(8.dp))
                TextButton(
                    onClick = {
                        prefsViewModel.addBikaBlockedTag(blockedInput)
                        blockedInput = ""
                    },
                    enabled = blockedInput.isNotBlank(),
                ) { Text("添加") }
            }
        }
    }

    SettingsSection("作品偏好 · Pixiv", "仅 Pixiv 生效")
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            PreferenceSwitchRow(
                title = "R-18 作品显示",
                subtitle = "默认关闭；包含裸露内容或性描写，开启前会再次确认年龄。",
                checked = showR18,
                onCheckedChange = { enabled ->
                    if (enabled) restrictedWarning = "R-18" else updatePixiv(r18 = false)
                },
            )
            PreferenceSwitchRow(
                title = "R-18G 作品显示",
                subtitle = "默认关闭；包含血腥或令人不适的内容，请谨慎开启。",
                checked = showR18g,
                onCheckedChange = { enabled ->
                    if (enabled) restrictedWarning = "R-18G" else updatePixiv(r18g = false)
                },
            )
            PreferenceSwitchRow(
                title = "AI 生成作品显示",
                subtitle = "默认开启；关闭后，标记为 AI 生成的作品不会出现在结果里。",
                checked = showAi,
                onCheckedChange = { updatePixiv(ai = it) },
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = tagsInput,
                onValueChange = { tagsInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Pixiv 标签黑名单") },
                placeholder = { Text("例如：R-18, AI生成") },
                minLines = 2,
                maxLines = 4,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "英文逗号、中文逗号或换行分隔；不区分大小写。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = {
                    val clean = parsePreferenceList(tagsInput)
                    UnifiedRouting.setPixivBlockedTags(clean)
                    tagsInput = UnifiedRouting.pixivBlockedTags.sorted().joinToString(", ")
                    onPixivPrefsChanged()
                }) { Text("保存标签") }
            }
            OutlinedTextField(
                value = uidsInput,
                onValueChange = { uidsInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Pixiv 画师 ID 黑名单") },
                placeholder = { Text("例如：123456, 789012") },
                minLines = 1,
                maxLines = 3,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "填写画师数字 ID，多个用逗号分隔。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = {
                    val clean = parsePreferenceList(uidsInput)
                    UnifiedRouting.setPixivBlockedUids(clean)
                    uidsInput = UnifiedRouting.pixivBlockedUids.sorted().joinToString(", ")
                    onPixivPrefsChanged()
                }) { Text("保存画师") }
            }
        }
    }

    val warning = restrictedWarning
    if (warning != null) {
        AlertDialog(
            onDismissRequest = { restrictedWarning = null },
            title = { Text("确认开启 $warning 作品显示？") },
            text = {
                Text(
                    if (warning == "R-18G") {
                        "请确认你已达到所在地法定成年年龄并自愿查看此类内容；R-18G 可能包含血腥或令人不适的画面，如感到不适请立即关闭。开启后会同时作用于原生 Pixiv 搜索和内嵌网页。"
                    } else {
                        "请确认你已达到所在地法定成年年龄，且查看此类内容不违反所在地法律法规。开启后会同时作用于原生 Pixiv 搜索和内嵌网页。"
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (warning == "R-18") updatePixiv(r18 = true) else updatePixiv(r18g = true)
                    restrictedWarning = null
                }) { Text("我已了解并开启") }
            },
            dismissButton = {
                TextButton(onClick = { restrictedWarning = null }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun PreferenceSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun parsePreferenceList(raw: String): Set<String> =
    raw.split(',', '，', '\n').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

@Composable
private fun RouteChoice(
    title: String,
    subtitle: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(6.dp),
        color = if (selected) accent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .border(2.dp, if (selected) accent else MaterialTheme.colorScheme.outline, CircleShape)
                    .background(if (selected) accent else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Text("✓", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (subtitle.isNotBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (selected) Text("当前", style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
        }
    }
}

private data class RouteLatencyUi(
    val testing: Boolean = false,
    val ms: Long? = null,
) {
    val label: String
        get() = when {
            testing -> "测速中…"
            ms != null -> "$ms ms"
            else -> "超时 / 不可用"
    }
}

private fun fastestRoute(latency: Map<String, RouteLatencyUi>): Pair<String, Long>? =
    latency.entries
        .filter { !it.value.testing && it.value.ms != null }
        .minByOrNull { it.value.ms ?: Long.MAX_VALUE }
        ?.let { it.key to (it.value.ms ?: 0L) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NativeRoutingCenter(
    onBack: () -> Unit,
    onJmHostChanged: (String?) -> Unit,
    onPixivBaseChanged: (String?) -> Unit,
    bikaDnsViewModel: DnsSettingsViewModel = hiltViewModel(),
) {
    val jmAccent = Color(0xFFFF8A3D)
    val pixivAccent = Color(0xFF0E9BF0)
    val bikaAccent = Color(0xFFE9548A)
    val bikaDnsState by bikaDnsViewModel.uiState.collectAsState()
    val bikaCandidateCount = bikaDnsState.lines.values.sumOf { it.size }
    var jmHosts by remember { mutableStateOf<List<String>>(emptyList()) }
    var jmLoading by remember { mutableStateOf(true) }
    var selectedJm by remember { mutableStateOf(UnifiedRouting.selectedJmHost) }
    var selectedPixiv by remember { mutableStateOf(UnifiedRouting.selectedPixivBase) }
    val jmClient = remember { JmSearchClient() }
    val pixivClient = remember { PixivSearchClient() }
    val pixivBases = remember { pixivClient.availableBases() }
    val pixivAutoNode = PixivRouteHealth.lastSuccessBase()
    val scope = rememberCoroutineScope()
    var jmLatency by remember { mutableStateOf<Map<String, RouteLatencyUi>>(emptyMap()) }
    var pixivLatency by remember { mutableStateOf<Map<String, RouteLatencyUi>>(emptyMap()) }
    var jmTesting by remember { mutableStateOf(false) }
    var pixivTesting by remember { mutableStateOf(false) }
    var bikaCandidatesExpanded by remember { mutableStateOf(false) }
    var jmCandidatesExpanded by remember { mutableStateOf(false) }
    var pixivCandidatesExpanded by remember { mutableStateOf(false) }

    fun runJmLatencyTest() {
        if (jmTesting || jmHosts.isEmpty()) return
        jmTesting = true
        jmLatency = jmHosts.associateWith { RouteLatencyUi(testing = true) }
        scope.launch {
            val measured = coroutineScope {
                jmHosts.map { host -> async { host to jmClient.measureLatency(host) } }.awaitAll()
            }
            jmLatency = measured.associate { (host, ms) -> host to RouteLatencyUi(ms = ms) }
            jmTesting = false
        }
    }

    fun runPixivLatencyTest() {
        if (pixivTesting || pixivBases.isEmpty()) return
        pixivTesting = true
        pixivLatency = pixivBases.associateWith { RouteLatencyUi(testing = true) }
        scope.launch {
            val measured = coroutineScope {
                pixivBases.map { base -> async { base to pixivClient.measureLatency(base) } }.awaitAll()
            }
            pixivLatency = measured.associate { (base, ms) -> base to RouteLatencyUi(ms = ms) }
            pixivTesting = false
        }
    }

    LaunchedEffect(Unit) {
        jmHosts = withContext(Dispatchers.IO) {
            runCatching { jmClient.availableHosts() }.getOrElse { listOf("www.cdnbtd.net", "www.cdnutc.cc", "www.cdngwc.net", "www.cdngwc.club") }
        }
        jmLoading = false
    }
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        SettingsTopBar("线路与分流", onBack)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            SettingsSection("三个来源")
            Spacer(Modifier.height(10.dp))

            val bikaLineNames = mapOf(
                "unicom" to "联通分流线路",
                "telecom" to "电信分流线路",
                "mobile" to "移动分流线路",
                "overseas" to "海外分流线路",
            )
            SourceSettingsCard(
                title = "哔咔 BIKA",
                badge = "DNS",
                subtitle = "DNS 直连与分流 · API / 图片",
                accent = bikaAccent,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        OutlinedButton(
                            onClick = { bikaDnsViewModel.loadAndTest() },
                            enabled = !bikaDnsState.isFetching && !bikaDnsState.isTesting,
                        ) {
                            Text(if (bikaDnsState.isFetching) "获取中…" else "刷新并测速")
                        }
                        OutlinedButton(
                            onClick = { bikaDnsViewModel.applyLowestLatencyIp() },
                            enabled = !bikaDnsState.isFetching &&
                                !bikaDnsState.isTesting &&
                                bikaDnsState.lines.isNotEmpty(),
                        ) {
                            Text("应用最低延迟")
                        }
                        TextButton(
                            onClick = { bikaDnsViewModel.resetToDefault() },
                            enabled = !bikaDnsState.isFetching && !bikaDnsState.isTesting,
                        ) {
                            Text("恢复默认")
                        }
                    }
                    if (bikaDnsState.isFetching || bikaDnsState.isTesting) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = bikaAccent,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (bikaDnsState.isFetching) "正在获取直连候选 IP…" else "正在测量直连 IP 握手延迟…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    bikaDnsState.error?.let { error ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                        ) {
                            Text(
                                error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                    RouteChoice(
                        title = "自动选择",
                        subtitle = "按线路健康度自动选线，坏线短暂跳过",
                        selected = bikaDnsState.autoMode,
                        accent = bikaAccent,
                        onClick = { bikaDnsViewModel.setAutoRoute(true) },
                    )
                    Text(
                        "当前生效",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "API  ${bikaDnsState.currentApiDnsSet.joinToString(", ").ifBlank { "默认系统解析" }}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "图片  ${bikaDnsState.currentImageDnsSet.joinToString(", ").ifBlank { "默认系统解析" }}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (bikaDnsState.autoMode) {
                        Text(
                            "当前自动线路  ${bikaDnsState.currentRouteLine.ifBlank { "自动" }}" +
                                (bikaDnsState.currentRouteApiIp?.let { " · API $it" } ?: "") +
                                (bikaDnsState.currentRouteImageIp?.let { " · 图片 $it" } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (bikaDnsState.lines.isEmpty() &&
                        !bikaDnsState.isFetching &&
                        !bikaDnsState.isTesting &&
                        bikaDnsState.error == null
                    ) {
                        Text(
                            "还没有可用的直连候选。点“刷新并测速”获取 IP 列表。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (bikaCandidateCount > 0) {
                        TextButton(onClick = { bikaCandidatesExpanded = !bikaCandidatesExpanded }) {
                            Text(
                                if (bikaCandidatesExpanded) "收起候选线路" else "展开候选线路（$bikaCandidateCount 条）",
                                color = bikaAccent,
                            )
                        }
                    }
                    if (bikaCandidatesExpanded) {
                        bikaDnsState.lines.forEach { (lineKey, results) ->
                            Text(
                                bikaLineNames[lineKey.lowercase()] ?: "$lineKey 分流线路",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = bikaAccent,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                            results.forEach { result ->
                                val latencyLabel = when (result.latency) {
                                    null -> "待测速"
                                    Long.MAX_VALUE -> "不可达 / 超时"
                                    else -> "${result.latency} ms"
                                }
                                val domainLabel = if (result.domain == "picaapi.picacomic.com") "API" else "图片"
                                RouteChoice(
                                    title = result.ip,
                                    subtitle = "$domainLabel · 握手延迟 $latencyLabel",
                                    selected = result.isSelected,
                                    accent = bikaAccent,
                                    onClick = {
                                        bikaDnsViewModel.selectIp(result.ip, result.domain, result.lineName)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            SourceSettingsCard(
                title = "JMComic3",
                badge = "主机",
                subtitle = if (jmLoading) "正在读取线路…" else "${jmHosts.size} 条候选 · 搜索与阅读主机",
                accent = jmAccent,
            ) {
                if (jmLoading) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = jmAccent)
                        Spacer(Modifier.width(10.dp))
                        Text("正在读取 JM 主机列表…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { runJmLatencyTest() }, enabled = !jmTesting && jmHosts.isNotEmpty()) {
                            Text(if (jmTesting) "测速中…" else "测试全部线路延迟")
                        }
                        val best = fastestRoute(jmLatency)
                        if (best != null) {
                            Text(
                                "最快 ${best.first} · ${best.second} ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            "当前选择  ${selectedJm ?: "自动选择"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (jmHosts.isNotEmpty()) {
                            TextButton(onClick = { jmCandidatesExpanded = !jmCandidatesExpanded }) {
                                Text(
                                    if (jmCandidatesExpanded) "收起候选线路" else "展开候选线路（${jmHosts.size} 条）",
                                    color = jmAccent,
                                )
                            }
                        }
                        if (jmCandidatesExpanded) {
                            RouteChoice(
                                title = "自动选择",
                                subtitle = "按健康度和最近延迟自动选线，坏线短暂跳过",
                                selected = selectedJm == null,
                                accent = jmAccent,
                                onClick = {
                                    selectedJm = null
                                    UnifiedRouting.setSelectedJmHost(null)
                                    onJmHostChanged(null)
                                },
                            )
                            jmHosts.forEach { host ->
                                RouteChoice(
                                    title = host,
                                    subtitle = buildString {
                                        append(if (host == "www.cdnbtd.net") "线路 1" else "JM 搜索与阅读主机")
                                        jmLatency[host]?.let { append(" · ${it.label}") }
                                    },
                                    selected = selectedJm == host,
                                    accent = jmAccent,
                                    onClick = {
                                        selectedJm = host
                                        UnifiedRouting.setSelectedJmHost(host)
                                        onJmHostChanged(host)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            SourceSettingsCard(
                title = "Pixiv Viewer",
                badge = "节点",
                subtitle = "${pixivBases.size} 个节点 · HibiAPI / 图片代理",
                accent = pixivAccent,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { runPixivLatencyTest() }, enabled = !pixivTesting && pixivBases.isNotEmpty()) {
                        Text(if (pixivTesting) "测速中…" else "测试全部线路延迟")
                    }
                    val best = fastestRoute(pixivLatency)
                    if (best != null) {
                        Text(
                            "最快 ${runCatching { Uri.parse(best.first).host }.getOrNull() ?: best.first} · ${best.second} ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        "当前选择  ${selectedPixiv ?: "自动选择"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (selectedPixiv == null) {
                        Text(
                            "最近成功节点  ${pixivAutoNode?.let { runCatching { Uri.parse(it).host }.getOrNull() ?: it } ?: "尚无，按节点顺序尝试"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (pixivBases.isNotEmpty()) {
                        TextButton(onClick = { pixivCandidatesExpanded = !pixivCandidatesExpanded }) {
                            Text(
                                if (pixivCandidatesExpanded) "收起候选线路" else "展开候选线路（${pixivBases.size} 条）",
                                color = pixivAccent,
                            )
                        }
                    }
                    if (pixivCandidatesExpanded) {
                        RouteChoice(
                            title = "自动选择",
                            subtitle = "按健康度和最近延迟自动选线，坏线短暂跳过",
                            selected = selectedPixiv == null,
                            accent = pixivAccent,
                            onClick = {
                                selectedPixiv = null
                                UnifiedRouting.setSelectedPixivBase(null)
                                onPixivBaseChanged(null)
                            },
                        )
                        pixivBases.forEach { base ->
                            val host = runCatching { Uri.parse(base).host }.getOrNull() ?: base
                            RouteChoice(
                                title = host,
                                subtitle = buildString {
                                    append(base)
                                    pixivLatency[base]?.let { append(" · ${it.label}") }
                                },
                                selected = selectedPixiv == base,
                                accent = pixivAccent,
                                onClick = {
                                    selectedPixiv = base
                                    UnifiedRouting.setSelectedPixivBase(base)
                                    onPixivBaseChanged(base)
                                },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "测速结果仅供参考，各来源分别生效、互不影响。JM、Pixiv 与哔咔均支持自动选线（按健康度优先，坏线短暂跳过），也可以手动选择优先线路。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(28.dp))
        }
    }
}

/**
 * v0.11.1-alpha in-app statement. Keep this readable outside the source repo:
 * the APK itself should tell people what the project is (and is not).
 */
@Composable
fun AboutLegalScreen(onBack: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val bikaAccent = Color(0xFFE9548A)
    val jmAccent = Color(0xFFFF8A3D)
    val pixivAccent = Color(0xFF0E9BF0)
    val aiAccent = Color(0xFF6D6AF0)
    var showNotice by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        SettingsTopBar("关于与开源声明", onBack)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        "三原色 · Sanyuanse",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "非官方 · 非商业 · 个人爱好项目",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "这是一个高中生利用课余时间做的 Android 实验：试着把三个内容来源放进一个更顺手、更统一的界面。没有公司、没有团队、没有融资，也不是为了替代或冒充任何原软件。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    )
                }
            }

            SettingsSection("使用须知", "适龄 · 账号 · 人机协作 · 备份与第三方服务")
            SettingsActionCard(
                title = "使用须知与适龄提示",
                subtitle = "首次打开已确认；可随时查看完整内容",
                badge = "必读",
                badgeColor = MaterialTheme.colorScheme.primary,
                onClick = { showNotice = true },
            )
            SettingsSection("基于什么制作", "站在开源项目的肩膀上")
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(modifier = Modifier.padding(15.dp)) {
                    Text(
                        "• 宿主与原生基础：BIKA v1.11.28（GPL-3.0）\n  开源第三方哔咔 Android 客户端。哔咔的账号、原生阅读器、下载、DNS 等功能来自 BIKA 原作者与贡献者。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "• Pixiv 模块：Pixiv Viewer（MIT）\n  上游参考提交 3ec50be7，Copyright (c) 2023 Yumine Sakura。Web 客户端仅在本地准备，不随源码仓库分发。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "• JM 模块：作者本地准备的 JMComic3 2.0.26 Web 资源\n  去掉了启动更新/广告后嵌入 WebView；搜索、详情、取页与切片还原用 Kotlin 原生实现。第三方 bundle 不随源码仓库分发，也不代表已取得其源代码授权。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "• Sanyuanse 自己的部分：统一搜索、历史、原生详情/阅读器、设置与线路入口、图标与文档，由作者与 AI 协作完成，按 GPL-3.0 发布。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "产品与交互参考：Kotatsu、Mihon、Pix-EzViewer 的公开 README（只参考设计，不复制代码）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            SettingsSection("DeepSeek 人机协作", "AI 是工具，作者负责取舍与结果")
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(modifier = Modifier.padding(15.dp)) {
                    Text(
                        "本项目在 DeepSeek Harness 中，由作者与 DeepSeek 驱动的编码智能体协作完成。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "DeepSeek 参与读代码、实现、接口侦查、调试、测试方案、架构与文档整理，以及图标素材制作。作者负责提出目标、体验取舍、真机测试、资源使用决定和最终发布。\n\nAI 会犯错，生成结果不等于正确。DeepSeek 是本次开发使用的 AI 工具，不是出资方、官方背书方或版权共有人。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            SettingsSection("内容、商标与适龄提示", "本应用不托管任何内容")
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(modifier = Modifier.padding(15.dp)) {
                    Text(
                        "本应用仅为客户端整合与界面实验，不生产、不存储、不销售、不代理任何漫画、插画或小说内容。所有内容与商标属于其各自权利人。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "本应用与 Bika、JMComic3、Pixiv、Pixiv Viewer、HibiAPI 及 DeepSeek 均无隶属、合作或官方背书关系。\n\n部分上游来源面向成年人。请自行确认已达到所在地法定成年年龄并遵守当地法律；继续使用即表示你理解并承担相应责任。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            SettingsSection("公开链接与致谢", "点击在浏览器打开")
            SettingsActionCard(
                title = "BIKA（哔咔原生宿主）",
                subtitle = "github.com/shizq123/BIKA · GPL-3.0 开源第三方客户端",
                badge = "GitHub",
                badgeColor = bikaAccent,
                onClick = { uriHandler.openUri("https://github.com/shizq123/BIKA") },
            )
            Spacer(Modifier.height(8.dp))
            SettingsActionCard(
                title = "Pixiv Viewer",
                subtitle = "github.com/asadahimeka/pixiv-viewer-app · MIT · 参考提交 3ec50be7",
                badge = "GitHub",
                badgeColor = pixivAccent,
                onClick = { uriHandler.openUri("https://github.com/asadahimeka/pixiv-viewer-app") },
            )
            Spacer(Modifier.height(8.dp))
            SettingsActionCard(
                title = "HibiAPI",
                subtitle = "github.com/mixmoe/HibiAPI · 公开 Pixiv API 实现（Apache-2.0）",
                badge = "致谢",
                badgeColor = pixivAccent,
                onClick = { uriHandler.openUri("https://github.com/mixmoe/HibiAPI") },
            )
            Spacer(Modifier.height(8.dp))
            SettingsActionCard(
                title = "DeepSeek",
                subtitle = "www.deepseek.com · 本次开发使用的 AI 工具（DeepSeek Harness）",
                badge = "AI",
                badgeColor = aiAccent,
                onClick = { uriHandler.openUri("https://www.deepseek.com/") },
            )
            Spacer(Modifier.height(8.dp))
            SettingsActionCard(
                title = "Sanyuanse 项目源码",
                subtitle = "github.com/lsz5h/sanyuanse · 个人爱好 · 非官方整合",
                badge = "GitHub",
                badgeColor = jmAccent,
                onClick = { uriHandler.openUri("https://github.com/lsz5h/sanyuanse") },
            )

            SettingsSection("版本与许可", "Sanyuanse $SANYUANSE_VERSION")
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(modifier = Modifier.padding(15.dp)) {
                    Text(
                        "Sanyuanse $SANYUANSE_VERSION · 2026\n原生宿主：BIKA v1.11.28\nPixiv Web 客户端：Pixiv Viewer（web 包 1.25.5 / 参考提交 3ec50be7）\nJM：本地准备的 JMComic3 2.0.26 Web bundle",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "许可：Sanyuanse 新增/修改代码为 GPL-3.0；BIKA 为 GPL-3.0；Pixiv Viewer 为 MIT（Copyright (c) 2023 Yumine Sakura）；HibiAPI 为 Apache-2.0。第三方资源不随源代码仓库分发。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "如果这个项目能对你有一点点帮助，希望它首先被记住的是：一个学生因为好奇和喜欢，和 AI 一起认真做出来的小东西。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(28.dp))
        }
    }
    if (showNotice) {
        UnifiedNoticeDialog(onDismiss = { showNotice = false })
    }
}
