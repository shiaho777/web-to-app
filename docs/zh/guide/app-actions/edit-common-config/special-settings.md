# 特殊设置

兼容性 polyfill、桥接和其他专门开关。这张卡片汇集了专门的 `WebViewConfig` 选项。

**位置:**[编辑通用配置](/zh/guide/app-actions/edit-common-config/)编辑器中的 **特殊设置** 卡片。

## 系统自动填充

在 **浏览体验** 中开启 **系统自动填充**，允许 Android 8 及以上设备的自动填充服务在系统 WebView 中提供登录建议。每个应用默认关闭。预览和桌面快捷方式使用已保存的设置，修改后需重新构建 APK 才能更新独立应用。

在设备设置中选择密码管理器，再点网页的账号或密码框。是否出现建议、是否提示保存，取决于网页表单、WebView 和密码管理器。此开关不接管 GeckoView 或 HTTP 身份验证。WebToApp 只导出开关值，不会把密码管理器中的账号密码打包进 APK。关闭开关不会删除系统已保存的凭据。

关闭后，部分 Android 版本仍可能启动自动填充会话。此时系统 WebView 不会通过自动填充接口提供网页表单字段，也不会接受回填。

## 系统 WebView 应用内登录

保存项目后，在 **特殊设置 → 浏览体验** 开启 **系统 WebView 应用内登录**。此开关默认关闭，可与 Android 系统自动填充分别启用。两者同时开启时，可能都会提示选择账号。

1. 在支持的 HTTPS 登录页点空白账号或密码框，先核对应用弹窗中的网站地址。
2. 首次使用时，在应用弹窗内输入账号和密码，点 **保存并填充** 并通过设备身份验证。也可以取消或选择此站点不再询问。直接在网页中输入的密码不会存入应用凭据库。
3. 再次访问时，选择已保存的账号并验证身份。点 **添加** 可保存其他账号，使用已有账号名时会先询问是否更新。填充后仍需手动提交表单。

仅处理主页面中使用同源 POST 提交、账号和密码框都可见且为空的登录表单。验证后会再次检查表单。内嵌框架、改密、分步登录、额外验证码输入框和部分自定义表单需手动填写。此功能要求启用 JavaScript、禁止混合内容、正常校验证书，并使用支持文档起始脚本和网页消息的 WebView。

两个内核的应用内登录开关独立，同一应用、站点实例和 HTTPS 来源共用加密凭据库。可在 **管理本机登录凭据** 中编辑或清空账号、恢复保存提示。独立 APK 有自己的凭据库，修改开关后需重新导出。

## GeckoView 登录凭据

保存项目并选择 GeckoView 内核后，可在 **特殊设置 → 浏览体验** 开启 **GeckoView 登录凭据**。此项默认关闭，独立于系统自动填充。未保存的新项目没有持久凭据库。使用系统 WebView、内核回退或不包含 GeckoView 的版本时，这个开关不会接管登录。

1. 在受支持的 HTTPS 表单提交账号和密码。GeckoView 识别到登录后会询问是否保存。可以取消本次保存，也可以选择 **此站点不再询问**。密码变化时需再次确认更新。
2. 再次访问时，点空白账号框，选择账号并通过设备身份验证后填充。点密码框时，GeckoView 可能只填写密码。同一站点可以保存多个账号，每次都需主动选择。
3. 在编辑器的 **管理本机登录凭据** 中修改或删除账号、恢复保存提示，或清空本应用的全部凭据和例外。预览与独立 APK 均可点浏览器工具栏的锁形图标。独立 APK 还可在支持应用快捷方式的 Android 7.1 及以上桌面长按应用图标。选择账号时也有管理入口。

填充和管理凭据前，请先设置设备锁屏 PIN 码、图案或密码。在 Android 11 及以上版本，应用有生物识别权限时也可使用设备支持的强生物识别。取消验证会保留表单原样。填充后仍需手动提交。通过验证进入管理界面后，可在编辑账号时查看密码。

凭据使用 Android Keystore 中的密钥加密，仅保存在当前安装的应用内。预览与快捷方式使用同一已保存项目的凭据。导出只携带开关，独立 APK 需重新保存账号。关闭开关会停止提示和填充，保留已有记录。如需删除，建议先清空再关闭。修改开关后需要重新导出 APK。

仅支持证书有效、页面与登录表单目标同源的 HTTPS 登录。子域名和非默认端口分别匹配。HTTP 身份验证、跨域表单、只有密码的表单以及部分分步或自定义登录页可能需要手动输入。

## Polyfill 与桥接

- **剪贴板 polyfill** —— `enableClipboardPolyfill`。
- **通知 polyfill** —— Web Notification 支持(`enableNotificationPolyfill`)。导出时打开网页通知,或打开这个开关后,`new Notification()` 和同源 service worker 的 `showNotification` 都会进系统通知栏。
- **方向 polyfill** —— `enableOrientationPolyfill`。
- **兼容 polyfill** —— 一组兼容 shim(`enableCompatPolyfills`)。
- **原生桥** —— 暴露带能力门控的 [`window.NativeBridge`](/zh/extensions/native-bridge)（`enableNativeBridge`、`nativeBridgeCapabilities`）。**文件夹**能力默认关闭。打开后，页面可选择一个目录，并在系统 WebView 上通过 `WtaDirectory` 列出、读取和写入。授权留在那台设备上，导出的应用需要再选一次。
- **打印桥**将 `window.print()` 和 PDF 交给 Android 打印框架（`enablePrintBridge`）。网页默认纵向打印，PDF 按第一页选择横向或纵向。可在系统打印对话框中更改方向和纸张大小。
- **媒体会话桥** —— 把网页媒体接入系统媒体通知和锁屏控制,支持蓝牙耳机和 Android Auto(`enableMediaSession`)。
- **后台继续播放** —— 离开应用后，正在播放的声音继续，通知栏可以暂停。画面会停，回到应用后接着播(`backgroundMediaPlayback`，默认关闭；打开时会同时打开媒体会话)。
- **网页分享** —— 网页把文字和文件交给系统分享面板，由用户选择目标应用（`enableShareBridge`，默认开启）。说明文字可以和文件一起送出。文档使用和文件选择器相同的 MIME 类型。
- **缩放 polyfill** —— `enableZoomPolyfill`。

## 媒体与内容

- **与其他应用同时播放** —— 让预览和导出使用 GeckoView，网页声音可以与其他应用同时播放。确认后会切换内核，未安装 GeckoView 时可前往「浏览器内核」下载。关闭选项会切回系统 WebView。GeckoView 会增加导出 APK 的体积，使用 ECH 时需要保留 GeckoView。音量由网页播放器和设备控制。
- **媒体自动播放** —— 带范围(`mediaAutoplayEnabled`、`mediaAutoplayScope`:仅视频……)。
- **图片修复** —— 修复损坏的图片(`enableImageRepair`)。
- **滚动记忆**按网址在当前会话中保存滚动位置（`enableScrollMemory`）。手动滚动或页面跳转会停止恢复。带有授权码或令牌的登录回调网址会被跳过。
- **启动时继续浏览** —— 网页应用可在**浏览体验**分组开启。下次打开时会回到上次加载的网页，恢复页面滚动位置。默认关闭，开启启动时清除浏览数据后不可用。通过链接打开应用时优先进入指定页面。
- **返回状态保留** —— `enableBackStatePreservation`。
- **Blob 下载拦截** —— 带范围和大小阈值(`enableBlobDownloadInterception`、`blobInterceptThresholdMb`)。仅系统 WebView;GeckoView 应用不需要这个开关也能保存 blob 和 `data:` 下载。
- **接收分享内容** —— 生成的 App 出现在 Android 系统分享面板中;收到的图片/文本经 `wta:share` DOM 事件送达页面,或预填页面的文件选择器(`receiveShareImages`、`receiveShareText`、`shareDeliveryMode`、`sharePromptBeforeUse`)。见[接收分享内容](/zh/guide/more-features/share-receive)。

## JavaScript 与窗口

- **JS 可打开窗口** —— 带策略(`javaScriptCanOpenWindows`、`jsOpenWindowsPolicy`)。
- **首次加载时模拟交互** —— 默认关闭。可选择模拟点击或按确认键，并设置触发时机。模拟点击可能误触网页左上角的按钮。（`primeUserActivation`, `primeUserActivationMode`, `primeUserActivationTiming`）
- **Base64 深度链接** —— 解码 base64 深度链接,仅手势或总是(`decodeBase64DeepLinks`、`decodeBase64Mode`)。

## 应用回跳

- **应用回跳** —— 声明其他应用把控制权**交回**本应用的通道,这样在对方应用内完成授权后,QQ、微博等第三方登录才能回到本应用(`enableAppReturn`,默认开启)。关闭后页面仍能*打开*对方应用(任何非 http scheme 都会交给系统),但回调无处可返,系统会提示没有可用于打开的应用。
  - 只声明**回跳**通道,绝不声明 `weixin`、`alipays` 这类唤起通道:声明它们会让本应用成为对方自家链接的候选,点"微信支付"可能弹出本应用而不是微信。
  - **自定义回跳 scheme**(`customAppReturnSchemes`)—— 部分平台把回调 scheme 绑定到你在它那里注册的应用 ID(例如微信的 `wx<appid>`),无法作为默认值提供。每行或用逗号分隔一个。

### 各平台的回跳方式

声明平台的**唤起** scheme(`weixin`、`alipays`、`taobao` 等)没有帮助,反而有害:这些 scheme 是用来**打开**该平台的,一旦你也声明,本应用就成了对方自家链接的候选,用户在支付中途会看到应用选择框。应用回跳只声明**回跳**通道。

| 平台 | 如何交回控制权 | 由谁覆盖 |
| --- | --- | --- |
| QQ(网页登录) | `mqqopensdkapi://browser?url=<回调地址>` —— 与调用方无关 | 内置,默认开启 |
| 微信(SSO / H5 支付) | 回到你在微信开放平台注册的 scheme(`wx<AppID>`);H5 支付还需要商户后台把它加入白名单 | **自定义回跳 scheme** —— 先注册应用,再填 `wx<AppID>` |
| 支付宝(H5 支付 / 授权) | 回到**调用方指定**的 scheme;浏览器和应用各传各的,页面里的那个值必须被改写才能回到本应用 | 不自动 —— 见下 |
| 微博(SSO) | 回到与你的 AppKey 匹配的 scheme(`wb<AppKey>`) | **自定义回跳 scheme** |
| 淘宝 / 天猫 / 京东 / 抖音 / 哔哩哔哩 | 没有与调用方无关的回跳通道;页面原地继续,或走自己域名下的 http(s) 回调 | 站点自身的 https 回调,导出时已声明 |

对于回跳到**被封装站点自己域名下的 https 回调**的平台(支付宝 H5、微信网页授权),导出时已声明该 host,所以回调能够回到本应用 —— 当浏览器也匹配时,Android 可能询问用哪个应用打开。

## 安全与其他

- **跨源隔离** —— `enableCrossOriginIsolation`。
- **防截屏** —— 阻止屏幕截取(`antiCapture`)。
- **视频全屏时隐藏状态栏** —— 网页视频进入 HTML5 全屏播放时强制隐藏状态栏,退出全屏后恢复(`hideStatusBarInVideoFullscreen`,默认开启)。视频全屏期间优先于[全屏模式](/zh/guide/app-actions/edit-common-config/fullscreen)中的"全屏显示状态栏"选项。
- **文件 URL 的文件访问** —— `allowFileAccessFromFileURLs`、`allowUniversalAccessFromFileURLs`。
- **错误页** —— 可自定义主页面加载失败时显示的内容。系统 WebView 和 GeckoView 在离线时都会使用此页，也可分别为 HTTP 4xx 和 5xx 响应启用它。遇到 Cloudflare 验证时会保留原页面，方便用户完成验证。如果登录后返回的 HTTPS 网页带有非空的 `code` 和 `state`，即使服务器以 404 返回 HTML，系统 WebView 也会保留该页面，让网站完成登录。
- **性能优化** —— `performanceOptimization`。
- **PWA 离线** —— 离线缓存策略(`pwaOfflineEnabled`、`pwaOfflineStrategy`)。
- **每次打开都是新会话** —— 在 **网络与离线** 卡片上,与 PWA 离线相邻(`clearBrowsingDataOnLaunch`)。默认关闭。生成的 APK 会在每次冷启动(包括第二次打开)清除 Cookie、站点存储和磁盘上的 WebView 资料。它不能和 PWA 离线同时开启。保持关闭则资料目录保留。
- **浮动返回按钮** —— `showFloatingBackButton`。
- **键盘调整模式** —— `keyboardAdjustMode`(resize……)。在 Android 11 及更高版本上,RESIZE 在键盘移动时保持页面顶部不动,并裁到键盘上沿。页面自身没有足够的滚动范围露出焦点输入框时,会在动画结束后一次性让出键盘高度;已经避开了键盘的页面保留完整高度,输入框既不会被移动也不会被画两次。在 Android 10 及以下,RESIZE 走经典窗口缩放路径(窗口非 edge-to-edge)。
- **全屏视频方向** —— 全屏视频如何转向(`fullscreenVideoOrientation`),如自动传感器横屏。
- **隐藏 URL 预览** —— `hideUrlPreview`。

## 说明

- 这些是高级用户开关;大多数应用保持默认即可。
- **默认值:**以下安全体验特性对新应用默认**开启**——剪贴板/方向/兼容 polyfill、媒体会话、分享、缩放与打印桥、图片修复、滚动记忆、返回状态保留、Blob 拦截、JS 窗口、用户激活预置、Base64 深链、应用回跳、私网桥和原生桥。刻意保持**关闭**:通知 polyfill(否则每个导出包都会弹通知权限)、定位、混合内容、第三方 Cookie、自动播放和弹窗拦截。
