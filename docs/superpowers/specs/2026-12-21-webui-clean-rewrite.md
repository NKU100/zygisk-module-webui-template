# WebUI 应用层重构设计

状态：待确认
日期：2026-12-21
工作分支：`NKU100/webui-clean-rewrite`
基线提交：`81006ca`

本分支固定在当前 fork 工作树的 `81006ca`。主工作树中的其他提交不属于本次重构，不并入该分支。

## 背景与目标

当前 WebUI 最初建立在较早的 KernelSU 交互实现之上，之后通过多次局部修复追赶宿主变化，已经积累了页面状态、搜索、输入法、返回导航和平台桥接之间的隐式耦合。继续在旧结构上逐点修补会不断扩大兼容分支，也不利于后续模板使用者理解和维护。

本次重构采用 clean-room 方式重写 WebUI 应用层，不复制 KernelSU Manager 的 Android 专属实现。目标是让同一套 UI 代码继续服务 KernelSU WebView 与 Magisk Android APK，同时用清晰的状态归属、导航模型、输入桥接和平台契约替代历史补丁。

成功标准：

- 保留模板的四个标签页、现有业务入口、视觉语言和已验证的液态玻璃与 Shader 效果。
- 搜索、输入法、返回导航、顶栏、悬浮底栏和 Overlay 由统一壳层协调，页面不再各自维护跨页面规则。
- KernelSU WebView 只使用新版 WebUI API，不再包含旧接口探测和命令回退。
- 删除浏览器预览、mock 数据、开发服务器支持和 `KsuWebUIStandalone` 兼容范围。
- 重构后的文本与二进制配置文件、应用列表、模块元数据、日志和包操作均在目标环境正常工作。

## 非目标与边界

以下内容不在本次重构范围：

- 不修改 `:module` 的 C++ 模块、CMake、Zygisk 逻辑、Shell 脚本和模块 ZIP 打包规则。
- 不修改 `module.gradle.kts` 中的模块元数据语义、配置路径 `/data/adb/<moduleId>/config.json`、`module.prop` 字段格式和日志文件路径。
- 不修改 `ModuleConfig` JSON 字段及默认值，不重命名已有配置项。
- 不增加新业务功能，不接入保存、下载或导出入口，不新增自定义 `ksu_download` 桥接。
- 不跟进 KernelSU Manager 的设置项、`miuix-glass`、HyperOS 4 视觉或 Android-only Manager 页面。
- 不升级 Miuix、Miuix Blur、Compose、Kotlin 或其他依赖版本。
- 不保留旧 KernelSU WebUI API 的兼容路径，也不支持缺少新版 API 的第三方 WebUI 宿主。
- 不实现浏览器预览，也不把普通桌面浏览器作为调试或验收环境。
- 不为 AVD 构建定制 KernelSU 内核或 LKM。

模板继续提供两个交付目标。KernelSU 目标生成 wasmJs 静态资源并放入模块 ZIP，在 KernelSU Manager 的 WebView 中运行。Magisk 目标继续提供 `webui-app` Android APK，通过原生平台实现和 root shell 工作。

## 已比较的路线

### 路线 A：只重写壳层

只替换导航、底栏、搜索 Overlay、返回和 IME 协调，页面内部状态与桥接继续保留。

优点是改动集中、回归面较小。缺点是 `PlaceholderPage`、跨页面 ViewModel 依赖、页面内平台调用和旧桥接仍会保留，无法达到“从头实现一次”的目标。

### 路线 B：重写 WebUI 应用层

重写 WebUI 的应用入口、壳层、页面状态、控制器、平台消费端和通用输入适配，保留原生模块、Gradle 与打包链路、配置协议、模块元数据以及已验证的视觉与 Shader 数学。

工作量较大，但能一次消除历史补丁造成的结构性问题，并让新版 API 约束直接进入设计。本方案采用这条路线。

### 路线 C：复刻 KernelSU Manager

以 KernelSU Manager 为模板重写完整管理器。KernelSU Manager 包含大量 Android-only 页面、数据库、Root 管理、模块仓库和系统集成，远超模块 WebUI 模板的职责，也不适合 wasmJs 与 Android APK 双目标。因此不采用。

## 支持范围与宿主契约

### KernelSU WebView

wasmJs 目标只在 KernelSU Manager 的 WebView 中运行，最低要求 KernelSU `v3.3.2`。模板在启动业务 UI 前检查宿主能力：

- `ksu.exec(command, options, callback)` 可用，用于 root 命令、Root 环境识别和应用操作。
- `ksu.toast(message)` 与 `ksu.enableEdgeToEdge(true)` 可用。
- `ksu.pm()` 可用，且 `version() >= 1`。
- `ksu.io()` 可用，且 `version() >= 1`。
- `ksu://icon/<packageName>` 资源可用。图标请求失败时显示字母图标。

`enableEdgeToEdge(true)` 必须在创建 Compose 视口前调用。能力检查在调用任何必需的宿主方法前完成；缺少接口或版本不满足要求时，只显示明确的“当前 KernelSU 版本不支持，请升级到 v3.3.2 或更高版本”提示页，不进入业务界面，也不回退到旧接口。

模板不调用未使用的宿主接口。桥接层只暴露实际使用的命令、提示、包查询、文件读写、边到边和安全区能力。

### KernelSU v3.3.2 原始 JS 协议

wasmJs 直接运行在 KernelSU 注入的 `window.ksu` 上，不引入 npm `kernelsu` 包装库。桥接以 KernelSU `v3.3.2` 的 `WebViewInterface.kt` 和 `js/index.d.ts` 为准，原始对象契约如下：

- `ksu.exec(command: string, optionsJson: string, callbackName: string)` 异步调用 `window[callbackName](errno, stdout, stderr)`。回调名每次唯一，收到回调或同步抛错后删除；底层错误以 `ShellResult(errno, stdout, stderr)` 返回。
- `ksu.toast(message: string)` 和 `ksu.enableEdgeToEdge(enable: boolean)` 为同步调用。
- `ksu.pm()` 返回对象，`version()` 返回数字版本。当前版本为 `1`。`listPackages(type)` 返回 JSON 字符串编码的包名数组；`getPackagesInfo(packageNamesJson)` 接收 JSON 字符串编码的包名数组，返回 JSON 字符串编码的元数据或错误对象数组。
- `getPackagesInfo` 的有效记录字段为 `packageName`、`versionName`、`versionCode`、`appLabel`、`isSystem`、`uid`、`userId`。错误记录至少包含 `packageName` 和 `error`。
- `ksu.io()` 返回对象，`version()` 返回数字版本。当前版本为 `1`。
- `ksu.io().FileInputStream()` 提供 `open(path): string`、`read(id, maxBytes?): string`、`available(id): number` 和 `close(id): boolean`。`open` 成功返回非空流 ID，`read` 返回无换行 Base64 文本，空字符串表示读完，`close` 必须成功返回 `true`。宿主默认块大小 8 KiB，最大 64 KiB，模板显式请求 64 KiB。
- `ksu.io().FileOutputStream()` 提供 `open(path, append?): string`、`write(id, base64): boolean`、`writeByte(id, b): boolean`、`flush(id): boolean` 和 `close(id): boolean`。`open` 失败返回空字符串，`write`、`flush`、`close` 返回布尔结果。
- 能力门禁把 `version()` 当作整数处理，要求 `pm().version() >= 1` 与 `io().version() >= 1`。读取版本或调用必需方法抛出异常时按宿主不支持处理。
- 图标仍由 WebView 拦截 `ksu://icon/<packageName>` 返回，使用 XHR 加载并解码；宿主对不存在或不可访问的包返回错误时降级为字母图标。

JS 桥接只负责上述原始调用。JSON 归一化、Base64 分块循环、UTF-8 编解码和错误转换放在可在 host JVM 测试的通用层。

### Magisk Android APK

Android 目标不经过 `window.ksu`。它使用原生 `PackageManager`、`ApplicationInfo`、`Intent`、Compose 原生文本输入和带超时保护的 root shell。应用列表、标签、图标、包操作和配置读写继续工作，不受 KernelSU JS API 版本影响。

### 不再支持的宿主

- `KsuWebUIStandalone` 不实现 `ksu.pm()` 和 `ksu.io()`，不在支持范围内。
- 普通浏览器没有 `window.ksu`，不提供 mock 模式或开发预览。
- 旧版 KernelSU 的顶层 `listPackages`、`getPackagesInfo` 和 `enableInsets` 不再使用。

## 目标架构

### 分层与依赖方向

应用层按职责分为五部分，依赖方向从 UI 指向平台契约，再由组合根注入具体实现。

```text
App 组合根
  ├─ 壳层与导航
  ├─ 页面与通用组件
  ├─ 状态控制器与领域规则
  ├─ 数据仓库与序列化
  └─ 平台契约 expect/actual
```

- **组合根**：在应用入口一次性构造平台桥接、仓库和控制器，不引入依赖注入框架。控制器生命周期覆盖整个应用，使 Apps 与 Logs 的状态在标签切换和业务路由返回后保持稳定。
- **壳层**：拥有路由出口、四标签 Pager、底栏、顶层搜索 Overlay、安全区与 IME 协调，以及唯一一套返回协调器。
- **页面**：Home、Apps、Logs、Settings、About、ThemeSettings、AppProfile 各自定义不可变 UiState 与回调集合，不直接拼接 Shell 命令，不直接操作 DOM，也不持有跨页面导航规则。
- **控制器与领域规则**：拥有配置、模块元数据、应用列表与筛选、搜索查询与结果、日志解析与筛选、主题映射等状态和纯逻辑。动画进度、布局高度和焦点等视口内状态留在 UI 层。
- **数据与平台**：仓库封装配置、包、日志和模块信息的持久化访问。`expect/actual` 只负责平台能力，不承载业务判断。

包结构按职责组织为应用壳层、数据、平台、业务页面和共享 UI 组件。原 `PlaceholderPage` 的集中 `when` 分发被移除，页面由壳层显式组合。

### 应用壳层与 Overlay

主界面继续使用 JetBrains Navigation 3 管理 `Main`、`About`、`ThemeSettings` 和 `AppProfile(packageName)` 四个路由。四个主标签 Home、Apps、Logs、Settings 继续由横向 Pager 承载，保留跨标签动画和手动滑动同步。

壳层采用固定结构：

```text
AppShell
  ├─ MainScaffold
  │    ├─ 当前标签页面
  │    └─ 底栏
  ├─ AppsSearchOverlay
  └─ LogsSearchOverlay
```

搜索 Overlay 在层级上位于主 Scaffold 和底栏之上。Apps 与 Logs 的搜索层是两个明确声明的槽位，仅当前激活标签的搜索层参与交互。这里不采用 KernelSU 的可变 Composable 收集器，因为 Compose Wasm 在跨作用域复用页面 lambda 时存在不更新问题。

底栏不使用 IME inset 调整位置。搜索面板或其他全屏输入层处于展开、展开中或收起中时，壳层统一隐藏底栏；收起动画结束、搜索层回到折叠状态后，底栏在原位置恢复。其他页面的底栏只按宿主底部安全区定位。这样 KernelSU WebView 因输入法缩小视口时，底栏不会跟随键盘上浮。

### 返回导航

返回语义集中到一个纯 Kotlin 的协调器，由它根据当前状态决定本次返回的消费者。优先级固定为：

1. 输入法可见时，由系统先收起输入法。
2. 存在业务路由页面时，弹出当前路由。
3. 当前标签搜索层已展开时，收起搜索。
4. 位于非首页标签时，返回 Home 标签。
5. 到达退出点后，不再拦截返回，由 WebView 或 Android Activity 退出。

Android 使用 NavigationEvent 在根节点接收一次系统返回事件并交给协调器。wasmJs 只保留一个历史保护适配器：

- 维护与协调器当前可返回深度一致的 `location.hash` 保护层；
- `hashchange` 只把一次返回请求交给协调器，由协调器决定弹路由、收起搜索或切回 Home；
- 不在 `hashchange` 回调内依赖同步重新入栈；
- 到达退出点后清理保护层，下一次返回交还给 WebView。

页面不再通过各自注册 `PlatformBackHandler` 来影响返回顺序。

### 搜索、输入法与文本输入桥

搜索领域状态与搜索动画状态分离。控制器拥有查询文本、结果状态、筛选结果和搜索范围；UI 拥有折叠、展开、收起动画状态、视口偏移和滚动位置。搜索退出动画期间保留当前查询文本与结果，不做会闪空的提前清空；动画完全结束后再清空查询、结果并复位滚动位置。

WebView 文本输入统一经过一个 `WebViewTextInputBridge`。页面只调用语义化的平台组件，不直接创建 HTML 节点、不自行检测 DOM 或维护全局输入元素。该桥接覆盖三类已验证行为：

- **首次点击唤起输入法**：折叠搜索栏上方使用透明原生 `<input>` 接收首次触摸，获得 WebView 可编辑焦点并唤起 IME，同时触发搜索层展开。展开后由 Compose 搜索框接管输入，原 primer 不再拦截触摸。
- **清除按钮保持焦点与键盘**：搜索内容非空时，清除按钮使用透明 DOM 接收层消费点击，在中文组合态下等待组合安全结束后清空文本。清除后 Compose 可编辑元素保持焦点和输入法，不触发 WebView 失焦。
- **弹窗单行与多行编辑**：AppProfile 的自定义日志标签使用 `<input>`，备注使用 `<textarea>`，两者共用同一个定位、样式同步、焦点提交和销毁协议。Android 端继续使用 Compose 原生 `TextField`。

wasmJs 目标只服务 KernelSU Android WebView，不需要普通浏览器输入降级。DOM 适配只在 wasmJs 的 actual 实现中存在，Android actual 为空操作。

### 平台桥接

#### 应用列表与元数据

WebView 的应用列表完全来自 `ksu.pm()`：

- 使用 `ksu.pm().listPackages("all")` 获取包名清单。
- 使用 `ksu.pm().getPackagesInfo(JSON.stringify(packageNames))` 获取标签、系统应用标记、UID 和 `userId`。
- 原始 JS 接口返回 JSON 字符串，wasmJs 桥接负责解析和校验；通用层接收结构化结果。
- `getPackagesInfo` 的错误条目只表示该包缺少元数据，不把包从 `listPackages` 提供的清单中删除。此类包使用包名作为标签并显示字母图标。
- 同一个包返回多个用户记录时归一为一个 UI 条目。优先选择 `userId == 0` 的记录；没有主用户记录时选择最小的 `userId` 和 `uid`，保证结果稳定。
- 新版本 KernelSU 对 `hasCode=false` 等应用的行为属于宿主自身语义，模板不通过 root shell 补偿。

Android APK 保留原生包来源与图标加载缓存。UI 接收统一的包模型，不区分宿主。

#### 文件读写

配置、`module.prop` 和日志文件在 WebView 中只走 `ksu.io()`。不保留 `ksu.exec("cat ...")` 或 `ksu.exec("echo ...")` 回退。

- `readFile(path)` 使用 `FileInputStream.open`、固定 64 KiB 的 `read(id, 65536)` 分块读取、Base64 解码并拼接字节，最后按 UTF-8 解码文本。
- `writeFile(path, content)` 将文本编码为 UTF-8，按 64 KiB 分块 Base64 编码后调用 `FileOutputStream.write`，最后刷新并关闭。
- 每次文件操作使用独立流，在 `finally` 中关闭。空流 ID、写入或关闭失败作为错误向上抛出。
- WebView 文件桥接串行化大文件操作，并在分块之间挂起让出执行机会，避免在同一同步调用栈中叠加多份大字符串。
- `close` 结果必须检查，不能只依赖缓冲流自然释放。

`ConfigRepository.save` 不再绕过平台层执行 `echo`，统一调用 `PlatformBridge.writeFile`。日志页清空日志同样调用统一写入接口。

#### Root 命令与包操作

`ksu.exec` 只用于 root 环境识别、root 命令和包操作。启动应用、强制停止和应用重启等命令从 Compose 页面移入包操作服务，由服务统一校验并安全转义包名。页面只调用 `launch(packageName)`、`forceStop(packageName)` 和 `restart(packageName)`。

Root 环境识别继续通过 `su -v` 和 UID 0 检查区分 Magisk、KernelSU、APatch 及未知实现。

#### 安全区与窗口

Inset 读取集中到单一平台提供者。Android 使用原生 `WindowInsets`，wasmJs 读取 KernelSU 注入的 `--safe-area-inset-top` 与 `--safe-area-inset-bottom`。这些变量已经由宿主换算为整数 dp，模板不再除以 `devicePixelRatio`。

wasmJs 不再用最长两秒的定时轮询等待 inset。适配器监听根节点样式变化和视口变化，在 `enableEdgeToEdge(true)` 后宿主更新 CSS 变量时立即刷新，并继续按当前 `pageScale` 做一次统一归一化。

wasmJs 暴露给布局的 dp 值按 `hostCssDp / normalizedPageScale` 计算。这里的 `hostCssDp` 是 KernelSU 已换算的整数 dp，`normalizedPageScale` 是把页面缩放限制在 0.8 到 1.1 后的值。由于 Compose 的 `LocalDensity` 同时乘以该缩放系数，最终物理像素仍等于宿主注入的安全区高度。例如宿主值为 `24`，`pageScale = 1.0` 时布局得到 `24.dp`；`pageScale = 1.1` 时布局得到约 `21.82.dp`，换算回物理像素仍与宿主一致。

`openUrl` 在 WebView 中通过 `ksu.exec` 调用 Android `am start`；Android APK 使用 `Intent.ACTION_VIEW`。

### 数据与状态

模块配置、模块元数据、应用清单、应用搜索、日志和主题分别由独立控制器持有。控制器只通过仓库和平台契约访问外部世界，所有业务规则可在 host JVM 上以 fake 平台运行。

配置加载保持现有 JSON 格式、默认值、未知字段忽略和 pretty print 输出。缺失或空配置返回默认 `ModuleConfig`。读写失败作为错误反馈给 UI，不能静默切到旧 shell 路径。`module.prop` 动态提供模块名称、版本、作者和更新渠道；构建生成代码只保留模块 ID、仓库地址、日志标签和固定路径，删除仅供浏览器预览使用的 `PREVIEW_MODULE_NAME` 与 `PREVIEW_MODULE_AUTHOR`。

应用筛选和排序保持现有语义：目标应用优先，其内按标签忽略大小写排序；系统应用开关继续把已选目标应用保留在列表中。应用级日志配置、备注和标签等输入提交继续即时保存。

日志解析、级别筛选、搜索匹配、清空和单项展开保持现有行为。日志读取统一使用 `ksu.io` 分块流后，日志文件增大不再受 `ksu.exec` 回调字符串长度限制。

### 视觉与共享组件

继续使用 Miuix `0.9.4`、Miuix Blur `0.9.4`、现有主题模式、动态配色、页面缩放、悬浮底栏、玻璃模糊、DampedDragAnimation、InteractiveHighlight 和 liquid 组件。视觉参数与 Shader 数学保持现状，只清理组件与页面之间的状态耦合和文件归属。

删除不再参与运行的预览专用分支和注释。保留 RecompositionTracker 作为开发诊断入口。

## 构建与文档调整

wasmJs 仍然是模块 WebUI 的生产构建目标。Gradle 中用于生成 `webui.js`、Wasm 文件和静态资源的浏览器分发配置继续保留，因为 KernelSU WebView 直接加载这些产物。

移除以下支持内容：

- 浏览器 mock 数据和 `hasPlatformApi()` 双路径；
- `MainViewModel` 与 `LogsViewModel` 中的 mock 包、mock 日志和预览元数据；
- 预览开发服务器说明和对应 runTask 配置；
- 需要本地 Chrome 的 `wasmJsTest` 支持承诺；
- `docs/ksu-webui-standalone.md` 及所有 `KsuWebUIStandalone` 链接和验证说明；
- README、AGENTS 中关于浏览器预览、旧版 API 和独立宿主的过时描述。

README 与 AGENTS 更新为新版 KernelSU API 要求、新的构建入口和三层验证方式。模板同步功能与脚本不属于本重构，保持现状。

## 错误处理

- **不支持的 KernelSU 宿主**：启动阶段显示阻塞式“不支持当前 KernelSU，请升级到 v3.3.2 或更高版本”提示页，不加载业务 UI，不调用缺失接口，也不回退旧桥。
- **根权限不可用**：Home 根环境卡显示未授权状态，点击可重试；Apps 保留 `root_list_failed` 提示和重试入口。失败不显示成空应用列表。
- **完整应用清单失败**：显示可重试的错误状态，保留已有列表并允许下拉刷新。`ksu.pm().getPackagesInfo` 中单个包的元数据错误只降级该包的标签和图标，不从包清单中删除。
- **配置保存失败**：界面状态回滚到上一次成功保存的配置并显示保存失败 toast。配置缺失或为空使用默认值；解析或 I/O 错误进入可见错误状态，不尝试 shell 回退。
- **`module.prop` 更新失败**：回滚更新渠道选择并显示错误 toast。
- **日志读取失败**：日志页显示现有错误卡片，可刷新重试。清空日志失败时保留当前行并显示错误 toast。
- **包操作失败**：启动、强停或重启命令返回非零 `errno` 时显示错误 toast，页面状态不被破坏。
- **图标加载失败**：继续降级为字母图标。

除上述明确的降级项外，`ksu.pm`、`ksu.io` 和 `ksu.exec` 的失败不吞掉，也不切换旧通道。

## 行为与视觉基线

行为基线固定为 `81006ca` 的当前实现、`commonTest` 中已有规则和此前在真机上确认的修复结果。重构需要完整迁移以下内容：

- 四个标签页的顺序、标题、图标和角标，Home 卡片入口，Settings 的模块开关、更新渠道、主题设置和 About，ThemeSettings 的全部现有设置，AppProfile 的模块开关、日志级别、堆栈开关、自定义标签、备注和三个应用操作。
- 现有主题模式、动态配色、页面缩放范围、模糊开关、悬浮底栏和玻璃效果，以及已验证的液态玻璃和 Shader 数学。
- 应用列表的系统应用开关、搜索、目标应用优先排序、下拉刷新和 AppProfile 导航。
- 日志页的解析格式、级别过滤、搜索、清空、行数显示和单项展开。
- KernelSU 交互修复：首次点击搜索框立即唤起输入法；清除文本后保持焦点与键盘，中文组合输入可安全提交；输入法显示时返回先收键盘；之后返回按“业务路由、搜索层、非首页标签回 Home、退出”的顺序处理；搜索展开时底栏不随输入法上浮，收起后原位恢复。
- `81006ca` 中已实现的 WebView 文本输入适配代码是本次迁移的协议参考：
  - `WebViewImeFocusPrimer.wasmJs.kt` 的透明 `<input>` 首次聚焦协议；
  - `WebViewClearFocusGuard.wasmJs.kt` 的清除透明层与组合态处理；
  - `EditableInputField.wasmJs.kt` 的 `<input>` / `<textarea>` 定位、样式同步和销毁流程；
  - `AndroidWebView.wasmJs.kt` 的组合态跟踪与提交时机。

重构把这些实现集中到统一桥接接口并消除页面直接 DOM 访问，不改变已经真机验证的触摸、焦点、组合输入和提交顺序。若实现过程中必须改变其中任一用户可见行为，先向用户确认再修改。

本次有意改变的范围仅包括移除浏览器预览、mock 数据、开发服务器支持、`KsuWebUIStandalone` 和旧 KernelSU API。其他正常路径的用户可见行为以 `81006ca` 为准。

## 验证策略

### Host JVM

`./gradlew :webui:testAndroidHostTest` 覆盖纯 Kotlin 逻辑与 fake 平台交互：

- 宿主能力校验及不支持版本分支；
- `ksu.pm` 返回值的错误条目过滤、多用户归一和包排序；
- `ksu.io` 分块读写协议、Base64 编解码、空流 ID、关闭失败和异常传播；
- 搜索查询、结果状态及退出动画完成后清理规则；
- 返回协调器优先级；
- 底栏显示策略与搜索状态关系；
- 标签 Pager 导航竞争和状态同步；
- 应用筛选、目标状态、日志解析和筛选、主题映射；
- 配置加载、保存和 `module.prop` 更新路径。

### 真机 KernelSU WebView

使用 Redmi K70 Pro，Android 17，KernelSU `v3.3.2` WebView 环境验证：

- 构建产物、模块 ZIP 安装和 WebUI 资源加载，确认无 JavaScript 异常或控制台错误；
- KernelSU API 能力检测和版本门禁；
- 应用、日志搜索首次点击即可唤起输入法，英文与中文组合输入正常；
- 清除按钮清空后焦点和键盘保持；
- 返回顺序、搜索收起、标签返回 Home；
- 搜索展开期间输入法弹出时底栏不上浮，取消或返回后底栏原位恢复；
- edge-to-edge 安全区、页面缩放、主题与玻璃效果；
- AppProfile 自定义标签与备注输入；
- 配置、日志和 `module.prop` 通过 `ksu.io` 读写，包含中文与 Emoji；大日志读取和无界面卡死；
- `ksu.pm` 应用清单、标签、系统标记、图标和包操作；
- 刷新、清空日志、更新渠道、启动/强停/重启应用。

### Android APK 与 Magisk AVD

使用 Android 17、ARM64、16 KiB 页的 Magisk AVD 安装 `webui-app-debug.apk` 验证：

- 冷启动、四个标签、业务路由、主题与页面缩放；
- 搜索首次点击、输入、清除、取消和返回；
- 输入法弹出时底栏不上浮；
- 应用列表、配置保存、日志、About、AppProfile 与包操作。

当前 Android 17.2 AVD 的 `kernel-ranchu` 使用非 GKI 的 3 级页表配置，与 KernelSU 官方预编译 LKM 的页表假设不兼容。尝试给 stock ramdisk 打入 `ksud v3.3.2` 后，syscall table 写入失败并导致 `ksuinit` 无法启动系统 init。该环境不作为 KernelSU WebUI 验证目标；若未来需要 KernelSU AVD，必须另行构建匹配内核。

当前会话已连接并授权使用 Redmi K70 Pro，Magisk AVD 也可启动。实施阶段直接使用这些环境完成端到端验收；如果设备暂时不可用，报告设备阻塞，不能用浏览器预览或 mock 结果替代真机验收。

### 构建验收

至少执行并通过：

```bash
./gradlew :webui:testAndroidHostTest
./gradlew :webui:buildWebUI
./gradlew :webui-app:assembleDebug
./gradlew :module:zipRelease
```

检查最终模块 ZIP 中的 WebUI 文件来自本次生产构建，Android APK 可安装启动。

## 完成定义

- 旧页面壳层、mock 数据、浏览器预览、旧 KernelSU 包与文件接口和 `KsuWebUIStandalone` 引用已删除。
- 新架构满足上述平台契约、状态归属和返回与输入规则。
- 所有 host 测试与构建任务通过。
- 真机 KernelSU WebView 和 Magisk AVD APK 的验收项通过。
- 文档与新支持范围一致，没有把临时计划或过程记录纳入提交。

## 留给实现阶段的决定

以下细节不改变产品范围，由实现阶段根据代码可读性和测试结果决定：

- 具体类名、包内文件拆分和模块间接口形态；
- 保持现有动画时长、缓动和视觉参数时的内部状态组织方式；
- 分块读写时让出执行的具体帧调度方式；
- host 测试中 fake 平台的组织形式；
- 不影响交互与视觉的 Compose 重组优化和内部命名。
