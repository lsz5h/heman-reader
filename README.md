<div align="center">

<img src="docs/assets/icon.png" width="132" alt="Sanyuanse icon: an original rounded square split into pure red, yellow and blue clock-like sectors, with no third-party logo artwork">

# 三原色 · Sanyuanse

**一个原生 Android 外壳里的三源漫画 / 插画阅读器**<br>
**One native Android reader for Bika, JMComic3 and Pixiv.**

[![release](https://img.shields.io/github/v/release/lsz5h/sanyuanse?include_prereleases&label=release&color=orange)](https://github.com/lsz5h/sanyuanse/releases)
[![downloads](https://img.shields.io/github/downloads/lsz5h/sanyuanse/total?label=downloads&color=brightgreen)](https://github.com/lsz5h/sanyuanse/releases)
[![CI](https://img.shields.io/github/actions/workflow/status/lsz5h/sanyuanse/android-ci.yml?branch=main&label=CI)](https://github.com/lsz5h/sanyuanse/actions/workflows/android-ci.yml)
[![license](https://img.shields.io/github/license/lsz5h/sanyuanse?label=license&color=orange)](LICENSE)
![platform](https://img.shields.io/badge/platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white)
[![stars](https://img.shields.io/github/stars/lsz5h/sanyuanse?label=stars&color=blue)](https://github.com/lsz5h/sanyuanse/stargazers)

非官方 · 非商业 · 个人爱好项目 · 当前版本 **v0.12.0-alpha**

[**⬇ 下载 APK**](#download) · [截图](#screenshots) · [常见问题](#faq) · [架构](docs/ARCHITECTURE.md) · [构建](docs/BUILDING.md) · [参与贡献](CONTRIBUTING.md) · [更新日志](CHANGELOG.md)

</div>

> **三原色 / Sanyuanse**（formerly Heman / 合漫）是一个非商业的个人爱好项目，不是任何上游服务的官方应用。
>
> This repository contains source code only: no third-party web bundle, APK, account token or signing key is committed. A **clean developer-preview APK** built from this public source is attached to [GitHub Releases](https://github.com/lsz5h/sanyuanse/releases). See [Third-party assets and licensing](#third-party-assets-and-licensing).

---

<a id="download"></a>

## 下载 · Download

**当前开发者预览：v0.12.0-alpha**（2026-12-27） · [Release notes](https://github.com/lsz5h/sanyuanse/releases/tag/v0.12.0-alpha) · [全部版本](https://github.com/lsz5h/sanyuanse/releases) · [更新日志](CHANGELOG.md)

| 你的设备 | 推荐 APK | 大小 |
| --- | --- | ---: |
| 近几年大多数 Android 手机（64 位） | [⬇ sanyuanse-v0.12.0-alpha-clean-arm64-v8a.apk](https://github.com/lsz5h/sanyuanse/releases/download/v0.12.0-alpha/sanyuanse-v0.12.0-alpha-clean-arm64-v8a.apk) | 6.48 MB |
| 老款 32 位 Android 手机 | [⬇ sanyuanse-v0.12.0-alpha-clean-armeabi-v7a.apk](https://github.com/lsz5h/sanyuanse/releases/download/v0.12.0-alpha/sanyuanse-v0.12.0-alpha-clean-armeabi-v7a.apk) | 6.48 MB |
| x86_64 模拟器 / 开发测试 | [⬇ sanyuanse-v0.12.0-alpha-clean-x86_64.apk](https://github.com/lsz5h/sanyuanse/releases/download/v0.12.0-alpha/sanyuanse-v0.12.0-alpha-clean-x86_64.apk) | 6.48 MB |

- 需要 **Android 8.0+（API 26+）**；v0.12.0 与 v0.9–v0.11 使用同一把发布签名密钥，可直接覆盖升级。早期本地 debug 签名版本（v0.8 及以前）需先卸载旧版。
- 校验文件：[SHA256SUMS.txt](https://github.com/lsz5h/sanyuanse/releases/download/v0.12.0-alpha/SHA256SUMS.txt) · 发布签名公钥：[sanyuanse-release-cert.pem](https://github.com/lsz5h/sanyuanse/releases/download/v0.12.0-alpha/sanyuanse-release-cert.pem)。各文件的 SHA-256 见下方[预览说明](#preview)。

> [!WARNING]
> **这是 alpha 阶段的开发者预览，不是功能完整的消费级发行版。** 公开 APK 是仅由本仓库源码构建的 **clean** 版，**不包含** JMComic3 与 Pixiv Viewer 的第三方网页 bundle：这两个来源的 WebView 登录/网页页面在此预览中不可用，原生搜索、详情与阅读器只在公共接口可用时工作。Bika 的已登录章节续读与真机触控/性能也尚未完成真机验证。详见 [Known gaps](#known-gaps) 和 [FAQ](#faq)。

<a id="screenshots"></a>

## Screenshots · 截图

<p align="center">
  <img src="docs/assets/screenshots/home.png" width="240" alt="Compact Sanyuanse home screen with the three content sources">
  <img src="docs/assets/screenshots/search.png" width="240" alt="Search type-ahead: typing frieren shows 葬送的芙莉莲 candidates">
  <img src="docs/assets/screenshots/mine.png" width="240" alt="Compact Mine screen with history, settings and about entries">
</p>

<sub>三张均为 v0.12.0 界面在 Android 11 x86_64 模拟器上的真实截图（720×1600；搜索页为 clean 构建，首页/我的为同一 UI 的 full 构建）。应用内展示的来源名称与图标归各自权利人所有，仅用于识别。</sub>

---

<a id="what-is-this"></a>

## v0.11 / v0.11.1 / v0.11.2 / v0.12 新功能 · What's new

- **多语言 IP 词库 + 输入联想（v0.12.0）**：别名表从代码迁到 `assets/search_aliases.json`（约 645 KB，802 个热门作品/IP 条目，覆盖中/日/英标题与常用别名）。搜索框输入时会即时给出候选；重名或短词不自动猜，点候选后按 id 生成三源查询计划。数据由 `scripts/build_search_aliases.py` 用公开 AniList 标题/别名与 bangumi-data（CC-BY-4.0）中文译名生成，再加少量人工游戏/角色种子。
- **统一搜索词与语言映射（v0.11.2）**：提示词统一成规范中文标签（原神、初音未来、蔚蓝档案、Fate/stay night、葬送的芙莉莲、同人），去掉没有可靠对应的词。点同一个词时，Bika/JMComic3 用中文译名查询，Pixiv 用日文标签查询（例如 `初音未来 → 初音ミク`、`蔚蓝档案 → ブルーアーカイブ`、`葬送的芙莉莲 → 葬送のフリーレン`）。旧搜索历史里的别名自动归一到同一标签；未知的手输词原样发给三个来源，不猜测翻译。
- **界面精简（v0.11.1）**：搜索页顶部只留搜索框，去掉大标题、副标题和说明卡片；结果页去掉重复的查询标题/统计行，直接显示紧凑来源标签和更大的封面网格。待搜索时只保留最近搜索与关键词快捷标签；底栏更矮，首页/我的/历史/详情移除无意义的长说明，保留必要的步骤提示与陌生功能说明（内容偏好、更新、线路测速等）。
- **分段加载搜索结果**：不再把每个来源截断在 30 条。每个来源先载入第一批；继续下滑接近底部会自动取下一段，也可点列表底部的「加载更多」。Bika / JMComic3 / Pixiv 各自翻页、互不阻塞；已载入的卡片会保留，某一段失败时可单独重试，重复作品按 id 去重。
- **应用内检查更新**：`设置中心 → 更新 → 检查更新` 读取 GitHub Releases（无需登录），把标签版本与本机 `SANYUANSE_VERSION` 做语义版本比较；有新版本时可打开发布页，或直接打开匹配本机 ABI 的 APK 下载链接。不会静默下载或安装。
- **清理缓存与存储**：`设置中心 → 存储与缓存 → 清理缓存与离线内容` 复用 Bika 原生存储管理：查看并清空 Coil 图片缓存、查看离线漫画占用并删除已下载内容；每次进入都会重新读取真实占用。
- **线路延迟测试**：`线路与分流中心` 里可一键并发测试全部 JMComic3 主机与 Pixiv HibiAPI 节点的真实端到端延迟，逐条显示毫秒数或超时/不可用，并给出当前最快线路提示；哔咔的直连 IP 延迟测试从同一页进入原生 DNS 设置。测速结果仅供参考，不会自动切换线路。

---

## What is this?

Sanyuanse is an experimental Android app that puts three different content sources behind one Material You interface:

| Source | Role in the app | Implementation |
|---|---|---|
| **BIKA / 哔咔** | The native host | Built from the open-source third-party [BIKA v1.11.28](https://github.com/shizq123/BIKA) codebase (Kotlin, Jetpack Compose, Hilt, Room, Ktor, Coil) |
| **JMComic3** | Comic source | The app's bundled web client, embedded in a persistent WebView for login/account-specific long-tail screens, plus a native search/detail/reader built on top of the same API |
| **Pixiv Viewer** | Illustration / manga source | The open-source Pixiv Viewer 1.6 web distribution for login/settings, plus native search, native details and a native reader/gallery |

The goal is not to be three bookmarked web apps. It is one app with a shared search box, shared search history, shared visual language, native reading surfaces, and one place to manage routing and source settings.

## 关于这个项目 · A personal hobby project

**三原色（Sanyuanse）是一个纯粹出于个人兴趣、在课余时间慢慢做出来的非商业实验项目。** 它不是公司产品，不是任何官方客户端，也不以盈利、引流或替代原软件为目的。最初只是想做一个实验：能不能把自己日常使用的三个内容来源，放进一个更顺手、更统一的 Android 应用里，同时借这个过程学习 Kotlin、Jetpack Compose 和真实项目里的软件工程。

**它是基于什么做的**

- 以开源第三方哔咔客户端 **BIKA v1.11.28**（GPL-3.0）的完整 Android 源码作为原生宿主和基础架构；账号、阅读器、下载、DNS 等很多能力来自上游作者。
- 接入开源的 **Pixiv Viewer** Web 客户端（上游仓库 `asadahimeka/pixiv-viewer-app`，固定参考提交 `3ec50be7`，MIT 许可）。网页发行包仅在本地准备，不随本仓库公开分发。
- JMComic3 部分来自作者在本地使用的一份 **JMComic3 2.0.26** 客户端 Web 资源及其 source map：去掉了启动更新/广告，并在其 API 形态之上实现了原生搜索、详情和阅读。该 bundle 不随本仓库公开分发，相关权利归原权利人；本项目不是 JMComic3 官方产品，也不声称已取得其源代码授权。
- 原生统一搜索、详情、阅读器、设置与线路入口、图标、文档等 Sanyuanse 新增部分由作者与 AI 协作完成，按 GPL-3.0 发布。

完整的上游链接、开源项目、API 服务和开发工具链接见 **[docs/SOURCES.md](docs/SOURCES.md)**；一份可以直接用于项目展示/发布介绍的文案见 **[SHOWCASE.md](SHOWCASE.md)**。

**DeepSeek 人机协作声明**

Sanyuanse 是在 **DeepSeek Harness** 中借助 DeepSeek 驱动的编码智能体完成的一个人机协作产品。DeepSeek 参与代码阅读与实现、接口侦查、调试、测试方案、架构整理、文档编写与图标素材制作；作者负责提出目标、体验取舍、真机测试、资源使用决定和最终发布。AI 会犯错，代码中也明确标注了尚未完成真机验证的部分；项目不把“AI 生成”当作正确性的保证。DeepSeek 是本次开发使用的 AI 工具，不是本项目的出资方、官方背书方或共同权利人。

> **Adult-content notice / 适龄提示：** Some upstream sources (BIKA and JMComic3) are services intended for adults. Sanyuanse does not produce, host or sell content. Links in the source docs are for attribution only; do not access them if you are not legally an adult in your jurisdiction. / 部分上游来源面向成年人；本仓库不托管、不生产任何内容，来源链接仅供说明，请自行遵守所在地法律。

## Feature status (v0.12.0-alpha)

### Working / implemented in source

- **One native shell**: bottom navigation is now `首页 / 搜索 / 我的` — brand names are content sources, not top-level destinations.
- **Persistent source screens**: JM and Pixiv WebViews are kept alive across tab switches (history, scroll and login state survive); the full Bika native app remains available as its own source tab.
- **Native unified search (v0.8 tabs + poster grid)**: a single query fans out to Bika, JM and Pixiv concurrently, then shows one source at a time behind **three horizontal category tabs** (哔咔 / JMComic3 / Pixiv). Each tab carries its own loading/error/count state; a slow source never pushes another to the bottom. Results use an adaptive two-column manga-style poster grid, and each source can be retried independently.
- **Search history**: local, deduplicated, most-recent-first, up to 20 entries; tap to search again or clear the list.
- **Canonical prompts + per-source query language (v0.11.2)**: `SearchKeywordPlanner` maps one canonical Chinese label to source-specific query variants. Bika/JMComic3 use Chinese translated titles; Pixiv uses Japanese tag forms (e.g. 初音未来 → 初音ミク, 蔚蓝档案 → ブルーアーカイブ, 葬送的芙莉莲 → 葬送のフリーレン). Unknown free text is sent unchanged. The first variant is primary; later variants are tried only when that source's first page is empty, and whichever variant produced results is remembered in `SourceSearchState.appliedQuery` so retry/load-more never switch language mid-pagination. Search history is normalized to the canonical label (old stored aliases included).
- **Scalable alias dictionary + type-ahead (v0.12.0)**: aliases moved out of Kotlin into `assets/search_aliases.json`, generated by `scripts/build_search_aliases.py` from popular AniList anime/manga titles & synonyms + bangumi-data Chinese/English translations (CC-BY-4.0) plus 11 curated game/character/tag seeds. 802 entries / ~645 KB at v0.12.0. `SearchKeywordPlanner` loads it in `Application.onCreate`, does punctuation/case/width-insensitive lookup, returns `candidates(prefix/substring)` for a compact panel below the search box, and auto-plans only exact canonical labels or unique aliases of at least 3 chars. Short/generic/ambiguous aliases (e.g. fma → two FMA entries) are never guessed: the user taps a candidate row and `submitCandidate(id)` uses `planById` instead. English type-ahead matches whole-word prefixes (so fma no longer matches "of magic"/"of massacre" substrings); CJK queries still match anywhere in a title. Unknown words still pass through raw. Data attribution lives in the asset's `sources` metadata and the generator script; no synopsis, images, user data or machine translation is included.
- **Segmented unified search (v0.11)**: real server-side pagination for all three sources. JMComic3 returns up to 80 works per segment, Pixiv up to 30 per HibiAPI page, and Bika follows its `pages` field. Scrolling near the grid end auto-loads the next segment; a footer button loads more manually. Loaded cards stay on screen if a later segment fails, with per-segment retry.
- **Compact search/home UI (v0.11.1)**: the search page has no heading or explanatory cards — just the search field, then compact source tabs + a larger-poster grid. Search intro keeps only recent-search and suggestion chips. Result cards use tighter padding and a taller poster ratio; the bottom dock is 50 dp high with smaller margins/icons. Source tabs no longer repeat a separate query/count header row.
- **One native detail template for all three sources (v0.8)**: Bika search results now open the same Kotlin detail shell as JM/Pixiv instead of pushing into Bika's native navigation graph. Bika adds a native chapter catalogue to the shared template (chapter cards, selected state, resume label), while JM/Pixiv keep their source-specific metadata. Back from a reader returns to this detail; back again returns to the search result tab — never to Bika's native home.
- **Shared native manga reader (v0.7+, now also Bika chapters)** for JM comics, Bika chapters and Pixiv manga items, brought much closer to Bika's own reading surface:
  - edge-to-edge dark page canvas, keep-screen-on, immersive system bars that show/hide together with the reader chrome;
  - tap-zone controls: centre toggles the controls, left/right areas turn pages (direction-aware for RTL); a floating page badge appears while the controls are hidden;
  - four layouts: **条漫 / webtoon continuous vertical**, **single page LTR**, **single page RTL**, **single page top-to-bottom**;
  - bottom scrubber slider, previous/next page buttons, jump-to-page dialog with validation, and a reading-settings bottom sheet;
  - reading mode, eye-care dim level and auto-scroll speed are persisted; auto-scroll (1–10 speed, removable HUD) is available in webtoon mode and pauses automatically at the end;
  - per-work/per-chapter reading progress is saved and resumed for JM albums, Bika chapters and Pixiv manga;
  - decoded pages use a memory-bounded LRU cache and adjacent pages are prefetched, with in-flight request deduplication and per-page retry;
  - JM page-slice descrambling ported from the web client's own `scramble_image` algorithm.
- **Pixiv gallery mode** for illustrations (`type=illust`): separate left/right paging viewer instead of the manga reader.
- **Native settings hub** (`我的 → 设置中心`):
  - the former 10/20/30 result cap is replaced by segmented loading (v0.11); loaded card counts and server totals are shown per source;
  - **Bika content preference**: edit the shared Bika blocked-tag list natively (add/remove chips). Those tags are applied to unified Bika search results and remain the same list used by Bika's own feeds;
  - **Pixiv content preferences**: R-18 / R-18G / AI-generated visibility with age confirmation for restricted switches, plus native tag blacklist and artist-ID blacklist fields. The same preferences are applied to native Pixiv search and mirrored into the bundled viewer's own local-storage keys when it is open;
  - upstream theme, fonts, animation and other appearance pages are intentionally **not** linked from the native settings hub anymore. Only settings that affect what the unified app shows or reads belong here.
- **Routing centre** (`设置中心 → 线路与分流中心`):
  - JM host list (auto or manual, persisted, used by native search/detail/pages and synced to the WebView);
  - Pixiv HibiAPI node list (auto or manual, persisted, used by native search/detail and synced to the WebView);
  - Bika's native DNS direct/split-routing settings page as its entry point;
  - **one-shot latency tests (v0.11)**: one real search request per candidate JM host / Pixiv node is sent concurrently; each row shows milliseconds or timeout/unavailable and the fastest successful line is highlighted as a text hint. It never switches routes automatically.
- **Bika storage manager (v0.11)**: `设置中心 → 存储与缓存` opens Bika's native storage screen inside the unified shell; shows live Coil image cache size and offline download sizes, clears the image cache, and deletes individual offline comic downloads.
- **GitHub update checker (v0.11)**: `设置中心 → 更新` compares the app version with the latest GitHub Release (including alpha tags), shows release notes excerpt and device ABI, and opens the GitHub release page or matching APK asset in the browser. No token, no silent install.
- **Pure tricolor launcher icon (v0.9.0-alpha, kept in v0.10)**: radial clock-style 120° thirds (12/4/8 o’clock) in red/yellow/blue with only the three colours and thin cream separators. The launcher, round icon, adaptive layers and splash mark contain no upstream source-logo artwork. **Inside the app**, the original Bika / JMComic3 / Pixiv Viewer icons are shown on the source hub, native detail pages and unified history rows to identify each app/source; they are not used as the Sanyuanse launcher identity. Those names and logo artwork remain the property of their respective owners; this is an unofficial project with no endorsement.
- **In-app declaration screen (v0.6.0-alpha)**: 我的 → 关于 card / 设置中心 → 关于与开源声明; includes hobby/non-commercial/unofficial statement, source/license credits, DeepSeek human–AI collaboration disclosure, adult-content notice and clickable upstream links.
- **Suggested search keywords (v0.6.0-alpha)**: quick chips on the empty search screen start a unified search immediately.

<a id="known-gaps"></a>

### Known gaps / roadmap

- Bika's unified detail is reading-focused: likes, favourites, comments and downloads remain in Bika's full native source tab, not yet in the shared detail template.
- JM's cross-cutting native preference is currently routing/host selection. Its web language, dark mode and dynamic image-source settings are source-page appearance/transport controls and are not duplicated in native settings yet; Pixiv's language/proxy/quality controls likewise stay source-specific.
- Routing centre now has one-shot latency tests for JM hosts and Pixiv nodes (Bika's native DNS page has its own IP tests), but it does not automatically switch to the fastest line: manual selection plus ordered fallback remain.
- **Unified history is local-only (v0.10)**: watch history covers Bika/JM/Pixiv details and reader progress on this device (latest 100 works). Unified favourites and a unified download queue are still source-specific / planned; history is not synced across devices.
- Pixiv novels are not part of the native reader yet; native image viewer has no pinch-zoom/save.
- The unified reader, v0.8 Bika detail/search/preferences UI, v0.10 history, v0.11 segmented search / storage / latency / update card and the clean release APK have been compile-checked in CI and smoke-tested on a headless Android 11 x86_64 emulator on the NAS. v0.11 clean build verified: search `原神` loaded JMComic3 80 → 400 and Pixiv 17 → 122; storage showed 1.72 MB Coil cache and cleared it to 0.00 B; JM latency test returned four per-line results and a fastest hint; update check returned “已是最新版本”. The emulator had no logged-in Bika account, so Bika's authenticated search pages, chapter resume and physical-device gestures/performance still need a real-device pass. Pixiv *illustrations* intentionally keep the simpler gallery viewer. Automatic next-chapter continuation and double-page spreads are not yet ported from Bika.
- R8 release builds and the separate release signing key are in place since v0.9; reproducible local asset preparation, versioned data migrations and a store-ready release pipeline are still not polished.
- No third-party web bundle is included in this repository, so a fresh clone is a *source checkout*, not an out-of-the-box full app build until you follow [docs/BUILDING.md](docs/BUILDING.md#prepare-the-web-sources).

See [ROADMAP.md](ROADMAP.md) and [CHANGELOG.md](CHANGELOG.md).

## Architecture at a glance

```mermaid
flowchart TB
    MainActivity --> UnifiedRoot
    UnifiedRoot --> Home[Home / Mine / Settings / Routing]
    UnifiedRoot --> Search[UnifiedSearchScreen]
    UnifiedRoot --> Bika[BikaApp: official native UI]
    UnifiedRoot --> JMView[Persistent JM WebView]
    UnifiedRoot --> PixivView[Persistent Pixiv WebView]
    UnifiedRoot --> Detail[NativeDetailScreen]
    Detail --> MangaReader[Shared native manga reader]
    Detail --> Gallery[Pixiv gallery viewer]
    Search --> VM[UnifiedSearchViewModel]
    VM --> BikaNet[BikaDataSource / official network stack]
    VM --> JMClient[JmSearchClient]
    VM --> PixClient[PixivSearchClient]
    JMClient --> JMDetail[JM album / comic_read / page decoder]
    PixClient --> PixDetail[Pixiv illust detail / images]
    Settings[NativeSettingsCenter] --> Routing[NativeRoutingCenter]
    Routing --> Prefs[UnifiedRouting SharedPreferences]
    Prefs --> JMClient
    Prefs --> PixClient
```

More detail: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

### Our code, in one place

Most Sanyuanse-specific code lives in `app/src/main/kotlin/com/shizq/bika/ui/`:

| File | Responsibility |
|---|---|
| `UnifiedRoot.kt` | App-level scaffold, tabs, persistent WebViews, native overlays, settings/routing entry points |
| `UnifiedSearchViewModel.kt` | Concurrent three-source search orchestration, per-source state, retry and search-history state |
| `UnifiedPreferencesViewModel.kt` | Bridges Bika's persisted blocked-tag list into the unified native UI |
| `UnifiedSearchClients.kt` | Native JM and Pixiv clients plus normalized search/detail models |
| `UnifiedSearchScreen.kt` | Material 3 unified search UI |
| `NativeDetailViewModel.kt` | Native detail/reader state machine |
| `NativeDetailScreen.kt` | One native detail layout for Bika/JM/Pixiv, Bika chapter catalogue, reader dispatch and Pixiv gallery viewer |
| `UnifiedMangaReader.kt` | Shared Bika/JM/Pixiv-manga reader: immersive controls, gesture zones, modes, progress, auto-scroll, eye-care veil and page cache |
| `JmPageLoader.kt` | Native JM page download and slice-rearrangement decoder |
| `UnifiedRouting.kt` | Unified-shell preferences (routing choices, result limit, search history, reader mode/dim/auto-speed/progress, Pixiv display filters/block lists) |
| `NativeSettingsScreen.kt` | Native settings hub: routing centre, result caps, Bika/Pixiv content preferences, About/Legal |

Sanyuanse-specific modifications to upstream Bika are intentionally small: `MainActivity.kt`, `BikaApp.kt`, manifest/resources, plus the files above. This initial public snapshot is based on upstream tag `v1.11.28`; compare it against that tag in a fresh upstream checkout to see the exact delta. Subsequent Sanyuanse changes are in `git log`.

## Third-party assets and licensing

This repository is **not** a redistribution of the three full apps. In particular:

| Component | Included here? | License / status |
|---|---|---|
| BIKA v1.11.28 source | Yes, forked from upstream Git history | GPL-3.0. Original repository: <https://github.com/shizq123/BIKA> |
| Sanyuanse changes | Yes | GPL-3.0 (as a derivative of Bika; see [LICENSE](LICENSE)) |
| Pixiv Viewer app/source | No (only public upstream links) | **MIT**. Upstream: <https://github.com/asadahimeka/pixiv-viewer-app>, commit `3ec50be7`; copyright notice and full MIT text retained in [third_party/PixivViewer-LICENSE.txt](third_party/PixivViewer-LICENSE.txt). Obtain/build the web distribution yourself; keep the notice if you redistribute it |
| HibiAPI (public API implementation / nodes) | No | Apache-2.0 upstream: <https://github.com/mixmoe/HibiAPI>; Sanyuanse calls public community nodes of the Pixiv API family, not a Sanyuanse-operated service |
| JMComic3 web bundle | No | Third-party proprietary material; distribution rights are not granted by this repo. Bring your own legally obtained/prepared local bundle; see docs/BUILDING.md |
| Logos / brand names | The **launcher icon is original pure tricolor artwork**. Original Bika / JMComic3 / Pixiv Viewer icons are included **inside the app** to identify the respective sources. | Names and trademarks belong to their respective owners; this is an unofficial project. If you reuse the in-app icons, you are responsible for the right to redistribute them. |
| Gradle dependencies | Fetch from Maven repositories, not vendored | Their own licenses; see dependency manifests |

> If you fork and publish an APK or a repository containing third-party web bundles or logos, **you** are responsible for having the right to redistribute them and for complying with all applicable licenses (including retaining the MIT copyright notice for Pixiv Viewer if its code/distribution is included, and any permission required for JMComic3 material). This repository deliberately stays on the safe side by keeping those bundles out of Git.

<a id="preview"></a>

## Clean public developer preview (v0.12.0-alpha)

The current binary preview is attached to [Releases · v0.12.0-alpha](https://github.com/lsz5h/sanyuanse/releases/tag/v0.12.0-alpha). It is built by the Gradle **release** variant on a NAS from this public source only, then signed with the dedicated Sanyuanse release key. The launcher identity remains original pure-tricolor artwork; original Bika/JMComic3/Pixiv Viewer icons appear only inside the app for source recognition. No third-party web bundles are included. The earlier v0.9.0-alpha release temporarily used custom in-app badges; v0.10 restored the original in-app icons and v0.11.1 keeps that branding.

| Asset | ABI | Size | SHA-256 |
|---|---|---:|---|
| `sanyuanse-v0.12.0-alpha-clean-arm64-v8a.apk` | arm64-v8a | 6,477,167 bytes | `a33663bc42e47deba65d9c8ba04b95320e56ba38cf158d9f7fe522a841fbb589` |
| `sanyuanse-v0.12.0-alpha-clean-armeabi-v7a.apk` | armeabi-v7a | 6,473,075 bytes | `31e9865f51690395584de07c35b83f34554c15daa70bdfcb634811c0aa671ca0` |
| `sanyuanse-v0.12.0-alpha-clean-x86_64.apk` | x86_64 (emulator) | 6,473,065 bytes | `6cd165cf878849c34a1b9359d58edd2326c7014c813314eb860343df08fa9ec8` |

- App label: 三原色 · package `com.shizq.bika.unified` · `versionCode 85` · `versionName 1.11.28` (inherited upstream value). In-app Sanyuanse version: `v0.12.0-alpha`.
- Release signing certificate SHA-256: `C5:79:32:9E:37:94:1B:3C:3D:41:39:DC:02:4B:5E:00:10:47:72:C5:26:71:63:54:71:AE:20:B4:CC:B5:61:C8`. The public certificate is attached to the release; the private key is kept outside Git with an encrypted backup.
- **Signing / upgrade path:** v0.12.0 uses the same release key as v0.9–v0.11, so it installs as an upgrade over any of them. That key is distinct from the development key used by earlier local debug-signed builds: uninstall an old 三原色/合漫 debug build before installing this preview on the same phone.
- **What works:** native unified search/tabs and segmented loading, compact search/home UI, native detail/reader paths, native settings, the in-app declarations, local unified watch history, Bika storage manager, JM/Pixiv route latency tests, and GitHub update checking. Fresh-install v0.11 release APK smoke test on the NAS Android 11 x86_64 KVM emulator: search `原神` returned JMComic3 4,267 total / 80 loaded, auto-continued to 400 after scrolling; Pixiv started at 17 filtered items and continued to 122; Coil cache showed 1.72 MB and cleared to 0.00 B; JM latency test returned per-line values (fastest www.cdnbtd.net · 737 ms in the clean run); update check reported `已是最新版本（v0.11.0-alpha）` against GitHub Releases. v0.12.0-alpha clean x86_64 fresh install: compact search intro works; typing `frieren` showed candidates 葬送的芙莉莲 and 葬送的芙莉莲 第二季; choosing the base returned JMComic3 356 / Pixiv 15; versionCode 85 / UI `v0.12.0-alpha`. v0.10 history/detail/reader smoke results remain recorded in the changelog: Pixiv detail opened and history persisted, JM reader page 2/28 produced `看到 2 / 28 页`, clicking the row reopened native detail with `继续阅读 · 上次到第 2 页` and reader resumed at 2/28.
- **v0.12.0 verification:** `SearchKeywordPlannerTest` 10/10 passed on the NAS JVM (`:app:testDebugUnitTest --tests com.shizq.bika.ui.SearchKeywordPlannerTest`), including dictionary asset loading, candidate search, ambiguous alias rejection (`fma`), punctuation-insensitive canonical lookup (`我推的孩子`), and per-source queries. Generated dictionary: 802 entries (550 anime, 241 manga, 9 game, 1 character, 1 tag), 645,414 bytes; dev-only upstream inputs are not committed. Full debug build on the Android 11 emulator: typing `frieren` showed candidates 葬送的芙莉莲 + second season; selecting the base searched as 葬送的芙莉莲 with JMComic3 356 / Pixiv 15; typing `fma` showed only the two FMA entries; tapping the 初音未来 chip returned JMComic3 116 / Pixiv 27. Clean release-signed x86_64 fresh install: versionCode 85, UI v0.12.0-alpha; same `frieren` type-ahead + candidate selection returned JMComic3 356 / Pixiv 15. Free-text queries outside the dictionary pass through unchanged; titles remain source-language originals (no machine translation).
- **What is intentionally missing:** JMComic3 and Pixiv Viewer web bundles are not included, so their in-app WebView login/source pages and features that require those web bundles are unavailable in this preview. They can still be explored through the project's native clients where the public APIs respond. This is a developer preview, not a Play Store or feature-complete consumer release.
- **Not yet verified on a physical phone:** authenticated Bika detail/chapter/reader flow and real touch/performance. The emulator had no Bika login and no real phone was attached to this build pass.
- **History notes:** entries are stored only in app-private preferences on the device (latest 100 works, one row per source+work). Clear/remove affect only this local list; account sessions, source favourites and the reader's saved resume positions are not deleted. Bika chapter selection/resume is implemented and compile-checked, but its authenticated end-to-end path could not be exercised on the logged-out emulator.

<a id="faq"></a>

## FAQ · 常见问题

**我该下载哪个 APK？ / Which APK should I download?**
近几年主流手机选 `arm64-v8a`；老款 32 位手机选 `armeabi-v7a`；`x86_64` 只用于模拟器和开发测试。Most modern phones need `arm64-v8a`; older 32-bit devices need `armeabi-v7a`; `x86_64` is emulator-only.

**为什么公开预览只有约 6 MB？JMComic3 / Pixiv 登录页为什么用不了？ / Why is the clean preview about 6 MB and missing some web screens?**
clean preview 只由公开源码构建，不携带第三方网页 bundle，所以 JM/Pixiv 的 WebView 登录和依赖网页 bundle 的长尾功能不可用；原生搜索、详情、阅读器在公共接口可用时仍可工作。完整本地构建需要自备合法取得的网页资源，见 [docs/BUILDING.md](docs/BUILDING.md#prepare-the-web-sources)。The clean preview is built from public source only and intentionally bundles no third-party web assets; bring your own locally prepared bundles to build the full app.

**这是官方应用吗？ / Is this an official app?**
不是。三原色是非官方、非商业的个人爱好项目，与 Bika、JMComic3、Pixiv、Pixiv Viewer 及其维护者没有关联，也不获得背书。No affiliation or endorsement.

**我的账号或历史会被上传给作者吗？ / Does the author receive my account data or history?**
不会。没有三原色服务器；各来源账号保存在各自应用/WebView 的本地存储中，统一观看历史只保存在本机应用私有 `SharedPreferences`（最多 100 条），阅读进度按来源分别保存。There is no Sanyuanse-operated server.

**安装时提示签名不一致怎么办？ / Signature mismatch when installing?**
v0.9 及以后使用同一把发布签名密钥，可互相覆盖升级。更早的本地 debug 签名版（v0.8 及以前）签名不同：先卸载旧的三原色/合漫再安装，这会清除旧应用数据。Uninstall pre-v0.9 debug builds first.

**发现 bug 或有想法去哪说？ / Where should I report bugs or ideas?**
用 [Issues](https://github.com/lsz5h/sanyuanse/issues)（有 bug / feature 模板）反馈，写清版本、Android 版本、机型和复现步骤。**不要**贴账号 token、Cookie 或含个人信息的截图；安全问题请按 [SECURITY.md](SECURITY.md) 私下报告。

## Getting started

### Requirements

- JDK 21
- Android SDK with platform 37 and build-tools (see [docs/BUILDING.md](docs/BUILDING.md))
- Git; Gradle Wrapper is included
- Your own local web bundles for JMComic3 and Pixiv (not in Git)

### Build in short

```bash
git clone https://github.com/lsz5h/sanyuanse.git
cd sanyuanse

# Put the two web source bundles in app/src/main/assets/web/{jm,pixiv}
# (see docs/BUILDING.md; they are git-ignored on purpose)

./gradlew :app:assembleDebug
```

The debug APK is split by ABI under `app/build/outputs/apk/debug/`.

- [Detailed build and signing guide](docs/BUILDING.md)
- [Architecture notes](docs/ARCHITECTURE.md)
- [Contributing](CONTRIBUTING.md)
- [Roadmap](ROADMAP.md)

## Repository layout

```
app/                     Android application module (Compose UI + Sanyuanse additions)
core/                    Shared data, network, domain and UI modules from Bika
feature/                 Bika feature modules (reader, settings, comic detail, …)
sync/                    Bika synchronisation/work module
build-logic/             Gradle convention plugins (from Bika)
gradle/                  Version catalog and wrapper
docs/                    Architecture, build guide, screenshots/icon
scripts/                 Local asset preparation and repository hygiene checks
.github/                 Issue templates, PR template, compile-check workflow
```

## A note on security and accounts

- No account token, password, signing key, `local.properties` or personal machine path is committed to this repository.
- Signing material is supplied locally through Gradle properties or environment variables.
- Log in to Bika/JM/Pixiv through their respective apps inside Sanyuanse; Sanyuanse does not proxy credentials to its own server (there is no Sanyuanse server).
- Please do not post account tokens, cookies, or identifying screenshots in issues. Redact usernames and device information before sharing logs.

## Disclaimer

Sanyuanse is an **unofficial**, non-commercial personal hobby project. It is not affiliated with or endorsed by Bika, JMComic3, Pixiv, Pixiv Viewer, or their maintainers. All content belongs to its respective providers; use the app in accordance with the terms and laws that apply to you. No copyrighted content is hosted by this repository. Some upstream services are intended for adults — see the notice above.

## License

Sanyuanse’s modifications to Bika are released under **GNU GPL v3.0** (see [LICENSE](LICENSE)). Third-party components retain their own licenses; read [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) before redistributing builds or assets.

## Keywords / 搜索关键词

> 便于在其他地方找到本项目；不表示官方关联、授权或内容推荐。

**中文：** 三原色、Sanyuanse、Android 漫画阅读器、漫画浏览器、插画阅读器、多源阅读器、漫画聚合、统一搜索、原生阅读器、哔咔、Pica、BIKA、JMComic3、JMComic、Pixiv、Pixiv Viewer、Jetpack Compose、Material You、个人爱好项目、非官方、DeepSeek 人机协作。

**English:** Sanyuanse, 三原色, Android manga reader, comic reader, illustration viewer, multi-source reader, unified search, open-source hobby project, Kotlin, Jetpack Compose, Material You, Bika, Pica, JMComic3, Pixiv Viewer, AI-assisted development, DeepSeek Harness.
