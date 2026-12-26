package com.shizq.bika.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shizq.bika.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
private fun SettingsTopBar(title: String, onBack: () -> Unit) {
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
private fun SettingsSection(title: String, hint: String? = null) {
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
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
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
            Text("进入 →", style = MaterialTheme.typography.labelMedium, color = badgeColor, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * Native settings hub. It owns unified-shell settings natively and exposes
 * one categorized entry per source. Bika's full settings are already native;
 * the other two sources' settings pages remain their source of truth until
 * their individual options are bridged one by one.
 */
@Composable
fun NativeSettingsCenter(
    onBack: () -> Unit,
    onOpenRouting: () -> Unit,
    onOpenBikaSettings: () -> Unit,
    onOpenJmSource: () -> Unit,
    onOpenPixivSettings: () -> Unit,
) {
    var resultLimit by remember { mutableStateOf(UnifiedRouting.searchResultLimit) }
    val jmHost = UnifiedRouting.selectedJmHost
    val pixivHost = UnifiedRouting.selectedPixivBase?.let { runCatching { Uri.parse(it).host }.getOrNull() } ?: "自动"
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        SettingsTopBar("设置中心", onBack)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Text(
                "一个入口，管理三源线路、搜索显示和各源设置。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
            )

            SettingsSection("线路与分流", "三源统一入口")
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(onClick = onOpenRouting),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "线路与分流中心",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text("进入 →", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "哔咔：DNS 直连与分流\nJM：${jmHost ?: "自动选择节点"}\nPixiv：${pixivHost}\n",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                    )
                }
            }

            SettingsSection("搜索与显示", "原生设置")
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("每个来源最多显示的结果数", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "当前 $resultLimit 条；下次搜索生效，三个来源各自独立应用。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(10, 20, 30).forEach { option ->
                            val selected = resultLimit == option
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        resultLimit = option
                                        UnifiedRouting.setSearchResultLimit(option)
                                    },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    "最多 $option",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }

            SettingsSection("外观、阅读、下载与隐私", "各源设置")
            SettingsActionCard(
                title = "哔咔 BIKA 原生设置",
                subtitle = "主题/夜间、文字大小、连续下拉追加、账号、下载配置、防截屏、标签屏蔽、日志等完整设置。",
                badge = "原生",
                badgeColor = Color(0xFFE9548A),
                onClick = onOpenBikaSettings,
            )
            Spacer(Modifier.height(8.dp))
            SettingsActionCard(
                title = "JMComic3 源设置",
                subtitle = "打开 JM 来源页，管理它自己的账号、界面和设置项目；源内值仍是唯一真相。",
                badge = "网页源",
                badgeColor = Color(0xFFFF8A3D),
                onClick = onOpenJmSource,
            )
            Spacer(Modifier.height(8.dp))
            SettingsActionCard(
                title = "Pixiv Viewer 源设置",
                subtitle = "直接打开 Pixiv 的设置页：主题、语言、下载、本地 API、图片代理等。",
                badge = "网页源",
                badgeColor = Color(0xFF0E9BF0),
                onClick = onOpenPixivSettings,
            )

            SettingsSection("关于", "v0.4 原生阅读与设置")
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("合漫 · 三源合一", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "基于 BIKA 1.11.28 · JMComic3 2.0.26 · Pixiv Viewer 1.6\n原生搜索、原生详情、Pixiv 图片查看器、JM 原生条漫阅读器。\n非官方整合测试版。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "说明：统一壳的原生选项（搜索数量、JM/Pixiv 线路）已在此页生效；哔咔完整设置已是原生页面，JM/Pixiv 的大量细项暂时仍由各自源页面承载。后续可按同一分类逐项搬到原生设置适配器。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(26.dp))
        }
    }
}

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
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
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

@Composable
fun NativeRoutingCenter(
    onBack: () -> Unit,
    onJmHostChanged: (String?) -> Unit,
    onPixivBaseChanged: (String?) -> Unit,
    onOpenBikaDns: () -> Unit,
) {
    val jmAccent = Color(0xFFFF8A3D)
    val pixivAccent = Color(0xFF0E9BF0)
    val bikaAccent = Color(0xFFE9548A)
    var jmHosts by remember { mutableStateOf<List<String>>(emptyList()) }
    var jmLoading by remember { mutableStateOf(true) }
    var selectedJm by remember { mutableStateOf(UnifiedRouting.selectedJmHost) }
    var selectedPixiv by remember { mutableStateOf(UnifiedRouting.selectedPixivBase) }
    val pixivBases = remember { PixivSearchClient().availableBases() }
    LaunchedEffect(Unit) {
        jmHosts = withContext(Dispatchers.IO) {
            runCatching { JmSearchClient().availableHosts() }.getOrElse { listOf("www.cdnbtd.net", "www.cdnutc.cc", "www.cdngwc.net", "www.cdngwc.club") }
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
            Text(
                "三个来源的线路在这里统一选择。切换后原生搜索立即使用；已打开的源 WebView 也会同步并刷新。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )

            SettingsSection("哔咔 BIKA", "DNS 直连与分流")
            Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("原生 DNS 分流优化", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "哔咔的直连 IP、延迟测试和最佳线路由它自己的原生 DNS 设置管理（已完整移植，不需要网页桥接）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = onOpenBikaDns, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp)) {
                        Text("打开哔咔 DNS 直连与分流 →", color = bikaAccent)
                    }
                }
            }

            SettingsSection("JMComic3", if (jmLoading) "正在读取线路…" else "${jmHosts.size} 条候选")
            if (jmLoading) {
                Row(modifier = Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = jmAccent)
                    Spacer(Modifier.width(10.dp))
                    Text("正在读取 JM 主机列表…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RouteChoice(
                        title = "自动选择",
                        subtitle = "按主机列表顺序尝试，直到成功",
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
                            subtitle = if (host == "www.cdnbtd.net") "线路 1" else "JM 搜索与阅读主机",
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

            SettingsSection("Pixiv Viewer", "HibiAPI 节点 / 图片代理")
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RouteChoice(
                    title = "自动选择",
                    subtitle = "按节点列表顺序尝试，直到返回可用结果",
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
                        subtitle = base,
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
            Spacer(Modifier.height(12.dp))
            Text(
                "备注：Pixiv 的图片代理节点（例如 i.pixiv.re）目前沿用 Viewer 默认值；这里管理的是 API 节点。JM 切换线路后如果登录态失效，需要回 JM 源重新登录。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(28.dp))
        }
    }
}
