# Plugin Authoring

Choose a plugin tutorial by file format. If you maintain the website, you can also use NativeBridge to call Android features.

| Type | What it is | Good for |
| --- | --- | --- |
| **[HCJ Plugin](/extensions/js-module)** | A `plugin.json` + single `plugin.html` package — plain HTML + CSS + JS, no DSL | Custom features, panels, settings UIs |
| **[Userscript](/extensions/userscript)** | Tampermonkey/Greasemonkey-style `.user.js` | Porting existing userscripts; `GM_*` APIs |
| **[Chrome MV3](/extensions/chrome-mv3)** | A Manifest V3 Chrome extension | Porting browser extensions; `chrome.*` APIs |
| **[NativeBridge](/extensions/native-bridge)** | `window.NativeBridge` on the system WebView | Clipboard, vibration, share, files, screen, and key events |

Install the first three formats through the plugin manager. To call Android features from your own website, enable the native bridge separately in the project.

Install a plugin in [Manage Plugins](/guide/more-features/extension-modules). In the [project editor](/guide/app-actions/edit-common-config/extension-modules), enable **Plugins** and tap **Add plugins** to choose which ones to run.

![Find installed and built-in plugins](../../.github/assets/screenshots/15-plugins.jpg)
![Choose which plugins run in this project](../guide/screenshots/plugins.jpg "mark:224,245,118,42")

## Check a plugin on one page

![Check installation, project selection, URL rules and the installed build](../guide/diagrams/plugin.svg)

Use embedded mode on [Example Site](/guide/getting-started). In your own [style plugin](/extensions/css-module), try `hcj.addStyle("h1 { outline: 3px solid #126b56 }")`. Limit matching to `https://example.com/*`.

1. Select just this plugin in the project, save and reload the home page. Look for a green outline around the heading.
2. If it is missing, check the final host and path after redirects. In Multi-Site, check the active site too. Use an existing selector if the page lacks an `h1`.
3. Switch plugins off in the project and reload. The outline should disappear. An empty selection restores the default set of installed plugins and visible built-ins. Enable the plugin again and rebuild before sharing a standalone APK.

## How injection works

Script plugins are injected at their configured **run time**:

| Run time | Fires at |
| --- | --- |
| `document_start` | Page loading begins. The body may not exist yet. |
| `document_end` | DOMContentLoaded (default) |
| `document_idle` | after load |

`hcj.addStyle()` applies CSS when the script calls it. Choose `document_start` for early styles or `document_end` to work with the page body. Check the final URL against both `matches` and `excludeMatches`.

## Where plugins live

For plugins with a visible entry, choose where to open them globally or per project.

- **Toolbar** — a plugins button in the native toolbar; tap to open the plugin drawer
- **Floating handle** — a draggable native handle that auto-collapses (works with the toolbar hidden)
- **Menu** — an item inside the overflow menu

A plugin whose `plugin.html` carries panel markup opens it in the user-chosen panel host — **bottom sheet**, **floating window**, or **fullscreen**. A page-only plugin fires its `hcj.on('action')` handler instead. Chrome extension `action.default_popup` pages are hosted in the same panel surface.

::: warning Accuracy notes
- In Android System WebView, declare grants for storage, network requests, clipboard access, opening tabs and menu commands. Reading with `GM_getValue` and writing with `GM_setValue` need separate grants. Helpers such as `GM_addStyle` and `GM_log` are available directly.
- **Chrome `ISOLATED` vs `MAIN` world is not truly isolated** — Android WebView has a single JS context; isolation is simulated.
- **The MV3 "background service worker" is a hidden WebView**, not a real service worker.
:::

## Where to go next

- [HCJ Plugins](/extensions/js-module) — the native package format.
- [CSS Plugins](/extensions/css-module) — pure style overrides.
- [Userscripts](/extensions/userscript) — the `GM_*` / `GM.*` API reference.
- [Chrome MV3](/extensions/chrome-mv3) — the supported `chrome.*` surface.
- [Publish to the Market](/extensions/publish) — share plugins with the community.
