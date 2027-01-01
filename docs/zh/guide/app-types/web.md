# 网页

用内嵌 WebView 或设备上已安装的浏览器打开网站。

![填写应用名称和完整网址](../../../../.github/assets/screenshots/zh/23-web-form.jpg "mark:71,154,263,58|23,214,311,55|241,723,102,42")

## 跟着做一次

1. 在 **创建应用 → 网页** 输入 `示例网站` 和 `https://example.com`，先保留「内嵌」。点底部 **保存**。
2. 点卡片，确认能看到 `Example Domain`，再试一次链接和返回。换成自己的网址时，请先在这台手机的浏览器里试开完整地址。
3. 需要调整网页样式或注入插件，保留内嵌模式。需要用浏览器已有的登录状态，先试 Custom Tabs。管理自己的 HTTPS 域名且希望隐藏浏览器工具栏，再按下文配置 TWA。

## 网页运行模式

新建或编辑「网页」应用，搜索「TWA」。已有项目默认使用「内嵌」。选择 **Custom Tabs** 可复用浏览器登录状态并显示工具栏。自己管理的网站还可以选择 **TWA**（受信任的 Web Activity），验证通过后可隐藏浏览器工具栏。

要在多个应用中复用登录，请选择同一浏览器和同一用户配置。网站仍需接入同一登录服务或使用有效的共享 Cookie 作用域，各域名的 Cookie 权限不变。脚本注入、广告拦截、插件和会话隔离等内嵌设置会保存在项目中，切回「内嵌」后重新生效。

### 配置 TWA

1. 填写完整的 HTTPS 起始网址，在「APK 导出配置」中确定包名和签名方式。若尚未生成证书，先构建一次 APK，再打开编辑页。
2. 选择 **TWA**。可以指定浏览器、填写 `#RRGGBB` 主题色、设置启动画面和方向，或开启沉浸式全屏。需要验证其他自有站点时，每行填写一个 HTTPS 来源，例如 `https://login.example.com`，不带路径。显示效果取决于浏览器支持。
3. 展开「检查网站关联」。通过 Google Play 分发时，填入 Play Console 中的**应用签名证书** SHA-256 指纹。只填写上传证书无法识别由 Play 签名的安装包。
4. 复制或导出 `assetlinks.json`，核对包名和每个要授权的证书。将声明部署到**每个来源**的 `/.well-known/assetlinks.json`。已有文件请合并到原有 JSON 数组。使用 HTTPS 直接返回状态码 200 和 `Content-Type: application/json`，避免重定向。
5. 点击「检查网站关联」逐站核对。更换包名或签名后请更新网站文件。预览使用 Custom Tabs。要验证实际效果，请安装导出的 APK 或通过 AAB 分发的应用。

浏览器会独立验证各个来源。默认策略下，未通过验证的页面会显示浏览器工具栏。也可以选择「外部浏览器」或「提示错误」，此时应用会在启动前检查 TWA 支持情况和主站关联。打开后跳转到未验证的来源，浏览器仍可能显示工具栏。设备不支持 Custom Tabs 时，应用会尝试使用普通浏览器。

参考 [Chrome TWA 指南](https://developer.chrome.com/docs/android/trusted-web-activity/quick-start)和[多来源验证](https://developer.chrome.com/docs/android/trusted-web-activity/multi-origin)。

## 内嵌模式设置

### 目标与引擎

- **目标 URL**　要加载的站点。
- **浏览器引擎**　默认系统 WebView;可选 GeckoView(构建前先在浏览器内核下载，ECH 必需)。见[浏览器内核](/zh/guide/more-features/browser-kernel)。
- **启动时恢复上次页面**　在「特殊设置 → 浏览」开启，重新打开上次加载的页面并恢复滚动位置。
- **在浏览器中打开点击的链接**　在「高级设置 → 导航与交互」开启，仪表盘留在应用内，点开的链接交给系统浏览器。
- **公开原生首屏**　在 [APK 导出配置](/zh/guide/app-actions/edit-common-config/apk-export#公开原生首屏)中导入随 APK 打包的首屏内容。

### User-Agent 与显示

- **User-Agent 模式**　系统默认或自定义 UA 字符串(`userAgentMode`、`customUserAgent`)。
- **桌面模式**　请求桌面版站点(`desktopMode`)。
- **缩放与视口**　启用缩放、初始缩放和视口模式。

### 注入

- **JS/CSS 注入**　在 document-start、document-end 或 idle 注入脚本/样式(`injectScripts`)。**查看代码**会打开内置编辑器，包括以文件保存的油猴脚本。在编辑器里保存会更新草稿。不保存就离开脚本对话框时，已存储的脚本保持原样。

### 弹窗与窗口

- **新窗口行为**　弹窗/新窗口如何打开(`newWindowBehavior`:同窗口、外部浏览器、弹窗)。
- **弹窗拦截**　拦截弹窗(`popupBlockerEnabled`)。
- **JS 可打开窗口**　带策略(`javaScriptCanOpenWindows`、`jsOpenWindowsPolicy`)。

![选择网站图标，核对名称与网址](../../../../.github/assets/screenshots/zh/05-editor-basic.jpg "mark:74,346,154,85")

## 说明

- 网页编辑器在单一界面中暴露 **完整** 的能力卡片(全屏、启动画面、去广告、DNS、伪装等)—— 网页应用有一个合并的编辑器，而非拆分的核心/通用配置。
- 多个站点合并到一个应用，用[多站点](/zh/guide/app-types/multi-web)。
- 把网站归档为离线使用，用[离线包](/zh/guide/app-types/offline-pack)。
- 系统 WebView 会把 `<video>` 留在页面写明的长度里，单位可以是 px、rem、em、vw 或 vh,写在视频上或它的上层元素上都可以。已经符合这个盒子的播放器、按百分比铺满的播放器，以及实时摄像头流，都保持原样。Gecko 本身会遵守页面的 CSS。
- Godot 网页导出会在系统 WebView 里启动。只有 User-Agent 里同时有 Chrome 时才去掉 `Version/4.0`,这样引擎不会被当成 Safari 4。真正的 Safari 版本号会保留。
