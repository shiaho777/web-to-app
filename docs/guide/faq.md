---
outline: [2, 3]
---

# FAQ

Practical questions, organized by topic. For full detail, follow the links.

## Basics

### Is WebToApp free?

Yes. WebToApp is open source under [The Unlicense](https://github.com/shiaho777/web-to-app/blob/main/LICENSE).

### What Android version do I need?

Android 7.0 (API 24) or newer.

### Can I switch from the GitHub APK to Google Play?

Yes. [Google Play](https://play.google.com/store/apps/details?id=shiaho.webtoapp) installs `shiaho.webtoapp` alongside the [GitHub edition](https://github.com/shiaho777/web-to-app/releases) (`com.webtoapp`). To move your projects, [export a backup](/guide/more-features/data-backup) from the GitHub edition and import it into the Play edition. Check that your projects open before removing the old app.

### Do I need a PC to build apps?

No. The entire build — binary patching, signing, and AAB export — happens on-device. A PC is only needed if you want to build WebToApp itself from source.

### How is this different from a URL-wrapper app?

A URL wrapper just opens a website in a WebView. WebToApp additionally runs **real server runtimes on-device** (Node.js, PHP, Python, Go, WordPress via fork+exec), ships a hardened network stack (DoH, TLS fingerprint, ECH), patches and signs APKs at the binary level, and supports modules/userscripts/MV3 extensions — all without a PC or remote build server.

### What app types can I create?

Twelve: Web, Multi-Web, HTML, Offline Pack, Frontend, PHP, WordPress, Node.js, Python, Go, Media, and Gallery. See [Create App](/guide/app-types/). PHP, WordPress, Node.js, Python, Go, and Media stay out of the create grid until [About → Advanced features](/guide/more-features/about) is on. Gallery does not need that switch.

## Creating & editing

### What's the difference between Edit Core Config and Edit Common Config?

- **Edit Core Config** — the type-specific source/runtime settings (different for each app type). See [Edit Core Config](/guide/app-actions/edit-core-config).
- **Edit Common Config** — the shared options every app has (appearance, networking, privacy, extensions, export). See [Edit Common Config](/guide/app-actions/edit-common-config/).

Web apps have a single combined **Edit** entry instead of the two.

### What's the difference between preview and export?

**Preview** runs the host path (everything on the builder's classpath). **Export** builds a standalone APK that runs the shell runtime, reading your config from an embedded `app_config.json`. See [Getting Started](/guide/getting-started).

## Building & export

### What are the build modes (FULL / CONTENT_OVERLAY / REUSE_UNSIGNED)?

Rebuilds are incremental and content-addressed:

- `FULL` — rebuild from the template (always used for encrypted builds).
- `CONTENT_OVERLAY` — only app content changed.
- `REUSE_UNSIGNED` — re-sign a previously built unsigned APK.

See [Build APK](/guide/app-actions/build-apk).

### What's the difference between APK and AAB export?

**Build APK** produces an installable, signed APK. **AAB export** (from [Google Play](/guide/more-features/google-play)) produces a Play-ready bundle and rewrites `targetSdk` to the Play-required level. See [APK Export Config](/guide/app-actions/edit-common-config/apk-export).

### Can I publish my app to Google Play?

Usually yes. Web, Multi-Web, HTML, Offline Pack, Frontend, Media, and Gallery apps all export a Play-ready AAB. Two cases cannot: **Node.js / PHP / Python / Go / WordPress** apps, and any build with **resource encryption** enabled. See [Google Play](/guide/more-features/google-play).

### What targetSdk do generated apps use?

Generated APKs inherit the shell template's `targetSdk` (currently 35) and `minSdk` 23. Node.js, PHP, Python, Go, and WordPress APKs are pinned to targetSdk 28 so they can exec bundled binaries; the targetSdk override does not apply to them. Other types can pin targetSdk 28/31/33/34/35/36, and any type can raise minSdk from 23 up to the current targetSdk, from [APK Export Config](/guide/app-actions/edit-common-config/apk-export). The AAB exporter rewrites `targetSdk` to the Play-required level.

### How do I sign with my own key?

Create or import a keystore (PKCS12/PFX/JKS/BKS) and choose the signature schemes (V1/V2/V3) in [APK Export Config](/guide/app-actions/edit-common-config/apk-export).

### Where are build outputs stored?

In the [File Manager](/guide/more-features/file-manager) — APK builds, AAB exports, app clones, and build logs.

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

The runtime binaries aren't bundled into the base app to keep it small; they're downloaded once on first use and cached. Manage them in [Runtime Manager](/guide/more-features/runtime-management) and the [Local Build Environment](/guide/more-features/linux-environment).

### My Node.js app fails with a `loadNode` / `loadJniBridge` error. Why?

The exported APK must embed `libnode_bridge.so`, `libnode.so` (16KB-aligned), and `libc++_shared.so`. A missing native library causes this failure. See the [Node.js](/guide/app-types/nodejs) export requirements.

### How are ports managed? What if there's a conflict?

Runtime apps allocate ports through the [Port Manager](/guide/more-features/port-manager) with a conflict policy: `REASSIGN` (pick another port), `AUTO_KILL` (stop the conflicting service), or `ALERT` (notify).

### Why does my runtime app need a DNS bridge?

The packed native binaries (musl-based) can't always reach the system DNS resolver, so a local DNS bridge proxy provides DNS resolution and outbound HTTP. This is wired automatically.

## Features & config

### How do I make my app fullscreen or hide the status bar?

Use [Fullscreen Mode](/guide/app-actions/edit-common-config/fullscreen) — it controls immersive mode and whether the status/navigation bars stay visible.

### How does ad blocking work in exported apps?

The host ad blocker serves preview, and the compiled rule set ships inside the exported APK. Configure rules/subscriptions per app under [Ad Blocking](/guide/app-actions/edit-common-config/ad-blocking); manage lists in [Hosts Blocking](/guide/more-features/hosts-adblock).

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

### A feature works in preview but not after export. Why?

Usually a config field did not flow through the export chain (model → `ApkConfig` JSON → shell config → runtime). See [Config Field Drift](/developer/config-drift) for the diagnosis checklist.

### My build failed. Where do I look?

The build dialog shows a diagnostic report (failure stage, cause, and the build-log tail) that you can copy. Build logs are also viewable in the [File Manager](/guide/more-features/file-manager).

### My exported app can't reach the network. What should I check?

Check the app's [Custom DNS](/guide/app-actions/edit-common-config/custom-dns) and proxy settings under [Advanced Settings](/guide/app-actions/edit-common-config/advanced-settings). For runtime apps, the local DNS bridge handles resolution automatically.

## Data & help

### How do I back up or migrate my apps?

Use [Data Backup](/guide/more-features/data-backup) (home ⋮ menu) to move the whole workspace. [Export source](/guide/app-actions/export-apk) shares one app as an Android Studio project.

### Where do I get help?

- GitHub: [github.com/shiaho777/web-to-app](https://github.com/shiaho777/web-to-app)
- Telegram: [t.me/webtoapp777](https://t.me/webtoapp777)
- X (Twitter): [@shiaho777](https://x.com/shiaho777)
