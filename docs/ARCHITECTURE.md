# Architecture

Sanyuanse is a fork of Bika that adds a thin unified shell on top of the existing multi-module Compose app. Upstream Bika remains responsible for its own account, reader, downloads, DNS and settings modules.

## Module map

```
:app                         application entry, Unified* UI/viewmodels, Hilt setup, resources
:core:model                  small shared models (BIKA ComicSummary, …)
:core:network                BikaDataSource, Ktor/OkHttp network stack, API models
:core:data                   repositories, paging sources, preferences (Bika)
:core:ui, core:common, …     design/system helpers
:feature:comicdetail         Bika native detail
:feature:reader              Bika native reader
:feature:settings            Bika native settings (including DNS direct/split routing)
:sync:work                   Bika background sync
```

All Sanyuanse-specific source code is in `app/src/main/kotlin/com/shizq/bika/ui/` unless noted.

## App shell

`MainActivity` keeps Bika’s original state/theme/edge-to-edge setup and passes its existing `AppState` into `UnifiedRoot` instead of rendering `BikaApp` directly.

`UnifiedRoot` is a `Scaffold` with an app-level state machine:

- Bottom destinations (`UnifiedBottomBar`): **首页 / 搜索 / 我的**. The dock is a floating, rounded Material surface; brand names are no longer top-level navigation.
- Content destinations:
  - `TAB_HOME` → `SourcesHubScreen` (brand header, search entry, three source cards);
  - `TAB_SEARCH` → `UnifiedSearchScreen`;
  - `TAB_MINE` → `MineScreen` (profile card, settings entry, planned library tiles, about);
  - `BIKA_SOURCE_TAB` → `SourceTopBar` + the original `BikaApp`;
  - `JM_SOURCE_TAB` / `PIXIV_SOURCE_TAB` → `WebSourceScreen` (source top bar + persistent WebView).
- Native overlays: `nativeDetail` (native detail/reader for JM/Pixiv) and `nativeOverlay` (`settings` / `routing`). Both hide the bottom dock. System back is handled by Compose `BackHandler`.

### Persistent web sources

`UnifiedRoot` owns `remember { mutableMapOf<String, WebView>() }`. Each of JM and Pixiv is created once by `createSourceWebView(...)` and reused across tab switches:

- `AndroidView(factory = { detach from old parent; return existing WebView })`;
- `DisposableEffect(webView)` calls `onResume()` when attached and `onPause()` when the tab is left;
- only `UnifiedRoot`’s disposal destroys the WebViews;
- `MainActivity` declares `configChanges` for orientation/size so rotation does not recreate the Activity and wipe the instances.

Assets are intercepted by `LocalAssetWebViewClient.shouldInterceptRequest`. The origins mimic each upstream Capacitor app:

| Source | Local origin | Asset root |
|---|---|---|
| JM | `http://localhost/index.html` | `assets/web/jm` |
| Pixiv | `https://localhost/index.html` | `assets/web/pixiv` |

Unknown extensionless paths fall back to `index.html` for SPA routes. MIME types are mapped manually and responses are served from the APK asset stream. `network_security_config.xml` allows cleartext for localhost/JM compatibility.

Navigation inside a web source is handled first by `WebView.goBack()`; when there is no web history, back returns home. Explicitly opening a search URL/detail in the same WebView appends to its history — that is intentional for browser-like navigation.

## Native unified search (v0.3b+)

`UnifiedSearchViewModel` owns three independent `SourceSearchState`s: `bika`, `jm`, `pixiv`. A submitted query starts three coroutines concurrently and publishes each result as soon as it arrives. A stale-response guard compares `state.searchedQuery` with the query captured by each job. Cancelling a search cancels old jobs. Retrying can be per-source or all sources. Search history lives in `UnifiedRouting` SharedPreferences: up to 20 entries, deduplicated case-insensitively, newest first.

Normalized result model:

```kotlin
enum class UnifiedSource { BIKA, JM, PIXIV }

data class UnifiedSearchItem(
    val source: UnifiedSource,
    val id: String,
    val title: String,
    val author: String,
    val coverUrl: String? = null,
    val category: String? = null,
    val mediaKind: String? = null,
)
```

### Bika adapter

Uses the official `BikaDataSource.advancedSearch(content, categories = emptyList(), sort = MOST_LIKED, page = 1)` from `core:network`; no separate HTTP client is needed and Bika’s own auth/DNS stack applies.

### JM adapter (`JmSearchClient`)

Derived from the bundled JM web client’s API usage (version 2.0.26):

1. Discover the current API hosts: fetch the `newsvr-*.txt` host-list endpoints, decrypt the AES-ECB/PKCS5 envelope with the key derived from the web client’s own constant, parse `Server[]`. A short fallback list is used if discovery fails.
2. Requests carry `Tokenparam: <epoch-seconds>,2.0.26` and `Token: md5(seconds + app token)` plus a mobile User-Agent.
3. Responses contain base64 AES-256-ECB data (strictly speaking: key = hex string of `md5(seconds + response secret)`, encoded UTF-8). Both keys shipped by the web client are tried.
4. Endpoints used:
   - `GET search?search_query=…&o=mr&page=1` → search list;
   - `GET album?id=…` → title/authors/tags/description/total_photos;
   - `GET comic_read?id=…` → `scramble_id`, page count and image URLs.

Only page 1 of search is fetched. No credentials are stored by this client. API constants are those of the third-party client and can change when the source app changes.

### Pixiv adapter (`PixivSearchClient`)

Uses the same public HibiAPI node family as Pixiv Viewer 1.6 (default `https://api.cocomi.eu.org/api/pixiv`, plus independent fallbacks including `hibi-nx.fly.dev`, `hibi-hn` nodes, etc.). Search calls `GET /search?word=…&page=1&search_target=partial_match_for_tags&sort=date_desc`. Detail calls `GET /illust?id=…` and reads `meta_pages` or `meta_single_page`.

Image URLs are rewritten from `i.pximg.net` to the viewer's usual `i.pixiv.re` image proxy. The public nodes are third-party services that may rate-limit or disappear. Native clients are not affiliated with Pixiv.

## Native detail and readers

`NativeDetailViewModel` has two independent state machines:

- `NativeDetailState`: `Loading` → `Jm(JmAlbumDetail)` / `Pixiv(PixivDetail)` / `Error`.
- `NativeReaderState`: `Closed` → `Loading` → `Manga(title, pages)` or `Illustration(title, urls)` / `Error`.

`NativeDetailScreen` renders a native Material 3 detail page. Opening the reader changes state inside the same overlay; back first closes the reader, then closes the detail and restores the search page (the activity-scoped `UnifiedSearchViewModel` keeps query and results).

### Shared manga reader

`MangaNativeReader` is used by JM comics and Pixiv `type=manga` works. It is a dark, immersive vertical reader with a fixed bottom bar (progress indicator, previous/next buttons, `current / total`). Pages are loaded lazily in a `LazyColumn`; each page has loading/error/retry UI.

- JM pages go through `JmPageLoader.load(...)`: OkHttp download, BitmapFactory decode, then `descrambleIfNeeded(...)`.
- Pixiv manga pages use `JmPageLoader.loadPlain(url)` and need no slice rearrangement.

### JM page descrambling

The port follows the bundled web client’s `utils/Function.js :: scramble_image` / `get_num` behavior:

- No rearrangement for `.gif` URLs or when `albumId < scrambleId`.
- Otherwise compute MD5 of `albumId + pageName` (page filename without extension, e.g. `00001`), take the last hex character’s ASCII code.
  - album ids `268850..421925`: `code %= 10`
  - album ids `>= 421926`: `code %= 8`
- Map `0..9` to slice counts `2,4,6,8,10,12,14,16,18,20`.
- Redraw slices bottom-to-top with remainder handled at the top slice (see code for exact rect mapping).

This was checked against a real page offline; it is not a generic image-scrambling framework.

### Pixiv gallery viewer

`type=illust` works stay on `NativeReaderState.Illustration`: `PixivNativeReader` is a dark, full-screen `HorizontalPager` over original image URLs (through the image proxy) with page indicator. Pinch-zoom and saving are not implemented yet.

## Settings and routing

`UnifiedRouting` is an app-local `SharedPreferences` facade (`unified_native_settings`) holding only unified-shell choices:

- `selectedJmHost` / `selectedPixivBase` (nullable = auto fallback order);
- `searchResultLimit` (10/20/30; applied when mapping search results);
- `recentSearches` (newline-separated local history).

`NativeSettingsCenter` is a categorized native hub: routing card, search-result limit control, source-settings entries (Bika native settings route, JM source page, Pixiv `/setting`), about. Bika settings remain fully native inside Bika. JM/Pixiv deep settings are not yet bridged item-by-item.

`NativeRoutingCenter`:

- JM: loads `availableHosts()` from the native client; selecting one persists it, reorders native requests to try it first, and pushes `localStorage.apiUrl = "https://<host>/"` + reload to an existing JM WebView.
- Pixiv: lists native client bases; selecting one persists it, reorders native requests, and writes `localStorage.HIBIAPI_BASE` + reload to an existing Pixiv WebView.
- Bika: entry opens Bika’s native `DnsSettingsRoute` (direct-IP / latency / best line logic already lives there).
- No live latency probing or automatic fastest selection yet. Auto mode means: try the candidate list in order, falling back on failure.

## Search return path from Bika

Bika search results navigate inside Bika’s own Navigation3 stack (`ConnectedRoute.UnitedDetailRoute`). Sanyuanse sets `bikaLaunchedFromSearch = true`; while in the Bika source, an additional host `BackHandler` composed after `BikaApp` and the source top-bar back button return to `TAB_SEARCH`. Leaving Bika clears the flag. This is a pragmatic interception layer, not a full multi-back-stack navigation rewrite; see ROADMAP.

## Assets and branding

The app icon is generated from the three source logos into a red/yellow/blue radial clock-like three-part composition with 120° sectors. Sources are credited in THIRD_PARTY_NOTICES. The working title and icons may change; the package id `com.shizq.bika.unified` is intentionally distinct from official Bika so both can coexist.

## Deliberately omitted from Git

- All web bundles under `app/src/main/assets/web/{jm,pixiv}` (see BUILDING).
- Upstream `app/appkey.jks` was removed from the public tree; debug builds use local/env signing as described in BUILDING.
- Any built APKs, Gradle caches/tools, account state, or local paths.
