# Changelog

> **Name change:** The project was originally called **合漫 / Heman**. It was renamed to **三原色 / Sanyuanse** at `v0.6.0-alpha`; older release tags and commit messages keep the historical name.

This is an early source repository. Versions before `v0.4.2-alpha` were developed locally and are recorded here for context; the public source snapshot starts at `v0.5.0-alpha`.

## v0.6.0-alpha — 2026-12-27 (rebrand)

- Renamed the app and project from 合漫 / Heman to **三原色 / Sanyuanse**; updated in-app labels, About/Legal links, README/docs, repository name and GitHub metadata; added a custom Social preview banner. Android applicationId/package unchanged for update continuity.
- No functional behavior changes relative to v0.5.0-alpha.

## v0.5.0-alpha — 2026-12-27 (public source snapshot; latest UI pending device verification)

- Added the in-app **关于与开源声明** screen, reachable from 我的 → 关于 card and 设置中心 → 关于与开源声明: personal hobby / non-commercial / unofficial statement; what Heman is built on (BIKA, Pixiv Viewer, JMComic3 local bundle, Heman additions); DeepSeek Harness human–AI collaboration and roles; third-party licensing; adult-content and trademark cautions; clickable links to BIKA, Pixiv Viewer, HibiAPI, DeepSeek and the Heman repository.
- Added suggested search keywords to the empty search screen (原神 / 初音ミク / 蔚蓝档案 / Fate / 葬送的芙莉莲 / 韩漫 / 同人) that immediately run the unified search.
- Corrected the Pixiv Viewer attribution throughout the repository to **MIT** (Copyright (c) 2023 Yumine Sakura) and included its upstream license text; corrected HibiAPI attribution (Apache-2.0). No AGPL code is included.
- Added docs/SOURCES.md, SHOWCASE.md, README hobby/AI-collaboration statement and GitHub repository topics/keywords.

## v0.4.2-alpha — 2026-12-27 (pending device verification)

- **Launcher icon**: replaced the first triangle-split design with a clock-like radial split: three equal 120° sectors from the centre, red/yellow/blue, each showing a clipped source icon (Bika / JM / Pixiv); adaptive + legacy density assets.
- No Kotlin/functional changes relative to v0.4.1.

## v0.4.1 — 2026-12-27 (pending device verification)

- Shared `MangaNativeReader` for JM comics and Pixiv manga; dark immersive surface, lazy pages, bottom progress bar and previous/next controls.
- Pixiv illustrations (`type=illust`) keep a separate gallery-style paging viewer.
- Bika results opened from unified search: host back handling intended to return to native search rather than Bika's own previous page.
- Search history: local, deduplicated, up to 20 entries, tap to re-search, clear-all action.
- First red/yellow/blue three-way split launcher icon (superseded by v0.4.2).

## v0.4 — 2026-12-27 (basic native flow tested on device)

- Native detail screens for JM and Pixiv search results; no browser handoff on opening.
- Pixiv native image viewer; JM native vertical manga reader including ported page-slice descrambler.
- Native settings hub: result-count limit (10/20/30), Bika full native settings entry, Pixiv `/setting`, JM source entry.
- Routing centre: JM host selection and Pixiv HibiAPI base selection, persisted and applied to native clients and live WebViews; Bika DNS settings entry.

## v0.3b — 2026-12-26 (device-tested: search works)

- True native concurrent search across Bika, JM and Pixiv; independent loading/error sections and retries.
- JM native client with host discovery, request signing and AES response decoding.
- Pixiv native client through public HibiAPI nodes.
- Search results rendered as one native card style.

## v0.3a

- Bottom navigation changed from source brands to app-level destinations: Home / Search / Mine.
- Native search page; JM/Pixiv were temporarily handed off to in-source search (superseded by v0.3b).

## v0.2 — 2026-12-26 (device-tested: tab state and layout)

- Persistent JM/Pixiv WebViews across tabs with pause/resume.
- Floating bottom dock only on app-level destinations; compact source top bar for source screens.
- Redesigned Mine dashboard with brand icons.

## v0.1 — 2026-12-26 (device-tested: four entries display and three sources open)

- Initial unified shell around official Bika v1.11.28 source.
- JM source from locally patched no-update/no-ads web bundle; Pixiv Viewer 1.6 web distribution.
- Four bottom tabs: Bika / JM / Pixiv / Mine; local asset interception and separate applicationId.
