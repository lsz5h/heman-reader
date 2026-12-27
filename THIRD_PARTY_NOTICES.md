# Third-party notices and attribution

Sanyuanse is an unofficial, non-commercial personal hobby project made by a student with DeepSeek AI assistance. It builds on the work of several open-source projects and interoperates with third-party services. This file records provenance; it is not legal advice. Read the upstream licences in full before redistributing binaries or assets. A fuller link directory is in [docs/SOURCES.md](docs/SOURCES.md).

## Bika (哔咔)

- Repository: <https://github.com/shizq123/BIKA>
- Releases: <https://github.com/shizq123/BIKA/releases>
- Bika web entry linked from upstream's settings: <https://manhuabika.com/>; upstream Wiki: <http://picawiki.xyz/>. These are upstream service links, not Sanyuanse-operated sites.
- Bika is an independent third-party open-source Pica/Bika client, not an official app. Its README says the interface is based on the Bika official API. Bika upstream's own attributions (for example @SOCK-MAGIC and @niuhuan) are retained in its README/history.
- Base revision: tag `v1.11.28`, commit `a6fcf3b4bba8ca8567ab38f7458586b96ad8e038`
- License: GNU General Public License v3.0. The full licence text is in [LICENSE](LICENSE).
- This repository is a fork of Bika's source. Upstream copyright notices remain in the source. Sanyuanse's modifications (the `Unified*`, `Native*`, `JmPageLoader`, resources and small hook changes listed in `git log`) are released under the same GPL-3.0 terms.

## Pixiv Viewer

- Repository: <https://github.com/asadahimeka/pixiv-viewer-app>
- Referenced revision: `3ec50be7`. The Android wrapper we started from identifies itself as Pixiv Viewer 1.6; the pinned web package reports `1.25.5`.
- Author in upstream `LICENSE`: Copyright (c) 2023 Yumine Sakura.
- License: **MIT** (verified against the `LICENSE` file at commit `3ec50be7`). The full upstream notice is retained in [third_party/PixivViewer-LICENSE.txt](third_party/PixivViewer-LICENSE.txt).
- Web preview: <https://pixiv.pictures>; Releases: <https://github.com/asadahimeka/pixiv-viewer-app/releases>; upstream README describes it as “Yet Another Pixiv Illustration & Novel Viewer” built with Vue/Capacitor/Tauri/Electron.
- **No Pixiv Viewer JavaScript/CSS/web distribution or source code is stored in this repository.** The app's Pixiv source tab requires a locally supplied web distribution (see docs/BUILDING.md). If you redistribute a build that includes that distribution, retain the MIT copyright and permission notice. The Kotlin code in `UnifiedSearchClients.kt` is an independent native client for a public API shape; it does not copy the viewer's source.
- Pixiv is a trademark of its respective owner. Sanyuanse is not affiliated with Pixiv or Pixiv Viewer.

## HibiAPI

- Repository: <https://github.com/mixmoe/HibiAPI> (Apache-2.0).
- Pixiv Viewer's README credits HibiAPI for providing most Pixiv App API support. Sanyuanse's native Pixiv adapter calls public HibiAPI-style community nodes (the same node family used by the bundled viewer), with manual/auto node fallback.
- HibiAPI/public nodes are third-party services, not operated by Sanyuanse. Their availability and rate limits are outside this project's control. No HibiAPI source is bundled here.

## JMComic3

- No JMComic3 APK, decompiled bundle, source map, JavaScript, CSS, image or font file is distributed in this repository.
- The web entry appearing inside the JMComic3 2.0.26 client bundle is <https://18comic.vip/>. JMComic3/18comic is a third-party adult-content service; the link is attribution/reference only, and domains may change. Sanyuanse is not affiliated with it and hosts no content from it. **Do not visit adult sites unless you are legally an adult in your jurisdiction.**
- This project did not find or use an official public JMComic3 source repository. Its local integration used the web resources/source maps shipped with a JMComic3 client copy that the author prepared locally; those files are excluded from Git.
- The native JM search/detail/page client implements interoperability with the API shape used by JMComic3 2.0.26. API constants, signing scheme and page slicing compatibility are included only to interoperate with a user-supplied client.
- Community third-party JM clients such as [niuhuan/jenny](https://github.com/niuhuan/jenny) and [niuhuan/jasmine](https://github.com/niuhuan/jasmine) are listed in [docs/SOURCES.md](docs/SOURCES.md) for ecosystem context only; their code was not used as a source for Sanyuanse.
- Users are responsible for the legal right to obtain, modify and use any JMComic3 material. Nothing in this repository grants rights to third-party proprietary material.

## Launcher icon

The Sanyuanse icon is a new composition (red/yellow/blue radial thirds) created for this project. It uses the publicly distributed Bika (`ic_bika.webp`), JM (`logo512.png`) and Pixiv Viewer (`img/icons/512.png`) logo artwork to identify the content sources. Those logos and names remain the property of their respective owners; no endorsement is implied. Replace them with neutral artwork if you plan to redistribute the icon under a different policy.

## Libraries

The Android modules depend on open-source libraries listed in `gradle/libs.versions.toml`, including Jetpack Compose, Material 3, Hilt/Dagger, Room, Ktor, OkHttp, Coil, kotlinx.coroutines and kotlinx.serialization. They are resolved from Maven repositories at build time and are not vendored. Their own licences apply.

## Third-party services

The JM and Pixiv adapters call third-party/community API endpoints (including JM host servers and public HibiAPI nodes). Those services are not operated by this project and may be rate-limited, unavailable, or change at any time. No user credentials are sent to any Sanyuanse-operated server; there is no Sanyuanse server. BIKA, JMComic3/18comic and Pixiv are separate services with their own terms and content policies.

## DeepSeek / AI assistance

DeepSeek (<https://www.deepseek.com/>, GitHub organization <https://github.com/deepseek-ai>) was used as the AI coding assistant through DeepSeek Harness. DeepSeek is a tool/technology used during development, not a copyright holder, publisher, sponsor or endorser of Sanyuanse. See README for the human–AI collaboration statement.
