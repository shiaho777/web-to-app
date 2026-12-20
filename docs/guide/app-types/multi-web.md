# Multi-Web

Combines multiple sites into a single app with a choice of layouts.

## When to use

Link hubs, portals, and app collections where you want several sites under one roof.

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

### Appearance

Open **Appearance** to choose a layout and preview it with your enabled sites in portrait or landscape. New projects use Material 3 theme surfaces. Pick a background image or color for the card home, drawer, feed, or tab bar. Top tabs use the page color until you switch off **Match the tab bar to the page color**. Open a site in the app preview to check the actual webpage.

The card home and drawer grid can display site covers. Tabs use compact icons and names. Feed entries use the source site's identity. Backgrounds and covers are saved into the project and embedded in the APK. Existing card collections keep their original colors when reordered. Use **Restore default** in a site's editor to switch its card to the theme surface.

### Layout & display

- **Display mode** (`displayMode`) — chosen in the editor. **Bottom Tabs** (`TABS`, the default for new apps), **Top Tabs** (`TOP_TABS`), **Card Home** (`CARDS`), **Side Drawer** (`DRAWER`), or **Feed** (`FEED`).
- **Top Tabs** — labels sit under the status bar. The selected site has a dot. A sideways swipe follows the finger and coasts onto the neighboring site. One gesture stays on the current page or the next one; past the ends the page rubber-bands. Bottom tabs, cards, the drawer, and the feed stay a discrete switch. The bar background follows a live sample of the top of the current page, then the site's theme color. The first paint is sampled again, so the bar is not left on the light fallback. **Show site icons** applies here too. On GeckoView the sample is unavailable, so the bar uses the theme color. A covered Gecko tab is collapsed, so switching back shows that tab's page instead of the newest frame.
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
