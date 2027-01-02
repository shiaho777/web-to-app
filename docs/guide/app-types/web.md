# Web

Open a website in an embedded WebView or through an installed browser.

![Enter a name and the full website URL](../../../.github/assets/screenshots/23-web-form.jpg "mark:71,154,263,58|23,214,311,55|241,723,102,42")

## Create a website project

1. In **Create App → Web**, enter `Example Site` and `https://example.com`. Keep **Embedded** and tap **Save**.
2. Open the card. Check for `Example Domain`, follow a link and go back. Before substituting your URL, test the full address in the phone browser.
3. Keep Embedded for styles and plugins. Try Custom Tabs to reuse a browser login. If you control the HTTPS domain and want to hide the browser toolbar, follow the TWA steps below.

## Web launch mode

In the **Web** editor, tap the globe between Search and Templates to open **Web launch mode**. You can also search for **TWA**. Select a mode to highlight its column in the comparison table. Return to the editor and tap **Save**.

Existing projects default to **Embedded**. Choose **Custom Tabs** to use the browser's sign-in session with a visible toolbar. Choose **TWA** (Trusted Web Activity) to request a toolbar-free window on sites you control.

For single sign-on, use the same browser and profile for each app. The sites still need to share a sign-in provider or a valid cookie scope. Each site keeps its own cookie permissions. Embedded settings such as script injection, ad blocking, plugins and session isolation stay in the project and apply again when you switch back to Embedded.

### Set up a Trusted Web Activity

1. Enter the full HTTPS start URL. Set the package name and signing options under **App & build**. If the certificate is unavailable, build an APK once and reopen the editor.
2. Choose **TWA**. Optionally select a browser, enter a `#RRGGBB` theme color, set the splash screen and orientation, or request immersive fullscreen. Add extra origins you control, one per line, such as `https://login.example.com`. Omit paths. The browser decides which display options it supports.
3. Expand **Check site association**. For Play distribution, add the SHA-256 fingerprint of the **app signing certificate** from Play Console. The upload certificate alone cannot identify Play-installed copies.
4. Copy or export `assetlinks.json`. Review the package name and every certificate you authorize. Publish the statement at `/.well-known/assetlinks.json` on **each** origin. Merge it into the existing JSON array if present. Serve it over HTTPS with status 200, `Content-Type: application/json` and no redirects.
5. Run **Check site association** to compare the published files with the project. After changing a package name or signing key, update the files. Preview uses Custom Tabs. Install the exported APK or a build distributed from the AAB to test browser verification.

The browser verifies each origin independently. With the default fallback it shows browser controls for unverified pages. You can also choose **External browser** or **Show error** when TWA is unavailable or the browser cannot verify the start origin. These options add a check before launch. Navigating to an unverified origin can still show the toolbar. If Custom Tabs are unavailable, the app tries a regular browser.

See the [Chrome TWA guide](https://developer.chrome.com/docs/android/trusted-web-activity/quick-start) and [multi-origin verification](https://developer.chrome.com/docs/android/trusted-web-activity/multi-origin).

## Embedded settings

Website projects keep the URL and common settings in one editor. Tap **⋯ → Edit**. Under **Basic**, check the name, address and icon, then open **Browser → Advanced Settings**.

![Choose a site icon and check the name and URL](../../../.github/assets/screenshots/05-editor-basic.jpg "mark:72,344,152,76")

| Goal | Where to look under Advanced Settings |
| --- | --- |
| Change engines | Choose System WebView or an installed GeckoView under **Engine & Display**. Both support ECH. See [engine differences](../more-features/browser-kernel) |
| Resume reading | Under **Offline & Cache → Reading position**, choose **On launch**. Keep JavaScript and DOM storage enabled and check whether startup clears browsing data |
| Send external links to the browser | Choose link handling under **Navigation & Interaction**. Test one same-site link and one external link |
| Adjust desktop layout or text size | Check desktop mode under **Browser Identity**, then set the viewport, zoom or text size under **Engine & Display → Page layout** |
| Test a script | Add a user script under **Developer**, set its timing, save both the script and project, then reload a matching page |

For popup sign-in, check popup blocking and the JavaScript window policy under **Navigation & Interaction**. Complete authorization and verify that the original page gets the result.

You can also [import public launch content](../app-actions/edit-common-config/apk-export#public-native-launch-content), [combine multiple sites](./multi-web) or [save an offline copy](./offline-pack).
