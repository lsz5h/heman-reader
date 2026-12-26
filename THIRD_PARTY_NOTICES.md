# Third-party notices and attribution

Heman is an unofficial integration project. It builds on the work of several open-source projects and interoperates with third-party services. This file records provenance; it is not legal advice. Read the upstream licences in full before redistributing binaries or assets.

## Bika (哔咔)

- Repository: <https://github.com/shizq123/BIKA>
- Base revision: tag `v1.11.28`, commit `a6fcf3b4bba8ca8567ab38f7458586b96ad8e038`
- License: GNU General Public License v3.0. The full licence text is in [LICENSE](LICENSE).
- This repository is a fork of Bika's source. Upstream copyright notices remain in the source. Heman's modifications (the `Unified*`, `Native*`, `JmPageLoader`, resources and small hook changes listed in `git log`) are released under the same GPL-3.0 terms.

## Pixiv Viewer

- Repository: <https://github.com/asadahimeka/pixiv-viewer-app>
- Referenced revision: `3ec50be7` (Pixiv Viewer 1.6 distribution)
- License: GNU Affero General Public License v3.0 (AGPL-3.0).
- **No Pixiv Viewer JavaScript/CSS/web distribution or source code is stored in this repository.** The app's Pixiv source tab requires a locally supplied web distribution (see docs/BUILDING.md). If you redistribute a build that includes that distribution, you must comply with AGPL-3.0 yourself, including its source-offer/network-use obligations. The Kotlin code in `UnifiedSearchClients.kt` is an independent native client for a public API shape; it does not copy the viewer's source.
- Pixiv is a trademark of its respective owner. Heman is not affiliated with Pixiv.

## JMComic3

- No JMComic3 APK, decompiled bundle, source map, JavaScript, CSS, image or font file is distributed in this repository.
- The JM source tab requires a locally supplied web bundle. The native JM search/detail/page client implements interoperability with the public API shape used by JMComic3 2.0.26. API constants, signing scheme and page slicing compatibility are included only to interoperate with a user-supplied client.
- Users are responsible for the legal right to obtain, modify and use any JMComic3 material. Nothing in this repository grants rights to third-party proprietary material.

## Launcher icon

The Heman icon is a new composition (red/yellow/blue radial thirds) created for this project. It uses the publicly distributed Bika (`ic_bika.webp`), JM (`logo512.png`) and Pixiv Viewer (`img/icons/512.png`) logo artwork to identify the content sources. Those logos and names remain the property of their respective owners; no endorsement is implied. Replace them with neutral artwork if you plan to redistribute the icon under a different policy.

## Libraries

The Android modules depend on open-source libraries listed in `gradle/libs.versions.toml`, including Jetpack Compose, Material 3, Hilt/Dagger, Room, Ktor, OkHttp, Coil, kotlinx.coroutines and kotlinx.serialization. They are resolved from Maven repositories at build time and are not vendored. Their own licences apply.

## Third-party services

The JM and Pixiv adapters call third-party/community API endpoints (including JM host servers and public HibiAPI nodes). Those services are not operated by this project and may be rate-limited, unavailable, or change at any time. No user credentials are sent to any Heman-operated server; there is no Heman server.
