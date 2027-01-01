# 插件开发

先按文件格式选择插件教程。如果你正在开发自己的网页，还可以通过 NativeBridge 调用 Android 功能。

| 类型 | 是什么 | 适合 |
| --- | --- | --- |
| **[HCJ 插件](/zh/extensions/js-module)** | `plugin.json` + 单文件 `plugin.html` 的包——纯 HTML + CSS + JS，无 DSL | 自定义功能、面板、设置界面 |
| **[油猴脚本](/zh/extensions/userscript)** | Tampermonkey/Greasemonkey 风格的 `.user.js` | 移植现成脚本；`GM_*` API |
| **[Chrome MV3](/zh/extensions/chrome-mv3)** | Manifest V3 Chrome 扩展 | 移植浏览器扩展；`chrome.*` API |
| **[NativeBridge](/zh/extensions/native-bridge)** | 系统 WebView 上的 `window.NativeBridge` | 剪贴板、震动、分享、文件、屏幕和按键 |

前三种格式都可以在插件管理页安装。要让自己的网页调用 Android 功能，请在项目里单独开启原生桥。

在[管理插件](/zh/guide/more-features/extension-modules)中安装插件。进入项目的[插件设置](/zh/guide/app-actions/edit-common-config/extension-modules)，打开 **插件**，点 **添加插件** 选择要运行的插件。

![查看已安装和内置的插件](../../../.github/assets/screenshots/zh/15-plugins.jpg)
![选择在当前项目中运行的插件](../guide/screenshots/plugins.jpg "mark:249,242,94,44")

## 用一个页面检查插件

![依次核对全局安装、项目清单、网址规则和导出版本](../guide/diagrams/plugin.svg)

用[示例网站](/zh/guide/getting-started)的内嵌模式试一个自己编写或信任的[样式插件](/zh/extensions/css-module)。给标题加轮廓，例如 `hcj.addStyle("h1 { outline: 3px solid #126b56 }")`。把匹配范围限制在 `https://example.com/*`。

1. 在项目里只选择这一个插件，保存后重新加载首页。标题应出现绿色边框。
2. 如果没有变化，核对跳转后的域名与路径。多站点项目还要检查正在查看的站点。页面没有 `h1` 时请换成真实存在的选择器。
3. 关闭项目的插件开关并重载，边框应消失。清空清单会恢复默认范围，包括未隐藏的内置插件和已安装的插件。需要分发时重新启用并构建独立 APK。

## 注入机制

脚本类插件按配置的**运行时机**注入：

| 运行时机 | 触发点 |
| --- | --- |
| `document_start` | 页面开始加载，正文可能尚未创建 |
| `document_end` | DOMContentLoaded（默认） |
| `document_idle` | 页面加载完成后 |

`hcj.addStyle()` 在脚本调用时更新页面样式。想尽早应用样式，可以选 `document_start`。如果脚本需要读取正文，建议选 `document_end`。检查 `matches` 是否包含最终网址，并确认 `excludeMatches` 没有排除该页。

## 插件入口在哪

对显示入口的插件，可以在全局或项目中选择打开方式。

- **工具栏** 原生工具栏里的插件按钮，点开插件抽屉
- **悬浮句柄** 可拖动的原生悬浮柄，自动收起（工具栏隐藏时也可用）
- **菜单** 收纳进右上角溢出菜单

`plugin.html` 里有面板内容的插件在用户选定的面板宿主中打开——**底部抽屉**、**悬浮窗**或**全屏**；纯页面插件则触发它的 `hcj.on('action')` 回调。Chrome 扩展的 `action.default_popup` 页面也托管在同一个面板面。

::: warning 准确性说明
- 在 Android 系统 WebView 中，存储、网络请求、剪贴板、打开标签页和菜单命令需要相应的 `@grant`。例如，只声明 `GM_getValue` 无法写入数据，还要单独声明 `GM_setValue`。`GM_addStyle` 和 `GM_log` 可直接使用。
- **Chrome `ISOLATED`/`MAIN` world 并非真隔离** Android WebView 只有一个 JS 上下文，隔离是模拟的。
- **MV3 "后台 service worker" 是一个隐藏 WebView**，不是真的 service worker。
:::

## 下一步

- [HCJ 插件](/zh/extensions/js-module) 原生包格式
- [CSS 插件](/zh/extensions/css-module) 纯样式覆盖
- [油猴脚本](/zh/extensions/userscript) `GM_*` / `GM.*` API 参考
- [Chrome MV3](/zh/extensions/chrome-mv3) 支持的 `chrome.*` 能力面
- [发布到市场](/zh/extensions/publish) 与社区分享插件
