# 桌面导出管线

Android 构建器在手机上组装 Windows、macOS 和 Linux 应用。用户无需准备仓库、云端构建任务或 Rust 环境。维护者单独编译可复用的启动器。修改功能前，先确定归档里的哪一部分负责实现它。

## 追踪一次导出

下文未单独注明路径的 Kotlin 文件位于 [core/desktopbuilder](https://github.com/shiaho777/web-to-app/tree/main/app/src/main/java/com/webtoapp/core/desktopbuilder)。

| 步骤 | 代码入口 | 需要保留的行为 |
| --- | --- | --- |
| 判断能否导出 | `AppType.supportsDesktop`、`WebAppSummary.supportsDesktop`、`WebApp.supportsDesktop`、`DesktopProject.problem()` | 分别判断类型是否支持、项目是否配置完整、输入是否合法。缺少必要文件或设置时，提示用户如何处理 |
| 构建页面 | `ui/screens/DesktopBuildScreen.kt`、`DesktopOptions.kt` | 区分项目持久设置和目标依赖等本次构建输入。导出前检查签名库所需的设备架构和运行包 |
| 计算生效值 | `DesktopProject.kt` | 统一处理旧项目与默认值。沿 `config()`、`pageSettings()` 和网络设置追踪到实际读取方 |
| 获取组件 | `DesktopExporter.kt`、`DesktopTemplates.kt`、`TemplateDownloader.kt` | 分别确定目标启动器、可选的服务端或游戏引擎、可选的浏览器内核。显示进度并响应取消 |
| 组装内容 | `DesktopBuilder.writeProject`、`DesktopContent`、`DesktopWebAssets`、`DesktopFeatures` | 写入入口、本地资源、功能脚本和所需运行包。受保护的内容交给 `DesktopProtection` |
| 完成归档 | `DesktopBuilder.export`、`MacOsSigner`、`WindowsIcon` | 先写完包内文件，再签名或归档。归档完成后通过原子重命名生成最终文件。`DesktopExporter` 将其导入文件库并清理临时文件 |
| 启动应用 | [desktop-shell/src/main.rs](https://github.com/shiaho777/web-to-app/blob/main/desktop-shell/src/main.rs) | 通过 `access::read` 读取配置，反序列化为 `Project`，检查格式版本与应用标识，再进入对应的运行时和平台代码 |

排查普通导出时，解压后查看 `runtime/config.json`。macOS 从应用包内的 `Contents/Resources/runtime/` 开始。请使用不含凭据的临时项目。排查受保护的应用时，沿正常解锁流程定位问题，避免将受保护的数据写进日志。

## 区分构建页的三种状态

- **项目设置**通过 `editDraft` 修改，其他编辑入口应读取同一个项目值。
- **本次导出**由 `DesktopBuildSession` 保存选择的目标、各目标的依赖归档和本次输入。变更输入时旧结果失效，避免分享上次的包。
- **本机项目偏好**有独立的存储位置。例如已保存项目的 Google 客户端 ID 记录在按项目区分的偏好中。客户端密钥只保留在本次输入中，但会写入需要登录的导出配置。分发前要考虑接收方可以读取客户端数据，不要使用服务端私密凭据。

![检查各平台共用的项目设置](../guide/screenshots/desktop-project.jpg)
![导出前核对目标平台和内核](../guide/screenshots/desktop-details.jpg)

## 根据项目找到运行时

- **网页、HTML 和前端**项目提供网址或本地入口。图片、视频、画廊和多站点项目会生成桌面内容。对应实现见 `DesktopContent.kt` 和[随包脚本](https://github.com/shiaho777/web-to-app/tree/main/app/src/main/assets/desktop)。桌面启动画面支持图片和视频，使用 Lottie 的项目需要更换素材。
- **服务端项目**查看 `DesktopServer`、`DesktopDependencies` 和 `server.rs`。Node.js、Python、PHP、Go 使用目标平台运行包，WordPress 复用 PHP。分发前先解析目标依赖，优先选择兼容的二进制，再通过 `DesktopNativeExtensions` 和 `DesktopCompiler` 支持的方案编译源码。要核对系统、架构和运行时 ABI。不能假设任意构建脚本或 Android 原生库都能跨平台使用。
- **Godot** 通过前端项目进入独立引擎路径。沿 `DesktopGodot` 和 `game.rs` 检查兼容的 PCK 和引擎。游戏交互由游戏运行时处理。
- **浏览器内核**和服务端独立选择，Gecko 可以与服务端运行包同时打包。选用系统内核时，如果某项功能需要通过项目代理处理请求，`macNetworkRuntime()` 也可能为 macOS 11–13 准备兼容内核。需要一起查看 `bundlesBrowser()`、`web_transport::public_proxy()` 和 `mac_network.rs`。

| 目标平台 | 归档与默认网页内核 | 需要注意的差异 |
| --- | --- | --- |
| Windows x64 | ZIP，WebView2 | 完整解压，保留 EXE、运行目录和随包的加载器 DLL。EXE 未进行 Authenticode 签名 |
| macOS ARM64 | ZIP 内含适用于 Apple 芯片的应用，WKWebView | 在 arm64-v8a 安卓设备导出。手机在组装后完成 Ad-hoc 签名。Developer ID 签名和 Apple 公证属于额外的分发步骤 |
| Linux x64 | tar.gz，WebKitGTK | 保留可执行权限。目标系统需要兼容的 glibc、GTK 3 和 WebKitGTK 4.1 |

## 判断需要重建的产物

| 改动 | 需要更新的产物 |
| --- | --- |
| 宿主界面、Kotlin 配置映射、`app/src/main/assets/desktop/` 下的文件，包括 `gecko/` | 更新构建器并重新导出。确认当前启动器能够读取新数据 |
| 编译进 `desktop-shell/src/` 的行为，包括嵌入的 JS、HTML 和系统辅助代码 | 重建受影响的原生启动器。发布时提供覆盖三个目标的完整清单和对应归档 |
| `desktop-shell/signer/` 下供 Android 使用的 macOS 签名库 | 按发行渠道更新 Android 签名库，留意 [F-Droid 源码构建](/zh/developer/fdroid)。在 ARM64 设备重新导出 |
| 随包语言运行时、Gecko 二进制、SDK 或 LLVM | 重新生成受影响的组件和元数据，保留许可证，确保 SDK 与运行时版本匹配 |
| Android 共享运行时或 APK 模板 | 按 [Shell 同步流程](/zh/developer/shell-sync)处理。涉及通用功能时另行核对桌面行为 |

例如，调整导出时的配色要沿 `DesktopProject.pageSettings()`、`DesktopFeatures.install()` 和 `appearance.js` 追踪。修改系统文件选择器则要看 `downloads.rs`。更新构建器无法替换已经分发的归档里的 Rust 代码。

## 保持旧版构建器可用

[构建器内置清单](https://github.com/shiaho777/web-to-app/blob/main/app/src/main/assets/desktop/templates.json)决定这一版构建器下载哪些文件。分别理解以下三个字段。

- `schema` 要与 `DesktopProject.SCHEMA` 和 `main.rs` 的读取逻辑一致。新增可选字段时保留旧版默认行为。格式不兼容时同步调整写入方、读取方和清单。
- `release` 指向启动器归档，`runtimeRelease` 指向运行包和工具链。后者缺省时沿用前者。只发布启动器时可以继续使用原来的运行包。
- 按每个目标检查文件大小、清单中提供的压缩前后摘要及引擎元数据。直连和镜像使用相同的内容校验。保留取消、临时文件清理和缓存校验逻辑。

获得发布授权后，按[维护者操作说明](https://github.com/shiaho777/web-to-app/blob/main/scripts/desktop/README.md)将通用产物、对应源码、许可声明和校验信息发布到[公开模板仓库](https://github.com/shiaho777/webtoapp-desktop-templates)。用户项目、凭据和签名后的用户应用不得上传。先确认无需登录即可下载且摘要一致，再更新构建器清单。文件内容有变化时使用新标签，让旧版构建器仍能下载它指定的文件。

## 定位问题

| 现象 | 优先比较 |
| --- | --- |
| 没有「桌面应用」选项 | 类型是否支持，项目是否保存了必要配置 |
| 下载量超出预期 | 目标平台、服务端、兼容内核和已校验的缓存 |
| 设置保存成功却没有效果 | Kotlin 生效值、序列化字段、注入脚本或 Rust 读取方，再看内核与系统 |
| 只在一台电脑上能运行 | 架构、解压完整性、系统库和原生集成 |
| 升级后仍看不到修复 | 安装的构建器、清单指定的启动器，以及项目是否已重新导出 |

`DesktopProjectTest` 和 `TemplateDownloaderTest` 只覆盖部分 Kotlin 逻辑。目标平台的实际运行情况需单独记录，写明系统、架构、内核、项目类型和启动器版本。详见[开发规范](/zh/developer/standards)。
