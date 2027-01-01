# 高级设置

一大组浏览器行为开关。这张卡片汇集了高级 `WebViewConfig` 选项。

**位置**　[编辑通用配置](/zh/guide/app-actions/edit-common-config/)编辑器中的 **高级设置** 卡片。

![按浏览器功能分组的高级设置](../../../../../.github/assets/screenshots/zh/11-editor-advanced.jpg)

## 从哪里开始

先在编辑器搜索「网页字体大小」，按[调整字号示例](/zh/guide/config/)观察效果。排查跳转时只改「导航与交互」里的一项，试一次站内链接和站外链接。保存前记下原值，便于对照恢复。

## User-Agent 与渲染

- **User-Agent**　这张卡片的第一块。系统默认、桌面风味或自定义字符串(`userAgentMode`、`customUserAgent`)。导出会写入这个选择。HTTP `User-Agent` 和 `Sec-CH-UA*` 保持成对，包括架构和机型。选择自定义会清掉残留的内核风味并关闭内核伪装，这样输入的字符串就是身份。桌面风味同时打开桌面模式。
- **桌面模式**　请求桌面版站点(`desktopMode`)。开关在同一块里。

### 页面布局

在 **引擎与显示 → 页面布局** 中选择一种布局。编辑通用配置、构建 APK 和桌面导出共用项目里的选择。

| 想要的效果 | 选择 |
| --- | --- |
| 让网站和浏览器自行排版 | 标准模式 |
| 让超出窗口的 Unity 或 Canvas 画面缩小到可见区域 | 适配屏幕 |
| 以 980 像素宽度排版 | 桌面视口 |
| 指定网页的排版宽度 | 自定义视口宽度，可选 320 至 3840 像素 |
| 按比例放大或缩小整页 | 初始页面缩放，可选 25% 至 500%，最多保留两位小数 |

选择宽度会取消固定缩放。选择缩放会取消固定宽度，重置到 100% 会恢复标准模式。如果旧项目同时保存了两种设置，优先使用非默认缩放比例。浏览器身份中的桌面模式仍控制网站收到的浏览器标识。

**允许手动缩放** 控制用户打开应用后能否使用缩放手势或快捷键。**网页字体大小** 单独调节文字比例，范围为 50% 至 200%，每次调节 5%。这两项都不会改写布局。

![在网页布局里调整网页字体大小](../../screenshots/text-size.jpg "mark:16,496,328,49")

Windows、macOS 和 Linux 上的固定宽度会随窗口宽度重新计算缩放，比例限制在 25% 至 500% 之间。窗口特别窄或特别宽时，实际排版宽度可能偏离目标。画布适配和桌面网页字体调整依赖 JavaScript。Android 自定义视口和 GeckoView 的初始缩放也需要 JavaScript。

桌面多网页应用按站点计算缩放，外层标签栏保持原尺寸。启用站点独立配置后，站点自己的布局优先。跨域或沙箱隔离的网页可能不允许外层调整其文字大小。

### JavaScript 和 DOM 存储

在 **引擎与显示** 中调整这两项。HTML 编辑器、通用配置和构建页会同步保存。旧项目两处设置不一致时，先按关闭处理。确认站点需要脚本或本地存储后，在任一入口重新开启即可。桌面应用的页面工具栏和刷新控件依赖 JavaScript。

## 导航与交互

在构建 APK 或导出桌面应用时修改以下选项，项目也会记住。返回按钮的显示位置在[工具栏](/zh/guide/app-actions/edit-common-config/browser-toolbar)中设置。

| 返回键行为 | 按下后的动作 |
| --- | --- |
| 返回上一页 | 有历史记录时后退。没有上一页时，在提示后 2.5 秒内再按一次退出。 |
| 首页一次退出 | 有上一页时后退，回到首页后按一次退出。 |
| 直接退出应用 | 无论是否有上一页都直接退出。 |
| 执行 JS | 先向页面发送可取消的 `wta:back` 事件。网页调用 `preventDefault()` 可接管返回，否则按“返回上一页”处理。 |

关闭 JavaScript 时，执行 JS 按返回上一页处理。**返回状态保留** 依赖 JavaScript，选择直接退出时不会生效。桌面端可以按 **Alt + ←**，macOS 也可以按 **⌘ + [**。

- **下拉刷新** 可选择仅从顶部边缘触发，或在页面滚动到顶后从任意位置触发。
- **边缘过度滚动**　默认开启(`overscrollEffectEnabled`)。关闭后，系统 WebView 不再出现 Android 12 及以上的边缘拉伸，GeckoView 自己的边缘效果也会关掉。下拉刷新仍然可用。页面自己用脚本做的回弹不受影响。
- **自动刷新**　应用在前台时每隔 5 至 600 秒重载页面。如果在后台期间已到刷新时间，回到前台时会刷新一次。可选择是否显示倒计时（`autoRefreshEnabled`、`autoRefreshIntervalSec`、`autoRefreshShowCountdown`）。
- **新窗口行为**　弹窗/新窗口如何打开(`newWindowBehavior`:同窗口、外部、弹窗……)。脚本打开的窗口，以及 OAuth 主机，会保持为真正的子窗口，弹窗登录可以把结果交给 `window.opener`。拦截仍然拦截。
- **弹窗拦截**　拦截弹窗(`popupBlockerEnabled`)。
- **链接打开方式**位于**高级设置 → 导航与交互**。已有项目保留原来的选择。
  - **在应用内打开**是默认选项。
  - **仅外部链接用浏览器打开**会把站内跳转保留在应用内。
  - **点击的链接都用浏览器打开**也适用于同一主机或不同端口的链接。点按导航卡片后，即使网页先查询服务地址再打开新窗口，也会交给默认浏览器。页内锚点、已识别的登录请求和自动跳转仍在应用内处理。

## 下载

- **下载**　启用下载并选择位置(`downloadEnabled`、`downloadLocationMode`:系统下载目录 / 应用私有 / 自定义 SAF 目录 / **每次选择位置**)。每次选择位置会为每一次下载弹出系统保存对话框，包括 blob、data 和媒体文件。取消对话框则不写入。默认仍是系统下载目录。
  - **自定义文件夹**需要安装后的应用单独获得授权。首次下载或原文件夹不可用时，选择文件夹并允许访问。保存成功后，应用会记住这个选择。选择“另存为”或“仅这次保存到公共下载目录”（Android 10 及以上）只影响当前文件。取消后不会改存到应用私有目录。
- **下载 APK 后打开安装界面**　在**导航与交互**中开启并重新构建应用。留在应用内时，下载完成会打开 Android 的安装确认界面；已切换到其他应用时，可点完成通知里的**安装**。首次安装时，系统可能要求允许此来源安装应用。

![设置网页下载的保存位置](../../screenshots/downloads.jpg)

## 网络与隐私

- **代理**　静态 HTTP/HTTPS/SOCKS5 或 PAC,带认证和绕过规则(`proxyMode`、`proxyHost`、`pacUrl`……)。
- **TLS 指纹**　模拟浏览器 JA3 配置(`tlsFingerprintEnabled`、`tlsFingerprintTemplate` 如 `CHROME_131`)。
- **CORS 绕过**　为跨源 SPA 绕过 CORS(`enableCorsBypass`)。
- **混合内容**　允许/兼容模式(`allowMixedContent`、`mixedContentMode`)。
- **私有网络桥**　桥接私有网络请求(`enablePrivateNetworkBridge`、`privateNetworkScope`)。
- **Hosts 映射**　host → IP 覆盖(`hostsMappingEnabled`、`hostsMappings`)。
- **Cookie**　第三方 Cookie 和持久化(`acceptThirdPartyCookies`、`thirdPartyCookieMode`)。
- **地理位置**　启用，带精度和策略(`geolocationEnabled`、`geolocationAccuracy`、`geolocationPolicy`)。

![选择固定代理或 PAC 脚本](../../screenshots/proxy.jpg)

## 内核与状态栏

- **内核伪装**　呈现不同的浏览器内核风味(`enableKernelDisguise`、`kernelFlavor`、`kernelDisguiseLevel`)。
- **Cloudflare 兼容**　Cloudflare 挑战的兼容模式(`enableCloudflareCompat`、`cloudflareCompatMode`)。默认 WebView 路径上，User-Agent 和 `Sec-CH-UA` 描述同一个 Chrome 身份。验证码框架跳过其他 document-start 脚本。验证码站点走 WebView 自己的连接，不经过本地 DNS 代理或 TLS 桥。
- **故障转移**　镜像 URL,带触发条件和超时(`failoverEnabled`、`failoverUrls`、`failoverTimeoutSeconds`)。

状态栏颜色/外观配置(颜色模式 `THEME`/`PAGE_TOP`/`TRANSPARENT`/`CUSTOM`、自定义颜色、深色图标、背景颜色/图片，明暗分别配置)位于[全屏模式](/zh/guide/app-actions/edit-common-config/fullscreen)卡片内的可展开区。

## 说明

- DNS 在[自定义 DNS](/zh/guide/app-actions/edit-common-config/custom-dns)中配置。
- 最特殊的开关(polyfill、原生桥、打印桥等)在[特殊设置](/zh/guide/app-actions/edit-common-config/special-settings)中。
