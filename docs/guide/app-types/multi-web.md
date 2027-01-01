# Multi-Web

Combines multiple sites into a single app with a choice of layouts.

## Try it step by step

1. Choose **Create App → Multi-Site**. Name it `Resources`. Add two custom sites such as Home and Help, each with a working full URL.
2. In **Appearance**, choose bottom tabs with both icons and text. Save, switch between tabs and check that each label opens the intended page.
3. Test any failing address separately in the phone browser. For similar sign-in pages, give each site a distinct name and icon.

![Add a site by name and URL](../screenshots/multi.jpg "mark:60,273,240,121")
![Choose tabs, cards, a drawer or a feed](../screenshots/multi-style.jpg)

## Core config

Backed by `MultiWebConfig` and a list of `MultiWebSite` entries.

### Sites

Each site entry has:

- **Name & URL** — the site's label and address.
- **Type** — `URL`, `LOCAL`, `INLINE_HTML`, or `EXISTING` (reuse another app/project).
- **Icon and cover** — choose images in the site editor and adjust their crop. A linked app starts with its own icon. Its name and artwork can be edited for this collection.
- **Accent color** — choose a color for the site card and navigation selection.
- **Category** — group sites within the app.
- **Selectors** — a CSS selector (`cssSelector`) and link selector (`linkSelector`) for content extraction.
- **Enabled & order** — toggle a site and set its sort index.
- **Per-site config** — a site can carry its own `webViewConfig` or `htmlConfig`. The model also has server-runtime config slots, but a site typed as a server-runtime app is not embeddable — see Notes.

### Site icons

**Fetch icons when adding sites** is on by default. When you add a web address or change it, the editor contacts the site and checks its linked resources for an icon. Turn this off in the site list before adding addresses if you want to choose images yourself. Your choice applies to future editing sessions.

Use **Fetch missing icons** to fill gaps in an existing collection. This skips disabled sites and sites with assigned icons. To try one site again, open it and tap **Fetch Icon**. An image you choose manually stays in place when the URL changes. Remove it first to fetch a replacement.

You can skip unfinished downloads when saving. Fetched icons are stored with the project and embedded in the APK for offline use. Both drawer layouts crop images to fill the circle. Adjust the crop in the site editor if the logo is off-center.

### Appearance

Open **Appearance** to choose a layout and preview it with your enabled sites in portrait or landscape. New projects use Material 3 theme surfaces. Pick a background image or color for the card home, drawer, feed, or tab bar. Top tabs use the page color by default. Choose **Theme** or **Custom** under **Tab bar background** to change it. Open a site in the app preview to check the actual webpage.

When top tabs follow the page color, each site keeps its own header color and contrast setting. Tab labels, the selection indicator and automatic status icons adjust together when they share that background. Manual status icon settings still take priority.

The card home and drawer grid can display site covers. Tabs use compact icons and names. Feed entries use the source site's identity. Backgrounds and covers are saved into the project and embedded in the APK. Existing card collections keep their original colors when reordered. Use **Restore default** in a site's editor to switch its card to the theme surface.

### Layout & display

- **Display mode** (`displayMode`) — chosen in the editor. **Bottom Tabs** (`TABS`, the default for new apps), **Top Tabs** (`TOP_TABS`), **Card Home** (`CARDS`), **Side Drawer** (`DRAWER`), or **Feed** (`FEED`).
- **Top and bottom tabs**. Under **Appearance**, choose icons, text or both. Adjust the tab width and use a line, dot or highlight for the active tab. Page color falls back to the site's theme color when sampling is unavailable.
- **Swipe to switch sites**. This starts on for top tabs and off for bottom tabs. Turn it off under **Behavior** to give the page all horizontal swipes. Choose **Tabs only** to keep swiping between sites without interfering with galleries. **Edges** and **Page** let you prioritize scrolling or switching sites. Scroll priority checks the browser's horizontal range and, on System WebView with JavaScript enabled, nested scroll containers at the touch point. Choose **Tabs only** for custom gesture controls.
- **Other actions**. Enable looping, hide the bar on swipe up, and choose slide, fade or no transition. Tapping the active tab again can reload, scroll to the top, open the site's home page or do nothing.
- **Cards and drawer**. Adjust corner radius, spacing, cover height and scaling, title position, borders, shadow and opacity. Set the drawer side, width and opening gesture. Hiding search or saved sites preserves saved entries.
- **Agent and editor**. Ask the Agent to keep top tabs and switch sites only when swiping the bar. The UpdateApp patch is `{"multiWebConfig":{"displayMode":"TOP_TABS","appearance":{"swipeEnabled":true,"swipeArea":"BAR"}}}`. Omit `sites` unless replacing the whole list. An open editor merges saved changes and keeps local edits when both change the same option.
- **Card home and drawer** — card home uses 1–4 columns (`cardColumns`, default 2). The side drawer uses 1–3 (`drawerColumns`, default 1). More columns shrink the whole card. A height slider shortens it further (`cardAspectRatio`, default 1.2). An old config that omits these keys keeps that layout. The drawer header filters by the visible name, the host, or the full URL. A star marks a site without opening it. Marked sites sit in a Saved section above the list. Marks stay on the device with the last-opened site, and they are not part of the editor config.
- **Floating drawer button** — drag it away from page controls, or tap it to open the site list. Its chosen position is remembered on the device. The editor's corner setting determines where the button starts before you move it.
- **Opening a site or article** — Card Home and Feed use the available viewport when you open an item. The return button joins the browser toolbar when enabled, or floats at the lower left. Tabs and Drawer reserve the system safe area once.
- **Independent sessions** — on System WebView versions that support multiple profiles, each site keeps its own cookies and sign-in state. Sites share cookies on GeckoView and on System WebView without profile support.
- **[System autofill](/guide/app-actions/edit-common-config/special-settings#system-autofill)** defaults to off. The multi-site app controls this setting for all its sites, even when a site uses its own configuration. Independent cookie sessions do not create separate password stores.
- **[In-app logins for System WebView](/guide/app-actions/edit-common-config/special-settings#in-app-logins-for-system-webview)** follows the parent app’s setting. Accounts are scoped to the source site even when cookie sessions are shared.
- **[GeckoView logins](/guide/app-actions/edit-common-config/special-settings#geckoview-logins)** uses the multi-site app’s switch. Each site instance keeps its own accounts and save exceptions, even when two entries open the same URL. Only the selected site can request a login. Feed articles use the source site’s accounts. Sites with missing or duplicate IDs cannot save or fill logins. GeckoView cookies remain shared.
- **Tab memory** — Bottom Tabs, Top Tabs, and Side Drawer keep recent ordinary System WebView pages live. Older pages can be released and loaded again when selected. The app remembers their address and keeps a bounded set of back/forward histories. Pages with text input or configured background media or web notifications can stay live longer.
- **Site order** — long-press the grip in the site list. The order is saved with the app and written into the export, so the generated app shows the same sequence.
- **Tab opened on launch** (`startTab`) — **Last opened** (`LAST`, the default) or a chosen site (`SITE` plus `startSiteId`). A pinned site that was removed or disabled falls back to the first site. Card home skips the grid when a site is pinned. Feed mode has no current tab, so the control is hidden there.
- **Show site icons** (`showSiteIcons`).

### Refresh

- **Refresh interval** (`refreshInterval`) — minutes between Feed refreshes.

### Shared injection

- Common JS/CSS applied across all sites.

## Notes

- Each site is still a web target, so per-app networking and privacy options apply to the whole multi-web app.
- Gallery / single-image / single-video sites have their media embedded at export and resolved at runtime, so they render instead of going black.
- Server-runtime apps (Node.js / PHP / Python / Go / WordPress) cannot be embedded as sites — their runtimes are not packaged into a multi-web APK. The site picker hides them, and a legacy config that still references one falls back to the site's URL at export.
- For a single site, use [Web](/guide/app-types/web) instead.
