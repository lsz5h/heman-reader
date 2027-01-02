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
import androidx.compose.material.icons.filled.Explore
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
import androidx.hilt.navigation.compose.hiltViewModel
import com.shizq.bika.R
import com.shizq.bika.navigation.ConnectedRoute
import com.shizq.bika.navigation.DiscoveryAction
import java.io.FileNotFoundException
import java.io.InputStream
import java.util.Locale

// v0.3 information architecture: the bottom dock only contains app-level
// destinations. Content sources are reached from Home / Search and shown as
// focused source screens with the compact top source bar.
private const val TAB_HOME = 0
private const val TAB_DISCOVER = 1
private const val TAB_SEARCH = 2
private const val TAB_MINE = 3
internal const val BIKA_SOURCE_TAB = 10
internal const val JM_SOURCE_TAB = 11
internal const val PIXIV_SOURCE_TAB = 12

private val BikaAccent = ComposeColor(0xFFE9548A)
private val JmAccent = ComposeColor(0xFFFF8A3D)
private val PixivAccent = ComposeColor(0xFF0E9BF0)

/**
 * 三原色 v0.11.1-alpha 的根界面。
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
    isDarkTheme: Boolean = false,
) {
    var selectedTab by rememberSaveable { mutableStateOf(TAB_HOME) }
    // v0.4: JM/Pixiv search results open this fully native detail/reader,
    // instead of navigating their WebViews to the original website pages.
    var nativeDetail by remember { mutableStateOf<UnifiedSearchItem?>(null) }
    // "settings" | "routing" | "storage" | "about" | "history" | "bika_login" | null —
    // an overlay above the current tab. It does not change the selected source.
    var nativeOverlay by remember { mutableStateOf<String?>(null) }
    // Settings sub-pages stay open underneath storage/routing/update/about so
    // returning from one of those lands back on the same category.
    var settingsCategory by remember { mutableStateOf(SettingsCategory.MAIN) }
    var searchReturnDetail by remember { mutableStateOf<UnifiedSearchItem?>(null) }
    var searchReturnTab by remember { mutableStateOf(TAB_HOME) }
    var searchReturnOverlay by remember { mutableStateOf<String?>(null) }
    val searchViewModel: UnifiedSearchViewModel = hiltViewModel()
    var offlineTask by remember { mutableStateOf<UnifiedDownloadTask?>(null) }
    var aboutFromSettings by remember { mutableStateOf(false) }
    val context = LocalContext.current
    remember(context) { UnifiedRouting.init(context) }
    // A login can also complete through the existing remembered-password
    // recovery instead of the overlay's submit button. Either way, close the
    // overlay back onto the page that requested login.
    LaunchedEffect(isLoggedIn) {
        if (isLoggedIn && nativeOverlay == "bika_login") {
            nativeOverlay = null
        }
    }
    // Long-lived WebView instances. Created lazily the first time a source is opened;
    // deliberately NOT destroyed on tab switches.
    val webViews = remember { mutableMapOf<String, WebView>() }
    var pendingJmSettings by remember { mutableStateOf(false) }
    var jmPageReady by remember { mutableStateOf(false) }
    var pixivNodeSyncedFor by remember { mutableStateOf<String?>(null) }
    val bikaTopRoute = appState.navigator.contentBackStack.lastOrNull()
    LaunchedEffect(bikaTopRoute) {
        val action = (bikaTopRoute as? ConnectedRoute.FeedRoute)?.action
        if (action is DiscoveryAction.AdvancedSearch) {
            UnifiedSearchBridge.remember(action.name, "哔咔")
        }
    }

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

    fun applyWebSourceAppearance(webView: WebView, sourceKey: String) {
        val dark = isDarkTheme
        val js = when (sourceKey) {
            "jm" ->
                "localStorage.setItem('darkMode',${JSONObject.quote(dark.toString())});" +
                    "document.documentElement.classList.toggle('dark',$dark);"
            "pixiv" ->
                "localStorage.setItem('PXV_DARK',${JSONObject.quote(if (dark) "true" else "")});" +
                    "document.documentElement.classList.toggle('dark',$dark);" +
                    "if(document.body){document.body.classList.toggle('dark',$dark);}"
            else -> return
        }
        webView.evaluateJavascript("(function(){try{$js}catch(e){}})()", null)
    }

    fun applyCachePolicyToWebView(webView: WebView) {
        webView.settings.cacheMode = if (UnifiedCachePolicy.diskCacheAllowed) {
            WebSettings.LOAD_DEFAULT
        } else {
            WebSettings.LOAD_NO_CACHE
        }
        if (!UnifiedCachePolicy.diskCacheAllowed) {
            runCatching { webView.clearCache(true) }
        }
    }

    LaunchedEffect(isDarkTheme) {
        webViews["jm"]?.let { applyWebSourceAppearance(it, "jm") }
        webViews["pixiv"]?.let { applyWebSourceAppearance(it, "pixiv") }
    }
    LaunchedEffect(UnifiedRouting.cacheMode, UnifiedCachePolicy.diskCacheAllowed) {
        webViews.values.forEach(::applyCachePolicyToWebView)
    }

    fun jmWebView(): WebView = webViews.getOrPut("jm") {
        createSourceWebView(
            context = context,
            assetRoot = "web/jm",
            startUrl = "http://localhost/index.html",
            sourceName = "JM",
            backgroundColor = Color.parseColor("#121212"),
            onPageFinished = { webView ->
                applyWebSourceAppearance(webView, "jm")
                jmPageReady = true
                if (pendingJmSettings) {
                    pendingJmSettings = false
                    webView.evaluateJavascript(
                        "sessionStorage.setItem('memberTab','11');location.href='/member';",
                        null,
                    )
                }
            },
            onUrlChanged = { url ->
                jmSearchQueryFromUrl(url)?.let { UnifiedSearchBridge.remember(it, "JMComic3") }
            },
        ).also(::applyCachePolicyToWebView)
    }

    fun pixivWebView(): WebView = webViews.getOrPut("pixiv") {
        createSourceWebView(
            context = context,
            assetRoot = "web/pixiv",
            startUrl = "https://localhost/index.html",
            sourceName = "Pixiv",
            backgroundColor = Color.WHITE,
            onPageFinished = { webView ->
                applyWebSourceAppearance(webView, "pixiv")
                // In automatic mode keep the bundled viewer on the node the
                // native client has actually reached successfully. The marker
                // prevents a reload loop when the page finishes again.
                val good = PixivRouteHealth.lastSuccessBase()
                if (UnifiedRouting.selectedPixivBase == null && good != null) {
                    if (pixivNodeSyncedFor != good) {
                        pixivNodeSyncedFor = good
                        webView.evaluateJavascript(
                            "(function(){try{var current=localStorage.getItem('HIBIAPI_BASE');" +
                                "if(current!=='${good.replace("'", "")}'){" +
                                "localStorage.setItem('HIBIAPI_BASE','${good.replace("'", "")}');" +
                                "location.reload();}}catch(e){}})()",
                            null,
                        )
                    }
                } else {
                    pixivNodeSyncedFor = null
                }
            },
            onUrlChanged = { url ->
                pixivSearchQueryFromUrl(url)?.let { UnifiedSearchBridge.remember(it, "Pixiv Viewer") }
            },
        ).also(::applyCachePolicyToWebView)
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

    fun openBikaLogin() {
        // Always start from LoginRoute, not from a previous registration screen.
        appState.navigator.resetAuthenticationStack()
        nativeOverlay = "bika_login"
    }

    fun openJmSettings() {
        nativeOverlay = null
        selectedTab = JM_SOURCE_TAB
        val webView = jmWebView()
        if (jmPageReady) {
            webView.evaluateJavascript(
                "sessionStorage.setItem('memberTab','11');location.href='/member';",
                null,
            )
        } else {
            pendingJmSettings = true
            webView.loadUrl("http://localhost/index.html")
        }
    }

    fun openPixivSettings() {
        nativeOverlay = null
        pixivWebView().loadUrl("https://localhost/setting")
        selectedTab = PIXIV_SOURCE_TAB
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

    val showBottomBar = selectedTab <= TAB_MINE && nativeDetail == null &&
        nativeOverlay == null && offlineTask == null
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                UnifiedBottomBar(
                    selectedTab = selectedTab,
                    onSelect = { nextTab ->
                        if (nextTab != TAB_SEARCH) {
                            searchReturnDetail = null
                            searchReturnOverlay = null
                        }
                        selectedTab = nextTab
                    },
                )
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            val detailItem = nativeDetail
            val overlay = nativeOverlay
            val offlineReaderTask = offlineTask
            // System back / predictive back must pop our overlay stack, not the Activity.
            // settings -> routing -> back goes to settings; settings/about -> back closes the overlay.
            BackHandler(
                enabled = detailItem == null && overlay != null && overlay != "bika_login",
            ) {
                if (overlay == "settings" && settingsCategory != SettingsCategory.MAIN) {
                    settingsCategory = SettingsCategory.MAIN
                } else {
                    nativeOverlay = when (overlay) {
                        "routing" -> "settings"
                        "storage" -> "settings"
                        "update" -> "settings"
                        "about" -> if (aboutFromSettings) "settings" else null
                        "settings" -> {
                            settingsCategory = SettingsCategory.MAIN
                            null
                        }
                        else -> null
                    }
                }
            }
            // App-level pages sit above Home. System back should return to Home
            // instead of closing the Activity; overlays and detail screens have
            // their own handlers and are not active here.
            BackHandler(
                enabled = detailItem == null && overlay == null &&
                    (selectedTab == TAB_DISCOVER ||
                        selectedTab == TAB_SEARCH ||
                        selectedTab == TAB_MINE),
            ) {
                if (selectedTab == TAB_SEARCH && searchReturnDetail != null) {
                    nativeDetail = searchReturnDetail
                    selectedTab = searchReturnTab
                    nativeOverlay = searchReturnOverlay
                    searchReturnDetail = null
                    searchReturnOverlay = null
                } else {
                    selectedTab = TAB_HOME
                }
            }
            if (offlineReaderTask != null) {
                UnifiedOfflineReaderScreen(
                    task = offlineReaderTask,
                    onBack = { offlineTask = null },
                )
            } else if (detailItem != null) {
                fun finishSearchTokenAction(handled: Boolean) {
                    if (handled) {
                        searchReturnDetail = detailItem
                        searchReturnTab = selectedTab
                        searchReturnOverlay = nativeOverlay
                        nativeDetail = null
                        nativeOverlay = null
                        selectedTab = TAB_SEARCH
                    } else {
                        Toast.makeText(
                            context,
                            "当前搜索无法这样修改，请至少保留一个关键词",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
                NativeDetailScreen(
                    item = detailItem,
                    onBack = { nativeDetail = null },
                    hasCurrentSearch = searchViewModel.state.chips.isNotEmpty(),
                    onTagAction = { tag, action ->
                        val handled = when (action) {
                            DetailTagAction.ADD_TO_CURRENT ->
                                searchViewModel.addTag(tag, detailItem.source)
                            DetailTagAction.EXCLUDE ->
                                searchViewModel.excludeTag(tag, detailItem.source)
                            DetailTagAction.NEW_SEARCH -> {
                                searchViewModel.submitTag(tag, detailItem.source)
                                true
                            }
                        }
                        finishSearchTokenAction(handled)
                    },
                    onCreatorAction = { name, kind, action ->
                        val handled = when (action) {
                            DetailTagAction.ADD_TO_CURRENT ->
                                searchViewModel.addCreator(name, kind, detailItem.source)
                            DetailTagAction.EXCLUDE ->
                                searchViewModel.excludeCreator(name, kind, detailItem.source)
                            DetailTagAction.NEW_SEARCH -> {
                                searchViewModel.submitCreator(name, kind, detailItem.source)
                                true
                            }
                        }
                        finishSearchTokenAction(handled)
                    },
                )
            } else if (overlay == "history") {
                UnifiedHistoryScreen(
                    onBack = { nativeOverlay = null },
                    onOpen = { historyItem ->
                        // Keep the history overlay underneath so Back returns to the list.
                        nativeDetail = historyItem
                    },
                )
            } else if (overlay == "favorites") {
                UnifiedFavoritesScreen(
                    onBack = { nativeOverlay = null },
                    onOpen = { favoriteItem -> nativeDetail = favoriteItem },
                )
            } else if (overlay == "downloads") {
                UnifiedDownloadsScreen(
                    onBack = { nativeOverlay = null },
                    onOpenOffline = { task -> offlineTask = task },
                )
            } else if (overlay == "about") {
                AboutLegalScreen(onBack = { nativeOverlay = if (aboutFromSettings) "settings" else null })
            } else if (overlay == "storage") {
                UnifiedStorageScreen(onBack = { nativeOverlay = "settings" })
            } else if (overlay == "update") {
                UnifiedUpdateScreen(onBack = { nativeOverlay = "settings" })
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
                )
            } else if (overlay == "bika_login") {
                BikaLoginOverlay(
                    appState = appState,
                    onCancel = { nativeOverlay = null },
                    onLoginSuccess = { nativeOverlay = null },
                    usePredictiveBack = usePredictiveBack,
                )
            } else if (overlay == "settings") {
                NativeSettingsCenter(
                    category = settingsCategory,
                    onCategoryChange = { settingsCategory = it },
                    onBack = {
                        if (settingsCategory != SettingsCategory.MAIN) {
                            settingsCategory = SettingsCategory.MAIN
                        } else {
                            nativeOverlay = null
                        }
                    },
                    onOpenRouting = { nativeOverlay = "routing" },
                    onOpenStorage = { nativeOverlay = "storage" },
                    onOpenUpdate = { nativeOverlay = "update" },
                    onOpenJmSettings = { openJmSettings() },
                    onOpenPixivSettings = { openPixivSettings() },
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
                TAB_HOME -> {
                    val homeViewModel: UnifiedHomeViewModel = hiltViewModel()
                    UnifiedHomeScreen(
                        isBikaLoggedIn = isLoggedIn,
                        onOpenSource = { selectedTab = it },
                        onOpenSearch = { selectedTab = TAB_SEARCH },
                        onOpenResult = { item -> nativeDetail = item },
                        onOpenBikaLogin = { openBikaLogin() },
                        viewModel = homeViewModel,
                    )
                }
                TAB_DISCOVER -> {
                    UnifiedDiscoverScreen(
                        isBikaLoggedIn = isLoggedIn,
                        onOpenResult = { item -> nativeDetail = item },
                        onOpenBikaLogin = { openBikaLogin() },
                    )
                }
                TAB_SEARCH -> UnifiedSearchScreen(
                    isBikaLoggedIn = isLoggedIn,
                    onOpenResult = { item ->
                        // All three sources now open the same native detail/reader overlay.
                        // Returning therefore lands back on this search tab, never inside Bika's native home.
                        searchReturnDetail = null
                        searchReturnOverlay = null
                        nativeDetail = item
                    },
                    onOpenBika = { openBikaLogin() },
                    onOpenWebSearch = { source, query ->
                        when (source) {
                            UnifiedSource.JM -> openSourceSearch(JM_SOURCE_TAB, query)
                            UnifiedSource.PIXIV -> openSourceSearch(PIXIV_SOURCE_TAB, query)
                            else -> Unit
                        }
                    },
                    viewModel = searchViewModel,
                )
                TAB_MINE -> MineScreen(
                    isBikaLoggedIn = isLoggedIn,
                    historyCount = UnifiedRouting.watchHistory().size,
                    favoriteCount = UnifiedFavorites.favorites.size,
                    downloadCount = UnifiedDownloads.tasks.size,
                    onOpenHistory = { nativeOverlay = "history" },
                    onOpenFavorites = { nativeOverlay = "favorites" },
                    onOpenDownloads = { nativeOverlay = "downloads" },
                    onOpenSettings = {
                        settingsCategory = SettingsCategory.MAIN
                        nativeOverlay = "settings"
                    },
                    onOpenAbout = {
                        aboutFromSettings = false
                        nativeOverlay = "about"
                    },
                )
                BIKA_SOURCE_TAB -> {
                    // BikaApp's NavDisplay pops its own back stack. Only when Bika is
                    // at its root (login or Dashboard) should back leave the source
                    // and return to the unified screen, never to the system launcher.
                    val bikaStackDepth = if (isLoggedIn) {
                        appState.navigator.contentBackStack.size
                    } else {
                        appState.navigator.authenticationBackStack.size
                    }
                    val exitBika = {
                        selectedTab = TAB_HOME
                    }
                    BackHandler(enabled = bikaStackDepth <= 1) {
                        exitBika()
                    }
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
                            onBack = exitBika,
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
// Bottom dock: app-level destinations only (首页 / 发现 / 搜索 / 我的)
// ---------------------------------------------------------------------------

@Composable
private fun UnifiedBottomBar(
    selectedTab: Int,
    onSelect: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DockItem("首页", null, Icons.Filled.Home, MaterialTheme.colorScheme.primary, selectedTab == TAB_HOME) { onSelect(TAB_HOME) }
            DockItem("发现", null, Icons.Filled.Explore, MaterialTheme.colorScheme.primary, selectedTab == TAB_DISCOVER) { onSelect(TAB_DISCOVER) }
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
    Column(
        modifier = Modifier
            .weight(1f)
            .padding(horizontal = 3.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(modifier = Modifier.height(24.dp).width(40.dp), contentAlignment = Alignment.Center) {
            when {
                iconRes != null -> Image(
                    painter = painterResource(iconRes),
                    contentDescription = label,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .graphicsLayer { alpha = if (selected) 1f else 0.55f },
                )
                else -> Icon(
                    imageVector = navIcon ?: Icons.Filled.Person,
                    contentDescription = label,
                    tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.66f),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(1.dp))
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
        color = MaterialTheme.colorScheme.background,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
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
                        .clickable { menuExpanded = true }
                        .padding(start = 7.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painter = painterResource(iconRes),
                        contentDescription = sourceLabel,
                        modifier = Modifier.size(28.dp).clip(RoundedCornerShape(4.dp)),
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
                    SourceMenuItem("发现", "三源榜单与频道", null, MaterialTheme.colorScheme.primary, selected = false, navIcon = Icons.Filled.Explore) {
                        menuExpanded = false
                        onSwitchSource(TAB_DISCOVER)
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
                    modifier = Modifier.size(26.dp).clip(RoundedCornerShape(4.dp)),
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
        Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(4.dp))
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
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "三原色",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "BIKA · JMComic3 · Pixiv Viewer",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .clickable(onClick = onOpenSearch)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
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
            }
        }
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(18.dp))
            SectionTitle("内容来源", "独立账号")
            Spacer(Modifier.height(6.dp))
            SourceCard(
                title = "哔咔 BIKA",
                description = if (isBikaLoggedIn) "已登录" else "未登录",
                tag = "原生",
                iconRes = R.drawable.ic_bika,
                accent = BikaAccent,
                onClick = { onOpenSource(BIKA_SOURCE_TAB) },
            )
            Spacer(Modifier.height(4.dp))
            SourceCard(
                title = "JMComic3",
                description = "独立账号",
                tag = "Web",
                iconRes = R.drawable.ic_source_jm,
                accent = JmAccent,
                onClick = { onOpenSource(JM_SOURCE_TAB) },
            )
            Spacer(Modifier.height(4.dp))
            SourceCard(
                title = "Pixiv Viewer",
                description = "独立账号",
                tag = "Web",
                iconRes = R.drawable.ic_source_pixiv,
                accent = PixivAccent,
                onClick = { onOpenSource(PIXIV_SOURCE_TAB) },
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun MineScreen(
    isBikaLoggedIn: Boolean,
    historyCount: Int,
    favoriteCount: Int,
    downloadCount: Int,
    onOpenHistory: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenDownloads: () -> Unit,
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
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(4.dp))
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
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        if (isBikaLoggedIn) "哔咔已登录" else "哔咔未登录",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .clickable(onClick = onOpenSettings)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "设置中心",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "线路 · 更新 · 存储 · 偏好",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    "进入",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(22.dp))
            SectionTitle("我的空间", "本机")
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickTile(
                    label = "收藏",
                    iconRes = R.drawable.ic_bookmarks,
                    modifier = Modifier.weight(1f),
                    subtitle = if (favoriteCount > 0) "$favoriteCount 条" else "暂无收藏",
                    onClick = onOpenFavorites,
                )
                QuickTile(
                    label = "历史",
                    iconRes = R.drawable.ic_history,
                    modifier = Modifier.weight(1f),
                    subtitle = if (historyCount > 0) "$historyCount 条" else "暂无记录",
                    onClick = onOpenHistory,
                )
                QuickTile(
                    label = "下载",
                    iconRes = R.drawable.ic_arrow_down,
                    modifier = Modifier.weight(1f),
                    subtitle = if (downloadCount > 0) "$downloadCount 项" else "暂无下载",
                    onClick = onOpenDownloads,
                )
                QuickTile(
                    label = "设置",
                    iconRes = R.drawable.ic_settings_24,
                    modifier = Modifier.weight(1f),
                    subtitle = "打开",
                    onClick = onOpenSettings,
                )
            }
            Spacer(Modifier.height(18.dp))
            SectionTitle("关于", "$SANYUANSE_VERSION 公开版")
            Spacer(Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(onClick = onOpenAbout)
                    .padding(vertical = 6.dp),
            ) {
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
                    "$SANYUANSE_VERSION · 非官方 · DeepSeek 人机协作 · 点击查看声明与来源",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = title,
            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(4.dp)),
        )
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
                Text(
                    text = tag,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = accent,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = "打开",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = accent,
        )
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
    Column(
        modifier = if (onClick != null) {
            modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 8.dp)
        } else {
            modifier.padding(vertical = 8.dp)
        },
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
    onPageFinished: ((WebView) -> Unit)? = null,
    onUrlChanged: ((String) -> Unit)? = null,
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
        webViewClient = LocalAssetWebViewClient(
            context.applicationContext,
            assetRoot,
            scheme,
            host,
            onPageFinished,
            onUrlChanged,
        )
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
    private val onPageFinished: ((WebView) -> Unit)? = null,
    private val onUrlChanged: ((String) -> Unit)? = null,
) : WebViewClient() {

    private fun notifyLocalUrl(url: String) {
        val uri = Uri.parse(url)
        if (assetScheme.equals(uri.scheme, ignoreCase = true) &&
            assetHost.equals(uri.host, ignoreCase = true)
        ) {
            onUrlChanged?.invoke(url)
        }
    }

    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
        super.doUpdateVisitedHistory(view, url, isReload)
        notifyLocalUrl(url)
    }

    override fun onPageFinished(view: WebView, url: String) {
        super.onPageFinished(view, url)
        val uri = Uri.parse(url)
        if (assetScheme.equals(uri.scheme, ignoreCase = true) &&
            assetHost.equals(uri.host, ignoreCase = true)
        ) {
            onUrlChanged?.invoke(url)
            onPageFinished?.invoke(view)
        }
    }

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
