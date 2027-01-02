# Web launch mode

In a Web project, tap the globe between Search and Templates or search for **TWA**. Selecting a mode highlights its column in the comparison table. Return to the editor and tap **Save**.

![Tap the globe between Search and Templates](../../../../.github/assets/screenshots/23-web-form.jpg "mark:270,53,33,35")
![Launch mode selector and comparison table](../../screenshots/launch-mode.jpg)

## Choose a mode

| Goal | Choose | What to expect |
| --- | --- | --- |
| Customize the toolbar, inject scripts, run plugins or block ads | **Embedded** | The app displays the page using System WebView or a supported GeckoView engine |
| Reuse a sign-in from the phone browser | **Custom Tabs** | An installed browser displays the page with its toolbar |
| Hide the browser toolbar on an HTTPS site you control | **TWA** | The browser verifies the site and app association before hiding the toolbar |

TWA stands for Trusted Web Activity. Start with Embedded for a typical website. If you need an existing browser session but cannot change the site files, choose Custom Tabs.

## Why some settings disappear

With TWA or Custom Tabs, the editor shows only the settings the selected mode can use. For example, **Runtime & permissions** only shows **Files and logs**. Switch back to Embedded to use your saved plugins, ad blocking and session isolation again.

For single sign-on, use the same browser and profile for each app. The sites still need to share a sign-in provider or a valid cookie scope. Each site keeps its own cookie permissions.

You can still edit the name, icon, URL, splash screen and popup announcement under **Basic**. **Display** retains Screen Orientation and **Features** retains Activation Code. The editor hides groups specific to embedded browsing.

## Use Custom Tabs

Select **Custom Tabs** and keep automatic browser selection or choose the browser you signed in with. Set a browser theme color if needed. Save and preview to check sign-in and Back.

![Browser choice and theme color for Custom Tabs](../../screenshots/custom-tabs.jpg)

## Set up a Trusted Web Activity

1. Enter the full HTTPS start URL. Set the package name and signing options under [App & build](./app-build). If the certificate is unavailable, build an APK once and reopen the editor.
2. Choose **TWA**. Optionally select a browser, enter a `#RRGGBB` theme color, set the splash screen and orientation, or request immersive fullscreen. Add extra origins you control, one per line, such as `https://login.example.com`. Omit paths. The browser decides which display options it supports.
3. Expand **Check site association**. For Play distribution, add the SHA-256 fingerprint of the **app signing certificate** from Play Console. The upload certificate alone cannot identify Play-installed copies.
4. Copy or export `assetlinks.json`. Review the package name and every certificate you authorize. Publish the statement at `/.well-known/assetlinks.json` on **each** origin. Merge it into the existing JSON array if present. Serve it over HTTPS with status 200, `Content-Type: application/json` and no redirects.
5. Run **Check site association** to compare the published files with the project. After changing a package name or signing key, update the files. Preview uses Custom Tabs. Install the exported APK or a build distributed from the AAB to test browser verification.

![Fullscreen options with TWA selected](../../screenshots/twa.jpg)

The browser verifies each origin independently. With the default fallback it shows browser controls for unverified pages. You can also choose **External browser** or **Show error** when TWA is unavailable or the browser cannot verify the start origin. These options add a check before launch. Navigating to an unverified origin can still show the toolbar. If Custom Tabs are unavailable, the app tries a regular browser.

See the [Chrome TWA guide](https://developer.chrome.com/docs/android/trusted-web-activity/quick-start) and [multi-origin verification](https://developer.chrome.com/docs/android/trusted-web-activity/multi-origin).
