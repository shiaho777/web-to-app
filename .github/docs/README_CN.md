<div align="center">

<img src="../../app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="96" alt="WebToApp 图标" />

# WebToApp

### 在手机上把 Web 项目打包成可安装的 Android APK。

导入网址、本地文件或服务端项目，在设备上预览、签名和安装。支持插件和本地运行时，符合条件的项目还可以导出 Google Play 所需的 AAB。

[English](../../README.md) · **简体中文**

<p align="center">
  <a href="https://github.com/shiaho777/web-to-app/stargazers">
    <img src="https://img.shields.io/github/stars/shiaho777/web-to-app?style=for-the-badge" alt="Stars">
  </a>
  <a href="https://github.com/shiaho777/web-to-app/network/members">
    <img src="https://img.shields.io/github/forks/shiaho777/web-to-app?style=for-the-badge" alt="Forks">
  </a>
  <a href="https://github.com/shiaho777/web-to-app/releases/latest">
    <img src="https://img.shields.io/github/v/release/shiaho777/web-to-app" alt="最新版本">
  </a>
  <a href="../../LICENSE">
    <img src="https://img.shields.io/badge/License-Unlicense-blue?style=for-the-badge" alt="License: Unlicense">
  </a>
  <a href="https://github.com/shiaho777/web-to-app/releases">
    <img src="https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 7.0+">
  </a>
  <a href="https://github.com/shiaho777/web-to-app/actions/workflows/android-ci.yml">
    <img src="https://github.com/shiaho777/web-to-app/actions/workflows/android-ci.yml/badge.svg" alt="Android CI">
  </a>
  <a href="https://shiaho777.github.io/web-to-app/zh/">
    <img src="https://img.shields.io/badge/docs-online-blue?style=for-the-badge" alt="文档站点">
  </a>
</p>

<p align="center">
  <a href="https://trendshift.io/repositories/22597?utm_source=trendshift-badge&utm_medium=badge&utm_campaign=badge-trendshift-22597" target="_blank" rel="noopener noreferrer">
    <img src="https://trendshift.io/api/badge/trendshift/repositories/22597/weekly?language=Kotlin" alt="shiaho777%2Fweb-to-app | Trendshift" width="250" height="55">
  </a>
</p>

<p align="center">
  <a href="https://play.google.com/store/apps/details?id=shiaho.webtoapp">
    <img src="../../docs/public/google-play-zh-cn.png" width="320" alt="在 Google Play 下载 WebToApp">
  </a>
</p>

</div>

<p align="center">
  <a href="#应用截图">应用截图</a> ·
  <a href="#webtoapp-有什么不同">有什么不同</a> ·
  <a href="#能力速览">能力速览</a> ·
  <a href="#能打包什么">能打包什么</a> ·
  <a href="#快速上手">快速上手</a> ·
  <a href="#完整能力地图">完整能力地图</a> ·
  <a href="#agent">Agent</a> ·
  <a href="#插件市场">插件市场</a> ·
  <a href="#文档站点">文档站点</a> ·
  <a href="#仓库目录">仓库目录</a> ·
  <a href="#架构说明">架构说明</a> ·
  <a href="#从源码构建">构建</a>
</p>

---

## 应用截图

<table>
  <tr>
    <td align="center" valign="top" width="25%"><img src="../assets/screenshots/01-home.jpg" width="200" alt="「我的应用」主页"><br><sub><b>我的应用</b><br>应用项目一览</sub></td>
    <td align="center" valign="top" width="25%"><img src="../assets/screenshots/02-app-types.jpg" width="200" alt="12 种应用类型创建面板"><br><sub><b>创建</b><br>12 种应用类型任选</sub></td>
    <td align="center" valign="top" width="25%"><img src="../assets/screenshots/03-app-actions.jpg" width="200" alt="单应用操作菜单"><br><sub><b>操作</b><br>构建、分享、导出等</sub></td>
    <td align="center" valign="top" width="25%"><img src="../assets/screenshots/04-toolbox.jpg" width="200" alt="主工具箱菜单"><br><sub><b>工具箱</b><br>Agent、模块、端口、引擎</sub></td>
  </tr>
  <tr>
    <td align="center" valign="top" width="25%"><img src="../assets/screenshots/05-editor-basic.jpg" width="200" alt="编辑器基本信息卡"><br><sub><b>编辑器</b><br>图标、名称、URL 与站点分析</sub></td>
    <td align="center" valign="top" width="25%"><img src="../assets/screenshots/06-editor-activation.jpg" width="200" alt="编辑器激活码卡片"><br><sub><b>编辑器</b><br>激活码</sub></td>
    <td align="center" valign="top" width="25%"><img src="../assets/screenshots/07-editor-fullscreen.jpg" width="200" alt="编辑器全屏设置"><br><sub><b>编辑器</b><br>全屏与方向</sub></td>
    <td align="center" valign="top" width="25%"><img src="../assets/screenshots/08-editor-floating.jpg" width="200" alt="编辑器悬浮窗设置"><br><sub><b>编辑器</b><br>悬浮窗</sub></td>
  </tr>
  <tr>
    <td align="center" valign="top" width="25%"><img src="../assets/screenshots/09-editor-toggles.jpg" width="200" alt="编辑器功能开关"><br><sub><b>编辑器</b><br>启动屏、音乐、翻译等</sub></td>
    <td align="center" valign="top" width="25%"><img src="../assets/screenshots/10-editor-more.jpg" width="200" alt="编辑器插件与广告拦截开关"><br><sub><b>编辑器</b><br>插件、广告拦截等</sub></td>
    <td align="center" valign="top" width="25%"><img src="../assets/screenshots/11-editor-advanced.jpg" width="200" alt="编辑器高级与导出设置"><br><sub><b>编辑器</b><br>高级与导出设置</sub></td>
    <td align="center" valign="top" width="25%"><img src="../assets/screenshots/12-agent.jpg" width="200" alt="Agent 界面与建议卡片"><br><sub><b>Agent</b><br>描述需求,AI 来构建</sub></td>
  </tr>
  <tr>
    <td align="center" valign="top" width="25%"><img src="../assets/screenshots/13-agent-chat.jpg" width="200" alt="用 Agent 创建全屏 OpenAI 应用的示例对话"><br><sub><b>Agent</b><br>应用构建示例对话</sub></td>
    <td align="center" valign="top" width="25%"><img src="../assets/screenshots/14-build-environment.jpg" width="200" alt="本地构建环境"><br><sub><b>构建环境</b><br>Node、npm 与本地工具链</sub></td>
    <td align="center" valign="top" width="25%"><img src="../assets/screenshots/15-plugins.jpg" width="200" alt="插件列表"><br><sub><b>插件</b><br>内置模块与模块市场</sub></td>
    <td align="center" valign="top" width="25%"><img src="../assets/screenshots/16-about.jpg" width="200" alt="关于页"><br><sub><b>关于</b><br>版本与帮助反馈</sub></td>
  </tr>
</table>

---

## WebToApp 有什么不同

- **在手机上完成构建。** 导入项目后可以直接预览、配置权限、签名和安装。构建过程无需远程服务器。
- **把运行时带进 APK。** 需要在设备上运行服务的项目可使用 Node.js、PHP、Python、Go 或 WordPress。所需组件按需下载。
- **按项目配置浏览器。** 为不同站点选择内核、DNS、代理、广告过滤和插件。支持用户脚本和兼容的 Chrome MV3 扩展。
- **按用途选择产物。** [构建 APK](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/build-apk) 用于安装，[导出源码](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/export-apk) 用于继续开发或恢复单个项目，[数据备份](https://shiaho777.github.io/web-to-app/zh/guide/more-features/data-backup) 用于迁移工作区。

---

## 能力速览

一眼看清里面有什么。每项都对应下方完整能力地图。

| 方向 | 亮点 |
| --- | --- |
| **构建目标** | Web · HTML · 前端 · WordPress · Node.js · PHP · Python · Go · 图片 · 视频 · 图库 · 多网站 |
| **浏览器引擎** | 默认系统 WebView;可选 GeckoView(Firefox)运行时 |
| **网络与反审查** | DoH(7 个服务商)、TLS 指纹伪装 + MITM 桥、ECH、静态/PAC/SOCKS5 代理、CORS 绕过 |
| **隐私与加固** | 50+ 维浏览器指纹伪装、资源加密(AES-256-GCM)、反调试、激活码门控 |
| **本地运行时** | 原生 Node.js 18.20、PHP 8.4 + Composer 2.10、Python 3.14、官方 Go 1.26.10、WordPress 7.x over SQLite |
| **扩展能力** | 内置模块、`GM_*` 油猴脚本、MV3 Chrome 扩展、Chrome 网上应用店实时搜索 |
| **APK/AAB 产物** | 设备端 V1/V2/V3 签名、Google Play AAB 导出(自动改写 targetSdk)、密钥库管理 |
| **Agent** | 通过最多 60 个工具全面操控应用:生成、构建、导出、端口/引擎/运行时管理、应用克隆、广告拦截、配置模板等;429/5xx 自动重试,提供商限流时换到下一把已保存的密钥 |
| **宿主语言** | **10 种界面语言** —— 中文 · English · العربية · Português · Español · Français · Deutsch · Русский · 日本語 · 한국어(阿语 RTL) |

---

## 能打包什么

| 输入 | 输出 | 适合场景 |
| --- | --- | --- |
| 网站 URL | 基于 WebView 的 APK | 官网、工具、后台、文档、内部系统 |
| HTML / 静态前端 | 本地文件或 localhost APK | React、Vue、Vite、静态构建。普通页面可以不申请网络权限 |
| Node.js / PHP / Python / Go | 带设备端本地服务的 APK | 小型服务端应用、管理工具、演示、原型 |
| WordPress | 本地 PHP + SQLite 承载的 APK | 便携站点、主题/插件演示、本地内容包 |
| 网页选区、HTML 或图片 | [桌面小组件](../../docs/zh/guide/app-types/widget.md) | 桌面数据看板和照片卡片，无需额外安装 APK |
| 图片 / 视频 / 图库 | 媒体型 APK | 相册、课程材料、作品集、离线浏览 |
| 多个网站 | 标签/卡片/信息流/抽屉布局 APK | 导航合集、门户、应用集合 |
| 已安装 APK | 重命名克隆或桌面快捷方式伪装 | 图标/名称/包名实验、APK 重打包研究 |

使用 Node.js、PHP、Python、Go 和 WordPress 前请打开 **关于 → 高级功能**。媒体画廊默认支持单项播放和相册。

---

## 3.1.5 新功能

- 在「我的应用」使用[全局搜索](https://shiaho777.github.io/web-to-app/zh/guide/main-screen/search)，直达设置、查找插件或创建项目。
- 构建[轻入口 APK](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/build-apk)，直接在 WebToApp 中打开已保存的项目。也可以把网页截图、HTML 或照片做成[桌面小组件](https://shiaho777.github.io/web-to-app/zh/guide/app-types/widget)。
- [网页应用](https://shiaho777.github.io/web-to-app/zh/guide/app-types/web)可以通过 Custom Tabs 或 TWA 打开网站。内嵌网页可以按需开启[登录填充](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/special-settings)或添加[虚拟控制器](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/virtual-controller)。

## 快速上手

1. 从 [GitHub Releases](https://github.com/shiaho777/web-to-app/releases) 下载构建器，安装到 Android 7.0（API 24）或更高版本的设备。
2. 在「我的应用」点**创建应用 → 网页**，填写应用名称和网站地址，点**保存**。
3. 点项目卡片预览。需要调整时，点卡片上的 **⋮ → 编辑**，用「搜索设置」定位选项。
4. 点卡片上的 **⋮ → 构建 APK → 构建**。完成后点**安装**，在独立应用中验证效果。

[快速开始](https://shiaho777.github.io/web-to-app/zh/guide/getting-started) · [选择应用类型](https://shiaho777.github.io/web-to-app/zh/guide/app-types/) · [调整构建器外观](https://shiaho777.github.io/web-to-app/zh/guide/main-screen/dark-light) · [导出 AAB](https://shiaho777.github.io/web-to-app/zh/guide/more-features/google-play)

---

## 完整能力地图

WebToApp 的开关非常多。下面按使用场景分组,并用可折叠区段保持页面顶部清爽可读。

<details>
<summary><b>🌐 浏览器引擎与网络</b></summary>

- **双引擎** —— 默认系统 WebView,可选 GeckoView(Firefox)运行时(首次使用时下载)。
- **内核风味伪装** —— 对外表现为 Chrome、Edge、Samsung Internet、Firefox 或 Safari 风格,但真实引擎不变。
- **桌面模式**、自定义 User-Agent,以及 document-start / end / idle 三种时机的 JS/CSS 注入。
- **[页面缩放](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/advanced-settings)**。为每个应用选择预设比例，或在 25% 到 500% 之间输入自定义值，最多保留两位小数，例如 99.99%。
- **网页导航** —— 启动时恢复上次页面和滚动位置，也可让点击的仪表盘链接在系统浏览器中打开。
- **Android TV** —— 导出网页类项目时可开启「兼容 Android TV」，让手机和电视安装同一个 APK。在电视上可用遥控器方向键移动光标，也可用遥控器切换站点。[构建 APK](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/build-apk)
- **公开原生首屏** —— 网页和多站点 APK 可在浏览器加载在线页面时先显示打包的首屏内容。见 [APK 导出指南](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/apk-export#公开原生首屏)。
- **弹窗处理** —— 当前窗口、外部浏览器、弹窗窗口或直接拦截。脚本打开的窗口保持为真正的子窗口,弹窗登录可以把结果交给 `window.opener`。
- **代理** —— 静态 HTTP/HTTPS/SOCKS5、PAC、身份验证、绕过规则和本地 HTTP-to-SOCKS 桥。
- **DNS-over-HTTPS** —— Cloudflare、Google、AdGuard、NextDNS、CleanBrowsing、Quad9、Mullvad,以及自定义 endpoint;支持 strict / automatic 模式。
- **ECH(Encrypted Client Hello)** —— 在**两种引擎**上加密 TLS 握手中的 SNI:GeckoView 经 TRR + 自身 ECH 配置;系统 WebView 经本地 MITM 桥的 Chromium 上行链路(首次使用自动下载组件,导出的 APK 内置)。开关启用时自动联动 DoH;与 SOCKS 上游代理互斥。
- **TLS 指纹伪装** —— 模拟 Chrome 131 / Firefox 133 / Safari 18 的 JA3 指纹(或自定义密码套件),经本地 TLS-MITM 桥接,让发出的 ClientHello 与真实浏览器一致。
- **CORS 绕过** —— 默认开启,让受限静态 SPA 能调用原本被 CORS 拦截的外部 API;同源请求不会被误拦,仅需 CORS/内网桥接时可用轻量 `PrivateNetworkNativeBridgeAdapter`,不必挂完整 Native Bridge。
- **回退链** —— 主目标不可达时自动回退到镜像 URL。
- **PWA** 离线缓存策略、自定义错误页、每应用 hosts 覆写和支付协议处理。
- **兼容开关** —— blob 下载拦截、滚动记忆、图片修复、剪贴板 / 方向 / 通知 polyfill、内网桥接和 Native Bridge 能力门控。文件夹能力让页面记住一个选定目录,并在其中读写文件。
- **下载位置** —— 系统 Downloads、应用私有目录、用户用 SAF 自选文件夹,或每次下载弹出系统保存对话框,整条打包透传链已接通。

</details>

<details>
<summary><b>🛡️ 隐私、指纹防御与加固</b></summary>

- **跨 50+ 维的浏览器指纹伪装** —— User-Agent、WebGL、Canvas、AudioContext、ClientRects、时区、语言、内存、媒体设备、WebRTC、字体、电池、权限、性能、存储、通知、CSS media、iframe 传播和错误栈清理。
- **hosts 规则广告拦截**和基于 MutationObserver 的元素过滤。内置 EasyList、uBlock Origin、AdGuard、AdAway 和多种语言过滤源。可按应用选择内置列表和自定义订阅，并将规则打包进 APK。
- **资源加密**(PBKDF2 + AES-256-GCM)覆盖打包进去的配置、HTML、媒体和 BGM;可设置自定义加密密码,比默认的包名/证书派生密钥更能抵御逆向提取。
- **运行时加固**(开启加密后可用)—— 反调试、反 Frida、DEX 篡改检测;威胁响应可选只记录、静默退出或随机崩溃。
- **WebView/内容隔离**覆盖存储、WebRTC、Canvas、Audio、WebGL、字体、请求头和 IP 暴露面。
- **激活码门控** —— 本地验证,或接入你自己的 HTTPS 接口并用 EC P-256 验签。接口契约见 [remote activation 文档](remote-activation.md)。

</details>

<details>
<summary><b>📦 设备端服务器运行时(fork + exec)</b></summary>

- **Node.js**(18.20.x)跑在独立 `:nodejs` OS 进程中,底层由原生 `node_launcher` 加载 `libnode.so`;支持自定义原生 `.node` 扩展。
- **PHP 8.4.16** 首次使用时下载 [Android arm64 运行时 wta2](https://github.com/shiaho777/web-to-app-runtimes/releases/tag/php-8.4.16-android-arm64-wta2)。支持内置 Web 服务器、原生文件上传、Composer 2.10.x 和自定义原生扩展（`zend_extension`、`.so`）。发行页提供配套源码和重建说明。
- **Python 3.14** —— Flask、Django、FastAPI/uvicorn、Tornado、内置 HTTP server;pip 依赖解析到 `.pypackages`,支持自定义原生扩展;二进制名按版本生成,后续升级不必硬编码路径。
- **Go 1.26** —— 官方 Linux arm64 工具链(`.tar.gz` 来自 `dl.google.com`,国内走 USTC 镜像),设备端 `go build` / `go mod` / `go run`、`vendor/` 离线构建、静态文件服务和原生 `go_exec_loader` 包装层;DNS 与 CA 信任走与 PHP 相同的本机 JVM 桥接。
- **WordPress 7.x** 跑在本地 PHP 之上,用 `sqlite-database-integration` 接 SQLite,支持主题和插件导入。
- **本地构建环境** 页面管理 Node、PHP、Python 的工具链和依赖。
- **Port Manager** 通过广播 receiver 协调不同生成应用之间的运行时端口。
- **本地 DNS 桥接代理**(运行在 Android JVM 的 HTTP CONNECT)在 musl/打包二进制无法访问系统 DNS 时,为运行时提供可用的 DNS 解析和出站 HTTP。

</details>

<details>
<summary><b>🧩 扩展与自动化</b></summary>

- **内置模块** —— 视频下载(YouTube / B 站 / 抖音 / 小红书提取器)、带 YouTube 净化(跳过广告、最高画质、后台播放、SponsorBlock)的视频增强、网页分析、页内查找、暗色模式、隐私工具、内容增强、元素拦截、网址切换和 YouTube 启动器。名称和说明跟随宿主语言。
- **悬浮插件手柄** —— 只启用一个插件时直接打开它。启用多个时从手柄扇形展开。
- **油猴脚本** —— Greasemonkey/Tampermonkey 风格的 `.user.js`,配套 `GM_*` 桥接(存储、请求、样式、菜单命令)和按授权开放的 Promise 风格 `GM.*` API。查看代码会打开内置编辑器,包括以文件保存的脚本。
- **MV3 Chrome 扩展运行时**,支持 manifest 内容脚本在 isolated 或 main world 注入,并提供覆盖 runtime、storage、tabs、scripting 和 declarative network request 解析的 `chrome.*` polyfill。
- **应用内 Chrome 网上应用店搜索** —— 按关键词浏览并安装浏览器扩展(也可粘贴商店链接 / 扩展 ID),离线时回退到手动导入。
- **分享码**(`WTA1:` gzip + Base64)和 ZXing 二维码传播。
- **Agent** —— 工具调用型助手,内置最多 60 个工具覆盖应用全部功能:创建/编辑/构建/导出应用、管理端口与浏览器引擎、安装/清理运行时、广告拦截 hosts 规则、通用配置模板(含 JSON 导出和导入)、使用统计、应用克隆、批量导入、Play 合规检查、模块开发。计划模式等待用户确认;对 429/5xx 自动退避重试。

</details>

<details>
<summary><b>📱 应用体验</b></summary>

- **启动屏** —— 图片或视频,支持跳过、视频裁剪区间和固定方向。
- **背景音乐** —— 播放列表 + LRC 同步歌词、歌词动画、自定义字体/颜色/描边/阴影、在线音乐搜索,以及可拖动的悬浮播放器和通知栏播放器。
- **工具栏、状态栏(亮色/暗色)、导航栏、悬浮窗模式和长按菜单样式。** 浏览器工具栏是一个主开关(默认关闭),可逐项控制标题/URL/后退/前进/刷新按钮,并带原生 **页内查找** 底栏(工具栏查找按钮)和 **控制台** 面板,便于在设备上调试。状态栏颜色可跟随主题、自定义色、全透明,或 **PAGE_TOP**(采样页面顶部像素,让系统栏跟内容同色)。
- **下载位置模式** —— 系统 Downloads、应用私有目录、用户用 SAF 自选文件夹,或每次下载弹出系统保存对话框。
- **公告模板**,可在启动、定时或无网络时触发。
- **宿主应用语言** —— 整个打包器界面可在 10 种语言间切换(中文 / English / العربية / Português / Español / Français / Deutsch / Русский / 日本語 / 한국어);阿拉伯语完整 RTL。
- **页内翻译覆盖层** —— 20 种目标语言,支持 Google、MyMemory、LibreTranslate、Lingva 引擎,并在引擎间自动故障转移(给*生成应用内容*做页内翻译,与宿主 UI 语言是两套能力)。
- **打印桥接** —— 拦截 `window.print()` 和 blob/data-URL 的 PDF,交给 Android 打印框架 / 导出 PDF(onPageStarted 会再注入一次,避免晚导航丢 hook)。
- **媒体会话桥接** —— 把网页媒体接入系统媒体通知和锁屏控制,支持蓝牙耳机和 Android Auto。
- **通知** —— Web Notification polyfill、定时与持久化通知(含进度更新)、URL 轮询前台服务、深链、开机自启、定时启动和后台运行服务。
- **每个 APK 的使用统计**、Vico 图表和 URL 健康监测。

</details>

<details>
<summary><b>🔧 APK / AAB 导出与签名</b></summary>

- **自定义包名**、`versionName`、`versionCode`、图标、名称、架构目标和导出格式。透明图标默认使用白色自适应底板,也可以选纯色,或选透明让底板空着。不透明图标沿用边缘颜色。
- **SDK 级别** —— 可以把 minSdk 提高到 23 以上,并把 targetSdk 固定为 28、31、33、34、35 或 36。服务端运行时类型仍固定 28。Play AAB 导出仍会把 targetSdk 改写到 36。
- **按生成 APK 的实际勾选注入权限** —— 第三方应用从 API 23 到 Android 17 可以声明的权限,一行一个。未使用的权限会从模板 manifest 中裁掉。
- **前台服务类型** —— 生成的 APK 只在对应服务还在时才声明该类型。媒体会话关闭时不带媒体播放类型。`DATA_SYNC` 只留在宿主上。
- **一键 AAB 导出** —— 按需自动构建 APK,转换成可直接上架的签名 AAB(自动把 `targetSdk` 改写到 Play 要求的级别,目前为 36,并在本地生成 protobuf 元数据);支持中途取消。除服务端运行时应用类型和开启资源加密的构建外全部可用 —— 见[哪些应用可以上架](https://shiaho777.github.io/web-to-app/zh/guide/more-features/google-play)。
- **密钥库管理** —— 创建、导入、导出、删除和证书指纹查看;支持 PKCS12/PFX/JKS/BKS 导入,包括 Android Studio upload key 那种 store 密码和 key 密码不同的情况。
- **签名方案** —— V1、V2、V3 独立控制,可对旧证书兼容性自动回退;自定义 V1 签名文件名,对应 `META-INF/<name>.SF` / `.RSA`。
- **性能选项** —— 图片压缩、WebP 转换、代码压缩、懒加载、DNS 预取、preload 提示。
- **构建历史**可搜索之前的 APK、查看失败报告和分析安装包大小。同版本重建也会保留上一次成功的产物。
- **批量管理项目**。按类型和已启用的功能筛选应用，跨分类多选后移动、备份或删除。创建副本可用新包名单独安装。
- **[选择性恢复](https://shiaho777.github.io/web-to-app/zh/guide/more-features/data-backup)**。导入前检查重复项，只恢复选中的项目，或用完整备份迁移工作区。

</details>

<details>
<summary><b>🗂 文件管理与项目工具</b></summary>

- **文件管理** —— 一个界面统一查看、分享、安装、打开和清空构建产物(APK 构建、AAB 导出、应用克隆、构建日志)和用户文件目录,并提供只读的构建日志查看器。
- **导出源码** —— 可以在 Android Studio 里打开的 Gradle 工程:清单、WebView Activity、配置和本地文件。这个 zip 同时也是单应用备份:重装后在「数据备份 → 导入数据」里选择它即可恢复该项目(含服务器运行时源码)。密钥库、`node_modules`、`.git` 和完整的 shell 运行时不会打进去。
- **网站爬虫**用于生成离线包 —— HTML、CSS、JS、图片、字体、`url()`、`srcset`、`@import`、路径重写、同域限制、深度限制和体积限制;并行流式 worker 池,进度回调回到主线程。
- **多网站应用** —— 底部标签、跟手滑动的顶部标签、卡片(1–4 列和高度滑杆)、信息流、抽屉(1–3 列)、站点顺序、启动时打开的标签,以及每站点独立图标/主题色/提取选择器/刷新间隔和共享 JS/CSS。
- **图库应用** —— 媒体分类、网格/列表/时间线视图、随机/单循、排序、缩略图条、浮层、视频自动下一个和播放记忆。
- **应用修改器** —— 桌面快捷方式伪装,或真正的二进制克隆、manifest/资源修补和重签名。

</details>

<details>
<summary><b>🔬 专项工具与研究功能</b></summary>

- **设备伪装**属于技术演示能力,必须在用户知情同意下使用。

</details>

---

## Agent

WebToApp 内置了一个 AI Agent(从 **⋮ → Agent** 打开),可以通过自然语言对话操控整个应用。你只需描述想做什么,Agent 就会通过工具调用循环在设备端执行,后端模型由你在 AI 设置中配置的任意受支持接口提供——Chat Completions、Anthropic Messages、OpenAI Responses 三种 API 格式,以及 Google Gemini 与 Ollama / LM Studio / VLLM 本地模型。

**工作原理:**

1. 你发送消息(也可附带图片作为视觉上下文)。
2. LLM 推理后发出 `tool_calls`。
3. Agent 在设备端执行每个工具 —— 只读工具直接运行;写入工具会先弹出权限确认对话框。
4. 结果回传给 LLM,LLM 继续执行直到任务完成或向你提出澄清问题。

**最多 60 个内置工具,按功能域分组(55 个基础 + 2 个计划模式 + 3 个图像;图像工具仅在配置了图像模型时加载):**

| 功能域 | 示例 |
| --- | --- |
| 文件 | 读取、写入、编辑、删除、列出、glob、grep 项目文件 |
| 应用 | 列出、查看、创建、更新应用配置 |
| 配置模板 | 列出、保存、套用、删除、导出和导入通用配置 JSON |
| 应用生命周期 | 构建 APK/AAB、导出、分享、创建快捷方式、复制、删除、移动分类 |
| 端口与引擎 | 扫描/终止端口,查看/切换/删除浏览器引擎(WebView、GeckoView) |
| 运行时 | Node.js、PHP、Python、Go、WordPress、本地构建环境的状态查看、安装和缓存清理 |
| 广告拦截 | 规则数量统计,导入/删除/启用/停用 hosts 订阅 |
| [统计与健康](https://shiaho777.github.io/web-to-app/zh/guide/more-features/usage-stats) | 查看应用用量、多站点应用中各网站的响应时间、可用率和检测失败原因 |
| 应用修改器 | 列出已安装应用、克隆/换壳、批量导入、导出模板 |
| 构建环境与合规 | 初始化 Linux 构建环境、安装组件、Google Play 合规检查 |
| 模块 | 列出、创建、更新扩展模块 |
| 交互 | 向用户提问(多选)、计划模式(提议→批准→执行)、待办跟踪 |

---

## 插件市场

WebToApp 有一个由 GitHub 驱动的插件市场,用来分发社区贡献的 HTML/CSS/JS 插件。目录本质上就是这个仓库里的文件,所以贡献流程就是普通 PR。

```
modules/
├── registry.json        # App 读取的目录
├── submissions.json     # CI 生成的 PR / 贡献者元数据
├── README.md            # 贡献者指南
└── <插件文件夹>/         # 每个插件(plugin.json + main.js + …)
```

App 会同时拉取 `registry.json` 和 `submissions.json`,只展示两边都存在的插件,保证应用内市场和已经合并的 PR 对齐。submissions 文件还会记录每个插件的全部贡献者,因此应用内会以叠加头像的形式展示所有参与过该插件的人,并按贡献插件数排出贡献者榜单。目录文件和插件图标会优先走全球镜像加速,raw.githubusercontent.com 和 jsDelivr 作为自动回退,因此商店在全球(含中国大陆)都能快速加载。

- 用户打开 **插件** 页面,点击右上角商店图标即可安装。
- 贡献者在 `modules/` 下添加文件夹,更新 `registry.json`,然后提交 PR。
- 客户端默认缓存 1 小时,插件合并后不需要发新版 App。

这里保留的是模块市场的高层说明;真正的投稿规则、字段 schema、审核 Checklist 和 CI 校验细节统一写在 [`modules/README.md`](../../modules/README.md)。

社区市场只承载 JS/CSS 扩展模块。**浏览器扩展(MV3)**不再是社区目录 —— **浏览器扩展** Tab 直接实时搜索 Chrome 网上应用店:输入关键词、浏览结果、通过现有的 CRX 下载链路按需安装。如果实时搜索不可达,也可以粘贴商店链接或 32 位扩展 ID 直接安装。实时搜索需要能访问 Google 的网络。

## 文档站点

官方文档站点发布在 **[shiaho777.github.io/web-to-app](https://shiaho777.github.io/web-to-app/)**,中英双语:

| 板块 | 地址 | 内容 |
| --- | --- | --- |
| 使用指南 | [/zh/guide/introduction](https://shiaho777.github.io/web-to-app/zh/guide/introduction) | 快速上手、主界面、应用类型、单应用操作与通用配置、FAQ |
| 开发者文档 | [/zh/developer/](https://shiaho777.github.io/web-to-app/zh/developer/) | 架构、导出管线、shell 同步、配置漂移、i18n、常见开发任务 |
| 扩展开发 | [/zh/extensions/](https://shiaho777.github.io/web-to-app/zh/extensions/) | JS/CSS 模块、油猴脚本、Chrome MV3、API 参考、发布流程 |
| English | [/](https://shiaho777.github.io/web-to-app/) | 上述全部页面的英文原版 |
| 隐私政策 | [/zh/privacy](https://shiaho777.github.io/web-to-app/zh/privacy) | 构建器本身的隐私政策。用它打包出去的应用需要自己的政策 |

## 仓库目录

| 目录 | 内容 |
| --- | --- |
| [`app/`](../../app/) | Android 构建器，包含编辑器、预览和导出。可从[源码导航](../../app/README.md)入手。 |
| [`shell/`](../../shell/) | 生成应用使用的运行时模板 |
| [`modules/`](../../modules/) | 插件目录和投稿指南 |
| [`sample-bundles/`](../../sample-bundles/) | 按需下载的样例依赖包 |
| [`examples/`](../../examples/) | [远程激活服务示例](../../examples/remote-activation-worker/)和协议测试 |
| [`docs/`](../../docs/) | 中英文文档站源码 |
| [`scripts/`](../../scripts/) | 构建工具、本地检查和设备测试 |
| [`gradle/`](../../gradle/) | Gradle Wrapper 和依赖仓库配置 |
| [`fastlane/`](../../fastlane/) | 各语言的商店介绍和更新日志 |
| [`metadata/`](../../metadata/) | [F-Droid 构建配置](../../metadata/com.webtoapp.yml) |
| [`.github/`](../../.github/) | [贡献指南](../../.github/CONTRIBUTING.md)、[安全政策](../../.github/SECURITY.md)和[自动化工作流](../../.github/workflows/) |

## 架构说明

共享运行时代码在 `app/` 中维护。构建时 Gradle 将所需源码同步到 `shell/` 并生成模板。手机端导出时，`ApkBuilder` 把项目配置和资源写入模板，修改清单和资源表，再为 APK 签名。[克隆支持库](../../app/clone-host/)仅供构建器使用，其 DEX 资源生成任务已停用。

面向更多平台的 Flutter 重构仍在开发中。

| 产物 | Android 版本与限制 |
| --- | --- |
| WebToApp 构建器 | 最低 API 24，目标 API 36 |
| 常规导出 APK | 默认最低 API 23，目标 API 35，可按项目调整 |
| Node.js、PHP、Python、Go、WordPress APK | 目标 API 固定为 28，以便执行打包的运行时。这些类型仅支持 APK 分发。 |
| Google Play AAB | 导出时将目标 API 改为 36。支持范围见 [Google Play 指南](https://shiaho777.github.io/web-to-app/zh/guide/more-features/google-play)。 |

## 技术栈

- **界面与数据**。Kotlin、Jetpack Compose、Material 3、Koin、Room、DataStore。参见[编辑器卡片与设置搜索](../../docs/zh/developer/editor-ui.md)。
- **浏览与运行时**。系统 WebView、可选 GeckoView、OkHttp、JNI 和原生 C++。
- **打包与验证**。Gson、apksig、Bouncy Castle、Protobuf 和 Robolectric。

具体依赖和版本见 [app/build.gradle.kts](../../app/build.gradle.kts) 和 [shell/build.gradle.kts](../../shell/build.gradle.kts)。

## 从源码构建

使用 JDK 17 和仓库自带的 Gradle wrapper。Android SDK、NDK 和 CMake 环境要求见[贡献指南](../CONTRIBUTING.md#贡献-webtoapp中文)。

本地开发没有发行签名时，可使用下方的测试签名选项。请勿分发使用调试签名的构建产物。

```bash
git clone https://github.com/shiaho777/web-to-app.git
cd web-to-app
./gradlew -PallowDebugSignedRelease=true :app:assembleStandardDebug
```

项目有两个分发 flavor,共享全部代码与构建规则:

| Flavor | `applicationId` | 用途 |
| --- | --- | --- |
| `standard` | `com.webtoapp` | GitHub / 侧载发布 |
| `gplay` | `shiaho.webtoapp` | Google Play(`com.webtoapp` 已被他方注册) |

```bash
./gradlew assembleStandardRelease
./gradlew bundleGplayRelease
./gradlew :app:assembleStandardRelease -Pfdroid=true
```

GitHub/Play 的签名 release 通过 `local.properties` 和 `app/build.gradle.kts` 配置。F-Droid 变体保持未签名。见 [F-Droid](https://shiaho777.github.io/web-to-app/zh/developer/fdroid)。

## 参与贡献

| 路径 | 内容 | 指南 |
| --- | --- | --- |
| `modules/` | 给应用内市场提交一个社区模块 | [modules/README.md](../../modules/README.md) |
| Issues | 报告 Bug 或申请功能 | [GitHub Issues](https://github.com/shiaho777/web-to-app/issues) |
| 代码 | 修 Bug 或在 Android 客户端做新功能 | [CONTRIBUTING.md](../CONTRIBUTING.md) |
| `AGENTS.md` | 面向 AI 编码助手与深度贡献者的权威指南(架构连线、shell 同步、导出流水线、配置漂移、打包约束) | [AGENTS.md](../../AGENTS.md) |

## 联系方式

开发者:**shiaho**。

| 平台 | 链接 |
| --- | --- |
| GitHub | [github.com/shiaho777/web-to-app](https://github.com/shiaho777/web-to-app) |
| Telegram | [t.me/webtoapp777](https://t.me/webtoapp777) |
| X (Twitter) | [@shiaho777](https://x.com/shiaho777) |
| Bilibili | [b23.tv/8mGDo2N](https://b23.tv/8mGDo2N) |
| QQ 群 | 1041130206 |

## 开源项目致谢

感谢以下开源项目的维护者和贡献者，WebToApp 的许多功能都建立在你们的工作之上。

- [AndroidX 与 Jetpack Compose](https://developer.android.com/jetpack)、[Material Components](https://github.com/material-components/material-components-android) 为编辑器和应用界面提供基础组件。
- [Chromium](https://www.chromium.org/)、[GeckoView](https://mozilla.github.io/geckoview/) 和 [OkHttp](https://square.github.io/okhttp/) 提供网页浏览和网络访问能力。
- 借助 [Node.js Mobile](https://github.com/nodejs-mobile/nodejs-mobile)、[PHP](https://www.php.net/)、[Python](https://www.python.org/)、[Go](https://go.dev/)、[WordPress](https://wordpress.org/)、[Godot](https://godotengine.org/) 和 [esbuild](https://esbuild.github.io/)，用户可以在 Android 上构建和运行多种项目。
- [React](https://react.dev/) 和 [Vue](https://vuejs.org/) 用于前端示例项目。

可查阅[第三方许可清单](../../app/src/main/assets/legal/third_party_licenses.json)，或在宿主中打开 **关于 → 隐私与许可 → 第三方许可**。实际包含的组件取决于构建版本和导出选项，各第三方组件沿用各自的许可证。

## 许可证

[The Unlicense](../../LICENSE)。

---

<div align="center">

**开源 · 为 Android 高阶用户打造 · Star 一下支持项目**

</div>
