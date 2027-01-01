# 浏览器内核

管理你的应用可用的浏览器引擎。从 [工具箱 → 浏览器内核](/zh/guide/main-screen/more) 打开。

![查看系统 WebView 和 GeckoView](../screenshots/kernel.jpg)

## 从哪里开始

用同一个项目和网址先试系统 WebView，记录登录、文件上传和返回操作。需要对比时，确认当前发行版提供 GeckoView，下载后在项目中切换内核，重复相同操作。分发前再核对[构建选项](/zh/guide/app-actions/build-apk)和安装包大小。

## 功能

- **当前 WebView 信息** —— 查看本设备的系统 WebView 版本。
- **内置引擎** —— 下载、管理和删除可选的 GeckoView(Firefox)运行时。显示下载大小和进度;沉重的原生产物在首次使用时获取。
- **更改 WebView 提供者** —— 切换系统 WebView 提供者(带开发者选项步骤指引)。
- **引擎说明** —— Chrome、Edge、Brave、Firefox 和 Via 的参考信息。

## 说明

- 各应用的引擎选择在[构建 APK](/zh/guide/app-actions/build-apk) 对话框中进行;本界面管理引擎本身。
- [ECH](/zh/guide/config/network) 在两种引擎上均可用;GeckoView 只是选项之一,并非必需。

## GeckoView(Firefox 内核)功能支持说明

GeckoView 是独立于系统 WebView 的完整第二引擎,而不是 WebView 的皮肤:网络层能力由内核原生实现,而一部分依赖 WebView 专有机制(请求拦截、`addJavascriptInterface`、JS 注入)的功能在 GeckoView 下不可用。构建 APK 选择内核前,请先读完本节。

### 完整支持(原生实现,与系统 WebView 无差异)

- **ECH(加密 SNI)** —— 两种内核均支持;GeckoView 经 TRR + 自身 ECH 配置原生实现,系统 WebView 经本地 MITM 桥的 Chromium 上行链路(首次使用自动下载组件,导出的 APK 内置)
- DoH、静态 / PAC / SOCKS5 代理、防抓包(强制直连、忽略系统代理)
- UA 模式与自定义 User-Agent、桌面模式
- JavaScript 开关、自动播放策略、视口模式(适应屏幕 / 桌面)、启动时清除浏览数据、下载开关
- HTTP 下载、全屏视频、文件上传(含拍照)、渲染崩溃自动恢复
- blob / data: 下载和 HTTP 下载一样保存 —— GeckoView 直接把文件内容交给应用，落到配置的保存位置，文件名和类型都会保留。拦截脚本和大小阈值仍只属于系统 WebView
- 摄像头 / 麦克风与地理位置授权策略(全部拒绝 / 按主机记住)
- mTLS 客户端证书、HTTP Basic / 代理认证对话框
- JS 对话框(alert / confirm / prompt)
- 页面加载错误提示、前进 / 后退历史导航、自动刷新、页内查找、控制台脚本执行
- 媒体会话 / 锁屏播放控制(Gecko 原生实现)
- 页面缩放 —— GeckoView 通过页面的 viewport meta 设置初始比例。双指缩放由内核处理。
- 远程页面的 `fetch` 和 XHR 留在引擎上,Cloudflare 验证可以完成。原生桥只在本地页面接管这些请求
- 脚本打开的窗口保持为真正的子窗口,弹窗登录可以把结果交给 `window.opener` 然后关闭

### 暂不可用(需要这些功能请选择系统 WebView 内核)

- **[广告拦截](/zh/guide/app-actions/edit-common-config/ad-blocking)** —— 网络规则过滤与元素隐藏均不生效
- **[Chrome MV3 扩展](/zh/extensions/chrome-mv3)**（含 declarativeNetRequest / webRequest 规则），以及除 `GM_addStyle` 以外还要调用 GM 接口的用户脚本。页面插件仍会运行：样式、开关、已保存的配置和面板。没有这类页面插件时，插件列表会说明扩展需要系统 WebView
- **[NativeBridge](/zh/extensions/native-bridge) 完整 JS API** —— 剪贴板、通知、震动、打印、分享、屏幕常亮、屏幕方向、Google 登录等;GeckoView 下仅 CORS 绕过 / 私有网络访问的 `httpRequest` 可用
- **JS 注入类功能** —— 浏览器指纹伪装、[设备伪装](/zh/guide/app-actions/edit-common-config/device-disguise)、内核伪装与风味、[页面翻译](/zh/guide/app-actions/edit-common-config/translate)、音频解锁、剪贴板 / 通知 / 屏幕方向 polyfill、Cloudflare 兼容辅助、自定义注入脚本、弹窗拦截、滚动位置记忆、图片修复、隐藏链接预览
- **PWA 离线(Service Worker 注入)、静态资产包、资源加密加载** —— 因此**开启资源加密的 HTML / [前端离线包](/zh/guide/app-types/frontend)类应用必须使用系统 WebView 内核**
- [长按菜单](/zh/guide/app-actions/edit-common-config/long-press-menu)(保存图片 / 视频、复制链接等)
- 状态栏自动取色(跟随页面顶部颜色;纯色 / 主题模式不受影响)
- 跟随系统深色模式
- Cookie 策略(GeckoView 固定接受全部 Cookie)
- Hosts 映射(域名 → IP)
- 控制台消息回传与 eval 结果返回(脚本会执行,但面板收不到消息与返回值)
- 普通链接的新窗口策略(当前窗口、外部浏览器或拦截)。脚本打开的窗口则是真正的子窗口
- 代理的用户名 / 密码认证
- WebView 状态保存 / 恢复(进程被杀后的会话还原)

### 设计上不支持(属于取舍,不是缺陷)

- **TLS 指纹伪装(MITM 桥)与强制 HTTP/3(QUIC)** —— 两者都经 MITM 桥实现,属于系统 WebView 内核的功能;GeckoView 原生携带真实的 Firefox TLS / JA3 指纹,本身就是最强"伪装",且 MITM 桥会终止 TLS 重签、与 GeckoView 原生 ECH 直接冲突。使用 GeckoView 时,目标网站看到的就是货真价实的 Firefox。
- **SSL 证书错误"仍要继续"** —— GeckoView 不允许忽略证书错误;编辑器导入的自定义 CA 也不会被 GeckoView 信任(仅可通过"信任用户证书"开关信任安装进 Android 系统的用户 CA)。
- DOM 存储 / 数据库无法关闭(GeckoView 始终开启)。
- 悬浮窗模式固定使用系统 WebView,不跟随各应用的内核选择。

### 选型建议

- 依赖广告拦截、用户脚本、Chrome 扩展、NativeBridge API 或资源加密打包 → 选择**系统 WebView**。
- 需要真实 Firefox 指纹或 Gecko 内核行为 → 选择 **GeckoView**,并接受上列功能缺失。
- ECH / SNI 加密在两种内核上均可用;如同时需要 TLS 指纹伪装或强制 HTTP/3,请选择**系统 WebView**。

## 为不同设备导出 GeckoView 应用

先在「浏览器内核设置」下载本机的 GeckoView，然后在项目中选择该内核。预览使用本机架构。缺少本机运行时，预览会使用系统 WebView。

导出 APK 或 AAB 时，WebToApp 会自动下载所选架构中缺少的运行时，每个约 80–90 MB。「通用」包含 ARM 和 x86 的 32 位及 64 位版本。「仅 32 位」和「仅 64 位」各包含两种架构。

要离线导出，请提前在「其他 APK 架构」中下载所需的版本。如果下载中断，联网后重新导出即可，已经安装完成的架构会保留。以前导出的应用需要重新构建并安装更新。
