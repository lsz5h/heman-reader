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

Since **v0.11**, results are no longer truncated to a fixed 10/20/30 card cap. Each `SourceSearchState` also carries `hasMore`, `nextPage`, `totalKnown`, `loadingMore` and `loadMoreError`. Page 1 is fetched on submit; `loadMore(source)` fetches only that source's next and appends it, de-duplicating by id. A new query or per-source retry cancels that source's pending load-more job. When a later segment fails, already loaded cards remain and the footer offers retry. `UnifiedSearchScreen` uses a `LazyVerticalGrid` + `derivedStateOf` on the last visible item to auto-load near the end (only when the current list is non-empty), plus a full-span footer with an explicit 「加载更多」 button. Each source pages independently; switching tabs does not refetch. Bika/JM report a real server `total`; Pixiv has no numeric total, so it is shown as loaded-count/“还有更多” instead.

### Query planning (v0.11.2)

`SearchKeywordPlanner` is a pure offline mapper: canonical Chinese label/common alias → per-source query variants. Since v0.12 its entries come from the JSON asset described below; the UI suggestion chips are `suggestedLabels` (原神 / 初音未来 / 蔚蓝档案 / Fate/stay night / 葬送的芙莉莲 / 同人) and no longer mix Japanese or drop uncertain generic terms into Pixiv. Examples: 初音未来 → Bika/JM primary `初音未来`, Pixiv primary `初音ミク`; 蔚蓝档案 → Pixiv `ブルーアーカイブ`; 葬送的芙莉莲 → Pixiv `葬送のフリーレン`. Anything not matched passes through trimmed/whitespace-collapsed unchanged. Lookup normalization is NFKC + case-fold + letters/digits only, so full-width/case/punctuation variants hit the same entry.

`UnifiedSearchViewModel.search()` computes a `SearchQueryPlan` and uses its `canonicalQuery` for the box/history/stale guard. Each source calls `fetchFirstPage`: try the first (primary) variant; if its first page has no visible items, try the next variant (errors also fall through to the next variant, and if all later variants fail an earlier empty result is kept). The variant that produced the state is stored in `SourceSearchState.appliedQuery`. `loadMore` and retries reuse that exact variant, so localization never changes in the middle of a paginated source list. `UnifiedRouting.recentSearches()` / `addSearchQuery()` also normalize stored history labels, so old `初音ミク` chips become `初音未来` and deduplicate with the canonical entry. Titles/authors remain the source's original metadata; no machine translation.

### Search alias dictionary + type-ahead (v0.12.0)

`assets/search_aliases.json` (schemaVersion 1, 802 entries, ~645 KB) is the data source. It is produced offline by `scripts/build_search_aliases.py` from popular AniList anime/manga titles & synonyms, bangumi-data v0.3.242 Chinese/English translations (CC-BY-4.0) and curated game/character/tag seeds; only titles, synonyms, canonical labels and query variants are stored. Top-level `suggested` holds the six chips. Each entry has `id`, `display`, `type`, `titles{zh,ja,en,romaji}`, `synonyms`, `queries{bika,jm,pixiv}`.

`SearchKeywordPlanner.init(context)` runs from `BikaApplication.onCreate` and indexes the asset: `canonicalIndex` (normalized display → entry), `aliasIndex` (normalized title/synonym → entries), `byId`, plus ordered entries for suggestions. Lookup normalization is NFKC + case-fold + only letters/digits, so punctuation/space/case/full-width variants match the same key. `plan(raw)` auto-maps an exact canonical display or a unique alias with at least 3 chars; ambiguous/short alias matches are left raw. `candidates(raw)` does whole-word prefix matching for Latin queries (then 4+ char substring) and substring matching for CJK, returning up to 6 entries in popularity/manual order with a Japanese/English subtitle. `isAmbiguous(raw)` identifies shared aliases; `planById(id)` lets the UI use an explicit candidate even when the raw text is short or ambiguous.

`UnifiedSearchScreen` renders a compact candidate panel below the search field when typed text yields candidates (excluding an already selected exact display), and hides it when the query equals the searched canonical label unless ambiguous. Tapping a row calls `submitCandidate(id)`, which resolves the plan by id and goes through the same `beginSearch`/`fetchFirstPage`/`appliedQuery` path as a keyboard search, so pagination and retries remain on the chosen source-language variant. Search history still stores canonical labels. The dictionary is bundled in the APK; no network lookup or translation is performed at search time.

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

Uses the official `BikaDataSource.advancedSearch(content, categories = emptyList(), sort = MOST_LIKED, page = page)` from `core:network`; no separate HTTP client is needed and Bika’s own auth/DNS stack applies. The requested page comes from `SourceSearchState.nextPage`; `PageData.nextPageKey(page)` follows Bika’s `pages` field (and stops on an empty page), while blocked-tag filtering is applied to each fetched page. `total` remains the server total before that local filter.

### JM adapter (`JmSearchClient`)

Derived from the bundled JM web client’s API usage (version 2.0.26):

1. Discover the current API hosts: fetch the `newsvr-*.txt` host-list endpoints, decrypt the AES-ECB/PKCS5 envelope with the key derived from the web client’s own constant, parse `Server[]`. A short fallback list is used if discovery fails.
2. Requests carry `Tokenparam: <epoch-seconds>,2.0.26` and `Token: md5(seconds + app token)` plus a mobile User-Agent.
3. Responses contain base64 AES-256-ECB data (strictly speaking: key = hex string of `md5(seconds + response secret)`, encoded UTF-8). Both keys shipped by the web client are tried.
4. Endpoints used:
   - `GET search?search_query=…&o=mr&page=N` → search list (the live API returns up to 80 works per page);
   - `GET album?id=…` → title/authors/tags/description/total_photos;
   - `GET comic_read?id=…` → `scramble_id`, page count and image URLs.

Search fetches the requested page and sets `hasMore` from `page × 80 < total` (plus a non-empty page). No credentials are stored by this client. API constants are those of the third-party client and can change when the source app changes. `measureLatency(host)` performs one real signed search on that exact host and returns the end-to-end milliseconds (including TLS, decryption and JSON parse), or `null` on failure/timeout; it is used only by the routing centre's latency test.

### Pixiv adapter (`PixivSearchClient`)

Uses the same public HibiAPI node family as Pixiv Viewer 1.6 (default `https://api.cocomi.eu.org/api/pixiv`, plus independent fallbacks including `hibi-nx.fly.dev`, `hibi-hn` nodes, etc.). Search calls `GET /search?word=…&page=N&search_target=partial_match_for_tags&sort=date_desc`. Detail calls `GET /illust?id=…` and reads `meta_pages` or `meta_single_page`. Search `hasMore` is derived from the presence of a non-blank `next_url` and a non-empty raw `illusts` array; `totalKnown = false` because HibiAPI gives no grand total. R18/tag/artist filters still run on every fetched page, so a segment can show fewer cards than the API returned. `measureLatency(base)` runs one real search per node for the routing centre test and returns end-to-end milliseconds or `null`.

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
- `recentSearches` (newline-separated local history).

`NativeSettingsCenter` is a categorized native hub: routing card, segmented-search info, Bika storage manager entry, source content preferences, the GitHub update card, and about. Bika settings remain fully native inside Bika. JM/Pixiv deep settings are not yet bridged item-by-item. Since v0.11 the `UnifiedRoot` overlay `"storage"` renders Bika's `StorageManagerScreen`; that screen reloads storage info in a `LaunchedEffect` on every entry because the Activity-scoped ViewModel can otherwise retain stale disk numbers from an earlier visit.

`NativeRoutingCenter`:

- JM: loads `availableHosts()` from the native client; selecting one persists it, reorders native requests to try it first, and pushes `localStorage.apiUrl = "https://<host>/"` + reload to an existing JM WebView.
- Pixiv: lists native client bases; selecting one persists it, reorders native requests, and writes `localStorage.HIBIAPI_BASE` + reload to an existing Pixiv WebView.
- Bika: entry opens Bika’s native `DnsSettingsRoute` (direct-IP / latency / best line logic already lives there).
- v0.11 latency tests: `测试全部线路延迟` starts concurrent `measureLatency` calls for every JM host or Pixiv node, fills each row with `ms` or `超时 / 不可用`, and shows a fastest-successful hint. Tests send one real search request per line with the client's ~14 s call timeout; they never change the selected route. Auto mode still means try the candidate list in order, falling back on failure; automatic “pick fastest” is not implemented.

## GitHub update checking (v0.11)

`UnifiedUpdate.kt` is a small public-GitHub API client with no login token. `GitHubUpdateChecker.check()` reads `GET https://api.github.com/repos/lsz5h/sanyuanse/releases?per_page=50` as an anonymous request, ignores drafts, parses `vMAJOR.MINOR.PATCH-…` tags with `parseSanyuanVersion`, and chooses the highest semantic version (pre-release suffixes do not affect ordering). It compares that with `SANYUANSE_VERSION` (currently `v0.12.0-alpha`; upstream `versionName` stays `1.11.28` for package/display continuity). When an update exists it selects the asset whose filename ends with `-<Build.SUPPORTED_ABIS first supported>.apk` (or a universal APK). The settings card uses `LocalUriHandler` to open the GitHub release page or that APK URL in the browser — there is no token, no silent download and no installer permission request. Errors are shown inline with retry and an “open GitHub Releases” fallback.

## Compact UI (v0.11.1)

`UnifiedSearchScreen` deliberately has no page title/subtitle anymore: the top area is just the search field (12 dp side padding, 4 dp top). When no query is submitted, `SearchIntro` renders only compact recent-search chips and keyword suggestion chips; the large explanatory cards were removed. After a search, `SearchResults` goes straight to a compact 3-tab source row (no duplicate query/count header); counts live inside the tabs and the footer handles load-more state. The grid uses 12 dp side padding, 10 dp gaps, a 148 dp adaptive column minimum; `UnifiedResultCard` uses 6 dp padding and a 0.70 poster aspect ratio so cover art occupies more of each card. `UnifiedBottomBar` uses a 50 dp inner height, 3 dp vertical margin, 24 dp corners and 22 dp icons. The same pass removed slogan/explanatory paragraphs from the Home hero, Mine/History/Detail screens and Settings hub while keeping content warnings, step hints and legal/about text. Note: the new `docs/assets/screenshots/{home,search,mine}.png` were captured from the v0.11.1/v0.11.2 full internal builds for UI review; public behavior is the same native shell.

## Search return path from Bika

Bika search results navigate inside Bika’s own Navigation3 stack (`ConnectedRoute.UnitedDetailRoute`). Sanyuanse sets `bikaLaunchedFromSearch = true`; while in the Bika source, an additional host `BackHandler` composed after `BikaApp` and the source top-bar back button return to `TAB_SEARCH`. Leaving Bika clears the flag. This is a pragmatic interception layer, not a full multi-back-stack navigation rewrite; see ROADMAP.

## Assets and branding

The app icon is generated from the three source logos into a red/yellow/blue radial clock-like three-part composition with 120° sectors. Sources are credited in THIRD_PARTY_NOTICES. The working title and icons may change; the package id `com.shizq.bika.unified` is intentionally distinct from official Bika so both can coexist.

## Deliberately omitted from Git

- All web bundles under `app/src/main/assets/web/{jm,pixiv}` (see BUILDING).
- Upstream `app/appkey.jks` was removed from the public tree; debug builds use local/env signing as described in BUILDING.
- Any built APKs, Gradle caches/tools, account state, or local paths.
