package com.shizq.bika.ui

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.graphics.Color
import android.net.Uri
import org.json.JSONObject
import android.os.Environment
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.shizq.bika.R
import com.shizq.bika.feature.settings.impl.StorageManagerScreen
import com.shizq.bika.navigation.ConnectedRoute
import java.io.FileNotFoundException
import java.io.InputStream
import java.util.Locale

// v0.3 information architecture: the bottom dock only contains app-level
// destinations. Content sources are reached from Home / Search and shown as
// focused source screens with the compact top source bar.
private const val TAB_HOME = 0
private const val TAB_SEARCH = 1
private const val TAB_MINE = 2
internal const val BIKA_SOURCE_TAB = 10
internal const val JM_SOURCE_TAB = 11
internal const val PIXIV_SOURCE_TAB = 12

private val BikaAccent = ComposeColor(0xFFE9548A)
private val JmAccent = ComposeColor(0xFFFF8A3D)
private val PixivAccent = ComposeColor(0xFF0E9BF0)

/**
 * 三原色 v0.11.0-alpha 的根界面。
 *
 * - 哔咔 Tab 仍是原封不动的 BIKA Compose 界面，导航栈保存在 [AppState] 中跨 Tab 保留。
 * - JM / Pixiv 各自只创建一个 WebView，放在 [webViews] 里跨 Tab 复用；切走只脱离父容器并
 *   onPause，不销毁，所以返回时仍停在原页面、原滚动位置。
 * - 底栏是应用级功能：首页 / 搜索 / 我的。哔咔、JM、Pixiv 都是内容来源，从首页或
 *   搜索结果进入；源界面使用同一条「来源」顶栏返回或切换，不再占据底栏。
 */
@Composable
fun UnifiedRoot(
    appState: AppState,
    isLoggedIn: Boolean,
    onLogout: () -> Unit,
    usePredictiveBack: Boolean = false,
) {
    var selectedTab by rememberSaveable { mutableStateOf(TAB_HOME) }
    // v0.4: JM/Pixiv search results open this fully native detail/reader,
    // instead of navigating their WebViews to the original website pages.
    var nativeDetail by remember { mutableStateOf<UnifiedSearchItem?>(null) }
    // "settings" | "routing" | "storage" | "about" | "history" | null — a native overlay above the current tab.
    var nativeOverlay by remember { mutableStateOf<String?>(null) }
    var aboutFromSettings by remember { mutableStateOf(false) }
    // Bika's detail/reader is already a full native graph. When opened from
    // unified search, a host back handler returns to the search page instead
    // of dropping the user into Bika's own navigation history.
    var bikaLaunchedFromSearch by remember { mutableStateOf(false) }
    val context = LocalContext.current
    remember(context) { UnifiedRouting.init(context) }
    LaunchedEffect(selectedTab) {
        if (selectedTab != BIKA_SOURCE_TAB) bikaLaunchedFromSearch = false
    }
    // Long-lived WebView instances. Created lazily the first time a source is opened;
    // deliberately NOT destroyed on tab switches.
    val webViews = remember { mutableMapOf<String, WebView>() }

    DisposableEffect(Unit) {
        onDispose {
            webViews.values.forEach { wv ->
                try {
                    wv.stopLoading()
                    wv.destroy()
                } catch (_: Exception) {
                }
            }
            webViews.clear()
        }
    }

    fun jmWebView(): WebView = webViews.getOrPut("jm") {
        createSourceWebView(
            context = context,
            assetRoot = "web/jm",
            startUrl = "http://localhost/index.html",
            sourceName = "JM",
            backgroundColor = Color.parseColor("#121212"),
        )
    }

    fun pixivWebView(): WebView = webViews.getOrPut("pixiv") {
        createSourceWebView(
            context = context,
            assetRoot = "web/pixiv",
            startUrl = "https://localhost/index.html",
            sourceName = "Pixiv",
            backgroundColor = Color.WHITE,
        )
    }

    fun openSourceSearch(tab: Int, query: String) {
        if (query.isBlank()) return
        when (tab) {
            JM_SOURCE_TAB -> {
                // JM's Search.tsx reads URLSearchParams("filter") and triggers
                // its own authenticated search automatically.
                jmWebView().loadUrl("http://localhost/search?filter=${Uri.encode(query.trim())}")
                selectedTab = JM_SOURCE_TAB
            }
            PIXIV_SOURCE_TAB -> {
                // Vue route /search/:keyword in the bundled Pixiv Viewer.
                pixivWebView().loadUrl("https://localhost/search/${Uri.encode(query.trim())}")
                selectedTab = PIXIV_SOURCE_TAB
            }
        }
    }

    fun applyJmHostToOpenWebView(host: String?) {
        val wv = webViews["jm"] ?: return
        val js = if (host == null) {
            "localStorage.removeItem('apiUrl');"
        } else {
            "localStorage.setItem('apiUrl','https://${host.replace("'", "")}/');"
        }
        wv.evaluateJavascript(js + "location.reload();", null)
    }

    fun pixivLocalStoragePrefsJs(): String {
        val contentSetting = "{\"r18\":${UnifiedRouting.pixivShowR18},\"r18g\":${UnifiedRouting.pixivShowR18g},\"ai\":${UnifiedRouting.pixivShowAi}}"
        return "localStorage.setItem('PXV_CNT_SHOW',${JSONObject.quote(contentSetting)});" +
            "localStorage.setItem('PXV_B_TAGS',${JSONObject.quote(UnifiedRouting.pixivBlockedTags.sorted().joinToString(","))});" +
            "localStorage.setItem('PXV_B_UIDS',${JSONObject.quote(UnifiedRouting.pixivBlockedUids.sorted().joinToString(","))});"
    }

    fun applyPixivBaseToOpenWebView(base: String?) {
        val wv = webViews["pixiv"] ?: return
        val js = if (base == null) {
            "localStorage.removeItem('HIBIAPI_BASE');"
        } else {
            "localStorage.setItem('HIBIAPI_BASE','${base.replace("'", "")}');"
        }
        wv.evaluateJavascript(js + pixivLocalStoragePrefsJs() + "location.reload();", null)
    }

    val showBottomBar = selectedTab <= TAB_MINE && nativeDetail == null && nativeOverlay == null
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                UnifiedBottomBar(
                    selectedTab = selectedTab,
                    onSelect = { selectedTab = it },
                )
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            val detailItem = nativeDetail
            val overlay = nativeOverlay
            // System back / predictive back must pop our overlay stack, not the Activity.
            // settings -> routing -> back goes to settings; settings/about -> back closes the overlay.
            BackHandler(enabled = detailItem == null && overlay != null) {
                nativeOverlay = when (overlay) {
                    "routing" -> "settings"
                    "storage" -> "settings"
                    "about" -> if (aboutFromSettings) "settings" else null
                    else -> null
                }
            }
            if (detailItem != null) {
                NativeDetailScreen(
                    item = detailItem,
                    onBack = { nativeDetail = null },
                )
            } else if (overlay == "history") {
                UnifiedHistoryScreen(
                    onBack = { nativeOverlay = null },
                    onOpen = { historyItem ->
                        // Keep the history overlay underneath so Back returns to the list.
                        nativeDetail = historyItem
                    },
                )
            } else if (overlay == "about") {
                AboutLegalScreen(onBack = { nativeOverlay = if (aboutFromSettings) "settings" else null })
            } else if (overlay == "storage") {
                StorageManagerScreen(onBackClick = { nativeOverlay = "settings" })
            } else if (overlay == "routing") {
                NativeRoutingCenter(
                    onBack = { nativeOverlay = "settings" },
                    onJmHostChanged = { host ->
                        UnifiedRouting.setSelectedJmHost(host)
                        applyJmHostToOpenWebView(host)
                    },
                    onPixivBaseChanged = { base ->
                        UnifiedRouting.setSelectedPixivBase(base)
                        applyPixivBaseToOpenWebView(base)
                    },
                    onOpenBikaDns = {
                        nativeOverlay = null
                        selectedTab = BIKA_SOURCE_TAB
                        if (isLoggedIn) appState.navigator.navigate(ConnectedRoute.DnsSettingsRoute)
                    },
                )
            } else if (overlay == "settings") {
                NativeSettingsCenter(
                    onBack = { nativeOverlay = null },
                    onOpenRouting = { nativeOverlay = "routing" },
                    onOpenStorage = { nativeOverlay = "storage" },
                    onPixivPrefsChanged = {
                        webViews["pixiv"]?.evaluateJavascript(
                            pixivLocalStoragePrefsJs() + "location.reload();",
                            null,
                        )
                    },
                    onOpenAbout = {
                        aboutFromSettings = true
                        nativeOverlay = "about"
                    },
                )
            } else when (selectedTab) {
                TAB_HOME -> SourcesHubScreen(
                    isBikaLoggedIn = isLoggedIn,
                    onOpenSource = { selectedTab = it },
                    onOpenSearch = { selectedTab = TAB_SEARCH },
                )
                TAB_SEARCH -> UnifiedSearchScreen(
                    isBikaLoggedIn = isLoggedIn,
                    onOpenResult = { item ->
                        // All three sources now open the same native detail/reader overlay.
                        // Returning therefore lands back on this search tab, never inside Bika's native home.
                        nativeDetail = item
                    },
                    onOpenBika = { selectedTab = BIKA_SOURCE_TAB },
                    onOpenWebSearch = { source, query ->
                        when (source) {
                            UnifiedSource.JM -> openSourceSearch(JM_SOURCE_TAB, query)
                            UnifiedSource.PIXIV -> openSourceSearch(PIXIV_SOURCE_TAB, query)
                            else -> Unit
                        }
                    },
                )
                TAB_MINE -> MineScreen(
                    isBikaLoggedIn = isLoggedIn,
                    historyCount = UnifiedRouting.watchHistory().size,
                    onOpenHistory = { nativeOverlay = "history" },
                    onOpenSettings = { nativeOverlay = "settings" },
                    onOpenAbout = {
                        aboutFromSettings = false
                        nativeOverlay = "about"
                    },
                )
                BIKA_SOURCE_TAB -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                    ) {
                        SourceTopBar(
                            sourceKey = "bika",
                            sourceLabel = "哔咔 BIKA",
                            iconRes = R.drawable.ic_bika,
                            accent = BikaAccent,
                            badgeText = "原生",
                            onBack = {
                                if (bikaLaunchedFromSearch) {
                                    bikaLaunchedFromSearch = false
                                    selectedTab = TAB_SEARCH
                                } else {
                                    selectedTab = TAB_HOME
                                }
                            },
                            onSwitchSource = { selectedTab = it },
                        )
                        BikaApp(
                            appState = appState,
                            isLoggedIn = isLoggedIn,
                            onLogout = onLogout,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .consumeWindowInsets(WindowInsets.statusBars),
                            usePredictiveBack = usePredictiveBack,
                        )
                        if (bikaLaunchedFromSearch) {
                            BackHandler {
                                bikaLaunchedFromSearch = false
                                selectedTab = TAB_SEARCH
                            }
                        }
                    }
                }
                JM_SOURCE_TAB -> {
                    WebSourceScreen(
                        webView = jmWebView(),
                        sourceKey = "jm",
                        sourceLabel = "JMComic3",
                        iconRes = R.drawable.ic_source_jm,
                        accent = JmAccent,
                        badgeText = "网页版",
                        onExit = { selectedTab = TAB_HOME },
                        onSwitchSource = { selectedTab = it },
                    )
                }
                PIXIV_SOURCE_TAB -> {
                    WebSourceScreen(
                        webView = pixivWebView(),
                        sourceKey = "pixiv",
                        sourceLabel = "Pixiv Viewer",
                        iconRes = R.drawable.ic_source_pixiv,
                        accent = PixivAccent,
                        badgeText = "网页版",
                        onExit = { selectedTab = TAB_HOME },
                        onSwitchSource = { selectedTab = it },
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Bottom dock: app-level destinations only (首页 / 搜索 / 我的)
// ---------------------------------------------------------------------------

@Composable
private fun UnifiedBottomBar(
    selectedTab: Int,
    onSelect: (Int) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        shape = RoundedCornerShape(30.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        shadowElevation = 12.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DockItem("首页", null, Icons.Filled.Home, MaterialTheme.colorScheme.primary, selectedTab == TAB_HOME) { onSelect(TAB_HOME) }
            DockItem("搜索", null, Icons.Filled.Search, MaterialTheme.colorScheme.primary, selectedTab == TAB_SEARCH) { onSelect(TAB_SEARCH) }
            DockItem("我的", null, Icons.Filled.Person, MaterialTheme.colorScheme.primary, selectedTab == TAB_MINE) { onSelect(TAB_MINE) }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.DockItem(
    label: String,
    iconRes: Int?,
    navIcon: ImageVector?,
    accent: ComposeColor,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .weight(1f)
            .padding(horizontal = 3.dp)
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.14f) else ComposeColor.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(modifier = Modifier.height(30.dp).width(44.dp), contentAlignment = Alignment.Center) {
            when {
                iconRes != null -> Image(
                    painter = painterResource(iconRes),
                    contentDescription = label,
                    modifier = Modifier
                        .size(27.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .graphicsLayer { alpha = if (selected) 1f else 0.55f },
                )
                else -> Icon(
                    imageVector = navIcon ?: Icons.Filled.Person,
                    contentDescription = label,
                    tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.66f),
                    modifier = Modifier.size(27.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------------------
// Web source: compact top "source switcher" + persistent WebView
// ---------------------------------------------------------------------------

@Composable
private fun WebSourceScreen(
    webView: WebView,
    sourceKey: String,
    sourceLabel: String,
    iconRes: Int,
    accent: ComposeColor,
    badgeText: String,
    onExit: () -> Unit,
    onSwitchSource: (Int) -> Unit,
) {
    BackHandler {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            onExit()
        }
    }

    // The instance survives tab switches; only resume/pause around its attached lifetime.
    DisposableEffect(webView) {
        webView.onResume()
        onDispose {
            try {
                webView.onPause()
            } catch (_: Exception) {
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        SourceTopBar(
            sourceKey = sourceKey,
            sourceLabel = sourceLabel,
            iconRes = iconRes,
            accent = accent,
            badgeText = badgeText,
            onBack = onExit,
            onSwitchSource = onSwitchSource,
        )
        AndroidView(
            modifier = Modifier.fillMaxWidth().weight(1f),
            factory = {
                // The same WebView may still be parented by the previous AndroidView holder.
                // Detach it there so the new holder can adopt it without reloading the page.
                (webView.parent as? ViewGroup)?.removeView(webView)
                webView
            },
        )
    }
}

@Composable
private fun SourceTopBar(
    sourceKey: String,
    sourceLabel: String,
    iconRes: Int,
    accent: ComposeColor,
    badgeText: String,
    onBack: () -> Unit,
    onSwitchSource: (Int) -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(54.dp)
                .padding(start = 4.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_back),
                    contentDescription = "返回首页",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { menuExpanded = true }
                        .padding(start = 7.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painter = painterResource(iconRes),
                        contentDescription = sourceLabel,
                        modifier = Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = sourceLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = "切换来源",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    SourceMenuItem("首页", "三原色 · 全部来源", null, MaterialTheme.colorScheme.primary, selected = false, navIcon = Icons.Filled.Home) {
                        menuExpanded = false
                        onSwitchSource(TAB_HOME)
                    }
                    SourceMenuItem("搜索", "统一搜索三个来源", null, MaterialTheme.colorScheme.primary, selected = false, navIcon = Icons.Filled.Search) {
                        menuExpanded = false
                        onSwitchSource(TAB_SEARCH)
                    }
                    SourceMenuItem("哔咔", "原生 · 完整功能", R.drawable.ic_bika, BikaAccent, selected = sourceKey == "bika") {
                        menuExpanded = false
                        onSwitchSource(BIKA_SOURCE_TAB)
                    }
                    SourceMenuItem("JMComic3", "Web 模块", R.drawable.ic_source_jm, JmAccent, selected = sourceKey == "jm") {
                        menuExpanded = false
                        onSwitchSource(JM_SOURCE_TAB)
                    }
                    SourceMenuItem("Pixiv Viewer", "Web 模块", R.drawable.ic_source_pixiv, PixivAccent, selected = sourceKey == "pixiv") {
                        menuExpanded = false
                        onSwitchSource(PIXIV_SOURCE_TAB)
                    }
                    SourceMenuItem("我的 / 关于", "来源状态与版本", null, MaterialTheme.colorScheme.primary, selected = false) {
                        menuExpanded = false
                        onSwitchSource(TAB_MINE)
                    }
                }
            }
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

@Composable
private fun SourceMenuItem(
    label: String,
    hint: String,
    iconRes: Int?,
    accent: ComposeColor,
    selected: Boolean,
    navIcon: ImageVector? = null,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        onClick = onClick,
        leadingIcon = {
            if (iconRes != null) {
                Image(
                    painter = painterResource(iconRes),
                    contentDescription = label,
                    modifier = Modifier.size(26.dp).clip(RoundedCornerShape(7.dp)),
                )
            } else {
                Icon(
                    imageVector = navIcon ?: Icons.Filled.Person,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(24.dp),
                )
            }
        },
        text = {
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        trailingIcon = if (selected) {
            {
                Text(
                    text = "当前",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                )
            }
        } else null,
    )
}

// ---------------------------------------------------------------------------
// 我的 / 来源总览（v0.2 重做为卡片式仪表盘；统一资料库仍待 v0.3）
// ---------------------------------------------------------------------------

@Composable
private fun SourcesHubScreen(
    isBikaLoggedIn: Boolean,
    onOpenSource: (Int) -> Unit,
    onOpenSearch: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(bottom = 24.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Column(modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "三",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "三原色",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = "BIKA · JMComic3 · Pixiv Viewer",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "把喜欢的故事，收进同一个书架。",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "三个独立账号与方法，一套干净入口。点开来源即可继续。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                )
            }
        }

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(20.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(onClick = onOpenSearch),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 1.dp,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "搜索漫画、插画、作者…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "统一搜索 →",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            SectionTitle("内容来源", "三个源 · 各自登录")
            Spacer(Modifier.height(10.dp))
            SourceCard(
                title = "哔咔 BIKA",
                description = if (isBikaLoggedIn) "已登录 · 原生完整功能" else "未登录 · 原生完整功能，登录后解锁内容",
                tag = "原生",
                iconRes = R.drawable.ic_bika,
                accent = BikaAccent,
                onClick = { onOpenSource(BIKA_SOURCE_TAB) },
            )
            Spacer(Modifier.height(10.dp))
            SourceCard(
                title = "JMComic3",
                description = "已去启动更新与广告 · 独立账号与浏览记录",
                tag = "Web",
                iconRes = R.drawable.ic_source_jm,
                accent = JmAccent,
                onClick = { onOpenSource(JM_SOURCE_TAB) },
            )
            Spacer(Modifier.height(10.dp))
            SourceCard(
                title = "Pixiv Viewer",
                description = "插画 / 漫画 / 小说 / 动图 · 独立账号与配置",
                tag = "Web",
                iconRes = R.drawable.ic_source_pixiv,
                accent = PixivAccent,
                onClick = { onOpenSource(PIXIV_SOURCE_TAB) },
            )
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun MineScreen(
    isBikaLoggedIn: Boolean,
    historyCount: Int,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(bottom = 24.dp),
    ) {
        Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
            Text(
                text = "我的",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(14.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "三",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "三原色用户",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            if (isBikaLoggedIn) "哔咔已登录 · 各来源账号保持独立"
                            else "哔咔未登录 · 各来源账号保持独立",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(onClick = onOpenSettings),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 1.dp,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            "设置中心",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                "线路分流 · 搜索显示 · 作品偏好",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        "进入 →",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(22.dp))
            SectionTitle("我的空间", "统一资料库 · 本机保存")
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickTile("收藏", R.drawable.ic_bookmarks, Modifier.weight(1f))
                QuickTile(
                    label = "历史",
                    iconRes = R.drawable.ic_history,
                    modifier = Modifier.weight(1f),
                    subtitle = if (historyCount > 0) "$historyCount 条" else "暂无记录",
                    onClick = onOpenHistory,
                )
                QuickTile("下载", R.drawable.ic_arrow_down, Modifier.weight(1f))
                QuickTile(
                    label = "设置",
                    iconRes = R.drawable.ic_settings_24,
                    modifier = Modifier.weight(1f),
                    subtitle = "打开",
                    onClick = onOpenSettings,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "观看历史已统一记录在三原色本机，详情与阅读进度自动更新，点历史即可回到上次阅读；收藏、下载仍由各来源管理。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(22.dp))
            SectionTitle("关于", "$SANYUANSE_VERSION 公开版")
            Spacer(Modifier.height(10.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(onClick = onOpenAbout),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "三原色 · 三源合一",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "基于 BIKA 1.11.28 · JMComic3 2.0.26 · Pixiv Viewer（web 1.25.5）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "$SANYUANSE_VERSION · 个人爱好 · 非官方 · DeepSeek 人机协作 · 点击查看声明与来源",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "功能入口：首页 / 搜索 / 我的。哔咔、JM、Pixiv 都是来源。本项目为个人非商业爱好项目，不代表任何官方立场。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SectionTitle(title: String, hint: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = hint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SourceCard(
    title: String,
    description: String,
    tag: String,
    iconRes: Int,
    accent: ComposeColor,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(iconRes),
                    contentDescription = title,
                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accent.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = "打开 →",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = accent,
            )
        }
    }
}

@Composable
private fun QuickTile(
    label: String,
    iconRes: Int,
    modifier: Modifier = Modifier,
    subtitle: String = "规划中",
    onClick: (() -> Unit)? = null,
) {
    Surface(
        modifier = if (onClick != null) {
            modifier.clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick)
        } else {
            modifier
        },
        shape = RoundedCornerShape(18.dp),
        color = if (onClick != null) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = label,
                tint = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (onClick != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                textAlign = TextAlign.Center,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Source WebView creation + local asset interception
// ---------------------------------------------------------------------------

@SuppressLint("SetJavaScriptEnabled")
private fun createSourceWebView(
    context: Context,
    assetRoot: String,
    startUrl: String,
    sourceName: String,
    backgroundColor: Int,
): WebView {
    val startUri = Uri.parse(startUrl)
    val scheme = startUri.scheme ?: "https"
    val host = startUri.host ?: "localhost"
    return WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        setBackgroundColor(backgroundColor)
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            loadsImagesAutomatically = true
            mediaPlaybackRequiresUserGesture = false
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = false
            displayZoomControls = false
            setSupportZoom(false)
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            userAgentString = userAgentString + " BIKA-Unified/$sourceName"
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        webViewClient = LocalAssetWebViewClient(context.applicationContext, assetRoot, scheme, host)
        webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message,
            ): Boolean {
                val href = view.hitTestResult.extra
                if (!href.isNullOrBlank()) {
                    view.loadUrl(href)
                }
                return false
            }
        }
        setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            if (url.startsWith("http://") || url.startsWith("https://")) {
                try {
                    val request = DownloadManager.Request(Uri.parse(url))
                    request.addRequestHeader("User-Agent", userAgent)
                    request.addRequestHeader("Cookie", CookieManager.getInstance().getCookie(url) ?: "")
                    request.setMimeType(mimeType)
                    request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    request.setDestinationInExternalPublicDir(
                        Environment.DIRECTORY_DOWNLOADS,
                        URLUtil.guessFileName(url, contentDisposition, mimeType),
                    )
                    (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
                    Toast.makeText(context, "已加入系统下载", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(context, "下载失败：${e.message}", Toast.LENGTH_LONG).show()
                }
            } else {
                Toast.makeText(context, "$sourceName 的这类下载暂未接通（MVP）", Toast.LENGTH_SHORT).show()
            }
        }
        loadUrl(startUrl)
    }
}

private class LocalAssetWebViewClient(
    private val context: Context,
    private val assetRoot: String,
    private val assetScheme: String,
    private val assetHost: String,
) : WebViewClient() {

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        val uri = request.url
        if (!assetScheme.equals(uri.scheme, ignoreCase = true) || !assetHost.equals(uri.host, ignoreCase = true)) {
            return null
        }
        val rawPath = uri.path ?: "/"
        val rel = rawPath.trimStart('/').ifEmpty { "index.html" }
        if (rel.contains("..")) return null
        val root = assetRoot.trim('/')
        val candidates = mutableListOf("$root/$rel")
        val lastSegment = rel.substringAfterLast('/')
        val hasExtension = lastSegment.contains('.')
        val acceptsHtml = request.requestHeaders?.any {
            it.key.equals("Accept", ignoreCase = true) && it.value.contains("text/html", ignoreCase = true)
        } == true
        if (request.isForMainFrame || acceptsHtml || !hasExtension) {
            candidates.add("$root/index.html")
        }
        for (candidate in candidates) {
            try {
                val stream: InputStream = context.assets.open(candidate)
                return assetResponse(candidate, stream)
            } catch (_: FileNotFoundException) {
            } catch (_: Exception) {
            }
        }
        return WebResourceResponse(
            "text/plain",
            "utf-8",
            404,
            "Not Found",
            emptyMap(),
            "Not found: $rel".byteInputStream(),
        )
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val uri = request.url
        if (assetScheme.equals(uri.scheme, ignoreCase = true) && assetHost.equals(uri.host, ignoreCase = true)) {
            return false
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme == "http" || scheme == "https") {
            view.loadUrl(uri.toString())
            return true
        }
        return true
    }

    private fun assetResponse(path: String, stream: InputStream): WebResourceResponse {
        val ext = path.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val mime = when (ext) {
            "html", "htm" -> "text/html"
            "js", "mjs", "cjs" -> "application/javascript"
            "css" -> "text/css"
            "json", "map" -> "application/json"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "svg" -> "image/svg+xml"
            "ico" -> "image/x-icon"
            "bmp" -> "image/bmp"
            "avif" -> "image/avif"
            "woff" -> "font/woff"
            "woff2" -> "font/woff2"
            "ttf" -> "font/ttf"
            "otf" -> "font/otf"
            "eot" -> "application/vnd.ms-fontobject"
            "wasm" -> "application/wasm"
            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            "m3u8" -> "application/vnd.apple.mpegurl"
            "mp3" -> "audio/mpeg"
            "ogg" -> "audio/ogg"
            "wav" -> "audio/wav"
            "txt" -> "text/plain"
            "xml" -> "application/xml"
            else -> "application/octet-stream"
        }
        val encoding = when {
            mime.startsWith("text/") -> "utf-8"
            mime == "application/javascript" || mime == "application/json" ||
                mime == "image/svg+xml" || mime == "application/xml" -> "utf-8"
            else -> null
        }
        return WebResourceResponse(mime, encoding, 200, "OK", emptyMap(), stream)
    }
}
