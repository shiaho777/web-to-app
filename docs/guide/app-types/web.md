# Web

Open a website in an embedded WebView or through an installed browser.

![Enter a name and the full website URL](../../../.github/assets/screenshots/23-web-form.jpg "mark:84,163,250,55|25,225,310,55|248,714,94,48")

## Create a website project

1. In **Create App → Web**, enter `Example Site` and `https://example.com`. Keep **Embedded** and tap **Save**.
2. Open the card. Check for `Example Domain`, follow a link and go back. Before substituting your URL, test the full address in the phone browser.
3. Keep Embedded for styles and plugins. Try Custom Tabs to reuse a browser login. If you control the HTTPS domain and want to hide the browser toolbar, follow the TWA steps below.

## Web launch mode

Tap the globe in the top bar. **Embedded** supports plugins and ad blocking. **Custom Tabs** can reuse a browser session. With **TWA**, an HTTPS site you control can hide the browser toolbar. [Compare the three modes](../app-actions/edit-common-config/web-launch-mode).

### Set up a Trusted Web Activity

Check the package name, signing certificate and domain, then follow the [site association steps](../app-actions/edit-common-config/web-launch-mode#set-up-a-trusted-web-activity). Preview uses Custom Tabs. Install the exported app to test TWA.

## Embedded settings

Website projects keep the URL and common settings in one editor. Tap **⋯ → Edit**. Under **Basic**, check the name and URL. Tap the square with a plus or pencil beside the name to [upload or replace the icon](../app-actions/edit-common-config/app-icon). For page behavior, open **Browser → Advanced Settings**.

![Expand App Icon after selecting an image to choose its style](../../../.github/assets/screenshots/05-editor-basic.jpg "mark:23,162,60,61|24,286,312,53|24,475,312,48")

| Goal | Where to look under Advanced Settings |
| --- | --- |
| Change engines | Choose System WebView or an installed GeckoView under **Engine & Display**. Both support ECH. See [engine differences](../more-features/browser-kernel) |
| Resume reading | Under **Offline & Cache → Reading position**, choose **On launch**. Keep JavaScript and DOM storage enabled and check whether startup clears browsing data |
| Send external links to the browser | Choose link handling under **Navigation & Interaction**. Test one same-site link and one external link |
| Adjust desktop layout or text size | Check desktop mode under **Browser Identity**, then set the viewport, zoom or text size under **Engine & Display → Page layout** |
| Test a script | Add a user script under **Developer**, set its timing, save both the script and project, then reload a matching page |

For popup sign-in, check popup blocking and the JavaScript window policy under **Navigation & Interaction**. Complete authorization and verify that the original page gets the result.

You can also [import public launch content](../app-actions/edit-common-config/app-build#public-native-launch-content), [combine multiple sites](./multi-web) or [save an offline copy](./offline-pack).
