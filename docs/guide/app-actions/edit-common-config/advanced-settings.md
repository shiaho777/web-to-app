# Advanced Settings

Open the [project editor](./). Under **Browser → Advanced Settings**, choose the group for your task.

![Advanced settings grouped by browser feature](../../../../.github/assets/screenshots/11-editor-advanced.jpg)

| What to change | Group |
| --- | --- |
| User-Agent, desktop mode, kernel disguise | Browser Identity |
| Browser engine, JavaScript, DOM storage, layout and text size | Engine & Display |
| Refresh, links, popups and back navigation | Navigation & Interaction |
| File destination, APK installation prompts and Blob downloads | Download |
| Sessions, cookie persistence, reading position, offline resources and error pages | Offline & Cache |
| Proxy, Hosts mappings and TLS | Network Access |
| Keyboard adjustment and user scripts | Developer |

## Find a setting by name

Search for Webpage Text Size and follow the [font exercise](./search-settings). For navigation problems, change one setting under Navigation and Interaction, then try an internal and external link. Record the original value before saving.

## User agent & rendering

- **User-Agent** In **Browser Identity**, choose the system default, desktop or a custom value. Check the request header on a test page before opening the target site.
- **Desktop mode** requests the desktop site. If it does not fit the screen, check the page layout below.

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

![Adjust Webpage Text Size under Page layout](../../screenshots/text-size.jpg "mark:14,541,332,56")

Windows, macOS and Linux recalculate fixed-width zoom when the window changes width. The scale stays between 25% and 500%, so very narrow or very wide windows may miss the target width. Canvas fitting and desktop text sizing require JavaScript. Android also uses JavaScript for custom viewport widths and GeckoView initial zoom.

Desktop multi-site apps scale each site once and keep the tab bar at its original size. Per-site layouts take precedence when enabled. Cross-origin and sandboxed frames can prevent the outer page from changing their text size.

### JavaScript and DOM storage

Change these under **Engine & Display**. The HTML editor, common settings and build screens save the same choices. If an older project contains conflicting values, the option starts off. Turn it on from any of these screens to update both values. The desktop page toolbar and refresh controls require JavaScript.

## Navigation & Interaction

Changes made on the APK or desktop build screen also update the project. Choose the button position under [Toolbar](/guide/app-actions/edit-common-config/browser-toolbar). With the toolbar off, enable **Floating Back Button** under **Navigation & Interaction → Controls**.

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
- **Popups** Check whether JavaScript can open windows under **Navigation & Interaction**, then select the destination. For third-party sign-in, verify that authorization returns to the original page.
- **Popup blocker** — block popups (`popupBlockerEnabled`).
- **Open links** groups three choices under **Advanced settings → Navigation & Interaction**. Existing projects keep their previous behavior.
  - **Open in the app** is the default.
  - **Open only external links in the browser** keeps navigation within the site in the app.
  - **Open all tapped links in the browser** also sends links on the same host or another port to the default browser. This works for dashboard cards that look up a service address before opening a new window. In-page anchors, recognized sign-in requests and automatic redirects stay in the app.

## Downloads

- Under **Download**, allow website downloads and choose system downloads, app-private storage, a custom folder or a prompt for every file.
  - **Custom folder** access is granted separately to each installed app. If prompted on the first download or after losing access, pick a folder and allow access. The app remembers it after a successful save. **Save as** and **Save to Downloads just this once** (Android 10 and later) apply only to the current file. Cancelling leaves no private copy.
- **Open the installer after downloading an APK** — turn this on under **Download** and rebuild the app. When an APK download finishes in the foreground, Android asks you to confirm installation. If you leave the app, tap **Install** in the completion notification. Android may ask you to allow installs from this source the first time.

![Choose where to save website downloads](../../screenshots/downloads.jpg)

## Network Access

Use **Hosts** to override a single domain. For a proxy, select a fixed server or PAC script and enter the details from your provider. After saving, check page text, images and sign-in separately. See [network troubleshooting](../../config/network).

![Choose a fixed proxy or a PAC script](../../screenshots/proxy.jpg)

## Related settings

- [Custom DNS](./custom-dns) is a separate section under **Browser**.
- Find third-party cookies under **Special Settings → Browsing**. Camera, microphone and location controls are under **Special Settings → System Bridge**.
- Backup URLs, mixed content and cross-origin settings are under **Special Settings → Site Compatibility**. See [Special Settings](./special-settings).
- To adjust the status or navigation bar, open [Fullscreen Mode](./fullscreen).
