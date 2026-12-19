# Zygisk Module WebUI Template

A Zygisk module template with **Compose Multiplatform** WebUI, based on [zygisk-module-template][zygisk-module-template].

## Features

- **Zygisk C++ module** built with CMake and the Android NDK's static libc++
- **Compose Multiplatform WebUI** — single codebase, dual platform:
  - **Web (Wasm)**: Renders in KernelSU manager's WebView via `webroot/`
  - **Android APK**: Standalone config app for Magisk users (no WebUI support)
- **Miuix UI framework** — KernelSU-style UI on both platforms, closely aligned with [KernelSU manager](https://github.com/tiann/KernelSU)
  - FloatingBottomBar with Miuix Blur, lens/vibrancy effects, and AGSL/SkSL shader highlights
  - Shared: DampedDragAnimation (spring physics, velocity deformation), InteractiveHighlight
  - SuperSearchBar, SearchStatus state machine, StatusTag — ported from KernelSU
- **KernelSU API abstraction** via `expect/actual` pattern (`PlatformBridge`)
  - Uses the KernelSU host bridge for shell commands, toasts, module metadata, app labels, and WebUI window controls
  - Browser mock data for development preview
  - **[KsuWebUIStandalone](https://github.com/NKU100/KsuWebUIStandalone)** can host the same WebUI on Magisk
- **ViewModel architecture** (Compose Multiplatform lifecycle 2.11.0)
  - `MainViewModel` with `viewModelScope`, `StateFlow<MainUiState>`, auto-managed search debounce
  - `MainPagerState` — cross-tab navigation with `isNavigating` guard (ported from KernelSU)
  - `LocalMainPagerState` CompositionLocal for child pages to trigger tab navigation
  - `rememberContentReady` — deferred pager rendering during enter animation
- **Apps page** fully aligned with KernelSU SuperUserMiuix
  - System app filter toggle, SuperSearchBar with full expand/collapse animation
  - Pull-to-refresh, IME-aware bottom padding, `contentWindowInsets` display cutout support
  - App icons via `AppIconImage` (expect/actual): Android uses `AppIconLoader` + `AppIconCache` (LRU, Semaphore, Hardware Bitmap); wasmJs fetches `ksu://icon/<pkg>` and decodes via Skia; falls back to `LetterIcon` when unavailable
- **App Profile page** — per-app settings with targeted toggle, log level, note, and app management actions (launch / force stop / restart)
- **JSON-based configuration** with kotlinx.serialization
- **Bundled CJK font** — NotoSansSC WOFF2 subset (~969 KB, GB2312 coverage) loaded via Compose Resources; no runtime symlink or system font dependency
- Supports **Magisk** and **KernelSU**
- GitHub Actions CI/CD with auto-release

## Project Structure

```
├── module/                          # Zygisk native module
│   ├── src/main/cpp/                # C++ source (Zygisk API v4)
│   └── template/                    # Magisk module template files
├── webui/                           # Compose Multiplatform UI
│   └── src/
│       ├── commonMain/              # Shared UI, data, platform expect declarations
│       │   ├── composeResources/
│       │   │   └── font/           # CJK font (NotoSansSC WOFF2 GB2312 subset)
│       │   ├── data/               # ModuleConfig, ConfigRepository
│       │   ├── platform/           # expect PlatformBridge, PlatformBackHandler, BrowserHistorySync
│       │   └── ui/
│       │       ├── animation/      # DampedDragAnimation, InteractiveHighlight
│       │       ├── component/      # FloatingBottomBar, SuperSearchBar, SearchStatus, StatusTag
│       │       ├── modifier/       # DragGestureInspector
│       │       ├── screen/         # MainViewModel, MainPagerState, all page composables
│       │       │   ├── home/       # HomePage
│       │       │   ├── apps/       # AppsPage, AppProfilePage
│       │       │   ├── logs/       # LogsPage (real-time log viewer with filtering)
│       │       │   └── settings/   # SettingsPage, AboutPage
│       │       ├── theme/          # AppTheme, ThemeMode, isSystemDarkTheme
│       │       └── util/           # DeferredContent, BlurExt (defaultBlurEffect, rememberDefaultBlurBackdrop), InsetsExt
│       ├── androidMain/            # Android target
│       │   ├── platform/           # PlatformBridge.android, PlatformBackHandler, BrowserHistorySync (no-op)
│       │   └── ui/
│       │       ├── animation/      # InteractiveHighlight (AGSL)
│       │       ├── component/      # AppIconImage.android (AppIconLoader + AppIconCache)
│       │       ├── util/           # AppIconCache (LRU, Semaphore, Hardware Bitmap)
│       │       └── theme/          # System theme and Android system bar appearance
│       ├── wasmJsMain/             # Web (Wasm) target
│       │   ├── platform/           # KernelSU JS bridge and WebView back navigation
│       │   └── ui/
│       │       ├── component/      # AppIconImage.wasmJs (ksu://icon/ + Skia decode)
│       │       └── animation/      # InteractiveHighlight (SkSL)
│       └── commonTest/             # Shared tests, runnable on the Android host JVM
├── webui-app/                       # Standalone Android APK hosting :webui
├── module.gradle.kts                # Module metadata (id, name, author)
└── build.gradle.kts                 # Global build config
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

Derived values:

- The native and logcat log tag keeps the ASCII letters and digits of `moduleName` (for example `ZygiskModuleSample`), falling back to `moduleId`.
- `updateJson` in `module.prop` and the `update.json` written by `:module:ciRelease` point to the GitHub repository of `git remote origin`. When origin is missing or not on GitHub, both are omitted and update checks are disabled.

### 3. Write native code

Edit `module/src/main/cpp/zygisk_module.cpp` with your Zygisk logic.

### 4. Customize WebUI

Edit files under `webui/src/commonMain/` to build your configuration UI:

- `data/ModuleConfig.kt` — add config fields (auto-serialized to JSON)
- `platform/PlatformBridge.kt` — add `expect` platform APIs
- `ui/screen/MainViewModel.kt` — add business logic, state fields
- `ui/screen/home/HomePage.kt` — Home tab
- `ui/screen/apps/AppsPage.kt` — Apps tab (target package selection)
- `ui/screen/settings/SettingsPage.kt` — Settings tab

### Root access

The installed-app inventory comes from the authorized root shell on both
Android and WebUI hosts. Grant root access to the APK or its WebUI host in your
root manager. A failed inventory query shows a retry notice. The WebUI uses
`getPackagesInfo` to look up app labels and displays package names when labels
are unavailable.
No Xiaomi-specific installed-app permission is requested.

The home page verifies UID 0 and identifies the active `su` provider from its
version response (Magisk, KernelSU, or APatch). Unrecognized providers stay
unknown; this does not detect dormant root installations or prove Zygisk injection.
See the upstream [KernelSU su implementation](https://github.com/tiann/KernelSU/blob/main/userspace/ksud/src/su.rs),
[APatch root shell](https://github.com/bmax121/APatch/blob/main/apd/src/apd.rs),
and [Magisk su implementation](https://github.com/topjohnwu/Magisk/blob/master/native/src/core/su/su.cpp).
ReZygisk exposes its own [state file](https://github.com/PerformanC/ReZygisk/blob/main/webroot/js/pages/home/index.js),
but that is not a common interface across Zygisk implementations, so no Zygisk
implementation label is currently shown.

### 5. Build

```bash
# Build module zip (includes WebUI)
./gradlew :module:zipRelease

# Build WebUI only (production)
./gradlew :webui:buildWebUI

# Build Android APK
./gradlew :webui-app:assembleDebug

# Run shared logic tests on the host JVM (no emulator or browser required)
./gradlew :webui:testAndroidHostTest

# Dev server (browser preview at http://localhost:8080)
./gradlew :webui:wasmJsBrowserDevelopmentRun
```

Find the module ZIP in `module/release/`, the standalone APK in
`webui-app/build/outputs/apk/debug/`, and the production WebUI files in
`webui/build/dist/wasmJs/productionExecutable/`.

The native module is built for `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`, and
`riscv64`, using the NDK-provided static libc++ runtime for every ABI.

### 6. Install

```bash
# Install the module ZIP with KernelSU
./gradlew :module:installKsuRelease

# Install the module ZIP with Magisk
./gradlew :module:installMagiskRelease

# Install the standalone Android settings APK
./gradlew :webui-app:installDebug

# Replace webroot/ in the installed module for WebUI development (requires root)
./gradlew :webui:install
```

## Extending

- **Add config fields**: Edit `ModuleConfig.kt`, add corresponding state/actions in `MainViewModel.kt`
- **Add platform APIs**: Add `expect` methods in `PlatformBridge.kt`, implement in `wasmJsMain` and `androidMain`
- **Add UI pages**: Add a new entry to `BottomTab`, create a page composable in `ui/screen/`, wire it up in `PlaceholderPage.kt`
- **Add ViewModel state**: Extend `MainUiState` and add methods in `MainViewModel`

## Tech Stack

| Component      | Technology                                                             |
|----------------|------------------------------------------------------------------------|
| Native module  | C++20, CMake, NDK r29, Zygisk API v4                                  |
| UI framework   | Compose Multiplatform 1.12.1                                           |
| Language       | Kotlin 2.5.0                                                           |
| Web target     | Kotlin/Wasm                                                            |
| UI library     | Miuix 0.9.4                                                            |
| Glass effects  | Miuix Blur 0.9.4                                                        |
| Shapes         | Compose `CircleShape` and `RoundedCornerShape`                       |
| Architecture   | ViewModel (lifecycle-viewmodel 2.11.0) + StateFlow + Navigation 3       |
| Serialization  | kotlinx.serialization (JSON)                                           |
| Build system   | Gradle 9.9.4, AGP 9.4.1                                                 |

## See also

- [zygisk-module-sample](https://github.com/topjohnwu/zygisk-module-sample)
- [KernelSU Module WebUI](https://kernelsu.org/guide/module-webui.html)
- [Template synchronization](docs/template-sync.md)
- [KsuWebUIStandalone](https://github.com/NKU100/KsuWebUIStandalone) — run module WebUI standalone on Magisk (full KSU JS API aligned)
- [KsuWebUIStandalone compatibility](docs/ksu-webui-standalone.md) — bridge, inset, and virtual resource expectations
- [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform)
- [Miuix](https://compose-miuix-ui.github.io/miuix/)
- [KernelSU JS API](https://www.npmjs.com/package/kernelsu)

## License

This repository contains components under different licenses. See [LICENSE](LICENSE) and [third-party notices](THIRD_PARTY_NOTICES.md) for the exact scope, attribution, and files whose licensing is still pending confirmation.

[zygisk-module-template]: https://github.com/5ec1cff/zygisk-module-template
