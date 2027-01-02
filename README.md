# Zygisk Module WebUI Template

A Zygisk module template with a **Compose Multiplatform** WebUI, based on [zygisk-module-template][zygisk-module-template].

## Features

- **Zygisk C++ module** built with CMake and the Android NDK's static libc++
- **Two deployment targets from one UI codebase**
  - **KernelSU or APatch WebView**: Kotlin/Wasm assets packaged in `webroot/`
  - **Android APK**: standalone settings app for Magisk installations without WebUI support
- **Raw WebUI APIs**
  - Uses `ksu.exec`, `ksu.toast`, `ksu.pm()` v1, `ksu.io()` v1, and `ksu://icon/<packageName>` directly
  - Gets safe-area insets from KernelSU's `enableEdgeToEdge(true)` or APatch's `internal/insets.css`
  - No npm wrapper, legacy package API fallback, or shell-based file fallback
  - Checks host capabilities at startup and explains missing support
- **Miuix UI framework** aligned with [KernelSU manager](https://github.com/tiann/KernelSU)
  - Floating bottom bar, blur backdrops, liquid-glass components, and AGSL/SkSL shader highlights
  - Search anchor, animated search panel, and top-bar transitions ported from KernelSU
  - Home shows the module status, device information and a link to the project README
  - Settings groups the module switch, appearance, update channel (when available) and About
- **Explicit application architecture**
  - `AppContainer` and `AppViewModel` composition root
  - Focused `ModuleController`, `AppsController`, and `LogsController` state owners
  - Repositories over injectable `FileStore`, `CommandRunner`, and `PackageInventory` contracts
  - Navigation 3 routes and a single back coordinator
- **Unified WebView interaction handling**
  - App search overlays render above the main scaffold and hide the bottom bar while open
  - Back order: dismiss IME, close route overlays, pop route, collapse app search, return Home, then exit
  - `WebViewTextInputBridge` handles first-tap IME focus, composition-safe clear, and editable dialogs
- **Apps and app profiles**
  - KernelSU-style top bar with log, search, sort, and overflow actions
  - App-name or package-name sorting with reverse order, enabled and configured app tiers, system app filter, pull-to-refresh, and application inventory from `ksu.pm()` or Android PackageManager
  - Per-app target switch and launch, force-stop, and restart actions
  - The sample writes one log entry when a targeted process starts. Each app can set its log level and tag. An empty tag uses the process name.
- **Logs and configuration**
  - Log reader opened from the Apps top bar, with dated log files, level filtering, top-bar search, selectable detail dialogs, pull-to-refresh, and file clear/delete
  - `ModuleConfig` stored as JSON with the existing field names and defaults
- **Bundled CJK font** — NotoSansSC WOFF2 subset loaded through Compose Resources
- **GitHub Actions CI/CD** with automatic release packaging

## Support Boundaries

- The module ZIP and configuration APK require **Android 12 (API 31) or newer**.
- Use **KernelSU v3.3.2 or newer** or **APatch** with `ksu.pm()` v1 and `ksu.io()` v1.
- APatch 11307 can open the WebUI, but the keyboard may cover input dialogs. Use a manager build with [APatch #1726](https://github.com/bmax121/APatch/pull/1726) (verified with build 11308).
- The embedded UI requires a WebView with [WasmGC and WebAssembly exception handling](https://kotlinlang.org/docs/wasm-faq.html#which-browsers-support-kotlin-wasm). Update Android System WebView if the page opens blank on an older device.
- The Android APK does not use `window.ksu`; it uses native PackageManager APIs and a root shell.
- Browser preview, mock data, the development-server workflow, standalone host wrappers, and legacy KernelSU WebUI APIs are not supported.

## Project Structure

```text
├── module/                          # Zygisk native module and module packaging
│   ├── src/main/cpp/                # C++ source (Zygisk API v4)
│   └── template/                    # Magisk module template files
├── webui/                           # Compose Multiplatform UI library
│   └── src/
│       ├── commonMain/
│       │   ├── composeResources/    # Strings and bundled CJK font
│       │   └── kotlin/io/github/nku100/webui/
│       │       ├── app/             # BackCoordinator, controllers, container, AppViewModel
│       │       ├── data/            # ModuleConfig and repositories
│       │       ├── platform/        # Host contract, bridge, insets, back dispatcher, time
│       │       └── ui/
│       │           ├── component/   # Search, text input, blur, floating bar, icons
│       │           ├── navigation/  # Navigator and Route
│       │           ├── screen/      # Home, Apps, AppProfile, Logs, Settings
│       │           ├── shell/       # AppShell and shell back state
│       │           ├── theme/       # Theme, system colors, page scale
│       │           └── util/        # Blur, insets, deferred content, diagnostics
│       ├── androidMain/             # Android APK platform and input actuals
│       ├── wasmJsMain/              # WebUI bridge, insets, history adapter, DOM input bridge
│       └── commonTest/              # Host JVM tests for controllers, repositories and platform logic
├── webui-app/                       # Minimal Android APK hosting :webui
├── module.gradle.kts                # Module metadata (ID, name, author, application ID)
└── build.gradle.kts                 # Shared Android and native build configuration
```

## Usage

### 1. Clone the template

```bash
git clone https://github.com/NKU100/zygisk-module-webui-template.git
cd zygisk-module-webui-template
```

### 2. Configure module metadata

Edit [module.gradle.kts](./module.gradle.kts):

```kotlin
val moduleId by extra("zygisk_sample")
val moduleName by extra("Zygisk Module Sample")
val moduleAuthor by extra("NKU100")
val moduleDesc by extra("A sample module for zygisk")
val moduleApplicationId by extra("io.github.nku100.zygisk.sample")
```

Derived behavior:

- The native and logcat tag keeps ASCII letters and digits from `moduleName`, falling back to `moduleId`.
- `updateJson` in `module.prop` and `update.json` from `:module:ciRelease` use the GitHub repository of `git remote origin`. When origin is missing or not on GitHub, update checks are omitted.
- Home and About read the installed module's name, version and author from `module.prop`. If the name is missing, they use `moduleName` from `module.gradle.kts`. Missing versions and authors are hidden.
- Configuration remains at `/data/adb/<moduleId>/config.json`. Logs are written to `/data/adb/<moduleId>/logs/YYYY-MM-DD.log` with same-day size rotation, 3-day retention, and a 10 MiB per-file limit.

### 3. Write native code

Edit `module/src/main/cpp/zygisk_module.cpp` with your Zygisk logic.

### 4. Customize WebUI

- **Manager card**: set the static fallback in `moduleDesc` and translate the card introduction in `module_description` under `values/` and `values-zh/`. Customize the status in `data/ModuleDescription.kt`.
- **Configuration fields**: edit `data/ModuleConfig.kt`, then update controller actions in `app/ModuleController.kt`
- **Platform APIs**: add `expect` declarations in `platform/`, then provide `androidMain` and `wasmJsMain` actuals
- **State and business rules**: extend `ModuleController`, `AppsController`, or `LogsController`; keep platform access behind repositories in `data/`
- **Tabs and navigation**: update `ui/shell/AppShell.kt`, `ui/navigation/Routes.kt`, and the page under `ui/screen/`
- **Search behavior**: use `SearchAnchor` and `SearchPanelOverlay` from `ui/component/SearchComponents.kt`
- **WebView text input**: keep DOM handling inside `ui/component/TextInputBridge.*`; pages use the semantic composables

### Root access and application inventory

The WebView obtains package names from `ksu.pm().listPackages("all")` and metadata from `ksu.pm().getPackagesInfo(...)`. Error records keep the package with its package name as label, and duplicate per-user records prefer the primary user before lower user and UID values.

The Android APK queries packages through its root shell and loads labels and icons through the native PackageManager. A failed or empty inventory is reported as a retryable failure instead of a successful empty list.

Home checks for UID 0 and identifies the active `su` provider from its version response (Magisk, KernelSU or APatch). Unrecognized providers stay unknown. “Enabled” means the module's configuration is enabled. It does not confirm Zygisk injection.

Tap the status card to check root access and reload the configuration and module information. Returning to the foreground runs the same check. If authorization or configuration loading fails, Settings disables the module switch until a check succeeds. The Apps badge counts installed target packages even when the module is disabled.

### Manager module description

On KernelSU and APatch, opening the WebUI, returning to it or saving changes refreshes the module card. The card shows the module switch and, when enabled, the number of distinct target packages in the saved configuration. This count includes targets that are no longer installed. The navigation badge counts installed targets only.

The manager stores one translated line. After changing the manager language, reopen the WebUI to switch between Chinese and English. Other languages use English. Return to the module list or pull down to refresh it.

At boot, `service.sh` restores the last valid description only if the configuration still matches. The first boot and an unmatched configuration use the static `module.prop` description. Read errors are temporary. Managers without override support keep the static description.

### Theme

In **Settings → Theme**, tap a preview to use light or dark mode, or turn on **Follow system**. Drag the **Page Scale** slider or tap its row to enter a percentage from 80% to 110%.

**Floating bottom bar** offers two styles. **Default** follows the blur setting. **iOS** keeps its glass effect on supported devices. Both styles use a solid background when shaders are unavailable.

### About and offline reading

Open **Settings → About** to see the module ID and configuration path. Long-press the version, ID or path to copy it. The animated background follows the blur setting on supported WebViews and Android 15+ devices. Other devices use the theme background.

**Open source licenses and third-party notices** opens a local copy of this project's notices. The build packages `THIRD_PARTY_NOTICES.md`, `LICENSE` and the license texts in `LICENSES/` for offline reading in both clients. Edit the originals in the repository root to update the reader. External websites still require a connection.

### 5. Build

```bash
# Build module ZIP (native libraries + packaged WebUI)
./gradlew :module:zipRelease

# Build production WebUI assets
./gradlew :webui:buildWebUI

# Build Android APK
./gradlew :webui-app:assembleDebug

# Run common logic tests on the host JVM
./gradlew :webui:testAndroidHostTest
```

Artifacts:

- Module ZIP: `module/release/`
- Standalone APK: `webui-app/build/outputs/apk/debug/`
- Production WebUI assets: `webui/build/dist/wasmJs/productionExecutable/`

The native module builds `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`, and `riscv64` with the NDK static libc++ runtime.

### 6. Verify

- **Host logic**: run `./gradlew :webui:testAndroidHostTest`
- **Android APK**: install `webui-app-debug.apk` on a rooted Android AVD or physical device
- **WebUI**: run the packaged module ZIP in KernelSU manager v3.3.2+ on a physical device or KernelSU AVD. Use APatch for targeted compatibility checks only.

Browser preview is not a supported verification path. Check asset loading, JavaScript errors, IME behavior, back navigation, and visual output in the manager's WebView.

### 7. Install

Use the full module ZIP for WebUI updates. On KernelSU installers that support [hot installation](https://kernelsu.org/guide/module.html#hot-install), the installer compares the staged files with the active module. If only `webroot/`, the version or the update URL changed, close and reopen the WebUI after installation. No device reboot is needed when KernelSU confirms a hot install.

First installs, disabled modules, pending changes and differences in native libraries, startup scripts or SELinux rules require a reboot. If the comparison fails, follow the manager's normal reboot prompt.

To test the installer and description helper on your development machine, run `scripts/test-hot-install.sh module/release/*-release.zip` and `scripts/test-module-description.sh module/release/*-release.zip` with a build that includes arm64.

In APatch, install the ZIP from `module/release/` in the manager and reboot.

```bash
# Install the module ZIP with KernelSU
./gradlew :module:installKsuRelease

# Install the module ZIP with Magisk
./gradlew :module:installMagiskRelease

# Install the standalone Android settings APK
./gradlew :webui-app:installDebug

# Replace webroot/ in the installed module (requires root)
./gradlew :webui:install
```

### 8. Publish

Push a `v*` tag to publish a stable release. To supply your own Markdown, read it from a file outside the repository when creating an annotated tag.

```bash
git tag -a v1.2 --cleanup=verbatim -F /path/to/release-notes.md
git push origin refs/tags/v1.2
```

The workflow uses the annotation as written, omitting an optional first line matching the tag name and any Git signature. Lightweight tags, empty annotations and annotations containing only the tag name fall back to `git-cliff`. Stable installations continue to check `releases/latest/download/update.json`.

Both GitHub Actions repository variables default to `true`.

| Variable | Behavior when set to `false` |
|----------|------------------------------|
| `RELEASE_AUTO_CHANGELOG` | Stop before building a stable release if the tag has no notes. |
| `CI_AUTO_CHANGELOG` | Use a link to the exact commit for the CI pre-release. |

The workflow appends source links and uses the same `changelog.md` for the GitHub release body and the module manager. It uploads the module ZIP, `update.json` and `changelog.md` to a draft before publishing.

#### Beta updates

Under **Settings → Pages**, select **GitHub Actions** as the publishing source. The workflow deploys a site containing only `ci.json`, so reserve this repository's Pages site for the feed. Enable **Immutable releases** in the repository settings to lock new releases and their tags.

Each push to `master` publishes a pre-release named `ci-<versionCode>`. The ZIP and changelog stay on that release. After verifying the assets, Actions deploys the feed at `https://<owner>.github.io/<repository>/ci.json`. A rerun reuses the published assets for the same commit. Keep the history of `master` intact because the version code is its commit count.

After the public feed matches the new release, cleanup keeps the current build, builds from the last 24 hours and the newest earlier build. Only numbered CI pre-releases created by this workflow are eligible for cleanup.

#### Migrate an existing `ci` channel once

Skip this step for new repositories. If installed modules still check `releases/download/ci/update.json`, wait for the first successful Pages deployment. With the GitHub CLI authenticated, preview the migration using the repository name and the numeric version code currently on Pages. Review the output before adding `--apply`.

```bash
python3 scripts/ci_release.py migrate OWNER/REPO 123
python3 scripts/ci_release.py migrate OWNER/REPO 123 --apply
```

The migration updates the existing mutable `ci` pre-release one last time. Its ZIP and changelog stay available under `ci` even after the numbered release expires. Keep this tag and release permanently. Users install the migration build through the usual update prompt. Their next check uses Pages, so users who skipped several builds may need a second update.

## Tech Stack

| Component      | Technology                                                       |
|----------------|------------------------------------------------------------------|
| Native module  | C++20, CMake, NDK r29, Zygisk API v4                             |
| UI framework   | Compose Multiplatform 1.13.0                                     |
| Language       | Kotlin 2.5.0                                                     |
| Web target     | Kotlin/Wasm                                                      |
| UI library     | Miuix 0.9.5-rc06                                                 |
| Glass effects  | Miuix Glass 0.9.5-rc06                                           |
| Architecture   | Controllers + StateFlow + Navigation 3, lifecycle 2.11.0         |
| Serialization  | kotlinx.serialization 1.13.0                                     |
| Build system   | Gradle 9.9.4, AGP 9.4.1                                          |

## See Also

- [zygisk-module-sample](https://github.com/topjohnwu/zygisk-module-sample)
- [KernelSU Module WebUI](https://kernelsu.org/guide/module-webui.html)
- [KernelSU](https://github.com/tiann/KernelSU)
- [Template synchronization](docs/template-sync.md)
- [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform)
- [Miuix](https://compose-miuix-ui.github.io/miuix/)

## License

This repository contains components under different licenses. See [LICENSE](LICENSE) and [third-party notices](THIRD_PARTY_NOTICES.md) for the exact scope, attribution, and files whose licensing is still pending confirmation.

[zygisk-module-template]: https://github.com/5ec1cff/zygisk-module-template
