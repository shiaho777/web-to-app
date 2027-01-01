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

Regular APKs target API 35 by default. [APK Export Config](/guide/app-actions/edit-common-config/apk-export) offers 28, 31, 33, 34, 35 and 36. Server projects use a fixed target of 28. The minimum defaults to 23 and can be raised up to the target. AAB export sets the target to 36.

### How do I sign with my own key?

Create or import a keystore (PKCS12, PFX, JKS or BKS) and choose the signature schemes (V1, V2 or V3) in [APK Export Config](/guide/app-actions/edit-common-config/apk-export). Keep the original package name and signing key for updates.

### Where are build outputs stored?

Open **Toolbox → [File Manager](/guide/more-features/file-manager)** in the top bar of My Apps to find APKs, AABs, clones and build logs.

### How do I get the download fixes in an app I already exported?

Update WebToApp to 2.9.5 or later, rebuild the project, and install the new APK over the existing app using the same package name and signing key. The export includes the runtime that handles page downloads. Large HTTPS downloads can use multiple connections when the server supports byte ranges and the response has a stable validator.

### How do existing APKs get the 2.9.7 startup and recovery changes?

Update the builder to 2.9.7 or later, rebuild the original project, and install the exported APK over the existing app with the same package name and signing key. Raise the exported version code if the original app had a higher code. Web and Multi-Site projects can also opt in to [public native launch content](/guide/app-actions/edit-common-config/apk-export#public-native-launch-content).

### How can I preview a private HTTPS site with my own CA?

In WebToApp 2.9.8 or later, install the CA in Android and turn on **Trust User-installed CA** in the project’s APK export settings. Open the project with System WebView using its usual HTTPS address. Other projects keep their own trust settings, and the certificate must still be valid for the site’s hostname. [Network trust settings](/guide/app-actions/edit-common-config/apk-export#network-trust)

### Why does my exported APK reject my private HTTPS site?

With **System WebView**, use **APK Export → Network Trust → Import Custom CA** to import the root CA that issued the site’s certificate, then rebuild the APK. The server should send its leaf certificate and any intermediates. The URL must match a Subject Alternative Name (SAN) in the leaf certificate. For `https://192.168.1.20`, the SAN must contain `192.168.1.20` as an IP address entry. Check the certificate validity and the device clock as well. [Network trust settings](/guide/app-actions/edit-common-config/apk-export#network-trust)

For **GeckoView**, install the root CA in Android and enable **Trust User-installed CA** in the project before rebuilding. [Browser kernel support](/guide/more-features/browser-kernel)

## Runtimes

### Why does my Node/PHP/Python/Go app download something on first use?

WebToApp downloads and caches components on demand to keep the builder small. Check installed components in [Runtime Manager](/guide/more-features/runtime-management) and prepare tools and dependencies in the [Local Build Environment](/guide/more-features/linux-environment).

### My Node.js app fails with a `loadNode` / `loadJniBridge` error. Why?

The exported APK must embed `libnode_bridge.so`, `libnode.so` (16KB-aligned), and `libc++_shared.so`. A missing native library causes this failure. See the [Node.js](/guide/app-types/nodejs) export requirements.

### How are ports managed? What if there's a conflict?

Check which service owns the port in [Port Manager](/guide/more-features/port-manager). To keep both services running, choose `REASSIGN` to allocate another port. `AUTO_KILL` stops the conflicting service and `ALERT` notifies you of conflicts.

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

### What's the difference between modules, userscripts, and MV3 extensions?

- **JS/CSS modules** — WebToApp's native format with a config UI and panel. See [JS Modules](/extensions/js-module).
- **Userscripts** — Tampermonkey/Greasemonkey-style `.user.js` with `GM_*` APIs. See [Userscripts](/extensions/userscript).
- **MV3 extensions** — Chrome Manifest V3 extensions with `chrome.*` APIs. See [Chrome MV3](/extensions/chrome-mv3).

### Are userscript `GM_*` functions gated by `@grant`?

No. `@grant` declarations are parsed and listed in `GM_info`, but all `GM_*` functions are exposed unconditionally. Declare grants anyway for portability with real Tampermonkey/Greasemonkey. See the [API Reference](/extensions/api-reference).

### Do MV3 extensions run in a truly isolated world?

No. Android WebView has a single JavaScript context; `ISOLATED` and `MAIN` worlds are simulated (each extension overwrites `globalThis.chrome`). See [Chrome MV3](/extensions/chrome-mv3).

### How do I publish a module to the market?

Add a folder under `modules/`, update `registry.json`, and open a pull request. See [Publish to the Market](/extensions/publish).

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
