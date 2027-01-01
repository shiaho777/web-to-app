---
outline: [2, 3]
---

# 常见问题

第一次使用可以先看[快速开始](/zh/guide/getting-started)。已经遇到问题？可以直接查看[故障排除](#故障排除)或[数据与帮助](#数据与帮助)。

## 先按现象定位

| 看到什么 | 先试这一步 |
| --- | --- |
| 网址能打开，断网后白屏 | 在线项目仍访问原站。试用[离线包](/zh/guide/app-types/offline-pack)或下载[离线清单](/zh/guide/offline-checklist)对照 |
| 导入后只有文字，样式丢了 | 检查 `index.html` 同级的样式文件及相对路径，见[前端目录示例](/zh/guide/app-types/frontend) |
| 预览已更新，桌面还是旧内容 | 核对[新包的版本码和安装步骤](/zh/guide/update-app) |
| 只有「编辑」，找不到核心配置 | 网页项目共用一个编辑器，见[配置入口](/zh/guide/config/) |
| 只能生成 APK，没有电脑选项 | 核对[受支持的项目、入口和依赖](/zh/guide/app-actions/export-desktop) |
| 导入备份时可导入数量为零 | 查看[导入预览里的重复项](/zh/guide/more-features/data-backup)，不要先删除原项目 |

## 基础

### 能在手机上打包电脑应用吗？

可以。打开 **构建应用 → 桌面应用**，导出 Windows x64、macOS ARM64 或 Linux x64 归档。首次获取模板需要联网。macOS 导出需要 ARM64 安卓设备。详见[导出步骤和运行要求](/zh/guide/app-actions/export-desktop)。

### WebToApp 免费吗？

是的。WebToApp 以 [The Unlicense](https://github.com/shiaho777/web-to-app/blob/main/LICENSE) 开源。

### 需要什么 Android 版本？

安装 WebToApp 需要 **Android 7.0（API 24）或更高版本**。常规独立 APK 默认最低支持 Android 6.0（API 23），项目可以提高最低版本。

### 已经装了 GitHub 版，能换到 Google Play 版吗？

可以。[Google Play 版](https://play.google.com/store/apps/details?id=shiaho.webtoapp)（`shiaho.webtoapp`）和 [GitHub 版](https://github.com/shiaho777/web-to-app/releases)（`com.webtoapp`）可以同时安装。要迁移项目，先在 GitHub 版[导出备份](/zh/guide/more-features/data-backup)，再到 Google Play 版导入。确认项目能正常打开后，再决定是否卸载旧版。

### 构建应用需要电脑吗？

不需要。预览、构建 APK、签名和导出 AAB 都可以在手机上完成。首次使用某些功能时，需要联网下载浏览器内核或运行时。

### 打包之后能离线使用吗？

取决于内容来源。[网页](/zh/guide/app-types/web)会打开原网站。[离线包](/zh/guide/app-types/offline-pack)可以保存抓取到的页面和资源。如果已有文件，用 [HTML](/zh/guide/app-types/html) 把它们一起打包。安装后断网测试，尤其要检查登录、搜索和图片加载。

### 能创建哪些应用类型？

默认能看到网页、多站点、离线包、HTML、前端、媒体画廊和桌面小组件。打开[关于 → 高级功能](/zh/guide/more-features/about)后，还能创建 PHP、WordPress、Node.js、Python 和 Go 项目。图片和视频都从「媒体画廊」进入。[按内容选择类型](/zh/guide/app-types/)

![在「关于」里打开高级功能](screenshots/advanced.jpg "mark:10,387,338,79")
![开启高级功能后的服务端项目列表](screenshots/servers.jpg "mark:184,309,161,44")

## 创建与编辑

### 编辑核心配置和编辑通用配置有什么区别？

- [编辑核心配置](/zh/guide/app-actions/edit-core-config)用来更换项目文件、选择入口或修改服务启动方式。
- [编辑通用配置](/zh/guide/app-actions/edit-common-config/)用来改图标、工具栏、网络、权限和导出选项。

网页项目只有一个 **编辑** 入口。修改网址和外观都在这里。

### 预览和导出有什么区别？

点项目卡片是在 WebToApp 中预览。独立 APK 使用构建时的配置，修改后要重新构建并安装。轻入口 APK 依赖 WebToApp，重新打开就能读取已保存的项目设置。详见[构建 APK](/zh/guide/app-actions/build-apk)。

## 构建与导出

### 为什么有时构建很快，有时要完整重建？

构建器会比较项目内容和上次的构建记录，自动选择重建方式。

- `FULL` 从模板完整重建。开启资源加密后每次都用这种方式。
- `CONTENT_OVERLAY` 适用于只改了项目内容的情况。
- `REUSE_UNSIGNED` 复用上次的未签名 APK 并重新签名。

见[构建 APK](/zh/guide/app-actions/build-apk)。

### APK 导出和 AAB 导出有什么区别？

要在手机上安装，请用[构建 APK](/zh/guide/app-actions/build-apk)。要提交 Google Play，请从顶栏 **工具箱 → [Google Play](/zh/guide/more-features/google-play)** 导出 AAB。

### 为什么看不到「导出 AAB」？

先查看 Google Play 页的检查结果。Node.js、PHP、Python、Go 和 WordPress 项目只能分发 APK。其他项目若使用了签名绑定加密，请把「密钥来源」改为 **内置密钥（商店安全）**，或关闭资源加密。[查看导出步骤](/zh/guide/more-features/google-play)

### 生成的应用使用什么 targetSdk？

常规 APK 默认使用 `targetSdk` 35，在 [APK 导出配置](/zh/guide/app-actions/edit-common-config/apk-export)里可选 28、31、33、34、35 或 36。服务端项目固定为 28。最低版本 `minSdk` 默认是 23，可以提高，但不能超过目标版本。导出 AAB 时目标版本会设为 36。

### 如何用自己的密钥签名？

在 [APK 导出配置](/zh/guide/app-actions/edit-common-config/apk-export)中创建或导入密钥库（PKCS12、PFX、JKS 或 BKS），再选择签名方案（V1、V2、V3）。更新已安装的应用时，请沿用原包名和签名密钥。

### 构建产物存在哪里？

在「我的应用」打开 **工具箱 → [文件管理](/zh/guide/more-features/file-manager)**，可以找到 APK、AAB、克隆应用和构建日志。

### 已经导出的应用怎么用上下载修复？

把 WebToApp 更新到 2.9.5 或更高版本，重新构建原项目，再用相同的包名和签名密钥覆盖安装。导出的 APK 内置处理网页下载的运行时。较大的 HTTPS 文件在服务器支持字节范围请求且文件版本可校验时，可以使用多条连接下载。

### 已导出的 APK 如何用上 2.9.7 的启动和恢复改进？

将构建器更新到 2.9.7 或更高版本，重新构建原项目，再用相同包名和签名密钥覆盖安装。如果旧 APK 的版本号更高，请提高新导出 APK 的 `versionCode`。网页和多站点项目还可以选择导入[公开原生首屏](/zh/guide/app-actions/edit-common-config/apk-export#公开原生首屏)。

### 如何预览由自己的 CA 签发证书的私有 HTTPS 站点？

使用 WebToApp 2.9.8 或更高版本，在 Android 中安装 CA，并在项目的 APK 导出设置中开启「信任用户安装 CA」。用系统 WebView 打开项目时即可沿用原来的 HTTPS 地址。其他项目仍使用各自的信任设置，站点证书也必须在有效期内并与主机名匹配。[网络信任设置](/zh/guide/app-actions/edit-common-config/apk-export#网络信任)

### 为什么导出的 APK 无法打开自建 HTTPS 站点？

使用**系统 WebView**时，在「APK 导出 → 网络信任 → 导入自定义 CA」中导入签发站点证书的根 CA，然后重新构建 APK。服务器应发送站点证书和所需的中间证书。访问的地址必须写进站点证书的 SAN（主题备用名称）。例如访问 `https://192.168.1.20` 时，SAN 需要包含类型为 IP 地址的 `192.168.1.20`。同时核对证书有效期和手机时间。[网络信任设置](/zh/guide/app-actions/edit-common-config/apk-export#网络信任)

使用 **GeckoView** 时，先在 Android 中安装根 CA，并在项目中开启「信任用户安装 CA」，再重新构建。[浏览器内核支持](/zh/guide/more-features/browser-kernel)

## 运行时

### 首次使用服务端项目时，为什么要下载运行时？

WebToApp 按需下载并缓存组件，减小了构建器安装包的体积。可以在[运行时管理](/zh/guide/more-features/runtime-management)里查看已安装的组件，在[本地构建环境](/zh/guide/more-features/linux-environment)中准备工具和依赖。

### 我的 Node.js 应用报 `loadNode` / `loadJniBridge` 错误，为什么？

先检查导出的 APK 是否包含 `libnode_bridge.so`、`libnode.so` 和 `libc++_shared.so`，以及 `libnode.so` 是否按 16 KB 对齐。缺少原生库可能导致加载失败。详见 [Node.js 导出要求](/zh/guide/app-types/nodejs)。

### 本地服务的端口被占用了怎么办？

打开[端口管理](/zh/guide/more-features/port-manager)查看哪个服务正在使用该端口。如果两个服务都要保留，选 `REASSIGN` 分配其他端口。选择 `AUTO_KILL` 会停止冲突的服务，选择 `ALERT` 会在冲突时提醒你。

### 为什么我的运行时应用需要 DNS 桥？

一些原生程序无法直接使用 Android 的域名解析服务。WebToApp 会自动为它们提供本地代理，处理域名解析和对外 HTTP 请求。

## 功能与配置

### 如何让应用全屏或隐藏状态栏？

打开[全屏模式](/zh/guide/app-actions/edit-common-config/fullscreen)，分别设置系统状态栏和导航栏。要隐藏网页地址栏，请另外关闭[浏览器工具栏](/zh/guide/app-actions/edit-common-config/browser-toolbar)。

### 更新广告规则后，已安装的应用会跟着更新吗？

独立 APK 包含构建时编译的规则。请先在 [Hosts 拦截](/zh/guide/more-features/hosts-adblock)中更新订阅，在项目的[广告拦截](/zh/guide/app-actions/edit-common-config/ad-blocking)中核对已选规则，预览确认后重新构建并安装。

### 如何使用自定义 DNS 或 DNS-over-HTTPS？

打开[自定义 DNS](/zh/guide/app-actions/edit-common-config/custom-dns)，可以选 Cloudflare、Google、AdGuard、NextDNS、CleanBrowsing、Quad9 或 Mullvad，也可以填写自己的 DoH 服务地址。

## 扩展

### 模块、油猴脚本和 MV3 扩展有什么区别？

- [JS/CSS 模块](/zh/extensions/js-module)是 WebToApp 的插件格式，可以带设置界面和操作面板。
- [油猴脚本](/zh/extensions/userscript)使用 `.user.js` 文件，可以调用 `GM_*` 接口。
- [Chrome MV3 扩展](/zh/extensions/chrome-mv3)使用 Manifest V3 格式，可调用 WebToApp 支持的 `chrome.*` 接口。

### 油猴脚本只能调用 `@grant` 声明的函数吗？

WebToApp 会在 `GM_info` 中记录 `@grant` 声明，但不会据此限制脚本可调用的 `GM_*` 函数。要兼容 Tampermonkey 和 Greasemonkey，仍建议声明脚本需要的权限。见 [API 参考](/zh/extensions/api-reference)。

### MV3 扩展和网页的 JavaScript 环境相互隔离吗？

在 Android WebView 中，WebToApp 用同一个 JavaScript 上下文模拟 `ISOLATED` 和 `MAIN`。不同扩展可能覆盖 `globalThis.chrome`。详见 [Chrome MV3](/zh/extensions/chrome-mv3)。

### 如何把模块发布到市场？

在 `modules/` 下添加模块目录，更新 `registry.json`，然后提交拉取请求。详细步骤见[发布到市场](/zh/extensions/publish)。

## 故障排除

### 预览正常，安装后效果不同，怎么排查？

1. 确认已经保存修改、重新构建并安装了最新的独立 APK。
2. 检查独立应用自己的系统权限。使用本机目录的媒体画廊需要重新授权。
3. 仍能复现时，记录项目类型、应用版本和操作步骤，并提供预览和安装后的对比截图。开发者可检查[配置字段映射](/zh/developer/config-drift)。

### 构建失败了，去哪里看？

在构建历史中找到失败的那次记录，打开错误报告，先看失败阶段和原因。也可以在[文件管理](/zh/guide/more-features/file-manager)中查看构建日志。

### 我导出的应用连不上网，该检查什么？

先用手机浏览器打开同一网址。如果浏览器能访问，再核对项目的[自定义 DNS](/zh/guide/app-actions/edit-common-config/custom-dns)和[代理设置](/zh/guide/app-actions/edit-common-config/advanced-settings)。本地服务项目还可以检查服务是否已启动、端口是否被占用。

## 数据与帮助

### 如何备份或迁移我的应用？

换机前先在 **工具箱 → [数据备份](/zh/guide/more-features/data-backup)** 导出项目，保留签名密钥，并把备份存到手机以外。只迁移一个项目也可以用[导出源码](/zh/guide/app-actions/export-apk)，但源码 ZIP 不含签名密钥。

### 去哪里获取帮助？

- [GitHub 项目主页](https://github.com/shiaho777/web-to-app)
- [Telegram 群组](https://t.me/webtoapp777)
- [X 上的 @shiaho777](https://x.com/shiaho777)
- QQ 群 1041130206
