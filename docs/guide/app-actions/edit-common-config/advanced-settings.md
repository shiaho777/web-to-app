# Advanced Settings

A broad set of browser behavior toggles. This card collects the advanced `WebViewConfig` options.

**Where:** the **Advanced settings** card in the [Edit Common Config](/guide/app-actions/edit-common-config/) editor.

![Advanced settings grouped by browser feature](../../../../.github/assets/screenshots/11-editor-advanced.jpg)

## First steps

Search for Webpage Text Size and follow the [font exercise](/guide/config/). For navigation problems, change one setting under Navigation and Interaction, then try an internal and external link. Record the original value before saving.

## User agent & rendering

- **User agent** — the first block of this card. System default, a desktop flavor, or a custom string (`userAgentMode`, `customUserAgent`). Export writes this choice. The HTTP `User-Agent` and `Sec-CH-UA*` stay a pair, including architecture and model. Choosing Custom clears a leftover kernel flavor and turns kernel disguise off, so the typed string is the identity. A desktop flavor also turns desktop mode on.
- **Desktop mode** — request the desktop site (`desktopMode`). The switch sits on the same block.

### Page layout

Choose one option under **Engine & Display → Page layout**. The common editor, APK builder and desktop exporter share this project setting.

| Desired result | Choose |
| --- | --- |
| Use the website and browser defaults | Standard |
| Shrink an oversized Unity or Canvas surface to fit the window | Fit Screen |
| Lay out the page at 980 pixels | Desktop Viewport |
| Specify a layout width | Custom viewport width from 320 to 3840 pixels |
| Scale the entire page | Initial Page Zoom from 25% to 500% with up to two decimal places |

Choosing a viewport clears fixed zoom. Choosing zoom clears the fixed width. Resetting zoom to 100% restores Standard. If an older project specifies both, a non-default zoom takes priority. Desktop mode in the browser identity settings still controls the user agent sent to the site.

**Allow manual zoom** controls zoom gestures or shortcuts after launch. **Webpage Text Size** adjusts text independently from 50% to 200% in 5% steps. Neither setting changes the layout choice.

![Adjust Webpage Text Size under Page layout](../../screenshots/text-size.jpg "mark:16,496,328,49")

Windows, macOS and Linux recalculate fixed-width zoom when the window changes width. The scale stays between 25% and 500%, so very narrow or very wide windows may miss the target width. Canvas fitting and desktop text sizing require JavaScript. Android also uses JavaScript for custom viewport widths and GeckoView initial zoom.

Desktop multi-site apps scale each site once and keep the tab bar at its original size. Per-site layouts take precedence when enabled. Cross-origin and sandboxed frames can prevent the outer page from changing their text size.

### JavaScript and DOM storage

Change these under **Engine & Display**. The HTML editor, common settings and build screens save the same choices. If an older project contains conflicting values, the option starts off. Turn it on from any of these screens to update both values. The desktop page toolbar and refresh controls require JavaScript.

## Navigation & Interaction

Changes made on the APK or desktop build screen also update the project. Choose the button position under [Toolbar](/guide/app-actions/edit-common-config/browser-toolbar).

| Back Button Behavior | Action |
| --- | --- |
| Go back in history | Go to the previous page. With no previous page, press again within 2.5 seconds of the prompt to exit. |
| Exit at first page | Go back if possible and exit on one press at the first page. |
| Exit app | Exit even when a previous page is available. |
| Run JavaScript | Dispatch a cancelable `wta:back` event. The page can call `preventDefault()` to take over. Otherwise, go back in history. |

With JavaScript off, Run JavaScript uses Go back in history. **Back Navigation State Preservation** requires JavaScript and is inactive for Exit app. Desktop shortcuts include **Alt + ←** and, on macOS, **⌘ + [**.

- **Swipe refresh** can start at the top edge or anywhere on the page while scrolled to the top.
- **Edge overscroll** — on by default (`overscrollEffectEnabled`). Off stops the Android 12+ stretch on the system WebView and GeckoView's own edge effect. Pull-to-refresh still works. A page's own scripted bounce is unchanged.
- **Auto refresh** — reloads the page every 5 to 600 seconds while the app is in the foreground. If the interval expires in the background, the page reloads once when you return. The countdown is optional (`autoRefreshEnabled`, `autoRefreshIntervalSec`, `autoRefreshShowCountdown`).
- **New-window behavior** — how popups/new windows open (`newWindowBehavior`: same window, external, popup, …). A script-opened window, and an OAuth host, stays a real child window so popup sign-in can reach `window.opener`. Block still blocks.
- **Popup blocker** — block popups (`popupBlockerEnabled`).
- **Open links** groups three choices under **Advanced settings → Navigation & Interaction**. Existing projects keep their previous behavior.
  - **Open in the app** is the default.
  - **Open only external links in the browser** keeps navigation within the site in the app.
  - **Open all tapped links in the browser** also sends links on the same host or another port to the default browser. This works for dashboard cards that look up a service address before opening a new window. In-page anchors, recognized sign-in requests and automatic redirects stay in the app.

## Downloads

- **Downloads** — enable downloads and choose a location (`downloadEnabled`, `downloadLocationMode`: system Downloads, app-private, a custom SAF folder, or **Choose each time**). Choose each time opens the system save dialog for every download, including blob, data, and media files. Cancelling the dialog writes nothing. The default stays system Downloads.
  - **Custom folder** access is granted separately to each installed app. If prompted on the first download or after losing access, pick a folder and allow access. The app remembers it after a successful save. **Save as** and **Save to Downloads just this once** (Android 10 and later) apply only to the current file. Cancelling leaves no private copy.
- **Open the installer after downloading an APK** — turn this on under **Navigation & Interaction** and rebuild the app. When an APK download finishes in the foreground, Android asks you to confirm installation. If you leave the app, tap **Install** in the completion notification. Android may ask you to allow installs from this source the first time.

![Choose where to save website downloads](../../screenshots/downloads.jpg)

## Networking & privacy

- **Proxy** — static HTTP/HTTPS/SOCKS5 or PAC, with auth and bypass rules (`proxyMode`, `proxyHost`, `pacUrl`, …).
- **TLS fingerprint** — impersonate a browser JA3 profile (`tlsFingerprintEnabled`, `tlsFingerprintTemplate` e.g. `CHROME_131`).
- **CORS bypass** — bypass CORS for cross-origin SPAs (`enableCorsBypass`).
- **Mixed content** — allow/compatibility mode (`allowMixedContent`, `mixedContentMode`).
- **Private network bridge** — bridge private-network requests (`enablePrivateNetworkBridge`, `privateNetworkScope`).
- **Hosts mappings** — host → IP overrides (`hostsMappingEnabled`, `hostsMappings`).
- **Cookies** — third-party cookies and persistence (`acceptThirdPartyCookies`, `thirdPartyCookieMode`).
- **Geolocation** — enable with accuracy and policy (`geolocationEnabled`, `geolocationAccuracy`, `geolocationPolicy`).

![Choose a fixed proxy or a PAC script](../../screenshots/proxy.jpg)

## Kernel & status bar

- **Kernel disguise** — present a different browser kernel flavor (`enableKernelDisguise`, `kernelFlavor`, `kernelDisguiseLevel`).
- **Cloudflare compatibility** — compatibility mode for Cloudflare challenges (`enableCloudflareCompat`, `cloudflareCompatMode`). On the default WebView path the User-Agent and `Sec-CH-UA` describe the same Chrome identity. Challenge frames skip the other document-start scripts. Captcha hosts use the WebView's own connection instead of the local DNS proxy or the TLS bridge.
- **Failover** — mirror URLs with triggers and timeout (`failoverEnabled`, `failoverUrls`, `failoverTimeoutSeconds`).

The status bar color/appearance configuration (color mode `THEME`/`PAGE_TOP`/`TRANSPARENT`/`CUSTOM`, custom color, dark icons, background color/image, light and dark separately) lives in the expandable section of the [Fullscreen Mode](/guide/app-actions/edit-common-config/fullscreen) card.

## Notes

- DNS is configured under [Custom DNS](/guide/app-actions/edit-common-config/custom-dns).
- The most exotic toggles (polyfills, native bridge, print bridge, etc.) live under [Special Settings](/guide/app-actions/edit-common-config/special-settings).
