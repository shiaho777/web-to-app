# Web

Open a website in an embedded WebView or through an installed browser.

![Enter a name and the full website URL](../../../.github/assets/screenshots/23-web-form.jpg "mark:71,154,263,58|23,214,311,55|241,723,102,42")

## Try it step by step

1. In **Create App → Web**, enter `Example Site` and `https://example.com`. Keep **Embedded** and tap **Save**.
2. Open the card. Check for `Example Domain`, follow a link and go back. Before substituting your URL, test the full address in the phone browser.
3. Keep Embedded for styles and plugins. Try Custom Tabs to reuse a browser login. If you control the HTTPS domain and want to hide the browser toolbar, follow the TWA steps below.

## Web launch mode

Create or edit a **Web** app and search for **TWA**. Existing projects default to **Embedded**. Choose **Custom Tabs** to use the browser's sign-in session with a visible toolbar. Choose **TWA** (Trusted Web Activity) to request a toolbar-free window on sites you control.

For single sign-on, use the same browser and profile for each app. The sites still need to share a sign-in provider or a valid cookie scope. Each site keeps its own cookie permissions. Embedded settings such as script injection, ad blocking, plugins and session isolation stay in the project and apply again when you switch back to Embedded.

### Set up a Trusted Web Activity

1. Enter the full HTTPS start URL. Set the package name and signing options under **APK Export Config**. If the certificate is unavailable, build an APK once and reopen the editor.
2. Choose **TWA**. Optionally select a browser, enter a `#RRGGBB` theme color, set the splash screen and orientation, or request immersive fullscreen. Add extra origins you control, one per line, such as `https://login.example.com`. Omit paths. The browser decides which display options it supports.
3. Expand **Check site association**. For Play distribution, add the SHA-256 fingerprint of the **app signing certificate** from Play Console. The upload certificate alone cannot identify Play-installed copies.
4. Copy or export `assetlinks.json`. Review the package name and every certificate you authorize. Publish the statement at `/.well-known/assetlinks.json` on **each** origin. Merge it into the existing JSON array if present. Serve it over HTTPS with status 200, `Content-Type: application/json` and no redirects.
5. Run **Check site association** to compare the published files with the project. After changing a package name or signing key, update the files. Preview uses Custom Tabs. Install the exported APK or a build distributed from the AAB to test browser verification.

The browser verifies each origin independently. With the default fallback it shows browser controls for unverified pages. You can also choose **External browser** or **Show error** when TWA is unavailable or the browser cannot verify the start origin. These options add a check before launch. Navigating to an unverified origin can still show the toolbar. If Custom Tabs are unavailable, the app tries a regular browser.

See the [Chrome TWA guide](https://developer.chrome.com/docs/android/trusted-web-activity/quick-start) and [multi-origin verification](https://developer.chrome.com/docs/android/trusted-web-activity/multi-origin).

## Embedded settings

### Target & engine

- **Target URL** — the site to load.
- **Browser engine** — System WebView by default; optional GeckoView (download it in Browser Kernel before building; required for ECH). See [Browser Kernel](/guide/more-features/browser-kernel).
- **Resume Last Page on Launch** — enable this under **Special settings → Browsing** to reopen the last loaded page and restore its scroll position.
- **Open Tapped Links in Browser** — enable this under **Advanced settings → Navigation & Interaction** to keep a dashboard in the app while its clicked links open in the system browser.
- **Public native launch content** — import a bundled first screen in [APK Export Config](/guide/app-actions/edit-common-config/apk-export#public-native-launch-content).

### User agent & display

- **User agent mode** — system default or a custom UA string (`userAgentMode`, `customUserAgent`).
- **Desktop mode** — request the desktop version of the site (`desktopMode`).
- **Zoom & viewport** — enable zoom, initial scale, and viewport mode.

### Injection

- **JS/CSS injection** — inject scripts/styles at document-start, document-end, or idle (`injectScripts`). **View Code** opens the built-in editor, including a userscript stored as a file. Saving the editor updates the draft. Leaving the script dialog without saving keeps the stored script.

### Popups & windows

- **New-window behavior** — how popups/new windows open (`newWindowBehavior`: same window, external browser, popup window).
- **Popup blocker** — block popups (`popupBlockerEnabled`).
- **JS can open windows** — with policy (`javaScriptCanOpenWindows`, `jsOpenWindowsPolicy`).

![Choose a site icon and check the name and URL](../../../.github/assets/screenshots/05-editor-basic.jpg "mark:72,344,152,76")

## Notes

- The Web editor exposes the **full** set of capability cards (fullscreen, splash, ad blocking, DNS, disguise, and more) in a single screen — Web apps have one combined editor rather than separate core/common config.
- For multiple sites in one app, use [Multi-Web](/guide/app-types/multi-web).
- To archive a site for offline use, use [Offline Pack](/guide/app-types/offline-pack).
- System WebView keeps a `<video>` inside a length the page specified in px, rem, em, vw, or vh, on the video or an ancestor. A player that already fits, a full-width percentage player, and a live camera stream stay as they are. Gecko follows the page's CSS on its own.
- A Godot web export starts on System WebView. The `Version/4.0` token is removed only when the user agent also contains Chrome, so the engine is not treated as Safari 4. A real Safari version string is left as it is.
