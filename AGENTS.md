# AGENTS.md

Repository guidance for coding agents working in this project.

## Project Overview

Zygisk module template with a Compose Multiplatform WebUI and two deployment targets:

- **Manager WebView**: KernelSU v3.3.2+ or APatch renders packaged `webroot/` assets from the module ZIP.
- **Magisk**: standalone Android APK (`webui-app`) provides the same UI through native Android and root-shell code.

The WebView path uses raw `window.ksu` APIs: `exec`, `toast`, `pm()` v1, `io()` v1, and `ksu://icon/`. Prefer `enableEdgeToEdge(true)`. On hosts exposing only `enableInsets`, request APatch's `internal/insets.css` to enable edge-to-edge and read safe-area values. There is no legacy API fallback, mock mode, browser preview, development-server workflow, or standalone host target.

## Documentation Lifecycle

- Commit design specs under `docs/superpowers/specs/` on the feature branch. Before merging into `master`, remove those specs with `git rm` and commit the removal on that branch. Earlier commits preserve the designs.
- Keep execution plans in `docs/superpowers/plans/` and never commit them.
- Record lasting decisions in the relevant user guide or developer documentation.
- Before committing, check that the staged files contain no session notes, plans, or other temporary artifacts.

## Build Commands

```bash
# Full module ZIP (native libraries + WebUI) → module/release/
./gradlew :module:zipRelease

# Production WebUI Wasm assets
./gradlew :webui:buildWebUI

# Common tests on the host JVM (no emulator or browser required)
./gradlew :webui:testAndroidHostTest

# Install to device
./gradlew :module:installKsuRelease    # KernelSU module
./gradlew :module:installMagiskRelease # Magisk module
./gradlew :webui:install               # Replace webroot/ in installed module
./gradlew :webui-app:installDebug      # Standalone Android APK

# CI release (module ZIP and update metadata for a GitHub origin)
./gradlew :module:ciRelease
```

Before editing, read this guide plus the relevant README, Gradle files, and scripts. If a module or Gradle task is unfamiliar, inspect `./gradlew projects` and `./gradlew tasks --all` instead of guessing names. Keep edits within the requested scope. Because this is a template, prioritize reusable infrastructure and representative sample flows over exhaustive tests for placeholder domain logic.

`commonTest` logic tests run on the Android host JVM with `:webui:testAndroidHostTest`.

## Verification Workflow

Choose verification by the changed path:

- **Android APK / Magisk path**: use a rooted Android AVD (or physical device) and verify the built APK.
- **WebView path**: verify packaged `webroot/` assets in KernelSU manager v3.3.2+ on a physical device or KernelSU AVD. Reserve APatch for targeted compatibility checks only.
- **Browser preview**: not a supported target or verification path.

Run the narrowest relevant build and tests first, then install the resulting artifact on the appropriate target when feasible. A successful compile or host test does not prove WebView integration.

For KernelSU WebView checks, confirm:

- Host capability gate and `enableEdgeToEdge(true)`
- Packaged asset responses and zero JavaScript exceptions
- First-tap search IME focus, Chinese composition, clear-button focus retention, and editable dialogs
- Back priority and search overlay behavior over the floating bottom bar
- Config, `module.prop`, and log access through `ksu.io()`
- Application inventory and icons through `ksu.pm()` and `ksu://icon/`

Filter device logs to the relevant process and time window. When environment details affect the result, record Android API, ABI, system-image type, page size, root implementation, KernelSU version, and WebView version.

## Architecture

### Three Subprojects

| Project | Role |
|---------|------|
| `:module` | Zygisk native C++ module and module ZIP packaging. CMake builds `lib<moduleLibName>.so`; shell scripts handle install and verification. |
| `:webui` | Kotlin Multiplatform UI library targeting `wasmJs` and `androidLibrary`. |
| `:webui-app` | Minimal Android activity hosting `:webui` with native Android context and toast support. |

### Platform Abstraction

`commonMain` declares contracts in `platform/`; `androidMain` and `wasmJsMain` provide actual implementations:

| expect | Android APK | wasmJs / Manager WebView |
|--------|-------------|---------------------------|
| `PlatformBridge` | Root shell, native PackageManager, file I/O through root shell | Raw `window.ksu.exec`, `toast`, `pm()` v1, `io()` v1 with 64 KiB Base64 chunks |
| `preparePlatformHost` | Always supported | Requires `exec`, `toast`, `pm()` v1, `io()` v1 and either `enableEdgeToEdge` or `enableInsets` before creating the viewport |
| `PlatformInsets` | Compose `WindowInsets` | Observes `--safe-area-inset-top/bottom` through root style mutations and resize events |
| `PlatformBackDispatcher` | Single root `NavigationBackHandler` | `location.hash` history guards sized to pending back depth, with one hashchange dispatcher |
| `AppIconImage` | `AppIconLoader` plus LRU hardware-bitmap cache | `ksu://icon/<packageName>` with Skia decode and letter fallback |
| `InteractiveHighlight` | AGSL `RuntimeShader` and `RenderEffect` | SkSL `RuntimeShaderBuilder` and `ImageFilter` |
| `TextInputBridge` | Native `TextField`; primer and clear guard are no-ops | DOM primer, clear focus guard, composition tracking, and positioned `<input>` / `<textarea>` dialog overlay |

Add platform-specific behavior by declaring the `expect` contract in `commonMain` first, implementing both actuals, and keeping business rules outside `expect/actual`.

### Data and State

- `AppContainer` constructs repositories, controllers, and `PackageActions` once for the application.
- `AppViewModel` owns the container, starts loads, and synchronizes target packages and configured packages from `ModuleController` into `AppsController`.
- `FileStore`, `LogFileStore`, `CommandRunner`, and `PackageInventory` isolate platform access for host tests.
- `ConfigRepository.update` replays a pure edit against the latest `/data/adb/<moduleId>/config.json`. Immediate controls update only the selected field in order, even when the user returns to the original value. Never write a cached whole config.
- For explicitly saved drafts, use `mergeField` to compare the original, requested, and current values. Extend `PackageSettings.mergeEdits` for new draft fields. A conflict aborts the whole save. Keep the draft until the save succeeds.
- APK and WebUI publish a staged file under the same `config.json.lock` after comparing the original bytes.
- `ModuleRepository` reads runtime metadata from `module.prop` and rewrites stable/beta `updateJson` URLs.
- `ModuleController` checks root, configuration and installed metadata together on launch, foreground return and status-card taps. Merge overlapping refreshes and coordinate reads with the corresponding writers. Home and Settings share `ModuleState.status`. A failed read never authorizes writing defaults.
- `ModuleController` updates the manager description from confirmed configuration after load and save. Localize it with Compose Resources. `description.sh` uses a temporary `override.description` and caches the last valid line with its config digest in `webui.description` for boot. Keep dynamic text out of `module.prop` so it cannot invalidate WebUI hot installs.
- `LogRepository` lists and reads `/data/adb/<moduleId>/logs/YYYY-MM-DD[-N].log` pages, returning at most the last 1000 lines per page; parsing and filtering remain pure common code. Legacy `module.log` files are ignored.
- `PackageActions` validates package names and builds quoted launch, force-stop, and restart commands.
- Controllers apply optimistic config/channel updates, roll back on write failure, and report failures through toast.
- `ModuleConfig` flows to native C++ via companion IPC (`OP_READ_CONFIG`); module metadata comes from `module.gradle.kts`.

### UI Architecture

- **Entry**: `ui/App.kt` creates `AppViewModel`, owns `MainPagerState`, `ShellBackState`, and the hoisted Apps `SearchPanelState`.
- **Navigation**: JetBrains Navigation 3 with `Route.Main`, `Route.Logs`, `Route.About`, `Route.Document(path)`, `Route.ThemeSettings`, and `Route.AppProfile(packageName)`.
- **Home**: the status card refreshes the module without reloading the app inventory. Both navigation styles use `AppsState.installedTargetCount` for the Apps badge. Device information is independent of module loading.
- **About**: the blur setting controls the animated background on capable WebViews and Android 15+ devices. Limit only the background to half-size rendering at 30 FPS. Pause when the header is collapsed, the route is covered or the host is hidden.
- **Documents**: use the bundled resource list for local links. Never pass a Markdown destination to privileged file APIs. Keep data retrieval and link routing separate from Markdown rendering.
- **Shell**: `ui/shell/AppShell.kt` owns the explicit three-tab Pager layout, bottom bar, and `AppsSearchOverlay` above the main Scaffold.
- **Tabs**: Home, Apps, and Settings (`BottomTab` enum). Logs is a secondary route opened from the Apps top bar. Navigation state stays in the central back coordinator; overlays use `OverlayBackHandler`.
- **Search**: `SearchPanelState` owns animation phase and anchor offset; `SearchDomainState` owns query and result status. Query and results stay intact during collapse and clear only when the collapse animation settles. The Apps and Logs top bars use `SearchTriggerButton`, which preserves the WebView IME primer. The Apps search panel lives in the shell; the Logs search panel lives in `LogsRoute`.
- **Apps**: KernelSU-style top bar actions for logs, search, sorting, and overflow options. `AppsController` owns filter, search, and sort state. Target packages sort first, packages with non-default `PackageSettings` sort second, and remaining apps follow the selected app-name or package-name order, with optional reverse ordering. System apps stay visible when targeted or configured.
- **Logs**: `LogsRoute` owns search, scroll, and detail-dialog state. A Miuix dropdown selects the active log file, search and level filtering apply to the selected file, refresh happens on entry and via pull-to-refresh, and no polling is used. The newest file is cleared while older files are deleted. Log entries use KernelSU-style cards with severity/PID/TID tags and open a Miuix `GlassDialog` containing the selectable raw line.
- **Bottom bar**: hidden whenever the Apps search panel is not `Collapsed`; it never applies IME inset padding, so it cannot rise above the keyboard. The Apps overlay is composed after the main Scaffold and draws above the bar. Routes cover the shell and bottom bar.
- **Back**: route-level overlays such as dialogs and Logs search register before the root dispatcher. Otherwise `resolveBack` uses fixed priority `HideIme`, `PopRoute`, `CollapseSearch`, `GoHome`, `Exit`. Android handles routes through `NavDisplay` and shell state through the root dispatcher; wasmJs uses one history adapter.
- **Text input**: pages call semantic bridge composables. Only the wasmJs actual creates DOM nodes or handles Android WebView focus/composition quirks.
- **Theme and i18n**: Compose Resources provide English and Simplified Chinese. Theme mode, Monet colors, page scale, blur effects, floating bottom bar, and navigation badge map to `ModuleConfig`.

### wasmJs Conventions

- Keep the KernelSU v3.3.2+ package and file API requirements on all hosts. Do not reintroduce top-level legacy package APIs, shell-based file fallbacks, browser mocks, or standalone host support.
- Keep raw JS interop thin: JSON normalization, Base64 chunking, and error handling belong in testable common contracts.
- `Date.now()` at high frequency causes wasmJs hangs; use `kotlin.time.TimeSource.Monotonic` plus `@JsFun` for timestamps.
- `fastFirstOrNull`, `fastRoundToInt`, and `fastCoerceIn` are unavailable in wasmJs; use stdlib equivalents.
- Be careful with `@JsFun` string escaping across Kotlin, JavaScript, and shell layers. Simple quoting and direct raw objects are safer than layered escaping.
- `PREFER_PROJECT` in `settings.gradle.kts` is required because the Kotlin/Wasm plugin adds a Node distribution repository.
- CJK font loading is gated before rendering to avoid a tofu flash.

## Key Conventions

### Gradle

- Configuration cache is enabled. Resolve `rootProject.extra` values into plain local values during configuration. Supply task inputs through task properties or providers so task actions do not capture a Gradle project or script instance.
- `settings.gradle.kts` and root `build.gradle.kts` both apply `module.gradle.kts`. Settings reads the module ID for `rootProject.name`; subprojects read metadata from root extras.
- `webui/build.gradle.kts` generates `ModuleInfo` constants. The installed `module.prop` supplies name, version and author. Only the name falls back to `moduleName`. The offline reader packages the root notices and license texts as generated Compose resources.

### Native Build (C++)

- CMake 3.22.1+, C++20, no RTTI, no exceptions, hidden visibility
- ccache enabled
- yyjson used for JSON parsing

### Shell Scripts and Token Replacement

`module/build.gradle.kts` uses Ant `ReplaceTokens` for `@TOKEN@` placeholders in shell scripts and Gradle `expand` for `${...}` placeholders in `module.prop`. Packaging adds per-file `.sha256` sidecars inside the module ZIP. `:module:ciRelease` writes `module/release/update.json` for a GitHub origin with version, version code, ZIP URL, and changelog URL.

Stable builds use the latest GitHub release. Beta builds check the project's Pages `ci.json` and download from `ci-<versionCode>`. Keep the legacy `ci` release for users migrating from the old feed. Only the explicit one-time migration command may update it. Run `python3 -B scripts/test_ci_release.py`, `scripts/test-release-notes.sh` and `actionlint` when changing the release flow.

### External Libraries

| Library | Purpose |
|---------|---------|
| Miuix | KernelSU-style UI components |
| Miuix Blur | Cross-platform liquid-glass and blur effects |

## Version Pinning

See `gradle/libs.versions.toml` for plugin and library versions, `gradle/wrapper/gradle-wrapper.properties` for Gradle, and root `build.gradle.kts` for Android SDK, build tools, and NDK. The module installer and APK require Android 12 (API 31) or newer. `webui-app` uses a manifest override for Miuix Blur's API 33 requirement.
