# 常见开发任务

## 修改界面或项目设置

- 调整界面时，参考[编辑器卡片与设置搜索](/zh/developer/editor-ui)和[国际化](/zh/developer/i18n)。将改动安装到模拟器，检查真实布局和交互。
- 新增影响生成 APK 的设置时，按[配置字段检查](/zh/developer/config-drift)追踪保存、导出和运行时读取。

## 修改桌面功能

1. 按[开发规范](/zh/developer/standards)确定保存值、导出值和目标平台读取方。先确认开关关闭或旧项目缺少字段时的行为。
2. 按[桌面导出管线](/zh/developer/desktop-export)选择需要重建的组件。区分构建器内置脚本与编译进启动器的脚本。
3. 验证时记录各目标平台实际使用的内核、项目类型和启动器版本。改动影响下载时分别覆盖首次获取、缓存复用和取消。

### 验证桌面注入脚本

在仓库根目录执行 `./gradlew :app:testStandardDebugUnitTest --tests '*DesktopScriptTest'`，再用 Node 22 或更高版本执行 `node scripts/desktop/check-scripts.mjs`。检查范围包括随包脚本、启用可选功能后拼接的完整脚本和每个项目的页面脚本。只检查单个文件会漏掉拼接时引入的语法错误。

在目标系统上准备 Python 3.10 或更高版本，登录 GitHub CLI，运行 `python3 scripts/desktop/verify-pages.py build/page-runtimes`。只测 Gecko 抽屉模式时追加 `--engine gecko --case DRAWER`。脚本校验清单锁定的启动器和运行包，启动生成的页面，通过本机回环服务核对界面。WordPress 用最小入口验证 PHP 启动流程，视频用例检查播放器和一段无声 WebM 的视频尺寸。检测代码只加到测试副本中。更新构建器后需要重新导出。

## 修改共享运行时

1. 编辑 `app/` 下的共享源码，核对 `syncShellRuntimeSources` 的包含和排除规则。
2. [重建模板](/zh/developer/shell-sync)，安装新构建器，再导出并运行一个测试项目。
3. 检查 Shell 依赖，避免引入宿主专用服务。通知渠道使用 `SafeNotificationChannels`，防止渠道创建失败导致前台服务崩溃。

### 验证 Android 网页复制

在系统 WebView 和 Gecko 上分别打开预览和新导出的独立 APK。用同一张测试页验证点击后立即复制、等待约 6 秒再调用 `writeText()`、通过 `ClipboardItem` 异步提供 `text/plain`。每次使用不同的多行文字，在另一个应用中粘贴核对。网页提示成功时也要检查剪贴板。

项目启用原生桥、剪贴板能力和网页兼容后，`ClipboardCompat` 优先调用浏览器。浏览器拒绝写入或缺少接口时，可见顶层页面在真实操作后的 10 秒内可通过 Android 补写一次文本。切换到后台会取消这次机会。Gecko 还校验会话和项目来源。此规则不授予读取权限。运行 `./gradlew :app:testStandardDebugUnitTest --tests '*ClipboardCompatTest'` 检查开关和脚本行为，脚本测试需要 Node.js。

## 添加宿主专属功能(编辑器、市场、工具)

1. 把实现放在宿主专属包(`core/apkbuilder`、宿主界面、sample/market、`core/host`……)。
2. 不要把宿主专属依赖拉进 `shell/build.gradle.kts`。

## 触及 APK 导出或增量重建

1. 优先用 `ApkBuildCache` / 内容哈希,而非时间戳。
2. 加密构建保持全量重建。
3. 不要把已签名输出当作模板。
4. 若模板字节变化,确保缓存键正确失效。

## 修改通知 / 引擎 / 网络加固

1. 保留统一的智能通知设置。沿 `unifyNotifications` 和 `SmartNotificationExport` 追踪到 Android 接收逻辑和桌面启动器。分别考虑前台提醒、用户同意的后台任务和进程退出后的行为。
2. 默认不要添加 OEM 推送 SDK。
3. FGS 渠道创建路径必须容忍 OEM/渠道失败。

## 插件市场与 APK 导出

1. 参考[投稿规则](https://github.com/shiaho777/web-to-app/blob/main/modules/README.md)，在 `modules/` 下添加 `plugin.json` 和 `plugin.html`，更新 `registry.json`。在仓库根目录运行 `python3 scripts/modules/validate_modules.py`。
2. 新建测试项目，开启插件并只选择目标插件。检查匹配和排除的网址各一个。再测试清空选择和关闭开关，两者范围不同，见[项目插件设置](/zh/guide/app-actions/edit-common-config/extension-modules)。
3. 修改运行逻辑时，检查 `PluginStore.effectiveIds`、`PluginExport.kt` 和 `ShellModeManager.kt`。重建受影响的运行时后，安装新导出的独立 APK，对照预览验证。

## 本地服务运行时 / 下载路径

1. 通过 `PortManager` 以配置的冲突策略分配端口;实现真正的停止处理器。
2. 当 fork+exec 进程需要宿主 DNS/proxy 环境时,接入 `LocalDnsBridgeProxy`。
3. 大文件 GET 下载通过 `ArtifactDownload.fetch` 使用 `NetworkModule.downloadClient`。指定稳定的目标路径和大小上限，有 SHA-256 和准确大小时一并传入。Android 依赖仍由 `DependencyDownloadEngine` 处理下载确认、暂停和慢速换源。

### 验证大文件断点续传

- 按优先级列出同一文件的下载地址。GeckoView 使用 Mozilla Maven 和 [仓库配置](https://maven.mozilla.org/config.js) 公布的源站。升级版本时，逐个架构核对 AAR 大小和对应的 `.sha256`，同步更新代码中的校验值。
- 断点文件应放在导出临时目录之外。固定 SHA-256 的文件可以跨站续传。没有固定摘要时，只有同一地址提供强 ETag 才能用 `If-Range` 续传。长度和格式检查无法证明文件来源。
- 下载器逐段核对起点、终点和总长度。服务器返回完整文件时从头写入，校验通过后才替换目标。网页下载按来源隔离 Cookie 和请求头，POST 下载沿用浏览器收到的响应。
- 运行 `ArtifactDownloadTest`、`DownloadFallbackPolicyTest`、`UpdateRoutesTest`、`TemplateDownloaderTest` 和 `WebDownloadTransferTest`。验证通用包时，把四个固定版本的 AAR 以 `<abi>.aar` 命名，放入可写目录。将 `WTA_GECKO_FIXTURES` 指向该目录，运行 `GeckoExportTest`。测试会模拟每个架构下载中断、从另一地址续传，并检查 APK 和 AAB 内容。

## 验证 Android 网页下载

下载附件时优先保存浏览器已收到的响应。Gecko 通过 `onExternalResponse` 提供输入流。系统 WebView 支持 `DOWNLOAD_HANDLER` 时，由内核写入暂存文件，再按项目的保存位置发布。Shell 仍支持 API 23，因此使用现有 AndroidX WebKit 的提供程序接口探测能力，避免把要求 API 24 的新版库引入模板。

旧版 WebView 的下载回调没有请求体。启用 JavaScript 时，`FormDownloads` 在页面内处理同源、有下载标记的 POST 表单和提交后立即移除的临时隐藏表单。保留浏览器的 Cookie、重复字段和表单编码。跨域、密码、文件上传以及没有下载标记的普通表单仍由浏览器提交。不要在下载回调中重放 POST，也不要把表单内容放进日志或下载地址。

在专用模拟器上安装标准 Debug 宿主和对应的 AndroidTest APK，授予通知权限。运行 `python3 scripts/device/browser_downloads.py SERIAL system`，再将 `system` 换成 `gecko`。Gecko 构建需要 ARM64 和 x86_64 运行包。测试会构建并安装独立 APK，对预览和导出分别检查单站点公共下载、多站点系统保存弹窗、请求次数和文件字节。测试服务使用本机 18215 端口。

## Node.js / Go 导出

1. **Node.js:** 确保 `injectNodeJsNativeLibs` 嵌入 `libnode_bridge.so` + `libnode.so`(经 `ElfAligner16k` 16KB 对齐)+ `libc++_shared.so`。Node 二进制解析优先 `nativeLibraryDir`,回退到下载缓存。
2. **Go:** 确保 `injectGoExecLoaderNativeLib` 嵌入 `libgo_exec_loader.so`。
3. `NodeService` 运行在独立的 `:nodejs` 操作系统进程中,使 V8 生命周期与宿主隔离。

## 导出 Godot Web 游戏

对关闭 PWA 的兼容 Godot 单线程 Web 导出，可以在导入前生成一份供测试的副本。需要 Python 3.9 或更高版本。

```bash
python3 scripts/prepare_godot_wasm.py /path/to/godot-export /path/to/prepared-export
```

用前端应用类型导入准备好的目录。脚本会保留原始项目，根据内容生成 WASM 文件名，让浏览器缓存该版本，并把网络响应交给流式编译器。若导出入口名称不同，传入 `--entry` 和不带扩展名的文件名。

## 导出 Godot 原生 Android APK

使用 Godot 4.7.0 或 4.7.1 的 GDScript 工程。先导出 Web 版本到一个目录，再使用该工程的 Android 导出预设，把项目包命名为 `game.android.pck` 并放在同一个目录。下面的 `Web` 和 `Android` 是导出预设名称。

```bash
godot --headless --path /path/to/project --export-release Web /path/to/web-export/index.html
godot --headless --path /path/to/project --export-pack Android /path/to/web-export/game.android.pck
```

将目录作为前端应用导入。在构建 APK 时选择「APK 运行引擎」中的「Godot 原生」。首次构建下载并校验官方 Godot Android 运行时，生成的 APK 包含 Android 项目包并直接启动原生引擎。当前实验支持 ARM64、Android 7.0 及以上、项目内的 GDScript 和 Godot 资源。构建需要关闭资源加密、激活码和 SAEP。

使用同一个已导入项目，选择「系统 WebView」即可构建 Web 版本做性能对照。

## 在打包网页中使用原生全屏视频

使用系统 WebView、开启 JavaScript，并以本地 HTTP 模式导出未加密的 HTML 或前端应用。在项目根目录放置 `wta-native-video.json`，将视频 ID 映射到包内的相对 MP4 路径。

```json
{"trailer":"media/trailer.mp4"}
```

在主页面的播放按钮里调用 `window.WebToAppNativeVideo.postMessage('trailer')`。当桥接对象不可用时，页面可以继续用 HTML `<video>` 播放。通过对象的 `onmessage` 可以接收 JSON 事件。首次渲染对应 `playing`，结束对应 `completed`，用户关闭对应 `closed`。错误对应 `error`，未声明的 ID 对应 `unavailable`，已有播放会话对应 `busy`。终止事件会带上系统提供的解码器名、帧数和掉帧数，Android 10 及以上还可以报告该解码器的硬件加速属性。

### 在页面内播放

Android 7.0 及以上可在主页面留一个完全位于视口内的固定矩形。将播放按钮放在矩形外，给 `showInline` 传入 CSS 像素坐标，Android 会在该处创建原生视频 Surface。页面布局变化时使用同样的坐标字段发送 `resizeInline`。

```js
const slot = document.querySelector('#video-slot')
const { x, y, width, height } = slot.getBoundingClientRect()
window.WebToAppNativeVideo?.postMessage(JSON.stringify({
  action: 'showInline', id: 'trailer', muted: false,
  x, y, width, height, viewportWidth: innerWidth, viewportHeight: innerHeight
}))
```

使用 `pauseInline`、`resumeInline`、`closeInline` 控制播放器。离开页面或应用进入后台时会关闭该会话。坐标超出视口时会收到 `invalid`，页面可继续使用 `<video>`。

## 批量渲染打包 PDF 的缩略图

使用系统 WebView，以本地 HTTP 模式导出未加密的 HTML 或前端应用。在项目根目录的 `wta-native-pdf.json` 里声明 PDF，例如 `{"guide":"docs/guide.pdf"}`。启用 JavaScript 后，主页面可向 `window.WebToAppNativePdf` 发消息。

```js
window.WebToAppNativePdf?.postMessage(JSON.stringify({
  id: 1, document: "guide", pages: [0, 1, 2], edge: 360
}))
```

页码从 0 开始。一次请求最多 16 页，缩略图长边为 96 至 480 像素，PDF 上限为 64 MiB。回调接收二进制 PNG 消息，前 8 字节依次为小端 32 位请求 ID 和页码。JSON 事件报告 `completed`、`invalid`、`unavailable`、`busy`、`error` 或 `cancelled`。发送 `{"id":1,"cancel":true}` 可取消批次。桥接对象不可用时可继续使用 PDF.js。

## 预渲染同源 HTTPS 路由

使用系统 WebView 导出网页应用。在起始网址同源的 HTTPS 主页面中，页面可以按需请求预渲染一条高概率的只读路由。

```js
const next = document.querySelector('a[href="/articles/next"]')
const bridge = window.WebToAppPrerender
let requested = false
if (bridge && next) {
  bridge.addEventListener('message', ({ data }) => {
    const { event } = JSON.parse(data)
    if (event === 'requested') requested = true
    if (['failed', 'unsupported', 'cancelled'].includes(event)) requested = false
    if (event === 'navigateNormally') location.assign(next.href)
  })
  next.addEventListener('click', (click) => {
    if (!requested || !click.isTrusted || click.defaultPrevented ||
        click.altKey || click.ctrlKey || click.metaKey || click.shiftKey) return
    click.preventDefault()
    bridge.postMessage(`navigate ${next.href}`)
  })
  bridge.postMessage(next.href)
}
```

收到 `requested` 后，网页可在用户点按时发送 `navigate <URL>`，由系统 WebView 发起导航并尝试激活候选页。遇到 `navigateNormally` 时，页面可以继续普通导航。开启点按链接交给外部浏览器时，桥接不可用。每个 WebView 同时保留一个候选，发送 `cancel` 可取消请求。实际激活依赖设备 WebView 的 `PRERENDER_WITH_URL` 能力，可以用目标页面的 `PerformanceNavigationTiming.activationStart` 核对。

## 验证命令

本地没有发行签名时，给下方常规 Gradle 命令加上 `-PallowDebugSignedRelease=true`。调试签名仅供本地验证，不能用于发布。

```bash
./gradlew :shell:assembleRelease :app:syncShellTemplateApk --no-configuration-cache
./gradlew :app:compileStandardDebugKotlin -x syncCloneHostDex --no-configuration-cache
./gradlew :app:checkConfigFieldDrift --no-configuration-cache
python3 scripts/check_config_field_drift.py
./gradlew --no-configuration-cache -PskipShellTemplateSync=true -Pfdroid=true \
  :app:compileStandardReleaseKotlin :shell:compileReleaseKotlin \
  :app:processStandardReleaseManifest :shell:processReleaseManifest
```

当你改动 shell 成员、导出打包或配置字段时使用这些。界面改动还需在模拟器中验证。

附近编辑后常值得运行的聚焦测试:`ApkBuildCacheTest`、`AdBlockerHostRuntimeTest`、`AdBlockExportWiringTest`、`PortManagerTest`、`BuildInputPreflightTest`、`GoBuildEnvironmentTest`、`RuntimePermissionSyncTest`。
