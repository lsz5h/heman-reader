# Building Sanyuanse from source

Sanyuanse builds on top of Bika’s Android project. You need a normal Android/Gradle toolchain plus two locally prepared web bundles that are **not stored in this repository**.

## 1. Prerequisites

- **JDK 21** (Gradle runs on 21; set `JAVA_HOME`)
- **Android SDK** with the platform/build-tools required by this revision (`compileSdk`/`targetSdk` 37 in the current source). Android Studio can install these, or use `sdkmanager`.
- Git (for the repository and hooks/checks)
- Python 3.10+ (only for `scripts/prepare_web_assets.py` and `scripts/check_public_repo.py`)
- Gradle Wrapper is committed (`./gradlew`, or `gradlew.bat` on Windows). No system Gradle is required.

Check what the current config expects:

```bash
grep -R "compileSdk\\|targetSdk\\|buildToolsVersion" -n app/build.gradle.kts build-logic core | head
```

<a id="prepare-the-web-sources"></a>

## 2. Prepare the web sources (not in Git)

The source checkout compiles without the bundles, but the JM and Pixiv source tabs need their local web assets at runtime:

```
app/src/main/assets/web/jm/      # prepared JMComic3 web bundle
app/src/main/assets/web/pixiv/   # Pixiv Viewer 1.6 web distribution
```

Both directories are **git-ignored** and deliberately absent from this repo.

### Pixiv Viewer

The app uses the web distribution from Pixiv Viewer (the Android wrapper we started from reports version 1.6; the pinned web package is `1.25.5`), corresponding to upstream commit `3ec50be7` of <https://github.com/asadahimeka/pixiv-viewer-app>. The upstream license is **MIT** (Copyright (c) 2023 Yumine Sakura; full text saved at `third_party/PixivViewer-LICENSE.txt`). Obtain/build that distribution yourself and place its web root (`index.html`, `js/`, `css/`, `img/`, etc.) at `--pixiv-source`. Keep the upstream license and copyright notice if you redistribute it.

### JMComic3

Obtain a legally usable, compatible JMComic3 web bundle (for example from an app copy you have the right to use/modify) and prepare a local bundle containing `index.html`, `static/`, `images/`, etc. Sanyuanse does not distribute, and does not help obtain, third-party proprietary APKs/content. 

The Sanyuanse plain-WebView integration expects two small early-boot patches in `index.html`: a native-app guard (`window.__IS_NATIVE_APP__ = true`) and the old ads-cache cleanup. The helper script injects these when copying:

```bash
python scripts/prepare_web_assets.py \
  --jm-source /path/to/your/prepared/jm-web-root \
  --pixiv-source /path/to/pixiv-viewer/assets/public
```

Use `--force` to replace an existing prepared bundle. The script never downloads anything. Read its docstring before using it: it does not audit arbitrary third-party bundles, and **you are responsible for the legal right to use/redistribute what you supply**.

> Some JM API work in `UnifiedSearchClients.kt` uses request signing/response decoding that matches the bundled JM web client version 2.0.26. If you update the JM bundle to another version, verify its API expectations and adjust accordingly.

## 3. Local SDK and signing configuration

Create `local.properties` at the repository root (it is ignored by Git):

```properties
sdk.dir=/absolute/path/to/android-sdk
```

Signing is optional for a source-checkout debug build:

- If `STORE_FILE`, `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` are set in `local.properties` or the process environment and the store file exists (relative paths are resolved from the repository root), both debug and release use that signing config.
- Otherwise **debug uses Android’s default debug keystore** and release is left unsigned.
- Never commit a keystore, `local.properties`, or passwords. For CI/releases use repository secrets/environment variables.

Example (local machine only):

```properties
STORE_FILE=/absolute/path/to/your-release.jks
STORE_PASSWORD=your-store-password
KEY_ALIAS=your-key-alias
KEY_PASSWORD=your-key-password
```

The project application id is `com.shizq.bika.unified`, so builds can be installed alongside an official Bika package.

## 4. Build

```bash
# Linux/macOS
chmod +x gradlew
./gradlew :app:assembleDebug --stacktrace

# Windows
gradlew.bat :app:assembleDebug --stacktrace
```

Outputs (ABI split, after ABI-split configuration):

```
app/build/outputs/apk/debug/BIKA_v1.11.28_armeabi-v7a.apk
app/build/outputs/apk/debug/BIKA_v1.11.28_arm64-v8a.apk
app/build/outputs/apk/debug/BIKA_v1.11.28_x86_64.apk
```

Install on a device with USB debugging enabled:

```bash
adb install -r app/build/outputs/apk/debug/BIKA_v1.11.28_armeabi-v7a.apk
```

The `x86_64` split is intended for the Android Emulator on an x86_64 host (for example a headless KVM AVD on a Linux machine). Source checkouts without local signing credentials produce unsigned debug APKs; sign the emulator artifact with `apksigner` and a local test keystore before installing it. Never commit that keystore.

For release/R8, supply your own signing secrets. Do not reuse or publish the maintainers’ local development keystore; the original upstream Bika keystore has been removed from this fork’s public tree.

### Network-restricted environments

Upstream repositories are reachable from GitHub Actions. If Maven Central/Google Maven are slow on your network, use a local Gradle **init script** or your own environment-level mirror configuration rather than committing mirror changes. Do not add personal paths or credentials.

## 5. CI

`.github/workflows/android-ci.yml` runs a Kotlin/resource compile check on GitHub’s Ubuntu runners with JDK 21. It intentionally does not publish APKs (the public repo has no third-party web bundles). Maintainers who want full APK artifacts in CI should add the assets/build steps using their own licensed bundles and secrets.

## 6. Repository hygiene before pushing

```bash
python scripts/check_public_repo.py
```

This checks tracked files for keystores, APKs/AABs, `local.properties`, literal signing passwords, possible tokens, local absolute user paths, or accidentally tracked third-party web bundles.

Also check:

```bash
git status --short
git ls-files | grep -Ei 'appkey|keystore|local\\.properties|\\.jks|\\.apk|\\.aab'
```
