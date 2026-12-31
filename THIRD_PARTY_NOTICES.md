# Open source licenses and third-party notices

The [project license](LICENSE) explains which parts of this project each
license covers. The module ZIP includes the license texts and notices linked
below.

## Project and KernelSU contributions

[GPL-3.0-or-later](LICENSES/GPL-3.0-or-later.txt) covers NKU100's contributions
to the WebUI, its Android companion app, GitHub Actions workflows and
repository scripts. In the native Zygisk module entry point, it covers only
NKU100's additions. The original sample code retains its 0BSD license.

The UI code adapted from the [KernelSU manager and WebUI](https://github.com/tiann/KernelSU/tree/402a5be64521888e631ac6a8194e97ce66d5297f)
retains [GPL-3.0-or-later](LICENSES/GPL-3.0-or-later.txt). These adaptations
include search and its transitions, status tags, page navigation, deferred
rendering, drag gestures, damped animations and interactive highlights.
The floating navigation bar also incorporates changes from
[KernelSU v3.3.0](https://github.com/tiann/KernelSU/tree/932014ab5b2c9b74a3d11e2ec4d17dd10fc9442e).
The home and About screens adapt the
[KernelSU manager](https://github.com/tiann/KernelSU/tree/747fc27a73651f152578496f953ee0efb6787919/manager)
layout. The animated background uses the Miuix example adapted by KernelSU.

## Third-party components

### Native module

- [Zygisk sample and API](https://github.com/topjohnwu/zygisk-module-sample)
  · [0BSD](LICENSES/0BSD.txt). The upstream API, sample entry point and NDK
  makefiles retain the notice of John “topjohnwu” Wu, © 2022–2023.
- [yyjson](https://github.com/ibireme/yyjson) · [MIT](LICENSES/MIT.txt).
  JSON parsing. Copyright © 2020 YaoYuan <ibireme@gmail.com>.
- [Android NDK libc++](https://github.com/llvm/llvm-project/blob/main/libcxx/LICENSE.TXT)
  · [Apache-2.0](LICENSES/Apache-2.0.txt) with the
  [LLVM exception](LICENSES/LLVM-exception.txt). The native module links
  this C++ runtime statically.

### User interface

- [Multiplatform Markdown Renderer](https://github.com/mikepenz/multiplatform-markdown-renderer)
  · [Apache-2.0](LICENSES/Apache-2.0.txt). Markdown rendering in the offline reader.
- [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)
  · [Apache-2.0](LICENSES/Apache-2.0.txt). Adapted glass effects.
- [Noto Sans SC](https://github.com/notofonts/noto-cjk)
  · [SIL Open Font License 1.1](LICENSES/OFL-1.1.txt).
  The [font notice](LICENSES/NotoSansSC.txt) credits Adobe, © 2014–2021,
  and identifies “Source” as a Reserved Font Name.
- [Kotlin](https://github.com/JetBrains/kotlin), KotlinX libraries,
  [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform),
  [AndroidX](https://github.com/androidx/androidx),
  [Miuix](https://github.com/compose-miuix-ui/miuix) and
  [AppIconLoader](https://github.com/zhanghai/AppIconLoader)
  · [Apache-2.0](LICENSES/Apache-2.0.txt). Transitive dependencies may carry
  separate notices.

## License pending confirmation

This project inherits material from
[5ec1cff/zygisk-module-template](https://github.com/5ec1cff/zygisk-module-template).
At the time of review, the upstream repository had no explicit open-source
license at its root. No separate permission to relicense the inherited
material has been confirmed.

The following inherited or adapted components remain outside the license
grants in this repository.

- Module packaging templates, including installer and lifecycle scripts.
- Project and native module Gradle builds, project settings and the dependency
  version catalog.
- The native module's Android manifest and CMake build definitions.

This notice makes no licensing claim or grant for that material. It does not
assess any rights that GitHub's Terms of Service may provide for hosted forks.
