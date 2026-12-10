# Advanced Settings

A broad set of browser behavior toggles. This card collects the advanced `WebViewConfig` options.

**Where:** the **Advanced settings** card in the [Edit Common Config](/guide/app-actions/edit-common-config/) editor.

## User agent & rendering

- **User agent** — the first block of this card. System default, a desktop flavor, or a custom string (`userAgentMode`, `customUserAgent`). Export writes this choice. The HTTP `User-Agent` and `Sec-CH-UA*` stay a pair, including architecture and model. Choosing Custom clears a leftover kernel flavor and turns kernel disguise off, so the typed string is the identity. A desktop flavor also turns desktop mode on.
- **Desktop mode** — request the desktop site (`desktopMode`). The switch sits on the same block.
- **Zoom** — enable pinch zoom (`zoomEnabled`).
- **Page zoom** — set an initial whole-page scale per app using a preset (50%–150%) or a custom percentage. System WebView applies the setting before loading the page, even with JavaScript disabled. At a custom scale, WebView sizes the viewport to the app window and the configured zoom takes precedence over custom viewport modes. GeckoView applies the setting through the page's viewport meta tag. Legacy values of `0` use the default of 100%.
- **Webpage text size** — use the slider to choose 50%–200% in 5% steps, then confirm to save the value for this app. The setting works in System WebView and GeckoView and can be combined with initial page zoom. Use **Reset** to return to the engine's default text sizing.
- **Viewport mode** — default or a custom viewport width (`viewportMode`, `customViewportWidth`).

## Navigation & refresh

- **Swipe refresh** — pull-to-refresh (`swipeRefreshEnabled`).
- **Edge overscroll** — on by default (`overscrollEffectEnabled`). Off stops the Android 12+ stretch on the system WebView and GeckoView's own edge effect. Pull-to-refresh still works. A page's own scripted bounce is unchanged.
- **Auto refresh** — reloads the page at the configured interval while the app is in the foreground. If the interval expires in the background, the page reloads once when you return. The countdown is optional (`autoRefreshEnabled`, `autoRefreshIntervalSec`, `autoRefreshShowCountdown`).
- **New-window behavior** — how popups/new windows open (`newWindowBehavior`: same window, external, popup, …). A script-opened window, and an OAuth host, stays a real child window so popup sign-in can reach `window.opener`. Block still blocks.
- **Popup blocker** — block popups (`popupBlockerEnabled`).
- **Open Tapped Links in Browser** — in **Advanced settings → Navigation & Interaction**, enable this for a bookmark dashboard or NAS homepage. Tapped web links, including links on the same host or another port, open in the system browser. In-page anchors, recognized sign-in requests, and automatic redirects are handled in the app. The setting starts off. Dashboard cards that look up a service address after a tap and then open a new window also use the default browser.

## Downloads

- **Downloads** — enable downloads and choose a location (`downloadEnabled`, `downloadLocationMode`: system Downloads, app-private, a custom SAF folder, or **Choose each time**). Choose each time opens the system save dialog for every download, including blob, data, and media files. Cancelling the dialog writes nothing. The default stays system Downloads.
- **Open the installer after downloading an APK** — turn this on under **Navigation & Interaction** and rebuild the app. When an APK download finishes in the foreground, Android asks you to confirm installation. If you leave the app, tap **Install** in the completion notification. Android may ask you to allow installs from this source the first time.

## Networking & privacy

- **Proxy** — static HTTP/HTTPS/SOCKS5 or PAC, with auth and bypass rules (`proxyMode`, `proxyHost`, `pacUrl`, …).
- **TLS fingerprint** — impersonate a browser JA3 profile (`tlsFingerprintEnabled`, `tlsFingerprintTemplate` e.g. `CHROME_131`).
- **CORS bypass** — bypass CORS for cross-origin SPAs (`enableCorsBypass`).
- **Mixed content** — allow/compatibility mode (`allowMixedContent`, `mixedContentMode`).
- **Private network bridge** — bridge private-network requests (`enablePrivateNetworkBridge`, `privateNetworkScope`).
- **Hosts mappings** — host → IP overrides (`hostsMappingEnabled`, `hostsMappings`).
- **Cookies** — third-party cookies and persistence (`acceptThirdPartyCookies`, `thirdPartyCookieMode`).
- **Geolocation** — enable with accuracy and policy (`geolocationEnabled`, `geolocationAccuracy`, `geolocationPolicy`).

## Kernel & status bar

- **Kernel disguise** — present a different browser kernel flavor (`enableKernelDisguise`, `kernelFlavor`, `kernelDisguiseLevel`).
- **Cloudflare compatibility** — compatibility mode for Cloudflare challenges (`enableCloudflareCompat`, `cloudflareCompatMode`). On the default WebView path the User-Agent and `Sec-CH-UA` describe the same Chrome identity. Challenge frames skip the other document-start scripts. Captcha hosts use the WebView's own connection instead of the local DNS proxy or the TLS bridge.
- **Failover** — mirror URLs with triggers and timeout (`failoverEnabled`, `failoverUrls`, `failoverTimeoutSeconds`).

The status bar color/appearance configuration (color mode `THEME`/`PAGE_TOP`/`TRANSPARENT`/`CUSTOM`, custom color, dark icons, background color/image, light and dark separately) lives in the expandable section of the [Fullscreen Mode](/guide/app-actions/edit-common-config/fullscreen) card.

## Notes

- DNS is configured under [Custom DNS](/guide/app-actions/edit-common-config/custom-dns).
- The most exotic toggles (polyfills, native bridge, print bridge, etc.) live under [Special Settings](/guide/app-actions/edit-common-config/special-settings).
