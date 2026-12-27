# Changelog

> **Name change:** The project was originally called **合漫 / Heman**. It was renamed to **三原色 / Sanyuanse** at `v0.6.0-alpha`; older release tags and commit messages keep the historical name.

This is an early source repository. Versions before `v0.4.2-alpha` were developed locally and are recorded here for context; the public source snapshot starts at `v0.5.0-alpha`.

## Unreleased — repository & README polish (2026-12-27)

- Rebuilt the README opening as a regular project landing page: release/downloads/CI/license/platform/stars badges, a direct ABI-labelled APK download table, a clear alpha-preview warning, three real v0.10 screenshots, quick links and a bilingual FAQ (which APK, missing web bundles, official?, local data, signing/upgrade, feedback).
- Added `docs/assets/screenshots/{home,search,history}.png` from the v0.10.0-alpha clean-preview Android 11 x86_64 emulator run (720×1600), referenced from the README.
- Refreshed stale README status text (version heading v0.8 → v0.10, local unified watch history, verified scope, release signing/R8 status), replaced the `git clone <this-repo>` placeholder with the real clone URL, and brought `ROADMAP.md` checkboxes up to date with v0.6–v0.10.
- Updated the GitHub About description to a bilingual Chinese/English summary with searchable keywords; marked v0.10.0-alpha as the current GitHub Release (the version name remains alpha) so `releases/latest`, latest-download URLs and release badges resolve. Repository topics retained.

## v0.10.0-alpha — 2026-12-27 (original in-app icons restored + unified local watch history)

**Branding correction**

- Keep the **original pure-tricolor artwork only for the Sanyuanse launcher/splash identity**: adaptive and legacy launcher icons, round icons, splash vector, docs icon and Social preview remain logo-free red/yellow/blue thirds.
- Restore the original upstream source icons inside the app (`ic_bika.webp`, `ic_source_jm.png`, `ic_source_pixiv.png`) on source cards, native detail pages, selectors and history rows. The v0.9 temporary heart/bookmark/eye badge replacement was an over-broad interpretation and is reverted. Source logos are used only for identification; unofficial/no endorsement.

**New: unified local watch history（观看历史）**

- New `我的 → 历史` entry with live count. Opens a native cross-source history screen; no account required and data is stored only in app-private local preferences.
- Every successful opening of a native Bika/JMComic3/Pixiv detail automatically records the work, source, title, author, cover, media kind and last-viewed time. Reopening the same work moves one row to the top instead of duplicating it.
- JM/Pixiv manga reader and Bika chapter reader update the history row with current/total pages as the user turns pages. Bika rows also remember the last chapter order/title. Tapping a Bika history row preselects that chapter; JM/Pixiv detail buttons show “继续阅读 · 上次到第 N 页” and resume through the existing saved progress.
- History rows show source icon/name, relative last-viewed time, cover (falls back to the source icon), title, author and a progress badge. Individual rows can be removed; `清空` asks for confirmation and clears only the local history list (account logins, source favourites and saved reader positions are unaffected).
- History is capped at 100 rows, serialized as JSON in the `unified_native_settings` preferences. The screen refreshes after returning from a detail and after remove/clear.
- `versionCode` 80 → 81, in-app version label v0.10.0-alpha. `versionName 1.11.28` remains inherited from upstream.

**Verification for this release**

- Public-source `:app:assembleRelease` on the NAS succeeded in 2m51s; three outputs signed with the same Sanyuanse release key as v0.9 (v2/v3 signatures valid). Signed assets: arm64-v8a 6,292,775 B (`11a89e…f40ca`), armeabi-v7a 6,288,683 B (`381455…4f407b`), x86_64 6,292,769 B (`20c044…79a0`).
- Fresh-install v0.10 release APK on the NAS Android 11 x86_64 emulator: launcher remains pure tricolor while original Bika/JM/Pixiv icons render inside the app; search returned live results; opening a Pixiv illustration created history row #1; selecting it reopened the native detail and Back returned to history; the row survived a force-stop/relaunch.
- Opened a JM album (original JM icon and detail rendered), entered the native reader at page 1/28, scrolled to page 2/28, then returned to `我的 → 历史`: two rows, newest JM first with badge `看到 2 / 28 页`, Pixiv second with cover and relative time. Reopening JM showed action `继续阅读 · 上次到第 2 页` and the reader resumed at `2 / 28`. The first reload after resume hit transient `Connection reset` on some JM images, but the saved page position itself was correct.
- JM/Pixiv web bundles remain excluded from the public clean preview. Bika authenticated chapter resume and physical-phone testing remain unverified (logged-out emulator); removal/clear controls are implemented but were not part of the quick smoke pass.

## v0.9.0-alpha — 2026-12-27 (original pure-tricolor branding + first clean public developer-preview APK)

- Replaced every launcher/splash source-logo composition with an original **pure tricolor** design: rounded square, red/yellow/blue 120° clock sectors and cream separators only. Regenerated adaptive background/foreground, legacy mdpi–xxxhdpi icons, round icons, splash vector, docs icon and Social preview artwork.
- Replaced the three in-app upstream source logos with original abstract badges drawn for this project (heart on pink / bookmark on orange / eye on blue). Brand names remain for interoperability; upstream logo artwork is no longer bundled by the public source build.
- `versionCode` 79 → 80; in-app version label v0.9.0-alpha. Added `x86_64` ABI split in the same public source so the clean build can also run in the headless NAS emulator.
- Introduced a separate Sanyuanse release signing key (not the local development key); its private key/passphrase backup remains outside Git. The public preview is built from the clean public source, contains **no JMComic3/Pixiv Viewer web bundles**, and is published as a developer preview only. Installing it alongside earlier locally signed developer builds requires uninstalling those builds because their signatures differ.
- Release build produced on the NAS with `:app:assembleRelease` (R8 + resource shrinking; 3m25s warm server build), then signed with `apksigner` v2/v3. Three ABI assets are attached to the v0.9.0-alpha GitHub Release: arm64-v8a 6,251,759 B (`07e5ae…2a2`), armeabi-v7a 6,247,667 B (`6f2ac4…a5a`), x86_64 6,251,753 B (`4b5da9…d32`). Release certificate SHA-256 `C579329E37941B3C3D4139DC024B5E00104772C52671635471AE20B4CCB561C8`.
- The release-signed x86_64 APK was installed on the clean NAS emulator (old debug-signed package uninstalled first) and smoke-tested: pure-tricolor launcher icon visible in the app drawer, in-app heart/bookmark/eye badges rendered, home/search/native settings opened, search returned live JM/Pixiv results; no third-party web bundle entries were present in the APK.

## v0.8.0-alpha — 2026-12-27 (truly unified shell: tabs, Bika detail, native content preferences; compiled + NAS emulator smoke test passed, physical-device verification pending)

- **Search results redesigned for a manga-app feel:** each source now appears behind one of three equal horizontal category tabs (哔咔 / JMComic3 / Pixiv), with independent loading, error and total-count state. Results for the selected source use an adaptive poster grid instead of vertically stacking three long sections. The source selector stays visible while scrolling; slow sources no longer bury Pixiv below Bika/JM.
- **Bika unified detail/reader flow:** Bika search results no longer navigate into Bika's native graph. They open the shared Kotlin `NativeDetailScreen` with the same hero cover/author/meta/tags/synopsis/bottom-action template as JM/Pixiv, plus a native chapter catalogue. Selecting a chapter loads its pages through Bika's authenticated `BikaDataSource` and reuses `UnifiedMangaReader` (mode/progress/eye-care/cache). Exiting a reader returns to the same unified detail; exiting detail returns to the unified search tab, never to Bika's native Dashboard/home.
- **Native content preferences instead of appearance links:** removed the three "source settings" shortcuts (Bika full settings, JM source settings, Pixiv Viewer settings) from the settings centre. Added native Bika blocked-tag management (shared with Bika's existing blocked-tag store and applied to unified Bika search), plus native Pixiv visibility filters (R-18 / R-18G with confirmation, AI-generated works), tag blacklist and artist-ID blacklist. Pixiv filters apply to native search and are mirrored to the embedded viewer's `PXV_CNT_SHOW`, `PXV_B_TAGS`, `PXV_B_UIDS` when open. Routing and result limits remain native.
- **Reader plumbing for Bika:** `MangaPage` gained an optional image Referer (Bika CDN pages omit the Pixiv proxy Referer); plain page loading remains compatible with Pixiv manga. Bika chapter progress keys are `bika:<comicId>:<order>`.
- UI text/version bumped to v0.8.0-alpha. New tabs/grid and native preference screens passed the headless NAS emulator smoke test below; Bika's authenticated unified detail/reader path is compile/CI verified but awaits a real-device account session test.
- **Emulator validation:** added an `x86_64` ABI split for the debug APK so the same source builds for an x86_64 KVM emulator. A headless Android 11 (API 30) AVD on the NAS launched the app from the NAS-built x86_64 APK; ADB screenshots confirmed the home shell, the new search intro, live search for 原神 with three separate tabs (JMComic3 4267 results, Pixiv 6 results, Bika showing the expected "login expired" state on a fresh emulator), poster-grid switching to JM/Pixiv (Pixiv covers rendered), and the native Bika/Pixiv content-preference screens. No physical-device pass yet; Bika's authenticated detail/reader round-trip was not exercised because the fresh emulator has no Bika login.

## v0.7.0-alpha — 2026-12-27 (native reader parity + navigation; compiled, pending real-device verification)

- Replaced the bare JM/Pixiv-manga vertical list with a new **UnifiedMangaReader** that follows Bika's reading-surface patterns: immersive fullscreen with system bars synchronized to the controls, keep-screen-on, centre-tap menu toggle, direction-aware left/right tap zones, hidden-controls page badge and dark edge-to-edge pages.
- Added four persisted reading layouts: 条漫（无缝竖向连续）, 单页从左到右, 单页从右到左, 单页从上到下. Horizontal layouts support swipe paging and reverse layout; all modes resume from the last page of each JM album / Pixiv manga work.
- Added Bika-style reader controls: scrubber slider, previous/next page, jump-to-page dialog with numeric validation, and a settings bottom sheet with layout picker, eye-care dim slider (0–60%), auto-scroll toggle and 1–10 speed. Auto-scroll is webtoon-only, shows a pause/speed HUD and pauses automatically at the end.
- Added a memory-bounded decoded-page LRU cache with in-flight request deduplication and adjacent-page prefetch (previous/current/next/two-ahead in webtoon); per-page error/retry remains. Removed the superseded old reader code from NativeDetailScreen.
- **Navigation fix:** `UnifiedRoot` now intercepts system/predictive Back for native overlays. Routing centre → back returns to Settings instead of exiting; About returns to Settings if opened there or to Mine otherwise; Settings closes its overlay.
- Android package/applicationId `com.shizq.bika.unified` remains unchanged. The new gestures and settings are compile-verified only; no real-device pass has been recorded yet.

## v0.6.0-alpha — 2026-12-27 (rebrand)

- Renamed the app and project from 合漫 / Heman to **三原色 / Sanyuanse**; updated in-app labels, About/Legal links, README/docs, repository name and GitHub metadata; added a custom Social preview banner asset to `docs/assets/social-preview.png` (GitHub web upload had not succeeded at the time of this entry). Android applicationId/package unchanged for update continuity.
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
