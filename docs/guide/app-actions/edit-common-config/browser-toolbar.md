# Browser toolbar

In the [project editor](./), turn on **Display → Toolbar** to see the back button position, toolbar preview and button choices. To keep a floating back button with the toolbar off, go to **Browser → Advanced Settings → Navigation & Interaction → Controls → Floating Back Button**.

![Preview the toolbar and choose its buttons](../../screenshots/toolbar.jpg "mark:21,292,316,213")

## Move the back button onto the page

Set the back button position to Toolbar and keep Title and Refresh. Save, follow a link and use the toolbar to go back. Switch to Floating and verify that the back button moves onto the page.

## Choose a back button position

| Back button position | Effect |
| --- | --- |
| Off | Hide the on-screen button. System Back and keyboard shortcuts remain available. |
| Toolbar | Turn on the toolbar and put Back in it. |
| Floating | Show Back over the page. The toolbar can still show the title, URL, forward, refresh, console and find controls. |

Only one Back button appears. If an older project enabled both, the visible toolbar button takes precedence. Choose what happens when you press it in [Advanced settings](/guide/app-actions/edit-common-config/advanced-settings) under **Navigation & Interaction → Back Button Behavior**.

## Customize the toolbar

The toolbar starts off. Turn it on to choose its items. Turning it off preserves those choices. Removing the last item hides the toolbar. Turning an empty toolbar on again restores the default items and keeps a floating Back button in its selected position.

## Runtime toolbar panels

Enable the console or find button in the toolbar settings and open the preview.

- **Console** — a toolbar button opens a console panel showing `console.log` / error output. Useful for debugging the loaded page at runtime.
- **Find in page** — a toolbar button opens a native bottom search bar with live match counting and previous/next navigation, powered by the WebView engine (`findAllAsync`). The keyboard is raised automatically when the bar opens.

For page zoom, open [Advanced Settings](./advanced-settings) → **Engine & Display → Page layout**.

## Notes

- For hiding the system status/navigation bars, see [Fullscreen Mode](/guide/app-actions/edit-common-config/fullscreen). Fullscreen does not hide this toolbar.
- The bar is one row. The title and the address share it. Multi-web drawer mode puts its site menu on this row instead of adding another bar.
