# Special Settings

Compatibility polyfills, bridges, and other specialized toggles. This card collects the specialized `WebViewConfig` options.

**Where:** the **Special settings** card in the [Edit Common Config](/guide/app-actions/edit-common-config/) editor.

![Find browsing, playback, bridge and sharing controls](../../screenshots/special.jpg)

## First steps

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

## Smart notifications

Turn on **Smart notifications**, export the app again and allow notifications when prompted. Most sites need no server settings. The app handles web notifications and explicitly marked notification messages from same-host WebSocket connections. New projects start with this feature off.

![Configure notification alerts and delivery](../../screenshots/notifications.jpg)

The common editor, APK builder and desktop builder share the project's notification settings. With JavaScript and **NativeBridge Interface** enabled, you can allow pages to schedule notifications and separately allow ongoing notifications and background control. The second permission lets a page start or stop a background service on demand. Use the background activity setting for automatic startup.

Turning off **Receive in background** keeps server addresses, headers and tokens in the project and omits them from new exports. Turning off **Open linked page on tap** also omits the configured notification link.

**Detect increases in unread count** watches a leading count such as `(3) Inbox` in the page title and the `data-unread-count` attribute. The first reading sets a baseline. A higher count while the page is hidden can trigger an alert unless a detailed message just arrived. Sites without these signals need a message source.

### Receive updates without changing the website

Enable **Smart notifications** and **Receive in background**, export with an updated template and allow notifications on first launch. Desktop apps ask before creating a background task for the current account. The built-in receiver needs no separate browser, UnifiedPush distributor or WebToApp server.

The app looks for existing sources on HTTPS sites.

- **Live alerts** can use a public event stream. For example, when the page opens a same-origin stream at `/api/alerts/events`, the app checks that it can read an event stream without credentials. For WebSockets it first needs to observe a recognizable notification. Keeping a connection open uses power and data.
- **Periodic checks** support RSS, Atom and JSON Feed, including links to common feed paths. If no feed is available, the app can track a public entry page containing at least two articles with titles and distinct same-origin links in the original HTML. It recognizes `article`, `h-entry` and `hentry`. The first read sets a baseline. Reordering or editing titles preserves the article IDs. Checks default to about 15 minutes apart and may be delayed.
- **Page-only signals** such as authenticated private messages, lists rendered entirely by JavaScript and unread counts in the title may be unavailable after exit. Automatic background requests do not copy cookies, tokens or URLs containing queries.

Manage or disable tasks with **Ctrl + Alt + N**, or **Control + Option + N** on Mac. Disable them before removing a portable app. Re-enable after updating older exports to refresh the task definition. Encrypted or activation-protected projects stay locked after exit.

### When all app processes have exited

Terminating the receiver closes its connection. The system may restart it, but immediate delivery during that gap is not guaranteed. Catch-up needs replay or history from the site.

- **Android** runs a foreground service in a separate process. The system can restart it after reclamation. Network availability can also trigger a catch-up job. Live sources request expedited execution subject to quotas and power restrictions. Stop on the ongoing notification pauses reception until the next launch. Reopen the app after force-stop.
- **Linux** uses a systemd user service. It requests a restart about two seconds after failure, limits rapid retries and uses a timer to recover from inactivity. A user session is required.
- **Windows and macOS** use Task Scheduler and LaunchAgent respectively. Windows requests recovery on sign-in, unlock and scheduled triggers. macOS requests a restart after abnormal exit.

### Optional website push

Sites using the repository’s `smart-notifications/` module can also offer Web Push via Edge or Safari. Confirm in that browser to let the site send notifications through a system channel even after all app processes exit. Use Edge with Windows Notification Service or Safari with Web Push on macOS Ventura or later. Policies, permissions, connectivity and Focus modes affect delivery and display.

Notifications belong to the website. When links are enabled, clicking opens a same-origin page in the browser. Apps for the same site share a subscription within that browser profile. Deleting an app leaves the subscription intact. Disable it in notification settings and confirm in the original browser, or revoke browser permissions. Sites supporting the updated revocation endpoint can switch back with **Use the app’s background receiver**. Browser site permissions remain under your control.

This optional public broadcast module retains the last 128 messages for replay. Private sessions, disabled cookie persistence, custom proxies and explicit project message sources skip browser enrollment.

### Sites already using UnifiedPush

Android and Linux support encrypted Web Push delivery through UnifiedPush. An independent distributor can wake the app after the OS removes its processes. The device needs a working distributor and the website must implement subscription and sending. Android uses the selected or default distributor. Linux detects a single distributor on the user session bus. Delivery can be interrupted if the distributor is unavailable, the OS restricts background execution, the user force-stops the app or signs out.

Advertise your subscription endpoint in the head of the HTTPS page. To use VAPID, add a `data-vapid` attribute containing the Base64URL public key. Keep the private key on the sender.

```html
<link rel="webtoapp-push" href="/notifications/subscribe">
```

Use the same origin as the page and project entry, with no credentials, query or fragment. After consent, the app sends an `application/json` POST containing `endpoint` and `keys`, with `p256dh` and `auth` inside `keys`. Update existing entries by endpoint on repeated requests. The app sends no page cookies. Use this for public updates. Do not associate subscriptions with private accounts based on this request alone.

Use a Web Push library on the server to send encrypted JSON with `id`, `title`, `body` and an optional `openUrl`. Keep the encrypted message within 4096 bytes, including overhead. Keep subscription details confidential and remove expired endpoints. Manage subscriptions through the app’s notification preferences in Android settings or **Ctrl + Alt + N** on Linux.


### Connecting a live source

An HTTPS site can advertise a dedicated public endpoint on the same host and port. Choose one of these declarations.

```html
<link rel="webtoapp-notifications" href="wss://example.com/notifications">
<link rel="webtoapp-notifications" type="text/event-stream" href="/notifications/events">
```

Without a declaration, the app can recognize explicit notification messages on dedicated same-host connections such as `/notifications` or `/api/notifications`. Automatic connections use no page cookies, login tokens or query strings. Clearing browsing data on launch disables automatic subscriptions.

For a manual connection, enter a WebSocket URL or an HTTPS endpoint serving `text/event-stream` in advanced settings. End each SSE message with a blank line.

```text
id: 42
data: {"type":"notification","title":"Order shipped","openUrl":"/orders/42"}

```

The receiver reconnects after interruptions. SSE requests include the last recorded `Last-Event-ID`. For manually configured WebSockets, the next `hello` includes the last successfully handled ID as `lastMessageId`. Replay subsequent messages in order, with up to 32 messages per batch. To recover missed messages, the server needs to support replay or provide a recent messages endpoint.

### When no live endpoint is available

Public feeds and ordinary HTTP endpoints still use scheduled recovery, normally about every 15 minutes. The OS may defer the check. Title counters and page scripts alone need the page to be running.

Without manual endpoints, HTTPS websites can advertise a same-origin RSS, Atom or JSON Feed. Use `<link rel="webtoapp-notifications" href="/updates.json">` to prefer a dedicated source. Without a declaration, the app tries `/.well-known/webtoapp-notifications.json`, a WebToApp convention. Automatic discovery only reads public same-origin addresses without credentials or query strings. It sends no page cookies and follows no redirects. Clearing browsing data on launch disables automatic subscriptions.

A source may return `{"notifications":[{"id":"42","title":"New article","openUrl":"/posts/42"}]}`. Put the newest items first. The first check records existing entries silently. Subsequent checks can alert for up to five recent items. Use public feeds for public updates. Personal messages require an authorized source. Title counters and page scripts alone can only report changes while the page runs.

### Sites with a message endpoint

Enter one or both server addresses under **Advanced options**. With both configured, the app uses the live connection, checks the feed during outages and tries to catch up after reconnecting. The feed must supply recent messages. Give each message a stable, unique `id` for deduplication. Keep server administrator credentials out of distributed apps.

```json
{"id":"order-123-ready","title":"Order shipped","body":"View tracking","openUrl":"/orders/123"}
```

Local HTML and websites you control can call `window.WebToAppNotifications?.show("Order shipped", { id: "order-123-ready", openUrl: "/orders/123" })`. The `history()` method returns up to 50 recent alerts submitted by this page. Use `clear()` to clear this list. Reloading or closing the page discards the list. OS delivery can vary.

## Polyfills & bridges

- **Clipboard polyfill** — `enableClipboardPolyfill`.
- **Orientation polyfill** — `enableOrientationPolyfill`.
- **Compat polyfills** — a bundle of compatibility shims (`enableCompatPolyfills`).
- **Native bridge** — expose [`window.NativeBridge`](/extensions/native-bridge) with capability gates (`enableNativeBridge`, `nativeBridgeCapabilities`). The **Folder** capability stays off until enabled. The page then picks one directory and can list, read, and write it through `WtaDirectory` on the system WebView. The grant is kept on that device, so an exported app asks again.
- **Print bridge** sends `window.print()` and PDFs to Android (`enablePrintBridge`). Web pages start in portrait. For a PDF, the first page determines the initial orientation. You can change orientation and paper size in the system print dialog.
- **Media Session bridge** — bridge web media to the system media notification and lock-screen controls, including Bluetooth headsets and Android Auto (`enableMediaSession`).
- **Keep playing in background** — audio that is already playing continues after you leave, and the notification can pause it. The picture stops until you come back (`backgroundMediaPlayback`, off by default; turning it on also turns on the media session).
- **Share from the page** — the page hands text and files to the system share sheet, and the user picks the target app (`enableShareBridge`, on by default). A caption can go with the files. Documents use the same MIME types as the file chooser.
- **Zoom polyfill** — `enableZoomPolyfill`.

![Review the device capabilities exposed to the page](../../screenshots/bridge.jpg)

## Media & content

- **Play alongside other apps** — uses GeckoView for preview and export so web audio can play alongside other apps. Confirm the engine change and download GeckoView from Browser Kernel if needed. Turning the setting off switches to System WebView. GeckoView adds to the exported APK size, and ECH requires GeckoView. Playback volume is controlled by the page and the device.
- **Media autoplay** — with scope (`mediaAutoplayEnabled`, `mediaAutoplayScope`: video-only, …).
- **Image repair** — fix broken images (`enableImageRepair`).
- Find **Reading position** under **Advanced Settings → Offline & Cache**. The default, **On back**, remembers scroll positions within a session and requires JavaScript and DOM storage. Web projects can also use **On launch** to reopen the last page at its saved position. Choose **Both** for both behaviors or **Off** if the site manages its own scrolling.
- Clearing browsing data at startup disables launch recovery. Desktop apps also need persistent cookies, JavaScript and DOM storage for launch recovery. Opening a specific link takes precedence.
- **Blob download interception** — with scope and size threshold (`enableBlobDownloadInterception`, `blobInterceptThresholdMb`). System WebView only; GeckoView apps save blob and `data:` downloads without this switch.
- **Receive shared content** — the generated app appears in the Android share sheet; incoming images/text arrive via the `wta:share` DOM event or prefill the page's file chooser (`receiveShareImages`, `receiveShareText`, `shareDeliveryMode`, `sharePromptBeforeUse`). See [Receive Shared Content](/guide/more-features/share-receive).

## JavaScript & windows

- **JS can open windows** — with policy (`javaScriptCanOpenWindows`, `jsOpenWindowsPolicy`).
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

## Security & misc

- **Cross-origin isolation** — `enableCrossOriginIsolation`.
- **Hide status bar in video fullscreen** — force-hide the status bar while a web video plays in HTML5 fullscreen, restoring it on exit (`hideStatusBarInVideoFullscreen`, on by default). Overrides the [Fullscreen Mode](/guide/app-actions/edit-common-config/fullscreen) "show status bar in fullscreen" option while the video holds the screen.
- **File access from file URLs** — `allowFileAccessFromFileURLs`, `allowUniversalAccessFromFileURLs`.
- **Error page** — choose the page shown when the main page cannot load. Offline failures use this page on both System WebView and GeckoView. You can also enable it separately for HTTP 4xx and 5xx responses. Cloudflare challenges remain interactive so visitors can complete them. For an HTTPS sign-in callback with nonempty `code` and `state` parameters, System WebView keeps the HTML returned by a GET request even on a 404 so the site can finish signing you in.
- **Performance optimization** — `performanceOptimization`.
- **PWA offline** — offline cache strategy (`pwaOfflineEnabled`, `pwaOfflineStrategy`).
- **Fresh session on launch** — on the **Network & Offline** card, next to PWA offline (`clearBrowsingDataOnLaunch`). Off by default. The generated APK then clears cookies, site storage, and the on-disk WebView profile on each cold start, including the second launch. It cannot be on together with PWA offline. Leaving it off keeps the profile.
- **Keyboard adjust mode** — `keyboardAdjustMode` (resize, …). On Android 11 and later, RESIZE keeps the top of the page still while the keyboard moves and clips at the keyboard. A page whose own scroll range cannot reveal the focused field gives up the keyboard height once, after the animation ends; a page that already avoids the keyboard keeps its full height, so the field is neither moved nor painted twice. On Android 10 and below, RESIZE uses the classic window-resize path (the window is not edge-to-edge).
- **Fullscreen video orientation** — how fullscreen video orients (`fullscreenVideoOrientation`), e.g. auto sensor landscape.
- **Hide URL preview** — `hideUrlPreview`.

## Notes

- These are power-user toggles; most apps leave them at defaults.
- **Defaults:** the safe experience features default to **ON** for new apps — clipboard / orientation / compat polyfills, media session, share, zoom and print bridges, image repair, scroll memory, back-state preservation, blob interception, JS windows, user-activation priming, base64 deep links, app return, private-network bridge, and the native bridge. Deliberately **OFF**: smart notifications (it would prompt `POST_NOTIFICATIONS` on every export), geolocation, mixed content, third-party cookies, autoplay, and popup blocking.
