# Userscripts

Save this example as `visits.user.js` and import it in [Manage Plugins](/guide/more-features/extension-modules). Select it in a website project using System WebView. Save and open `https://example.com/`. The heading should read `Visits 1` on the first visit and increase on reload.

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

## Choose pages and timing

- Keep the metadata block at the top. The importer treats a file without it as plain JavaScript.
- Use `@match` and `@include` to select pages and `@exclude` or `@exclude-match` to omit pages. Without an inclusion rule, the script matches every URL.
- `@run-at` accepts `document-start`, `document-end` and `document-idle` (default). `document-body` maps to `document-end`.
- `@require` loads dependencies before your script. Declare resources with `@resource name url`. Check dependency URLs and cached files if a library is missing.

## Declare grants

In Android System WebView, declare grants for storage, network requests, clipboard access, opening tabs and menu commands. Reading with `GM_getValue` and writing with `GM_setValue` need separate grants. Helpers such as `GM_addStyle` and `GM_log` are available directly.

`@grant none` grants no additional access. Check `GM_info.script.grants` after import.

## `GM_*` API

| API | Notes |
| --- | --- |
| `GM_getValue` / `GM_setValue` / `GM_deleteValue` / `GM_listValues` | Backed by SharedPreferences, namespaced per script. |
| `GM_xmlhttpRequest` | Requires a grant. Use `onload` and `onerror` to handle the result. |
| `GM_addStyle` | Inject a stylesheet. |
| `GM_setClipboard` | Write to the clipboard. |
| `GM_openInTab` | Open a URL in a new tab. |
| `GM_log` | Log output. |
| `GM_notification` | **Simplified — logs only; does not show a system notification.** |
| `GM_getResourceText` / `GM_getResourceURL` | Read `@resource` contents. |
| `GM_registerMenuCommand` / `GM_unregisterMenuCommand` | Integrated into the floating window menu. |
| `GM_openScriptWindow` / `GM_updateScriptWindow` / `GM_closeScriptWindow` | WebToApp-specific script windows. |
| `GM_info` | `{script:{name,version,description,author,namespace,grants,resources}, scriptHandler:'WebToApp', version:'1.0'}` |

Storage methods such as `GM.getValue` return promises. `GM.xmlHttpRequest` uses callbacks. Handle responses with `onload` and errors with `onerror`. Its `abort()` method does not cancel the request.
