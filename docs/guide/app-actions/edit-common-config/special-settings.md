# Special Settings

Open the [project editor](./). Under **Browser → Special Settings**, choose the section for browsing, media, system integration, links, site compatibility or errors. For website notifications, open **Features → [Smart notifications](./smart-notifications)**.

![Find browsing, playback, bridge and sharing controls](../../screenshots/special.jpg)

## Choose capabilities for the project

Choose one scenario. For messages, test the open page first and then delivery after leaving it. Test autofill with the selected engine. For device access, review trusted origins, enable only the needed capability and repeat the test in the installed build.

## System autofill

Turn on **System autofill** under **Browsing** to let the Android autofill service offer sign-in suggestions in the system WebView on Android 8 and later. The setting defaults to off for each app. Previews and home screen shortcuts use the saved setting. Rebuild an exported APK to apply a change.

Choose a password manager in Android settings, then tap a username or password field. Suggestions and save prompts depend on the form, WebView and password manager. This switch does not manage GeckoView or HTTP authentication. WebToApp exports the setting without copying passwords into the APK. Turning it off leaves saved credentials in your password manager.

Some Android versions may still start an autofill session when the setting is off. In that case, the system WebView withholds form fields from the autofill service and ignores fill requests.

## In-app logins for System WebView

Save the project and enable **In-app logins for System WebView** under **Special settings → Browsing**. This switch defaults to off. You can enable Android system autofill independently. If both are enabled, either manager may offer a suggestion.

1. Tap the empty username or password field on a supported HTTPS page. Check the site address in the app dialog before entering anything.
2. For a new account, enter the credentials in the dialog, select **Save and fill**, then verify your identity on the device. You can cancel or suppress the first-use prompt for that site. Credentials typed directly into the webpage stay out of the app’s vault.
3. For a saved account, select it and verify your identity. Use **Add** to save another account. Reusing an existing username prompts for confirmation before replacing it. Submit the form yourself.

The page must have a visible, empty username and password pair in one same-origin POST form in the main document. The app checks the fields again after verification. Frames, password changes, multi-step sign-in, extra code fields and some custom forms require manual entry. The feature requires JavaScript, WebView document-start scripts and web messaging, blocked mixed content and normal certificate checks.

The two in-app login switches use the same encrypted store for the same app, site instance and HTTPS origin. Use **Manage saved logins** to edit or clear accounts and reset exceptions. The exported APK has its own store. Rebuild it to apply changes to the switches.

## GeckoView logins

Save the project, select the GeckoView engine and enable **GeckoView logins** under **Special settings → Browsing**. This option defaults to off and is independent of system autofill. Unsaved projects have no persistent login store. The option has no effect on the system WebView, including fallback to that engine, or on builds without GeckoView.

1. Submit a username and password on a supported HTTPS page. When GeckoView recognizes the login, choose whether to save it. Cancel to skip once, or choose **Never for this site**. A password change requires confirmation.
2. On the next visit, tap the empty username field, choose an account and verify your identity on the device. Tapping the password field may fill only the password. You can save multiple accounts and choose one each time.
3. Use **Manage saved logins** in the editor to edit or delete entries, restore save prompts or clear all logins and exceptions for this app. In preview or an exported APK, use the lock in the browser toolbar. In an exported APK, you can also long-press the app icon on a launcher supporting app shortcuts on Android 7.1 or later. The account picker also offers a management action.

Set up a device PIN, pattern or password before filling or managing logins. On Android 11 and later, you can also use a supported strong biometric when the app has the biometric permission. Cancelling verification leaves the form unchanged. Opening the manager requires verification, then you can reveal an individual password in the editor. Filling a form does not submit it.

Logins are encrypted with a key held in Android Keystore and stay in the current installation. Preview and shortcuts share the saved project's logins. Only the switch is exported. Save logins separately in each installed APK. Turning the switch off stops prompts and filling while keeping existing entries. Clear them first if you want them removed. Rebuild the APK after changing the switch.

The page and form destination must share an HTTPS origin with a valid certificate. Subdomains and non-default ports are matched separately. HTTP authentication, cross-origin forms, password-only forms and some custom or multi-step logins may require manual entry.

## System Bridge

Expand **System Bridge → Device capabilities → NativeBridge Interface**. Check allowed origins, then enable the capabilities your page needs, such as clipboard, orientation or folder access. Some features can also handle the corresponding web APIs. Test your page in preview and again in the installed APK. See the [NativeBridge examples](/extensions/native-bridge).

- **Print bridge** sends `window.print()` and PDFs to Android (`enablePrintBridge`). Web pages start in portrait. For a PDF, the first page determines the initial orientation. You can change orientation and paper size in the system print dialog.
- **Media Session bridge** — bridge web media to the system media notification and lock-screen controls, including Bluetooth headsets and Android Auto (`enableMediaSession`).
- **Keep playing in background** — audio that is already playing continues after you leave, and the notification can pause it. The picture stops until you come back (`backgroundMediaPlayback`, off by default; turning it on also turns on the media session).
- **Share from the page** — the page hands text and files to the system share sheet, and the user picks the target app (`enableShareBridge`, on by default). A caption can go with the files. Documents use the same MIME types as the file chooser.

![Review the device capabilities exposed to the page](../../screenshots/bridge.jpg)

## Media & content

- **Play alongside other apps** — uses GeckoView for preview and export so web audio can play alongside other apps. Confirm the engine change and download GeckoView from Browser Kernel if needed. Turning the setting off switches to System WebView. GeckoView adds to the exported APK size, and ECH requires GeckoView. Playback volume is controlled by the page and the device.
- **Media autoplay** — with scope (`mediaAutoplayEnabled`, `mediaAutoplayScope`: video-only, …).
- **Image repair** — fix broken images (`enableImageRepair`).
- Find **Reading position** under **Advanced Settings → Offline & Cache**. The default, **On back**, remembers scroll positions within a session and requires JavaScript and DOM storage. Web projects can also use **On launch** to reopen the last page at its saved position. Choose **Both** for both behaviors or **Off** if the site manages its own scrolling.
- Clearing browsing data at startup disables launch recovery. Desktop apps also need persistent cookies, JavaScript and DOM storage for launch recovery. Opening a specific link takes precedence.
- For files generated in the page, check Blob download scope and the size threshold under **Advanced Settings → Download** in System WebView.
- **Receive shared content** — the generated app appears in the Android share sheet; incoming images/text arrive via the `wta:share` DOM event or prefill the page's file chooser (`receiveShareImages`, `receiveShareText`, `shareDeliveryMode`, `sharePromptBeforeUse`). See [Receive Shared Content](/guide/more-features/share-receive).

## JavaScript & windows

- To allow, block or prompt for JavaScript windows, open [Advanced Settings](./advanced-settings) → **Navigation & Interaction**.
- **Simulate input on first load** — Off by default. Choose when to simulate a tap or a press of the OK key. A tap may activate a button in the top left of the page. (`primeUserActivation`, `primeUserActivationMode`, `primeUserActivationTiming`)
- **Base64 deep links** — decode base64 deep links, gesture-only or always (`decodeBase64DeepLinks`, `decodeBase64Mode`).

## App-to-app returns

- **App return** — declare the channels other apps use to hand control **back**, so an OAuth / SSO login (QQ, Weibo, …) can return to this app once you have authorised inside the provider app (`enableAppReturn`, on by default). Without it the page can still *open* the provider app — any non-http scheme is handed to the system — but the callback has nowhere to return to, and the system reports that no app can handle the link.
  - Only **return** channels are declared, never launcher schemes such as `weixin` or `alipays`: claiming one of those would make this app a candidate for the real provider's own links.
  - **Custom return schemes** (`customAppReturnSchemes`) — some providers bind the callback scheme to the app id you registered with them (WeChat's `wx<appid>`, for instance), so it cannot ship as a default. Enter one per line or comma-separated.

### How each platform returns

Declaring a provider's *launcher* scheme (`weixin`, `alipays`, `taobao`, …) does not help and can hurt: those schemes are how the provider is **opened**, so claiming one makes this app a candidate for the provider's own links and the user gets an app chooser mid-payment. App return declares return channels only.

| Platform | How it hands control back | Covered by |
| --- | --- | --- |
| QQ (web OAuth) | `mqqopensdkapi://browser?url=<redirect_uri>` — app-agnostic | Built in, on by default |
| WeChat (SSO / H5 pay) | Returns to the scheme you registered on WeChat Open Platform (`wx<AppID>`); H5 pay additionally requires the merchant to whitelist it | **Custom return schemes** — register an app, then enter `wx<AppID>` |
| Alipay (H5 pay / auth) | Returns to a scheme **the caller supplies**; browsers and apps pass their own, and the page's value has to be rewritten to reach this app | Not automatic — see below |
| Weibo (SSO) | Returns to the scheme matching your AppKey (`wb<AppKey>`) | **Custom return schemes** |
| Taobao / Tmall / JD / Douyin / Bilibili | No app-agnostic return channel; the page resumes in place, or via an http(s) callback on its own host | The site's own https callback, which the export already declares |

For platforms that return to an **https** callback on the wrapped site's own host (Alipay H5, WeChat web authorisation), the export already declares that host, so the callback can come back to the app — Android may ask which app to use when a browser also matches.

## Site Compatibility

- Use **Failover (Backup URLs)** for a site with multiple entry points. Check sign-in and resources at the backup address first. Configure triggers and a timeout, then simulate an unavailable primary site in a test project.
- If only part of a page loads, inspect the failed request. Check mixed content for HTTP resources on HTTPS pages, the private network bridge for local services and server response headers for cross-origin requests.

## Error Notifications

Choose when to show an error for network failures, HTTP 4xx and HTTP 5xx responses. To change the content or preview a style, open **Advanced Settings → Offline & Cache**.

- **Error page** — choose the page shown when the main page cannot load. Offline failures use this page on both System WebView and GeckoView. You can also enable it separately for HTTP 4xx and 5xx responses. Cloudflare challenges remain interactive so visitors can complete them. For an HTTPS sign-in callback with nonempty `code` and `state` parameters, System WebView keeps the HTML returned by a GET request even on a 404 so the site can finish signing you in.

## Where to find related controls

- **Advanced Settings → Offline & Cache** covers reading position, offline resources and fresh sessions. Clearing browsing data on launch removes sign-in state and cannot be combined with PWA offline mode.
- Adjust keyboard behavior under **Advanced Settings → Developer**. Test an input near the bottom of a page with the keyboard visible.
- Set fullscreen video orientation and status bar behavior in the media playback section. Use [Screen Orientation](./orientation) for the page.
- For resource compression, see **Performance Optimization** in [Runtime & permissions](./runtime-permissions).

## Smart notifications

Open **Features → [Smart notifications](./smart-notifications)** for alerts, background delivery and tap behavior. The guide also covers these tasks.

- <span id="receive-updates-without-changing-the-website"></span>[Receive updates without changing the website](./smart-notifications#receive-updates-without-changing-the-website)
- <span id="when-all-app-processes-have-exited"></span>[When all app processes have exited](./smart-notifications#when-all-app-processes-have-exited)
- <span id="optional-website-push"></span>[Optional website push](./smart-notifications#optional-website-push)
- <span id="sites-already-using-unifiedpush"></span>[Sites already using UnifiedPush](./smart-notifications#sites-already-using-unifiedpush)
- <span id="connecting-a-live-source"></span>[Connecting a live source](./smart-notifications#connecting-a-live-source)
- <span id="when-no-live-endpoint-is-available"></span>[When no live endpoint is available](./smart-notifications#when-no-live-endpoint-is-available)
- <span id="sites-with-a-message-endpoint"></span>[Sites with a message endpoint](./smart-notifications#sites-with-a-message-endpoint)
