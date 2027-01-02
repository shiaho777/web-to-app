# Smart notifications

In the [editor](./), open **Features** and turn on **Smart notifications** below Auto Start Settings. Leave **Custom endpoints** empty to start with notifications the site already provides.

1. Choose sound, vibration and badge options. Select **In background** to receive updates while the app is in the background.
2. Choose **Open on tap** to open the linked page. **Detect unread** watches the unread count supplied by the site.
3. Save and export again. Install the app, allow notifications, trigger a real message on the site and tap the alert to verify its destination.

![Configure notification alerts and delivery](../../screenshots/notifications.jpg)

## What the site provides

The app handles web notifications and explicitly marked notification messages from same-host WebSocket connections. New projects start with this feature off.

The common editor, APK builder and desktop builder share the project's notification settings. With JavaScript and **NativeBridge Interface** enabled, you can allow pages to schedule notifications and separately allow ongoing notifications and background control. The second permission lets a page start or stop a background service on demand. Use the background activity setting for automatic startup.

Turning off **In background** keeps server addresses, headers and tokens in the project and omits them from new exports. Turning off **Open on tap** also omits the configured notification link.

**Detect unread** watches a leading count such as `(3) Inbox` in the page title and the `data-unread-count` attribute. The first reading sets a baseline. A higher count while the page is hidden can trigger an alert unless a detailed message just arrived. Sites without these signals need a message source.

## Receive updates without changing the website

Enable **Smart notifications** and **In background**, export with an updated template and allow notifications on first launch. Desktop apps ask before creating a background task for the current account. The built-in receiver needs no separate browser, UnifiedPush distributor or WebToApp server.

The app looks for existing sources on HTTPS sites.

- **Live alerts** can use a public event stream. For example, when the page opens a same-origin stream at `/api/alerts/events`, the app checks that it can read an event stream without credentials. For WebSockets it first needs to observe a recognizable notification. Keeping a connection open uses power and data.
- **Periodic checks** support RSS, Atom and JSON Feed, including links to common feed paths. If no feed is available, the app can track a public entry page containing at least two articles with titles and distinct same-origin links in the original HTML. It recognizes `article`, `h-entry` and `hentry`. The first read sets a baseline. Reordering or editing titles preserves the article IDs. Checks default to about 15 minutes apart and may be delayed.
- **Page-only signals** such as authenticated private messages, lists rendered entirely by JavaScript and unread counts in the title may be unavailable after exit. Automatic background requests do not copy cookies, tokens or URLs containing queries.

Manage or disable tasks with **Ctrl + Alt + N**, or **Control + Option + N** on Mac. Disable them before removing a portable app. Re-enable after updating older exports to refresh the task definition. Encrypted or activation-protected projects stay locked after exit.

## When all app processes have exited

Terminating the receiver closes its connection. The system may restart it, but immediate delivery during that gap is not guaranteed. Catch-up needs replay or history from the site.

- **Android** runs a foreground service in a separate process. The system can restart it after reclamation. Network availability can also trigger a catch-up job. Live sources request expedited execution subject to quotas and power restrictions. Stop on the ongoing notification pauses reception until the next launch. Reopen the app after force-stop.
- **Linux** uses a systemd user service. It requests a restart about two seconds after failure, limits rapid retries and uses a timer to recover from inactivity. A user session is required.
- **Windows and macOS** use Task Scheduler and LaunchAgent respectively. Windows requests recovery on sign-in, unlock and scheduled triggers. macOS requests a restart after abnormal exit.

## Optional website push

Sites using the repository’s `smart-notifications/` module can also offer Web Push via Edge or Safari. Confirm in that browser to let the site send notifications through a system channel even after all app processes exit. Use Edge with Windows Notification Service or Safari with Web Push on macOS Ventura or later. Policies, permissions, connectivity and Focus modes affect delivery and display.

Notifications belong to the website. When links are enabled, clicking opens a same-origin page in the browser. Apps for the same site share a subscription within that browser profile. Deleting an app leaves the subscription intact. Disable it in notification settings and confirm in the original browser, or revoke browser permissions. Sites supporting the updated revocation endpoint can switch back with **Use the app’s background receiver**. Browser site permissions remain under your control.

This optional public broadcast module retains the last 128 messages for replay. Private sessions, disabled cookie persistence, custom proxies and explicit project message sources skip browser enrollment.

## Sites already using UnifiedPush

Android and Linux support encrypted Web Push delivery through UnifiedPush. An independent distributor can wake the app after the OS removes its processes. The device needs a working distributor and the website must implement subscription and sending. Android uses the selected or default distributor. Linux detects a single distributor on the user session bus. Delivery can be interrupted if the distributor is unavailable, the OS restricts background execution, the user force-stops the app or signs out.

Advertise your subscription endpoint in the head of the HTTPS page. To use VAPID, add a `data-vapid` attribute containing the Base64URL public key. Keep the private key on the sender.

```html
<link rel="webtoapp-push" href="/notifications/subscribe">
```

Use the same origin as the page and project entry, with no credentials, query or fragment. After consent, the app sends an `application/json` POST containing `endpoint` and `keys`, with `p256dh` and `auth` inside `keys`. Update existing entries by endpoint on repeated requests. The app sends no page cookies. Use this for public updates. Do not associate subscriptions with private accounts based on this request alone.

Use a Web Push library on the server to send encrypted JSON with `id`, `title`, `body` and an optional `openUrl`. Keep the encrypted message within 4096 bytes, including overhead. Keep subscription details confidential and remove expired endpoints. Manage subscriptions through the app’s notification preferences in Android settings or **Ctrl + Alt + N** on Linux.

## Connecting a live source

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

## When no live endpoint is available

Public feeds and ordinary HTTP endpoints still use scheduled recovery, normally about every 15 minutes. The OS may defer the check. Title counters and page scripts alone need the page to be running.

Without manual endpoints, HTTPS websites can advertise a same-origin RSS, Atom or JSON Feed. Use `<link rel="webtoapp-notifications" href="/updates.json">` to prefer a dedicated source. Without a declaration, the app tries `/.well-known/webtoapp-notifications.json`, a WebToApp convention. Automatic discovery only reads public same-origin addresses without credentials or query strings. It sends no page cookies and follows no redirects. Clearing browsing data on launch disables automatic subscriptions.

A source may return `{"notifications":[{"id":"42","title":"New article","openUrl":"/posts/42"}]}`. Put the newest items first. The first check records existing entries silently. Subsequent checks can alert for up to five recent items. Use public feeds for public updates. Personal messages require an authorized source. Title counters and page scripts alone can only report changes while the page runs.

## Sites with a message endpoint

Enter one or both server addresses under **Smart notifications → Custom endpoints**. With both configured, the app uses the live connection, checks the feed during outages and tries to catch up after reconnecting. The feed must supply recent messages. Give each message a stable, unique `id` for deduplication. Keep server administrator credentials out of distributed apps.

```json
{"id":"order-123-ready","title":"Order shipped","body":"View tracking","openUrl":"/orders/123"}
```

Local HTML and websites you control can call `window.WebToAppNotifications?.show("Order shipped", { id: "order-123-ready", openUrl: "/orders/123" })`. The `history()` method returns up to 50 recent alerts submitted by this page. Use `clear()` to clear this list. Reloading or closing the page discards the list. OS delivery can vary.

## Open a page from a notification

For WebSocket or polling, put `openUrl` in the message data, for example `{"data":{"openUrl":"/orders/123"}}`. WebSocket and polling messages also accept `openUrl` directly on the message object. Existing `url`, `clickUrl` and `link` fields still work. Send one destination field per message.

Paths starting with `/` resolve from the site root. Absolute HTTP and HTTPS URLs must match the app's host restrictions. A notification tap takes priority over the last reading page. Ordinary launches still follow the configured session settings. Rebuild and install an update for APKs created with older templates.
