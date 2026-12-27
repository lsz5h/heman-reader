# Contributing

Thanks for helping make Sanyuanse better. This project is an unofficial, experimental integration; small focused changes with clear evidence are the easiest to review.

## Before you start

- Read [README.md](README.md), [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) and [ROADMAP.md](ROADMAP.md).
- Search existing issues before opening a new one.
- For large changes (new source adapters, architecture changes, new dependencies), open a design discussion first.
- **Do not attach proprietary web bundles, APKs, account tokens, cookies, signing keys or screenshots showing personal account details to issues or pull requests.**

## Development setup

1. Fork/clone the repository.
2. Follow [docs/BUILDING.md](docs/BUILDING.md) to install JDK 21 / Android SDK and to prepare the third-party web sources locally (they are not in Git).
3. Create a branch: `git switch -c feat/short-description`.
4. Make the smallest change that solves the problem; keep upstream Bika changes minimal and documented.

## Pull requests

- Describe what user-facing problem the change solves, what you tested, and any known limitations.
- Include a device test note when the change touches layout, WebViews, native readers, storage or routing: Android version, device ABI (armeabi-v7a / arm64-v8a), steps and result.
- Keep refactors out of feature PRs unless discussed.
- Do not include third-party assets unless you can clearly state their licence and the project maintainers agree to redistribute them.
- Run the compile check and `python scripts/check_public_repo.py` before pushing.

## Code style

- Kotlin: follow the surrounding Bika conventions; Material 3 / Compose idioms for new Sanyuanse UI code.
- Keep unified-shell code under `app/src/main/kotlin/com/shizq/bika/ui/Unified*`, `Native*` and `JmPageLoader.kt` unless a different placement is clearly better.
- Never log tokens, cookies, passwords, request signatures or raw account responses. Redact them from bug reports.
- Prefer small composables and explicit state models; use strings/resources if a label will be translated later.

## Reporting bugs

Use the issue templates. Useful details:

- Sanyuanse version (e.g. v0.10.0-alpha), Android version, device model and ABI.
- Source and step: Home / Search / My / Settings / Routing → exact action → expected vs actual.
- For source crashes/blank screens: source tab screenshot with sensitive data hidden; if possible a debug `adb logcat` snippet containing only relevant errors.

## Licensing of contributions

By submitting a contribution you agree it can be distributed under GPL-3.0 as part of Sanyuanse. Only contribute code you wrote or have the right to submit. Derivative work from another upstream must be clearly marked and compatible with the project’s licensing and the upstream licence; do not paste third-party proprietary code or assets. The original Pixiv Viewer web distribution is MIT-licensed and is not bundled here; keep its copyright notice if you redistribute it.

## Security

See [SECURITY.md](SECURITY.md). Do not report leaked credentials in a public issue.
