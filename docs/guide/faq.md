---
outline: [2, 3]
---

# FAQ

For your first app, see [Getting started](/guide/getting-started). For an existing project, jump to [troubleshooting](#troubleshooting) or [backup and help](#data-help).

## Start with the symptom

| What you see | First check |
| --- | --- |
| Website works online but goes blank offline | Web still contacts the site. Try [Offline Pack](/guide/app-types/offline-pack) or compare with the [offline checklist](/guide/offline-checklist). |
| Imported page has text but no styling | Check paths relative to `index.html` against the [sample folder](/guide/app-types/frontend). |
| Preview changed but the installed app did not | Check the [version code and installation steps](/guide/update-app). |
| Only Edit appears on the card | Web projects use a [single editor](/guide/config/). |
| No desktop option | Check [supported projects, entry and dependencies](/guide/app-actions/export-desktop). |
| Backup shows no new projects | Inspect [duplicates in the preview](/guide/more-features/data-backup). Keep the original projects. |

## Basics

### Can I build a desktop app on my phone?

Yes. Open **Build app → Desktop** to export for Windows x64, macOS ARM64 or Linux x64. The first template download requires a connection. Exporting for macOS requires an ARM64 Android device. See [instructions and requirements](/guide/app-actions/export-desktop).

### Is WebToApp free?

Yes. WebToApp is open source under [The Unlicense](https://github.com/shiaho777/web-to-app/blob/main/LICENSE).

### What Android version do I need?

WebToApp requires **Android 7.0 (API 24) or later**. Regular standalone APKs default to Android 6.0 (API 23) as their minimum. A project can set a higher minimum.

### Can I switch from the GitHub APK to Google Play?

Yes. [Google Play](https://play.google.com/store/apps/details?id=shiaho.webtoapp) installs `shiaho.webtoapp` alongside the [GitHub edition](https://github.com/shiaho777/web-to-app/releases) (`com.webtoapp`). To move your projects, [export a backup](/guide/more-features/data-backup) from the GitHub edition and import it into the Play edition. Check that your projects open before removing the old app.

### Do I need a PC to build apps?

No. Preview, APK builds, signing and AAB export all run on your phone. Some features need a connection to download a browser engine or runtime on first use.

### Will my app work offline?

It depends on the content. [Web](/guide/app-types/web) opens the live site. [Offline Pack](/guide/app-types/offline-pack) saves pages and resources it can fetch. If you already have the files, package them with [HTML](/guide/app-types/html). Test the installed app offline, especially sign-in, search and images.

### What app types can I create?

The picker shows Web, Multi-Site, Offline Pack, HTML, Frontend, Media Gallery and Home screen widget by default. Enable [About → Advanced features](/guide/more-features/about) for PHP, WordPress, Node.js, Python and Go. Use Media Gallery for both images and videos. [Compare project types](/guide/app-types/)

![Turn on Advanced features in About](screenshots/advanced.jpg "mark:10,485,338,82")
![Server projects after enabling Advanced features](screenshots/servers.jpg "mark:173,297,168,43")

## Creating & editing

### What's the difference between Edit Core Config and Edit Common Config?

- Use [Edit Core Config](/guide/app-actions/edit-core-config) to replace files, pick an entry point or change how a server starts.
- Use [Edit Common Config](/guide/app-actions/edit-common-config/) to change the icon, toolbar, network, permissions and export options.

For a Web project, tap **Edit** to change both the URL and appearance.

### What's the difference between preview and export?

Tap a card to preview the project inside WebToApp. A standalone APK uses settings from build time, so rebuild and reinstall it after edits. A launcher APK opens the saved project in WebToApp and picks up new settings when reopened. See [Build APK](/guide/app-actions/build-apk).

## Building & export

### Why do some builds take longer than others?

WebToApp compares the project with the last build and picks a rebuild mode automatically.

- `FULL` starts from the template. Encrypted builds always use this mode.
- `CONTENT_OVERLAY` updates the project content when only that content changed.
- `REUSE_UNSIGNED` signs the previous unsigned APK again.

See [Build APK](/guide/app-actions/build-apk).

### What's the difference between APK and AAB export?

For direct installation, use [Build APK](/guide/app-actions/build-apk). For a store upload, open **Toolbox → [Google Play](/guide/more-features/google-play)** in the top bar and export an AAB.

### Why is Export AAB unavailable?

Check the report on the Google Play screen. Node.js, PHP, Python, Go and WordPress projects require APK distribution. For other projects with signature-bound encryption, change **Key Source** to **Embedded key (store-safe)** or turn off resource encryption. [Review export steps](/guide/more-features/google-play)

### What targetSdk do generated apps use?

Regular APKs target API 35 by default. [App & build](/guide/app-actions/edit-common-config/app-build) offers 28, 31, 33, 34, 35 and 36. Server projects use a fixed target of 28. The minimum defaults to 23 and can be raised up to the target. AAB export sets the target to 36.

### How do I sign with my own key?

Create or import a keystore (PKCS12, PFX, JKS or BKS) and choose the signature schemes (V1, V2 or V3) in [App & build](/guide/app-actions/edit-common-config/app-build). Keep the original package name and signing key for updates.

### Where are build outputs stored?

Open **Toolbox → [File Manager](/guide/more-features/file-manager)** in the top bar of My Apps to find APKs, AABs, clones and build logs.

### Why does my installed app still behave the same after updating WebToApp?

A standalone APK includes the runtime used when you built it. Startup, page restoration or attachment downloads may already work in preview while the installed app still runs the old code.

1. Find the original project in **My Apps** and tap **⋯ → Build app → Standalone APK**. If the menu shows **Build APK**, start there.
2. Keep the original package name and signing key. Set the version code (`versionCode`) higher than the installed version and tap **Build**.
3. Tap **Install** and confirm the update in Android. Open the app from the launcher and retry the action that failed. See the [step-by-step update example](/guide/update-app).

For a launcher APK or shortcut, reopen the project after updating WebToApp. Desktop apps need a [fresh export](/guide/app-actions/export-desktop).

### Why can I save attachments in preview but not find them in the installed app?

Check the project's [download destination](/guide/app-actions/edit-common-config/advanced-settings#downloads). For a custom folder, select the folder and grant access again on the first download in the standalone app. To see exactly where a file goes, set the app to ask for a location each time, rebuild, install and repeat the download.

Large HTTPS downloads can use multiple connections when the server supports range requests and the app can verify that all parts belong to the same file version.

### Can I show an introduction while a page loads?

Web and Multi-Site projects can [import public native launch content](/guide/app-actions/edit-common-config/app-build#public-native-launch-content). Add text, images and links that people can use while the website loads. This content ships with the APK, so keep it public.

### How can I preview a private HTTPS site with my own CA?

Check that the trusted CA certificate for the site is installed on your phone. In **Runtime & permissions → [Network trust](/guide/app-actions/edit-common-config/runtime-permissions#network-trust)**, enable **Trust User-installed CA**, save and preview the original URL with System WebView. Other projects keep their own settings. The certificate must still be valid for the site’s hostname.

### Why does my exported APK reject my private HTTPS site?

With **System WebView**, use **Export → Runtime & permissions → Network Trust → Trust sources → Import Custom CA** to import the root CA that issued the site’s certificate, then rebuild the APK. The server should send its leaf certificate and any intermediates. The URL must match a Subject Alternative Name (SAN) in the leaf certificate. For `https://192.168.1.20`, the SAN must contain `192.168.1.20` as an IP address entry. Check the certificate validity and the device clock as well. [Network trust settings](/guide/app-actions/edit-common-config/runtime-permissions#network-trust)

For **GeckoView**, install the root CA in Android and enable **Trust User-installed CA** in the project before rebuilding. [Browser kernel support](/guide/more-features/browser-kernel)

## Runtimes

### Why does my Node/PHP/Python/Go app download something on first use?

WebToApp downloads and caches components on demand to keep the builder small. Check installed components in [Runtime Manager](/guide/more-features/runtime-management) and prepare tools and dependencies in the [Local Build Environment](/guide/more-features/linux-environment).

### My Node.js app fails with a `loadNode` / `loadJniBridge` error. Why?

The exported APK must embed `libnode_bridge.so`, `libnode.so` (16KB-aligned), and `libc++_shared.so`. A missing native library causes this failure. See the [Node.js](/guide/app-types/nodejs) export requirements.

### How are ports managed? What if there's a conflict?

Check the existing service in [Port Manager](/guide/more-features/port-manager). To keep both projects running, enable **Auto Assign Port** in the project or choose a different free port. For a fixed port, **Alert Port In Use** leaves the existing service running. **Auto Kill Occupying Process** attempts to stop it.

### Why does my runtime app need a DNS bridge?

The packed native binaries (musl-based) can't always reach the system DNS resolver, so a local DNS bridge proxy provides DNS resolution and outbound HTTP. This is wired automatically.

## Features & config

### How do I make my app fullscreen or hide the status bar?

Use [Fullscreen Mode](/guide/app-actions/edit-common-config/fullscreen) to control the Android status and navigation bars. To hide the address bar, turn off [Browser Toolbar](/guide/app-actions/edit-common-config/browser-toolbar) separately.

### Do installed apps pick up new ad blocking rules?

Standalone APKs include the rules compiled at build time. Update subscriptions in [Hosts Blocking](/guide/more-features/hosts-adblock), review your selection under [Ad Blocking](/guide/app-actions/edit-common-config/ad-blocking), then preview, rebuild and install the update.

### How do I use a custom DNS or DNS-over-HTTPS?

See [Custom DNS](/guide/app-actions/edit-common-config/custom-dns) — choose a DoH provider (Cloudflare, Google, AdGuard, NextDNS, CleanBrowsing, Quad9, Mullvad) or a custom endpoint.

## Extensions

### What's the difference between HCJ plugins, userscripts and MV3 extensions?

- [HCJ plugins](/extensions/js-module) use WebToApp’s native format and can include settings and an interactive panel.
- **Userscripts** — Tampermonkey/Greasemonkey-style `.user.js` with `GM_*` APIs. See [Userscripts](/extensions/userscript).
- **MV3 extensions** — Chrome Manifest V3 extensions with `chrome.*` APIs. See [Chrome MV3](/extensions/chrome-mv3).

### Are userscript `GM_*` functions gated by `@grant`?

In Android System WebView, declare grants for storage, network requests, clipboard access, opening tabs and menu commands. Reading with `GM_getValue` and writing with `GM_setValue` need separate grants. Helpers such as `GM_addStyle` and `GM_log` are available directly. See the [userscript example](/extensions/userscript).

### Do MV3 extensions run in a truly isolated world?

No. Android WebView has a single JavaScript context; `ISOLATED` and `MAIN` worlds are simulated (each extension overwrites `globalThis.chrome`). See [Chrome MV3](/extensions/chrome-mv3).

### How do I publish a plugin to the market?

Create a folder under `modules/` with `plugin.json` and `plugin.html`. Update `modules/registry.json` and open a pull request. See [Publish to the Market](/extensions/publish).

## Troubleshooting

### Why does the installed app look different from the preview?

1. Save your changes, rebuild and install the latest standalone APK.
2. Check permissions for the installed app. A gallery using a local video directory needs its own grant.
3. If the issue persists, record the project type, version and steps, and include screenshots of both results. Developers can check the [exported settings](/developer/config-drift).

### My build failed. Where do I look?

Open the failed entry in build history and read the stage and cause in its error report. You can also find build logs in [File Manager](/guide/more-features/file-manager).

### My exported app can't reach the network. What should I check?

Open the same URL in a browser on your phone. If it works, check the project’s [Custom DNS](/guide/app-actions/edit-common-config/custom-dns) and [proxy settings](/guide/app-actions/edit-common-config/advanced-settings). For local servers, check that the service started and that its port is available.

## Data & help

### How do I back up or migrate my apps?

Before switching phones, open **Toolbox → [Data Backup](/guide/more-features/data-backup)** in the top bar. Keep your signing keys and save the backup off the device. [Export source](/guide/app-actions/export-apk) can also move one project, but its ZIP excludes signing keys.

### Where do I get help?

- GitHub: [github.com/shiaho777/web-to-app](https://github.com/shiaho777/web-to-app)
- Telegram: [t.me/webtoapp777](https://t.me/webtoapp777)
- X (Twitter): [@shiaho777](https://x.com/shiaho777)
