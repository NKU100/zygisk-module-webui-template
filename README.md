# Zygisk Module WebUI Template

A Zygisk module template with **Compose Multiplatform** WebUI, based on [zygisk-module-template][zygisk-module-template].

## Features

- **Zygisk C++ module** built with CMake and the Android NDK's static libc++
- **Compose Multiplatform WebUI** — single codebase, two targets:
  - **Web (Wasm)**: Renders in KernelSU manager's WebView via `webroot/`
  - **Android APK**: Standalone config app for Magisk users (no WebUI support)
- **Miuix UI framework** — KernelSU-style UI on both platforms, closely aligned with [KernelSU manager](https://github.com/tiann/KernelSU)
  - Floating bottom bar with blur and shader effects, search, and animated navigation
- **KernelSU API abstraction** via `expect/actual`
  - Uses the KernelSU host bridge for shell commands, toasts, module metadata, app labels, and window controls
  - Browser mock data for development preview
  - **[KsuWebUIStandalone](https://github.com/NKU100/KsuWebUIStandalone)** can host the same WebUI on Magisk
- **ViewModel and StateFlow architecture** for navigation, search, and configuration state
- **Apps and App Profile pages** with target selection, system app filtering, app icons, per-app settings, and app management actions (launch / force stop / restart)
- **Logs page** for viewing and filtering module logs
- **JSON-based configuration** with kotlinx.serialization
- **Bundled CJK font** loaded via Compose Resources; no runtime system font dependency
- Supports **Magisk** and **KernelSU**
- GitHub Actions CI/CD with auto-release

## Project Structure

- `module/` — Zygisk native module source and Magisk/KernelSU packaging files
- `webui/` — shared Compose Multiplatform UI library targeting Android and Wasm, plus shared tests
- `webui-app/` — standalone Android APK hosting `:webui`
- `docs/` — template synchronization and host compatibility documentation
- `module.gradle.kts` — module metadata
- `build.gradle.kts` — global build configuration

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

| Component      | Technology                                      |
|----------------|-------------------------------------------------|
| Native module  | C++20, CMake, Android NDK                       |
| UI framework   | Compose Multiplatform                           |
| Language       | Kotlin                                          |
| Web target     | Kotlin/Wasm                                     |
| UI library     | Miuix and Miuix Blur                            |
| Architecture   | ViewModel + StateFlow + Navigation 3            |
| Serialization  | kotlinx.serialization JSON                      |
| Build system   | Gradle and Android Gradle Plugin                |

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
