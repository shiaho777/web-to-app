# 网页运行模式

新建或编辑网页项目时，点右上角搜索与配置模板之间的地球图标。也可以搜索 **TWA** 进入。点选一种模式，对比表会突出显示对应的一列。返回编辑器，点 **保存**。

![点搜索和模板之间的地球图标](../../../../../.github/assets/screenshots/zh/23-web-form.jpg "mark:270,53,33,35")
![网页运行模式选择器和对比表](../../screenshots/launch-mode.jpg)

## 选哪一种

| 需求 | 建议 | 使用条件 |
| --- | --- | --- |
| 自定义网页工具栏、注入脚本、使用插件或广告拦截 | **内嵌** | 应用自己显示网页，可选系统 WebView 或支持的 GeckoView |
| 继续使用手机浏览器里的登录状态 | **Custom Tabs** | 已安装的浏览器负责显示网页，保留浏览器工具栏 |
| 自己管理 HTTPS 网站，希望隐藏浏览器工具栏 | **TWA** | 浏览器验证网站与应用的关联后才能隐藏工具栏 |

TWA 是受信任的 Web Activity。只想把普通网站做成应用时，先使用内嵌。无法修改网站文件又需要浏览器登录状态时，选 Custom Tabs。

## 切换后有些设置不见了

使用 TWA 或 Custom Tabs 后，编辑器只保留当前模式能使用的设置。比如 **运行与权限** 中只显示 **文件与日志**。切回内嵌即可重新使用之前的插件、广告拦截和会话隔离设置。

要在多个应用中复用登录，请选择同一浏览器和同一用户配置。网站仍需接入同一登录服务或使用有效的共享 Cookie 作用域，各域名的 Cookie 权限不变。

在 **基本** 里仍可改名称、图标、网址、启动画面和弹窗公告。**显示** 保留屏幕方向，**功能** 保留激活码。界面会隐藏内嵌浏览器专用的分组。

## 使用 Custom Tabs

选择 **Custom Tabs**，保留自动选择浏览器或指定已登录的浏览器。按需设置浏览器主题颜色。保存并预览，确认登录状态和返回操作。

![Custom Tabs 的浏览器选择与主题色](../../screenshots/custom-tabs.jpg)

## 配置 TWA

1. 填写完整的 HTTPS 起始网址，在[应用与构建](./app-build)中确定包名和签名方式。若尚未生成证书，先构建一次 APK，再打开编辑页。
2. 选择 **TWA**。可以指定浏览器、填写 `#RRGGBB` 主题色、设置启动画面和方向，或开启沉浸式全屏。需要验证其他自有站点时，每行填写一个 HTTPS 来源，例如 `https://login.example.com`，不带路径。显示效果取决于浏览器支持。
3. 展开「检查网站关联」。通过 Google Play 分发时，填入 Play Console 中的**应用签名证书** SHA-256 指纹。只填写上传证书无法识别由 Play 签名的安装包。
4. 复制或导出 `assetlinks.json`，核对包名和每个要授权的证书。将声明部署到**每个来源**的 `/.well-known/assetlinks.json`。已有文件请合并到原有 JSON 数组。使用 HTTPS 直接返回状态码 200 和 `Content-Type: application/json`，避免重定向。
5. 点击「检查网站关联」逐站核对。更换包名或签名后请更新网站文件。预览使用 Custom Tabs。要验证实际效果，请安装导出的 APK 或通过 AAB 分发的应用。

![选择 TWA 后可调整全屏等选项](../../screenshots/twa.jpg)

浏览器会独立验证各个来源。默认策略下，未通过验证的页面会显示浏览器工具栏。也可以选择「外部浏览器」或「提示错误」，此时应用会在启动前检查 TWA 支持情况和主站关联。打开后跳转到未验证的来源，浏览器仍可能显示工具栏。设备不支持 Custom Tabs 时，应用会尝试使用普通浏览器。

参考 [Chrome TWA 指南](https://developer.chrome.com/docs/android/trusted-web-activity/quick-start)和[多来源验证](https://developer.chrome.com/docs/android/trusted-web-activity/multi-origin)。
