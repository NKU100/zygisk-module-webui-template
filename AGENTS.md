# AGENTS.md

Repository guidance for coding agents working in this project.

## Project Overview

Zygisk module template with Compose Multiplatform WebUI. Two deployment targets:
- **KernelSU**: WebUI renders in the KSU manager's WebView (`webroot/` in module zip)
- **Magisk**: Standalone Android APK (`webui-app`) since Magisk lacks WebUI support

## Documentation Lifecycle

- Keep durable design decisions in `docs/superpowers/specs/` or the relevant user-facing documentation.
- Treat files under `docs/superpowers/plans/` as temporary execution plans; do not commit them.
- If a plan contains a decision that will remain useful after the task, extract that decision into a spec or user-facing documentation before committing.
- Before committing, inspect the staged file list and remove session notes, temporary plans, and other process artifacts.

## Build Commands

```bash
# Full module zip (includes native libs + WebUI) → module/release/
./gradlew :module:zipRelease

# WebUI Wasm production build
./gradlew :webui:buildWebUI

# Focused common tests on the JVM (no emulator or browser required)
./gradlew :webui:testAndroidHostTest

# Browser dev server (http://localhost:8080, mock data when window.ksu unavailable)
./gradlew :webui:wasmJsBrowserDevelopmentRun

# Install to device
./gradlew :module:installKsuRelease    # KernelSU
./gradlew :module:installMagiskRelease  # Magisk
./gradlew :webui:install               # Replace webroot/ in the installed module
./gradlew :webui-app:installDebug       # Standalone APK

# CI release (module ZIP and update metadata for a GitHub origin)
./gradlew :module:ciRelease
```

Before editing, read this guide and the relevant README, build files, and scripts. If a module or Gradle task is unfamiliar, inspect `./gradlew projects` and `./gradlew tasks --all` instead of guessing task or package names. Keep edits within the requested scope. Because this is a template, prioritize reusable infrastructure and representative sample flows over exhaustive tests for placeholder domain logic.

Focused `commonTest` logic tests run on the Android host JVM with
`:webui:testAndroidHostTest`. Browser-based `wasmJsTest` still requires a local
Chrome installation. Choose UI verification based on the changed path: use
browser preview when browser behavior is the target; use an Android device or
AVD for Android APIs, WebView integration, permissions, or platform bridges.

## Verification Workflow

Run the narrowest relevant build and tests first. Inspect the resulting artifact
and install it on the target when feasible. For embedded WebUI, a successful
build or browser preview alone does not verify KernelSU manager integration;
test the packaged assets in the intended Android host when practical.

```bash
# Build and install both targets to device
./gradlew :webui-app:installDebug :webui:install

# Launch Android side (<moduleApplicationId> from module.gradle.kts)
adb shell am start -n <moduleApplicationId>/io.github.nku100.webui.MainActivity

# Launch wasmJs side (requires root + KsuWebUIStandalone; <moduleId> and <moduleName> from module.gradle.kts)
adb shell am start -n io.github.a13e300.ksuwebui/.WebUIActivity \
  --es id <moduleId> --es name "<moduleName>"
```

The emulator must be rooted (Magisk) for full wasmJs testing. Root AVD
instructions, app-level root grants, and staged-module reboot guidance are in
`.agents/skills/root-avd/SKILL.md`.

For WebView tests, verify asset responses, JavaScript errors, and a screenshot of
the rendered screen; HTTP 200 responses alone do not prove the UI rendered.
Filter device logs to the relevant process and time window. When they affect the
result, record the Android API, ABI, system-image type, page size, root
implementation, and WebView version. Report environment limitations separately
from application failures.

## Architecture

### Three Subprojects

| Project | Role |
|---------|------|
| `:module` | Zygisk native C++ module + Magisk/KSU packaging. CMake builds `lib<moduleLibName>.so` from `zygisk_module.cpp`. Shell scripts handle install/verify. |
| `:webui` | Kotlin Multiplatform library — the main codebase. Targets: **wasmJs** and **androidLibrary**. |
| `:webui-app` | Minimal Android APK hosting `:webui` for Magisk users. |

### External Build Dependencies

The native module links the Android NDK's static libc++ for every configured ABI. UI dependencies are resolved from Maven repositories.

### Platform Abstraction (expect/actual)

`commonMain` declares `expect` interfaces; `androidMain` and `wasmJsMain` provide `actual` implementations:

| expect | Android | wasmJs |
|--------|---------|--------|
| `PlatformBridge` | Root shell via `Runtime.exec()` | KernelSU JS API v3.0.2 via `@JsFun` |
| `PlatformBackHandler` | Android `BackHandler` | Hash guard interception |
| `BrowserHistorySync` | No-op | 5-layer hash guard for WebView back nav |
| `AppIconImage` | `AppIconLoader` + LRU cache (Hardware Bitmap) | `ksu://icon/<pkg>` URI + Skia decode |
| `InteractiveHighlight` | AGSL `RuntimeShader` + `RenderEffect` | SkSL `RuntimeShaderBuilder` + `ImageFilter` |

When adding new platform-specific code, always create the `expect` declaration in `commonMain/platform/` first, then implement both `actual` variants.

### Data Flow

`ModuleConfig` (kotlinx.serialization) → JSON at `/data/adb/<moduleId>/config.json` → read by native C++ via companion IPC (`OP_READ_CONFIG`). Config metadata is in `module.gradle.kts` (module ID, name, author, ABIs).

### UI Architecture

- **ViewModel**: `MainViewModel` with `StateFlow<MainUiState>`, lifecycle-viewmodel 2.11.0
- **Navigation**: JetBrains Navigation 3 with `Route` sealed interface (`Main`, `About`, `AppProfile(packageName)`)
- **Pager**: Custom `MainPagerState` (ported from KernelSU) with `isNavigating` guard for cross-tab animation
- **4 tabs**: Home, Apps, Logs, Settings (`BottomTab` enum)
- **i18n**: Compose Resources, English + Chinese (Simplified) in `composeResources/values/`

## Key Conventions

### Gradle

- **Configuration cache is enabled.** Resolve `rootProject.extra` values into plain local values during configuration. Supply task inputs through task properties or providers so task actions can run without capturing a Gradle project or script instance.
- `settings.gradle.kts` and the root `build.gradle.kts` both apply `module.gradle.kts`. Settings reads the module ID for `rootProject.name`. Subprojects read module metadata from the root project's extras.

### Native Build (C++)

- CMake 3.22.1+, C++20, **no RTTI, no exceptions, hidden visibility**
- ccache enabled for faster rebuilds
- yyjson used for JSON parsing in C++

### Shell Scripts & Token Replacement

`module/build.gradle.kts` uses Ant `ReplaceTokens` for `@TOKEN@` placeholders in the shell scripts and Gradle `expand` for `${...}` placeholders in `module.prop`. Packaging adds per-file `.sha256` sidecars inside the module ZIP. `:module:ciRelease` writes `module/release/update.json` for a GitHub origin, with the version, version code, ZIP URL, and changelog URL.

### wasmJs Development

- Browser preview uses mock data when `window.ksu` is undefined (dev mode)
- CJK font (~969 KB WOFF2) loaded via Compose Resources with `fontsReady` gate to prevent tofu flash
- `Date.now()` at high frequency causes wasmJs hangs — use `kotlin.time.TimeSource.Monotonic` + `@JsFun` for timestamps
- `fastFirstOrNull`/`fastRoundToInt`/`fastCoerceIn` are not available in wasmJs — use stdlib equivalents
- **`@JsFun` JS string escaping**: Kotlin string escape → JS string escape → shell escape三层嵌套极易出错。简单方案优于精巧方案（URL 不加 shell 引号比多层转义安全）
- `PREFER_PROJECT` in `settings.gradle.kts` is required — Kotlin/Wasm plugin dynamically adds `nodejs.org/dist` repository, which `PREFER_SETTINGS` blocks

### External Libraries

| Library | Purpose |
|---------|---------|
| Miuix | KernelSU-style UI components |
| Miuix Blur | Cross-platform liquid-glass and blur effects |

## Version Pinning

See `gradle/libs.versions.toml` for plugin and library version pins, `gradle/wrapper/gradle-wrapper.properties` for the Gradle version, and root `build.gradle.kts` for Android SDK, build tools, and NDK versions. `webui-app` uses a manifest override for Miuix Blur's API 33 requirement while retaining the template's minSdk 26.
