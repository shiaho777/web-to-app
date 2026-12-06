# 常见改动配方

日常工作的默认做法。把每条链路走到底;停在 UI 或宿主专属代码上,正是预览与导出分叉的原因。

## 1. 添加或修改宿主 UI 字符串

1. 在正确的 `Strings*` 拆分中添加属性,覆盖全部 10 种语言。
2. 像相邻代码那样从 Compose/UI 引用它。

见[国际化](/zh/developer/i18n)。

## 2. 添加一个必须影响生成 APK 的编辑器设置

追踪并更新**全部**:

1. 模型(`WebApp` / 嵌套配置)与编辑器 UI 绑定。
2. 导出映射(`ApkBuilder` / `ApkConfig` / `ApkConfigJsonFactory`)。
3. shell 配置类型(`ShellModeManager` / shell 配置数据类),如果运行时读取它们。
4. shell 同步代码中的运行时使用点。
5. 当开关变化时,为导出接线编写单元测试。

见[配置字段漂移](/zh/developer/config-drift)。

## 3. 修改每个生成应用都用的 shell 运行时行为

1. 编辑 `app/` 下的源码(共享运行时)。
2. 确认该文件被 `syncShellRuntimeSources` 包含。
3. 若需验证打包,重建 shell 模板。
4. 保持改动外科手术式精准;shell 的依赖集精简。
5. 若触及 FGS / 通知渠道创建,通过 `SafeNotificationChannels` 软失败。

## 4. 添加宿主专属功能(编辑器、市场、工具)

1. 把实现放在宿主专属包(`core/apkbuilder`、宿主界面、sample/market、`core/host`……)。
2. 不要把宿主专属依赖拉进 `shell/build.gradle.kts`。

## 5. 触及 APK 导出或增量重建

1. 优先用 `ApkBuildCache` / 内容哈希,而非时间戳。
2. 加密构建保持全量重建。
3. 不要把已签名输出当作模板。
4. 若模板字节变化,确保缓存键正确失效。

## 6. 修改通知 / 引擎 / 网络加固

1. 优先用现有渠道抽象(polyfill / 轮询 / WebSocket / FCM)。
2. 默认不要添加 OEM 推送 SDK。
3. FGS 渠道创建路径必须容忍 OEM/渠道失败。

## 7. 模块市场 / `modules/`

1. 遵循 `modules/README.md` 的目录布局(`registry.json` + 模块文件夹)。
2. 若随生成 APK 一起发布,运行时消费仍走扩展/shell 路径。

## 8. 本地服务运行时 / 下载路径

1. 通过 `PortManager` 以配置的冲突策略分配端口;实现真正的停止处理器。
2. 当 fork+exec 进程需要宿主 DNS/proxy 环境时,接入 `LocalDnsBridgeProxy`。
3. 大型依赖 / 引擎 / 运行时下载使用 `NetworkModule.downloadClient`。

## 9. Node.js / Go 导出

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

```bash
./gradlew :shell:assembleRelease :app:syncShellTemplateApk --no-configuration-cache
./gradlew :app:compileStandardDebugKotlin -x syncCloneHostDex --no-configuration-cache
./gradlew :app:checkConfigFieldDrift --no-configuration-cache
python3 scripts/check_config_field_drift.py
./gradlew --no-configuration-cache -PskipShellTemplateSync=true -Pfdroid=true \
  :app:compileStandardReleaseKotlin :shell:compileReleaseKotlin \
  :app:processStandardReleaseManifest :shell:processReleaseManifest
```

当你改动 shell 成员、导出打包或配置字段时使用这些。对于宿主专属的 UI/字符串工作,通常对 `:app` 做定向编译即可。

附近编辑后常值得运行的聚焦测试:`ApkBuildCacheTest`、`AdBlockerHostRuntimeTest`、`AdBlockExportWiringTest`、`PortManagerTest`、`BuildInputPreflightTest`、`GoBuildEnvironmentTest`、`RuntimePermissionSyncTest`。
