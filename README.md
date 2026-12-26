<div align="center">

<img src="docs/assets/icon.png" width="148" alt="Heman icon: three clock-like sectors in red, yellow and blue with Bika, JM and Pixiv logos">

# 合漫 · Heman

**一个原生 Android 外壳里的三源漫画 / 插画阅读器**

BIKA（哔咔） · JMComic3 · Pixiv Viewer

非官方、社区驱动的整合项目 · 当前版本 **v0.4.2-alpha**

</div>

> **Working title.** “合漫 / Heman” is a temporary project name. The authors may rename it before a public release.
>
> This repository does **not** ship any third-party web bundle, APK, account token, or signing key. See [Third-party assets](#third-party-assets-and-licensing).

---

## What is this?

Heman is an experimental Android app that puts three different content sources behind one Material You interface:

| Source | Role in the app | Implementation |
|---|---|---|
| **BIKA / 哔咔** | The native host | Built from the official open-source [BIKA v1.11.28](https://github.com/shizq123/BIKA) codebase (Kotlin, Jetpack Compose, Hilt, Room, Ktor, Coil) |
| **JMComic3** | Comic source | The app's bundled web client, embedded in a persistent WebView for login/account-specific long-tail screens, plus a native search/detail/reader built on top of the same API |
| **Pixiv Viewer** | Illustration / manga source | The open-source Pixiv Viewer 1.6 web distribution for login/settings, plus native search, native details and a native reader/gallery |

The goal is not to be three bookmarked web apps. It is one app with a shared search box, shared search history, shared visual language, native reading surfaces, and one place to manage routing and source settings.

## Feature status (v0.4.2-alpha)

### Working / implemented in source

- **One native shell**: bottom navigation is now `首页 / 搜索 / 我的` — brand names are content sources, not top-level destinations.
- **Persistent source screens**: JM and Pixiv WebViews are kept alive across tab switches (history, scroll and login state survive); Bika uses its original native navigation.
- **Native unified search**: a single query fans out to Bika, JM and Pixiv concurrently. Each source has its own loading / error / result section; partial success is allowed and each section can retry independently.
- **Search history**: local, deduplicated, most-recent-first, up to 20 entries; tap to search again or clear the list.
- **Native detail pages for JM and Pixiv**: no browser-style handoff when opening a search result.
- **Shared native manga reader** for JM comics and Pixiv manga items:
  - dark immersive surface;
  - lazy page loading and per-page retry;
  - bottom progress bar and previous/next page controls;
  - JM page-slice descrambling ported from the web client's own `scramble_image` algorithm.
- **Pixiv gallery mode** for illustrations (`type=illust`): separate left/right paging viewer instead of the manga reader.
- **Native settings hub** (`我的 → 设置中心`): search-result display cap per source is native and persisted; Bika's complete settings screen is reachable natively; Pixiv's `/setting` and JM source page are linked as their settings fallback.
- **Routing centre** (`设置中心 → 线路与分流中心`):
  - JM host list (auto or manual, persisted, used by native search/detail/pages and synced to the WebView);
  - Pixiv HibiAPI node list (auto or manual, persisted, used by native search/detail and synced to the WebView);
  - Bika's native DNS direct/split-routing settings page as its entry point.
- **New launcher icon**: radial clock-style 120° thirds (12/4/8 o’clock) in red/yellow/blue with the three source icons clipped into their sectors.

### Known gaps / roadmap

- Bika search results still open Bika's own native detail/reader (the reference experience); full shared detail template across all three sources is future work.
- JM/Pixiv settings are mostly still on their source pages, not yet individual native controls.
- Routing centre has manual selection and automatic fallback, but not live latency probing or “pick fastest automatically”.
- Unified library (favourites / history / downloads) and cross-source progress are not implemented.
- Pixiv novels are not part of the native reader yet; native image viewer has no pinch-zoom/save.
- JM native reader is vertical only; no reading-progress persistence yet.
- Release/R8 build, versioned migrations and public release signing are not polished yet.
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

Most Heman-specific code lives in `app/src/main/kotlin/com/shizq/bika/ui/`:

| File | Responsibility |
|---|---|
| `UnifiedRoot.kt` | App-level scaffold, tabs, persistent WebViews, native overlays, settings/routing entry points |
| `UnifiedSearchViewModel.kt` | Concurrent three-source search orchestration, per-source state, retry and search-history state |
| `UnifiedSearchClients.kt` | Native JM and Pixiv clients plus normalized search/detail models |
| `UnifiedSearchScreen.kt` | Material 3 unified search UI |
| `NativeDetailViewModel.kt` | Native detail/reader state machine |
| `NativeDetailScreen.kt` | Native detail layout, manga reader, gallery viewer |
| `JmPageLoader.kt` | Native JM page download and slice-rearrangement decoder |
| `UnifiedRouting.kt` | Unified-shell preferences (routing choices, result limit, search history) |
| `NativeSettingsScreen.kt` | Native settings hub and routing centre |

Heman-specific modifications to upstream Bika are intentionally small: `MainActivity.kt`, `BikaApp.kt`, manifest/resources, plus the files above. This initial public snapshot is based on upstream tag `v1.11.28`; compare it against that tag in a fresh upstream checkout to see the exact delta. Subsequent Heman changes are in `git log`.

## Third-party assets and licensing

This repository is **not** a redistribution of the three full apps. In particular:

| Component | Included here? | License / status |
|---|---|---|
| BIKA v1.11.28 source | Yes, forked from upstream Git history | GPL-3.0. Original repository: <https://github.com/shizq123/BIKA> |
| Heman changes | Yes | GPL-3.0 (as a derivative of Bika; see [LICENSE](LICENSE)) |
| Pixiv Viewer app/source | No (only public upstream links) | AGPL-3.0. Upstream: <https://github.com/asadahimeka/pixiv-viewer-app>, commit `3ec50be7`; build/obtain it yourself and comply with AGPL when distributing builds that include it |
| JMComic3 web bundle | No | Third-party proprietary material; distribution rights are not granted by this repo. Bring your own legally obtained/prepared local bundle; see docs/BUILDING.md |
| Logos / brand names | Referenced for interoperability and source identification | Trademarks of their respective owners; this is an unofficial project |
| Gradle dependencies | Fetch from Maven repositories, not vendored | Their own licenses; see dependency manifests |

> If you fork and publish an APK or a repository containing the third-party web bundles, **you** are responsible for having the right to redistribute them and for complying with all applicable licenses (including AGPL-3.0 for Pixiv Viewer if its code/distribution is included). This repository deliberately stays on the safe side by keeping those bundles out of Git.

## Getting started

### Requirements

- JDK 21
- Android SDK with platform 37 and build-tools (see [docs/BUILDING.md](docs/BUILDING.md))
- Git; Gradle Wrapper is included
- Your own local web bundles for JMComic3 and Pixiv (not in Git)

### Build in short

```bash
git clone <this-repo>
cd heman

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
app/                     Android application module (Compose UI + Heman additions)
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
- Log in to Bika/JM/Pixiv through their respective apps inside Heman; Heman does not proxy credentials to its own server (there is no Heman server).
- Please do not post account tokens, cookies, or identifying screenshots in issues. Redact usernames and device information before sharing logs.

## Disclaimer

Heman is an **unofficial** integration project. It is not affiliated with or endorsed by Bika, JMComic3, Pixiv, Pixiv Viewer, or their maintainers. All content belongs to its respective providers; use the app in accordance with the terms and laws that apply to you. No copyrighted content is hosted by this repository.

## License

Heman’s modifications to Bika are released under **GNU GPL v3.0** (see [LICENSE](LICENSE)). Third-party components retain their own licenses; read [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) before redistributing builds or assets.
