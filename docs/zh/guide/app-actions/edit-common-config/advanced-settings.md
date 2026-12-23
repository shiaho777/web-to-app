# 高级设置

一大组浏览器行为开关。这张卡片汇集了高级 `WebViewConfig` 选项。

**位置:**[编辑通用配置](/zh/guide/app-actions/edit-common-config/)编辑器中的 **高级设置** 卡片。

## User-Agent 与渲染

- **User-Agent** —— 这张卡片的第一块。系统默认、桌面风味或自定义字符串(`userAgentMode`、`customUserAgent`)。导出会写入这个选择。HTTP `User-Agent` 和 `Sec-CH-UA*` 保持成对,包括架构和机型。选择自定义会清掉残留的内核风味并关闭内核伪装,这样输入的字符串就是身份。桌面风味同时打开桌面模式。
- **桌面模式** —— 请求桌面版站点(`desktopMode`)。开关在同一块里。
- **缩放** —— 启用双指缩放(`zoomEnabled`)。
- **初始页面缩放** —— 选择预设（50%–150%）立即应用，或输入 25%–500% 之间的数值后点**确定**。最多支持两位小数，例如 `99.99`。**重置**恢复 100%，旧项目的 `0` 也按默认值处理。非默认缩放优先于视口模式。系统 WebView 在页面加载前设置比例，并在布局完成后微调自定义比例，无需 JavaScript。GeckoView 通过 JavaScript 修改页面的 viewport。实际显示比例受内核和页面限制。
- **网页字体大小** —— 拖动滑块可在 50% 至 200% 之间按 5% 调节，点击确认后保存到当前应用。支持系统 WebView 和火狐内核，可与初始页面缩放同时使用。点击 **重置** 可恢复内核的默认字号。
- **视口模式** —— 默认或自定义视口宽度(`viewportMode`、`customViewportWidth`)。

## 导航与刷新

- **下拉刷新** —— 拉动刷新(`swipeRefreshEnabled`)。
- **边缘过度滚动** —— 默认开启(`overscrollEffectEnabled`)。关闭后,系统 WebView 不再出现 Android 12 及以上的边缘拉伸,GeckoView 自己的边缘效果也会关掉。下拉刷新仍然可用。页面自己用脚本做的回弹不受影响。
- **自动刷新** —— 应用在前台时按设定间隔重载页面。如果在后台期间已到刷新时间，回到前台时会刷新一次。可选择是否显示倒计时（`autoRefreshEnabled`、`autoRefreshIntervalSec`、`autoRefreshShowCountdown`）。
- **新窗口行为** —— 弹窗/新窗口如何打开(`newWindowBehavior`:同窗口、外部、弹窗……)。脚本打开的窗口,以及 OAuth 主机,会保持为真正的子窗口,弹窗登录可以把结果交给 `window.opener`。拦截仍然拦截。
- **弹窗拦截** —— 拦截弹窗(`popupBlockerEnabled`)。
- **链接打开方式**位于**高级设置 → 导航与交互**。已有项目保留原来的选择。
  - **在应用内打开**是默认选项。
  - **仅外部链接用浏览器打开**会把站内跳转保留在应用内。
  - **点击的链接都用浏览器打开**也适用于同一主机或不同端口的链接。点按导航卡片后，即使网页先查询服务地址再打开新窗口，也会交给默认浏览器。页内锚点、已识别的登录请求和自动跳转仍在应用内处理。

## 下载

- **下载** —— 启用下载并选择位置(`downloadEnabled`、`downloadLocationMode`:系统下载目录 / 应用私有 / 自定义 SAF 目录 / **每次选择位置**)。每次选择位置会为每一次下载弹出系统保存对话框,包括 blob、data 和媒体文件。取消对话框则不写入。默认仍是系统下载目录。
  - **自定义文件夹**需要安装后的应用单独获得授权。首次下载或原文件夹不可用时，选择文件夹并允许访问。保存成功后，应用会记住这个选择。选择“另存为”或“仅这次保存到公共下载目录”（Android 10 及以上）只影响当前文件。取消后不会改存到应用私有目录。
- **下载 APK 后打开安装界面** —— 在**导航与交互**中开启并重新构建应用。留在应用内时，下载完成会打开 Android 的安装确认界面；已切换到其他应用时，可点完成通知里的**安装**。首次安装时，系统可能要求允许此来源安装应用。

## 网络与隐私

- **代理** —— 静态 HTTP/HTTPS/SOCKS5 或 PAC,带认证和绕过规则(`proxyMode`、`proxyHost`、`pacUrl`……)。
- **TLS 指纹** —— 模拟浏览器 JA3 配置(`tlsFingerprintEnabled`、`tlsFingerprintTemplate` 如 `CHROME_131`)。
- **CORS 绕过** —— 为跨源 SPA 绕过 CORS(`enableCorsBypass`)。
- **混合内容** —— 允许/兼容模式(`allowMixedContent`、`mixedContentMode`)。
- **私有网络桥** —— 桥接私有网络请求(`enablePrivateNetworkBridge`、`privateNetworkScope`)。
- **Hosts 映射** —— host → IP 覆盖(`hostsMappingEnabled`、`hostsMappings`)。
- **Cookie** —— 第三方 Cookie 和持久化(`acceptThirdPartyCookies`、`thirdPartyCookieMode`)。
- **地理位置** —— 启用,带精度和策略(`geolocationEnabled`、`geolocationAccuracy`、`geolocationPolicy`)。

## 内核与状态栏

- **内核伪装** —— 呈现不同的浏览器内核风味(`enableKernelDisguise`、`kernelFlavor`、`kernelDisguiseLevel`)。
- **Cloudflare 兼容** —— Cloudflare 挑战的兼容模式(`enableCloudflareCompat`、`cloudflareCompatMode`)。默认 WebView 路径上,User-Agent 和 `Sec-CH-UA` 描述同一个 Chrome 身份。验证码框架跳过其他 document-start 脚本。验证码站点走 WebView 自己的连接,不经过本地 DNS 代理或 TLS 桥。
- **故障转移** —— 镜像 URL,带触发条件和超时(`failoverEnabled`、`failoverUrls`、`failoverTimeoutSeconds`)。

状态栏颜色/外观配置(颜色模式 `THEME`/`PAGE_TOP`/`TRANSPARENT`/`CUSTOM`、自定义颜色、深色图标、背景颜色/图片,明暗分别配置)位于[全屏模式](/zh/guide/app-actions/edit-common-config/fullscreen)卡片内的可展开区。

## 说明

- DNS 在[自定义DNS](/zh/guide/app-actions/edit-common-config/custom-dns)中配置。
- 最特殊的开关(polyfill、原生桥、打印桥等)在[特殊设置](/zh/guide/app-actions/edit-common-config/special-settings)中。
