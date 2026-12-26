# Changelog

This is an early source repository. Versions before `v0.4.2-alpha` were developed locally and are recorded here for context; only the `v0.4.2-alpha` snapshot is published in this initial repository.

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
