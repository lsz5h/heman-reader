# Roadmap

Status reflects the `v0.10.0-alpha` source snapshot. Items are ordered by user value and dependency, not by promised dates.

## P0 — finish the “one app” foundation

- [ ] **Unify Bika detail/reading into the same MangaDetail/MangaReader contract.** Bika already has the richest native reader; JM/Pixiv manga now share a Bika-inspired manga reader, but Bika still uses its own detail stack. Abstract a common detail/chapter model and decide whether Bika becomes a backend of the shared UI or stays as reference.
- [ ] **Verify host back interception from Bika search results** on gesture/predictive back devices; replace with explicit per-tab back stacks if interception is unreliable.
- [ ] **Native settings adapters for JM and Pixiv**: bridge source `localStorage`/settings through a typed JS bridge, categorise into Appearance, Reader, Account, Network, Downloads, Privacy, Advanced; source pages remain fallback for unsupported options.
- [ ] **Routing centre v2**: concurrent latency probing, current-line status, “auto fastest”; Pixiv image-proxy selection; validate switching sessions without accidental account logout.
- [ ] Reading progress persistence and restore/continue for JM and Pixiv manga.

## P1 — unified library and media

- [ ] Unified favourites and history (start with read-only aggregation; source badge per item).
- [ ] Unified download queue and local library; blob/data download bridge for WebView sources.
- [ ] Pixiv illustration viewer: pinch zoom, save/share, multi-page original viewer polish.
- [ ] Pixiv novels (detail + native reader), or a clear source-page fallback.
- [ ] Search pagination / “load more”, plus novel/manga filters.
- [ ] Unified reader settings (direction, brightness, auto-append etc.).

## P1 — robustness

- [ ] Real-device test matrix (Android 11 32-bit low-memory MP4-size devices, modern arm64 phones).
- [ ] Instrumented/unit tests for SharedPreferences history/routing, JM page-descrambling, response parsing.
- [ ] Crash reporting opt-in (privacy-preserving) and local debug log export.
- [ ] TLS/cleartext review: current cleartext config exists for JM compatibility; narrow it when source API constraints allow.

## P2 — release and community

- [ ] Pick final project name; update app label, package id, repository name, icon if needed.
- [ ] Release signing outside Git; minimal R8 config and smaller APK.
- [ ] Screenshots and a short video/GIF for README.
- [ ] Reproducible build notes; maybe an optional local-asset preparation helper for more users.
- [ ] Issue labels, good-first-issues, contribution guide refinement.

## Explicitly out of scope for now

- Hosting or proxying copyrighted content or user accounts.
- Bundling third-party proprietary web bundles or APKs in this repository.
- Claiming affiliation with Bika, JMComic3, Pixiv or Pixiv Viewer.
