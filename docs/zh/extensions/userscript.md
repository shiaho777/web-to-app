# 油猴脚本

将下方代码保存为 `visits.user.js`，在[管理插件](/zh/guide/more-features/extension-modules)里导入。给使用系统 WebView 的网页项目添加此脚本，保存并打开 `https://example.com/`。首次运行时标题应为 `Visits 1`，重新加载后数字增加。

```js
// ==UserScript==
// @name         Visit counter
// @version      1.0.0
// @match        https://example.com/*
// @grant        GM_getValue
// @grant        GM_setValue
// @run-at       document-end
// ==/UserScript==

const visits = Number(GM_getValue('visits', 0)) + 1
GM_setValue('visits', visits)
document.title = 'Visits ' + visits
const heading = document.querySelector('h1')
if (heading) heading.textContent = document.title
```

## 选择页面和运行时机

- 保留文件开头的元数据块。缺少这段声明时，导入器会把文件当成普通 JavaScript。
- `@match` 和 `@include` 指定要运行的页面，`@exclude` 和 `@exclude-match` 排除特定页面。省略匹配范围会匹配所有网址。
- `@run-at` 支持 `document-start`、`document-end` 和 `document-idle`（默认）。`document-body` 按 `document-end` 处理。
- `@require` 指定先加载的脚本，`@resource 名称 网址` 声明资源。先检查依赖地址和缓存，再排查主脚本。

## 声明权限

在 Android 系统 WebView 中，存储、网络请求、剪贴板、打开标签页和菜单命令需要相应的 `@grant`。例如，只声明 `GM_getValue` 无法写入数据，还要单独声明 `GM_setValue`。`GM_addStyle` 和 `GM_log` 可直接使用。

`@grant none` 不会授予额外权限。导入后可在 `GM_info.script.grants` 核对声明。

## `GM_*` API

| API | 说明 |
| --- | --- |
| `GM_getValue` / `GM_setValue` / `GM_deleteValue` / `GM_listValues` | 由 SharedPreferences 支撑，按脚本命名空间隔离。 |
| `GM_xmlhttpRequest` | 需声明权限，使用 `onload` 和 `onerror` 处理结果。 |
| `GM_addStyle` | 注入样式表。 |
| `GM_setClipboard` | 写入剪贴板。 |
| `GM_openInTab` | 在新标签页打开 URL。 |
| `GM_log` | 日志输出。 |
| `GM_notification` | **简化实现 仅记录日志，不弹系统通知。** |
| `GM_getResourceText` / `GM_getResourceURL` | 读取 `@resource` 内容。 |
| `GM_registerMenuCommand` / `GM_unregisterMenuCommand` | 集成到浮窗菜单。 |
| `GM_openScriptWindow` / `GM_updateScriptWindow` / `GM_closeScriptWindow` | WebToApp 专属脚本窗口。 |
| `GM_info` | `{script:{name,version,description,author,namespace,grants,resources}, scriptHandler:'WebToApp', version:'1.0'}` |

`GM.getValue` 等存储接口返回 Promise。`GM.xmlHttpRequest` 使用回调，分别通过 `onload` 和 `onerror` 处理响应和错误。请勿依赖 `abort()` 取消请求。
