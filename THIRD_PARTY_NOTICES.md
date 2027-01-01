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

## Launcher icon and in-app source icons (v0.10.0-alpha)

**Launcher/icon identity:** the Sanyuanse launcher identity is an original pure tricolor design: a rounded square split into red, yellow and blue clock-like thirds with thin cream separators. It contains no source-company logo artwork and no text. The adaptive background, legacy/round launcher icons, documentation icon and social-preview artwork remain from this design. The Android/Compose splash mark (`ic_launcher_foreground`) was replaced in v0.14 with an original cream-backed tricolor pinwheel and also contains no source-company logo artwork.

**Inside the app:** the user clarified that removing the original icons was intended only for the launcher identity. Starting with v0.10.0-alpha, the original upstream source icons (`ic_bika.webp`, `ic_source_jm.png`, `ic_source_pixiv.png`) are restored on the home source cards, native detail pages, selectors and watch-history rows so users can recognise the original Bika, JMComic3 and Pixiv Viewer apps they already know. Those icons and names remain the property of their respective owners; their inclusion is solely for truthful source identification and implies no affiliation or endorsement. A temporary v0.9 preview had used custom badges; v0.10 reverts that in-app branding change.

The clean public developer-preview APK is built from this public source without any third-party web bundle. It does contain the restored in-app source icons described above; the launcher icon remains original pure tricolor artwork.

## Search alias metadata (v0.12.0)

`app/src/main/assets/search_aliases.json` contains only work/character titles, synonyms and derived per-source search query hints. It is generated offline by `scripts/build_search_aliases.py` from:

- **bangumi-data** (v0.3.242), <https://github.com/bangumi-data/bangumi-data> — Chinese/English title translations, licensed **CC-BY-4.0**; attribution and source note are also embedded in the asset's `sources` field.
- **AniList** public GraphQL metadata, <https://anilist.co> — popular anime/manga titles and synonyms; accessed as public metadata subject to AniList's own terms. Sanyuanse is not affiliated with or endorsed by AniList.
- **Sanyuanse manual seeds** — eleven curated game/character/tag entries and query overrides (原神、初音未来、蔚蓝档案、Fate/stay night、崩坏：星穹铁道、崩坏3、明日方舟、绝区零、鸣潮、东方Project、同人).

No synopsis, images, ratings, user data or machine translations are included. Titles and trademarks belong to their respective owners; the dictionary is an interoperability/search aid only.

## Extended search metadata (Danbooru)

`app/src/main/assets/search_extra.json` contains derived tags, character names, work titles, artist names, synonyms and per-source query hints. It is generated offline by `scripts/build_search_extra.py` from:

- **danbooru-zh-dict**, <https://github.com/wangjue520/danbooru-zh-dict> — a Chinese translation and alias dictionary for Danbooru tags. The repository declares the **MIT License** and notes that upstream Danbooru tag data and translations have their own provenance; review the upstream licence and any third-party notices before redistribution. The generated asset embeds this source note.

The extended asset stores a bounded, usage-ranked selection (2750 entries: 1500 tags, 700 characters, 300 works, 250 artists) and contains no images, synopses, ratings or user data. Adult/meme aliases present in the source are retained so they remain searchable; normal names are preferred when picking the primary Pixiv query. Titles, tag names and translations belong to their respective owners; this dictionary is an interoperability/search aid only. Raw upstream CSV/JSON data is not committed.

## Libraries

The Android modules depend on open-source libraries listed in `gradle/libs.versions.toml`, including Jetpack Compose, Material 3, Hilt/Dagger, Room, Ktor, OkHttp, Coil, kotlinx.coroutines and kotlinx.serialization. They are resolved from Maven repositories at build time and are not vendored. Their own licences apply.

## Third-party services

The JM and Pixiv adapters call third-party/community API endpoints (including JM host servers and public HibiAPI nodes). Those services are not operated by this project and may be rate-limited, unavailable, or change at any time. No user credentials are sent to any Sanyuanse-operated server; there is no Sanyuanse server. BIKA, JMComic3/18comic and Pixiv are separate services with their own terms and content policies.

## DeepSeek / AI assistance

DeepSeek (<https://www.deepseek.com/>, GitHub organization <https://github.com/deepseek-ai>) was used as the AI coding assistant through DeepSeek Harness. DeepSeek is a tool/technology used during development, not a copyright holder, publisher, sponsor or endorser of Sanyuanse. See README for the human–AI collaboration statement.
