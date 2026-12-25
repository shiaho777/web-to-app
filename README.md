<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="96" alt="WebToApp icon" />

# WebToApp

### Build Android APKs from web projects, directly on your phone.

Start with a URL, local files or a server project. Preview it on your phone and build a signed APK. WebToApp also supports plugins, on-device runtimes and Google Play bundles for eligible projects.

**English** · [简体中文](.github/docs/README_CN.md)

<p align="center">
  <a href="https://github.com/shiaho777/web-to-app/stargazers">
    <img src="https://img.shields.io/github/stars/shiaho777/web-to-app?style=for-the-badge" alt="Stars">
  </a>
  <a href="https://github.com/shiaho777/web-to-app/network/members">
    <img src="https://img.shields.io/github/forks/shiaho777/web-to-app?style=for-the-badge" alt="Forks">
  </a>
  <a href="https://github.com/shiaho777/web-to-app/releases/latest">
    <img src="https://img.shields.io/github/v/release/shiaho777/web-to-app" alt="Latest Version">
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-Unlicense-blue?style=for-the-badge" alt="License: Unlicense">
  </a>
  <a href="https://github.com/shiaho777/web-to-app/releases">
    <img src="https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 7.0+">
  </a>
  <a href="https://github.com/shiaho777/web-to-app/actions/workflows/android-ci.yml">
    <img src="https://github.com/shiaho777/web-to-app/actions/workflows/android-ci.yml/badge.svg" alt="Android CI">
  </a>
  <a href="https://shiaho777.github.io/web-to-app/">
    <img src="https://img.shields.io/badge/docs-online-blue?style=for-the-badge" alt="Documentation">
  </a>
</p>

<p align="center">
  <a href="https://trendshift.io/repositories/22597?utm_source=repository-badge&utm_medium=badge&utm_campaign=badge-repository-22597" target="_blank" rel="noopener noreferrer">
    <img src="https://trendshift.io/api/badge/repositories/22597" alt="shiaho777%2Fweb-to-app | Trendshift" width="250" height="55">
  </a>
</p>

<p align="center">
  <a href="https://play.google.com/store/apps/details?id=shiaho.webtoapp">
    <img src="docs/public/google-play-en.png" width="368" alt="Get WebToApp on Google Play">
  </a>
</p>

</div>

<p align="center">
  <a href="#screenshots">Screenshots</a> ·
  <a href="#what-makes-webtoapp-different">What's different</a> ·
  <a href="#capability-overview">Capability overview</a> ·
  <a href="#what-you-can-build">What you can build</a> ·
  <a href="#quick-start">Quick start</a> ·
  <a href="#full-feature-map">Feature map</a> ·
  <a href="#agent">Agent</a> ·
  <a href="#plugin-market">Plugin market</a> ·
  <a href="#documentation">Docs</a> ·
  <a href="#repository-layout">Repository layout</a> ·
  <a href="#architecture">Architecture</a> ·
  <a href="#build-from-source">Build</a>
</p>

---

## Screenshots

<table>
  <tr>
    <td align="center" valign="top" width="25%"><img src=".github/assets/screenshots/01-home.jpg" width="200" alt="My Apps home screen"><br><sub><b>My Apps</b><br>your projects at a glance</sub></td>
    <td align="center" valign="top" width="25%"><img src=".github/assets/screenshots/02-app-types.jpg" width="200" alt="Create panel with 12 app types"><br><sub><b>Create</b><br>pick from 12 app types</sub></td>
    <td align="center" valign="top" width="25%"><img src=".github/assets/screenshots/03-app-actions.jpg" width="200" alt="Per-app action menu"><br><sub><b>Actions</b><br>build, share, export & more</sub></td>
    <td align="center" valign="top" width="25%"><img src=".github/assets/screenshots/04-toolbox.jpg" width="200" alt="Main toolbox menu"><br><sub><b>Toolbox</b><br>Agent, plugins & local tools</sub></td>
  </tr>
  <tr>
    <td align="center" valign="top" width="25%"><img src=".github/assets/screenshots/05-editor-basic.jpg" width="200" alt="Editor basic info card"><br><sub><b>Editor</b><br>Icon, name, URL & analysis</sub></td>
    <td align="center" valign="top" width="25%"><img src=".github/assets/screenshots/06-editor-activation.jpg" width="200" alt="Editor activation code card"><br><sub><b>Editor</b><br>activation codes</sub></td>
    <td align="center" valign="top" width="25%"><img src=".github/assets/screenshots/07-editor-fullscreen.jpg" width="200" alt="Editor fullscreen settings"><br><sub><b>Editor</b><br>fullscreen & orientation</sub></td>
    <td align="center" valign="top" width="25%"><img src=".github/assets/screenshots/08-editor-floating.jpg" width="200" alt="Editor floating window settings"><br><sub><b>Editor</b><br>floating window</sub></td>
  </tr>
  <tr>
    <td align="center" valign="top" width="25%"><img src=".github/assets/screenshots/09-editor-toggles.jpg" width="200" alt="Editor feature toggles"><br><sub><b>Editor</b><br>Splash, music & translation</sub></td>
    <td align="center" valign="top" width="25%"><img src=".github/assets/screenshots/10-editor-more.jpg" width="200" alt="Editor plugins and ad-blocking toggles"><br><sub><b>Editor</b><br>plugins, ads & more toggles</sub></td>
    <td align="center" valign="top" width="25%"><img src=".github/assets/screenshots/11-editor-advanced.jpg" width="200" alt="Editor advanced and export settings"><br><sub><b>Editor</b><br>advanced & export settings</sub></td>
    <td align="center" valign="top" width="25%"><img src=".github/assets/screenshots/12-agent.jpg" width="200" alt="Agent screen with build suggestions"><br><sub><b>Agent</b><br>describe it, AI builds it</sub></td>
  </tr>
  <tr>
    <td align="center" valign="top" width="25%"><img src=".github/assets/screenshots/13-agent-chat.jpg" width="200" alt="Sample Agent conversation about building a fullscreen OpenAI app"><br><sub><b>Agent</b><br>sample app-building chat</sub></td>
    <td align="center" valign="top" width="25%"><img src=".github/assets/screenshots/14-build-environment.jpg" width="200" alt="Local build environment"><br><sub><b>Build env</b><br>Node, npm & build tools</sub></td>
    <td align="center" valign="top" width="25%"><img src=".github/assets/screenshots/15-plugins.jpg" width="200" alt="Plugins list"><br><sub><b>Plugins</b><br>Built-in & market modules</sub></td>
    <td align="center" valign="top" width="25%"><img src=".github/assets/screenshots/16-about.jpg" width="200" alt="About page"><br><sub><b>About</b><br>version & support</sub></td>
  </tr>
</table>

---

## What makes WebToApp different

- **Build on your phone.** Import a project, preview it, choose permissions, sign the APK and install it without a remote build server.
- **Package a runtime.** Projects that need a local server can use Node.js, PHP, Python, Go or WordPress. The builder downloads the required components on demand.
- **Configure each website.** Choose its browser engine, DNS, proxy, filters and plugins. Userscripts and compatible Chrome MV3 extensions are supported.
- **Choose an output.** [Build an APK](https://shiaho777.github.io/web-to-app/guide/app-actions/build-apk) to install, [export source](https://shiaho777.github.io/web-to-app/guide/app-actions/export-apk) to develop or restore a single project, or [back up your workspace](https://shiaho777.github.io/web-to-app/guide/more-features/data-backup) to migrate devices.

---

## Capability overview

A quick scan of what's in the box. Each links to the detailed feature map below.

| Area | Highlights |
| --- | --- |
| **Build targets** | Web · HTML · Frontend · WordPress · Node.js · PHP · Python · Go · Image · Video · Gallery · Multi-Web |
| **Browser engines** | System WebView by default; optional GeckoView (Firefox) runtime |
| **Network & anti-censorship** | DoH (7 providers), TLS fingerprint spoofing + MITM bridge, ECH, static/PAC/SOCKS5 proxies, CORS bypass |
| **Privacy & hardening** | 50+ vector browser fingerprint disguise, resource encryption (AES-256-GCM), anti-debug, activation gating |
| **Local runtimes** | Native Node.js 18.20, PHP 8.4 + Composer 2.10, Python 3.14, official Go 1.26.10, WordPress 7.x over SQLite |
| **Extensions** | Built-in modules, userscripts with `GM_*`, MV3 Chrome extensions, live Chrome Web Store search |
| **APK/AAB output** | On-device V1/V2/V3 signing, Google Play AAB export with targetSdk rewrite, keystore management |
| **Agent** | Full-app automation via up to 60 tools: generate, build, export, manage ports/engines/runtimes, clone apps, ad-block rules, config templates, and more; auto-retry on 429/5xx, and rotate to another saved key when a provider rate-limits the session |
| **Host languages** | **10 UI languages** — 中文 · English · العربية · Português · Español · Français · Deutsch · Русский · 日本語 · 한국어 (Arabic RTL) |

---

## What you can build

| Input | Output | Good for |
| --- | --- | --- |
| Website URL | WebView-based APK | Landing pages, tools, dashboards, docs, internal systems |
| HTML / static front-end | Local file or localhost APK | React, Vue, Vite, static builds. A plain page can omit the internet permission |
| Node.js / PHP / Python / Go | APK with an on-device local server | Small server apps, admin tools, demos, prototypes |
| WordPress | APK running WordPress over local PHP + SQLite | Portable sites, theme/plugin demos, content packages |
| Website crop, HTML or pictures | [Home screen widget](docs/guide/app-types/widget.md) hosted by WebToApp | Dashboards and photo cards, no extra APK |
| Images / video / galleries | Media-focused APK | Albums, course materials, portfolios, offline viewers |
| Multiple sites | Tab/card/feed/drawer multi-web APK | Link hubs, portals, app collections |
| Installed APK | Rebranded clone or shortcut disguise | Icon/name/package experiments, repackaging research |

Enable **About → Advanced features** for Node.js, PHP, Python, Go and WordPress. Media Gallery supports single files and albums by default.

---

## New in 3.1.6

- Open **About → Third-party licenses** to read the dependency list and notices. Exported APKs keep these files even when you encrypt project assets.
- [Site Health](https://shiaho777.github.io/web-to-app/guide/more-features/usage-stats) recognizes LuCI sign-in pages. [Multi-Site](https://shiaho777.github.io/web-to-app/guide/app-types/multi-web) tabs and automatic status icons stay readable as page colors change.
- WebView loads resources across domains with custom DNS, Hosts or SOCKS5. This release also fixes ad filter updates, playback notifications, the floating plugin button and Element Blocker.
- **Before rebuilding [PHP](https://shiaho777.github.io/web-to-app/guide/app-types/php) or WordPress apps**, check for direct calls to the optional `arraydebug` and `xxhash` extensions. PHP 8.4.16 wta2 removes both.

Rebuild and reinstall standalone APKs to apply the runtime fixes.

## Quick start

1. Download the builder from [GitHub Releases](https://github.com/shiaho777/web-to-app/releases) and install it on **Android 7.0 (API 24) or newer**.
2. On **My Apps**, tap **Create App → Web**, enter an app name and website URL, then tap **Save**.
3. Tap the project card to preview it. To adjust it, tap **⋮ → Edit** on the card and use **Search settings**.
4. Tap **⋮ → Build APK → Build** on the project card. When the build finishes, tap **Install** and test the standalone app.

[Getting started](https://shiaho777.github.io/web-to-app/guide/getting-started) · [Choose an app type](https://shiaho777.github.io/web-to-app/guide/app-types/) · [Customize the builder](https://shiaho777.github.io/web-to-app/guide/main-screen/dark-light) · [Export an AAB](https://shiaho777.github.io/web-to-app/guide/more-features/google-play)

---

## Full feature map

WebToApp has a large number of switches. The sections below group them by use case, kept collapsible so the top of the page stays scannable.

<details>
<summary><b>🌐 Browser engine & networking</b></summary>

- **Dual engine** — System WebView by default, or an optional GeckoView (Firefox) runtime downloaded on first use.
- **Kernel flavor disguise** — present as Chrome, Edge, Samsung Internet, Firefox, or Safari-style while keeping the real engine.
- **Desktop mode**, custom User-Agent, and JS/CSS injection at document-start / end / idle.
- **[Page zoom](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/advanced-settings).** Choose a preset or set the initial zoom per app from 25% to 500% with up to two decimal places, such as 99.99%.
- **Web app navigation** — reopen the last page and scroll position on launch, or open tapped dashboard links in the system browser.
- **Android TV** — enable Android TV compatibility when exporting a web-based project to use the same APK on phones and TVs. TV users can move the cursor with the D-pad and switch sites with the remote. [Build APK](https://shiaho777.github.io/web-to-app/guide/app-actions/build-apk)
- **Native launch content** — package a public first screen for Web and Multi-Site APKs while the configured browser loads the live page. See the [APK export guide](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/apk-export#public-native-launch-content).
- **Popup handling** — same window, external browser, popup window, or block. A script-opened window stays a real child, so popup sign-in can reach `window.opener`.
- **Proxies** — static HTTP/HTTPS/SOCKS5, PAC, authentication, bypass rules, and a local HTTP-to-SOCKS bridge.
- **DNS-over-HTTPS** — Cloudflare, Google, AdGuard, NextDNS, CleanBrowsing, Quad9, Mullvad, plus custom endpoints; strict or automatic modes.
- **Encrypted Client Hello (ECH)** — encrypt the SNI in the TLS handshake on **both engines**: GeckoView via TRR + its ECH prefs, the system WebView via the MITM bridge's Chromium upstream (auto-downloaded on first use, embedded in exported APKs). Auto-wires DoH when toggled; a SOCKS upstream proxy takes precedence.
- **TLS fingerprint spoofing** — impersonate Chrome 131 / Firefox 133 / Safari 18 JA3 profiles (or custom ciphers), served through a local TLS-MITM bridge so the outgoing ClientHello matches a real browser.
- **CORS bypass** — on by default for static SPAs that call external APIs blocked by CORS; same-origin traffic is left alone, and CORS-only apps can use a lightweight `PrivateNetworkNativeBridgeAdapter` without the full Native Bridge surface.
- **Failover** — automatic fallback to mirror URLs when the primary target is unreachable.
- **PWA** offline cache strategies, custom error pages, per-app host overrides, and payment-scheme handlers.
- **Compatibility toggles** — blob download interception, scroll memory, image repair, clipboard / orientation / notification polyfills, private-network bridging, and Native Bridge capability gates. The folder gate lets a page keep one chosen directory and read and write files inside it.
- **Download location** — system Downloads, app-private storage, a user-picked SAF folder, or the system save dialog on every download, wired through the full packaging passthrough chain.

</details>

<details>
<summary><b>🛡️ Privacy, fingerprint defense & hardening</b></summary>

- **Browser fingerprint disguise across 50+ vectors** — User-Agent, WebGL, Canvas, AudioContext, ClientRects, timezone, language, memory, media devices, WebRTC, fonts, battery, permissions, performance, storage, notifications, CSS media, iframe propagation, and error-stack cleanup.
- **Hosts-rule ad blocker** with cosmetic MutationObserver filtering, built-in lists from EasyList, uBlock Origin, AdGuard, AdAway, and language-specific sources. Select lists and custom subscriptions per app and bundle the rules in the APK.
- **Resource encryption** (PBKDF2 + AES-256-GCM) for packaged config, HTML, media, and BGM; optional custom encryption password stronger than package/certificate-derived keys.
- **Runtime hardening** when encryption is on — anti-debug, anti-Frida, DEX-tamper checks; threat response of log-only, silent exit, or randomized crash.
- **WebView/content isolation** for storage, WebRTC, Canvas, Audio, WebGL, fonts, headers, and IP surfaces.
- **Activation-code gating** — local verification, or your own HTTPS endpoint signed with EC P-256. See the [remote activation docs](.github/docs/remote-activation.md).

</details>

<details>
<summary><b>📦 Local server runtimes (fork + exec on-device)</b></summary>

- **Node.js** (18.20.x) runs in a dedicated `:nodejs` OS process via a native `node_launcher` wrapper loading `libnode.so`; supports custom native `.node` extensions.
- **PHP 8.4.16** uses the [wta2 runtime for Android arm64](https://github.com/shiaho777/web-to-app-runtimes/releases/tag/php-8.4.16-android-arm64-wta2), downloaded on first use. It supports the built-in web server, native uploads, Composer 2.10.x and custom native extensions (`zend_extension`, `.so`). The release includes matching sources and rebuild instructions.
- **Python 3.14** — Flask, Django, FastAPI via uvicorn, Tornado, the built-in HTTP server; pip dependencies resolved into `.pypackages`, custom native extensions supported; binary names are versioned so future bumps do not hard-code paths.
- **Go 1.26** — official Linux arm64 toolchain (`.tar.gz` from `dl.google.com`, USTC mirror for CN), on-device `go build` / `go mod` / `go run`, `vendor/` offline builds, static serving, and the native `go_exec_loader` wrapper; DNS and CA trust go through the same local JVM bridge used by PHP.
- **WordPress 7.x** over local PHP + SQLite (`sqlite-database-integration`), with theme and plugin import.
- **Local Build Environment** screen manages toolchains and dependencies for Node, PHP, and Python.
- **Port Manager** coordinates runtime ports across generated apps via broadcast receivers.
- A **local DNS bridge proxy** (HTTP CONNECT in the Android JVM) gives runtimes working DNS resolution and outbound HTTP where the musl/packed binary can't reach the system resolver.

</details>

<details>
<summary><b>🧩 Extensions & automation</b></summary>

- **Built-in modules** — video download (YouTube / Bilibili / Douyin / Xiaohongshu extractors), video enhancer with YouTube cleanup (ad skip, max quality, background play, SponsorBlock), web analyzer, find-in-page, dark mode, privacy tools, content enhancer, element blocker, URL Switcher, and YouTube launcher. Names and descriptions follow the host language.
- **Floating plugin handle** — one enabled plugin opens directly. Several fan out from the handle.
- **Userscripts** — Greasemonkey/Tampermonkey-style `.user.js` with a `GM_*` bridge (storage, requests, styles, menu commands) and promise-based `GM.*` APIs gated by script grants. View Code opens the built-in editor, including a script stored as a file.
- **MV3 Chrome extension runtime** for manifest content scripts in isolated or main worlds, with `chrome.*` polyfills for runtime, storage, tabs, scripting, and declarative network-request parsing.
- **In-app Chrome Web Store search** — browse and install browser extensions by keyword (or paste a store URL / extension ID), with offline fallback to manual import.
- **Export codes** (`WTA1:` gzip + Base64) and QR sharing via ZXing.
- **Agent** — a tool-calling assistant with up to 60 built-in tools covering the entire app surface: create/edit/build/export apps, manage ports and browser engines, install/clear runtimes, ad-block hosts rules, common-config templates (including JSON export and import), usage stats, app cloning, batch import, Play policy checks, and module development. Plan mode waits for user approval; automatic retry/backoff on 429/5xx.

</details>

<details>
<summary><b>📱 App experience</b></summary>

- **Splash screens** — image or video, with skip behavior, trim ranges, and fixed orientation.
- **Background music** — playlists with synced LRC lyrics, lyric animations, custom font/color/stroke/shadow, online music search, a draggable floating player, and a notification player.
- **Toolbar, status bar (light & dark), navigation, floating-window mode, and long-press menu styles.** The browser toolbar is a master toggle (off by default) with per-item buttons for title/URL/back/forward/refresh plus a native **find-in-page** bottom bar and a **console** panel for on-device debugging. Status bar color can follow theme, a custom color, full transparency, or **PAGE_TOP** (sample the page’s top pixels so the chrome matches the content).
- **Download location mode** — system Downloads, app-private directory, a custom SAF folder, or the system save dialog on every download.
- **Announcement templates** for launch, interval, and no-network moments.
- **Host app language** — switch the entire builder UI among 10 languages (中文 / English / العربية / Português / Español / Français / Deutsch / Русский / 日本語 / 한국어); Arabic is full RTL.
- **Translation overlay** — 20 target languages via Google, MyMemory, LibreTranslate, or Lingva engines, with automatic failover across them (in-page translate for the *content* of generated apps, separate from host UI language).
- **Print bridge** — intercept `window.print()` and blob/data-URL PDFs to the Android print framework / PDF export (with an onPageStarted re-inject fallback so late navigations stay hooked).
- **Media Session bridge** — surface web media on the system media notification and lock-screen controls, with Bluetooth and Android Auto support.
- **Notifications** — Web Notification polyfill, scheduled and persistent notifications with progress, URL-polling foreground service, deep links, boot auto-start, scheduled launch, and background-run service.
- **Per-app usage stats** with Vico charts and URL health monitoring.

</details>

<details>
<summary><b>🔧 APK / AAB export & signing</b></summary>

- **Custom package name**, `versionName`, `versionCode`, icon, label, architecture target, and export format. A transparent icon gets a white adaptive plate by default, or a solid color you pick, or a transparent plate. An opaque icon keeps its edge color.
- **SDK levels** — raise minSdk above 23, and pin targetSdk to 28, 31, 33, 34, 35, or 36. Server-runtime types stay at 28. Play AAB export still rewrites targetSdk to 36.
- **Build-time permission injection** — one row per permission a third-party app can declare from API 23 through Android 17. Unused permissions are pruned from the template manifest.
- **Foreground service types** — a generated APK declares a type only when that service ships. Media playback is omitted when media session is off. `DATA_SYNC` stays on the host.
- **One-tap AAB export** — auto-builds the APK on demand, converts it to a Play-ready signed AAB with `targetSdk` rewritten to the Play-required level (currently 36) and protobuf metadata generated locally; cancellable mid-build. Available for every app type except the server-runtime ones and encrypted builds — see [which apps can be published](https://shiaho777.github.io/web-to-app/guide/more-features/google-play).
- **Keystore management** — create, import, export, delete, and certificate-fingerprint viewing; PKCS12/PFX/JKS/BKS import including Android Studio upload-key cases where store and key passwords differ.
- **Signature schemes** — V1, V2, V3 independently controlled, with auto-fallback for legacy certificates; custom V1 signer filename for `META-INF/<name>.SF` / `.RSA`.
- **Performance options** — image compression, WebP conversion, code minification, lazy loading, DNS prefetch, and preload hints.
- **Build history** lets you search previous APKs, read failure reports and inspect package size. Rebuilding the same version keeps the previous successful output.
- **Manage projects in batches.** Filter by type and enabled features, then move, back up or delete apps across categories. Duplicate a project to install a separate copy.
- **[Selective restore](https://shiaho777.github.io/web-to-app/guide/more-features/data-backup).** Review duplicates before importing, restore selected projects or migrate the workspace with a full backup.

</details>

<details>
<summary><b>🗂 File manager & project tooling</b></summary>

- **File manager** — a single screen to view, share, install, open, and clear build outputs (APK builds, AAB exports, app clones, build logs) and a user-files directory, with a read-only build-log viewer.
- **Export source** — a Gradle project you can open in Android Studio: manifest, WebView activity, config, and local files. The zip also doubles as a single-app backup: pick it from **Data Backup → Import Data** after reinstalling to restore that project, including its server-runtime sources. The keystore, `node_modules`, `.git`, and the full shell runtime stay out.
- **Website scraper** for offline packs — HTML, CSS, JS, images, fonts, `url()`, `srcset`, `@import`, path rewriting, same-domain limits, depth limits, and size limits; parallel streaming worker pool with main-thread progress callbacks.
- **Multi-Web layouts** — bottom tabs, top tabs that follow a sideways swipe, cards (1–4 columns and a height slider), feeds, drawers (1–3 columns), site order, the tab opened on launch, per-site icons/theme colors/extraction selectors/refresh intervals, and shared JS/CSS.
- **Gallery apps** — categorized media, grid/list/timeline views, shuffle/single-loop, sorting, thumbnail bar, overlays, auto-next, and playback memory.
- **App Modifier** — shortcut disguise or real binary clone with manifest/resource patching and re-signing.

</details>

<details>
<summary><b>🔬 Specialized tools & research features</b></summary>

- **Device disguise** is included for technical demonstration and must only be used with informed user consent.

</details>

---

## Agent

WebToApp ships a built-in AI agent (open from **⋮ → Agent**) that can operate the entire app through natural-language conversation. Instead of tapping through menus, you describe what you want and the Agent executes it via a tool-calling loop backed by any LLM you configure in [AI Settings](#tech-stack) — Chat Completions, Anthropic Messages, or OpenAI Responses endpoints, plus Google Gemini and Ollama / LM Studio / VLLM locals.

**How it works:**

1. You send a message (or attach an image for visual context).
2. The LLM reasons and emits `tool_calls`.
3. The Agent executes each tool on-device — read-only tools run immediately; write tools pop a permission dialog first.
4. Results flow back to the LLM, which continues until the task is done or it asks you a clarifying question.

**Up to 60 built-in tools, grouped by domain (55 base + 2 plan mode + 3 imagery; the imagery tools load only with an image-capable model):**

| Domain | Examples |
| --- | --- |
| Files | Read, Write, Edit, Delete, List, Glob, Grep project files |
| Apps | List, Get, Create, Update app configurations |
| Config templates | List, save, apply, delete, export, and import a common-config JSON file |
| App lifecycle | Build APK/AAB, Export, Share, Create shortcut, Duplicate, Delete, Move to category |
| Ports & engines | Scan/kill ports, check/select/delete browser engines (WebView, GeckoView) |
| Runtimes | Status, install, and cache-clear for Node.js, PHP, Python, Go, WordPress, Linux env |
| Ad-block | Rule counts, import/remove/enable/disable hosts subscriptions |
| [Stats & health](https://shiaho777.github.io/web-to-app/guide/more-features/usage-stats) | App usage, response times, success rates and failure reasons for each website in a Multi-Site project |
| App modifier | List installed apps, clone/rebrand, batch import, export templates |
| Build env & compliance | Initialize Linux build env, install components, Google Play policy checks |
| Modules | List, create, update extension modules |
| Interaction | Ask user questions (multi-select), plan mode (propose → approve → execute), todo tracking |

---

## Plugin market

WebToApp has a GitHub-backed plugin market for community HTML/CSS/JS plugins. The catalog is just files in this repository, so contributions use a normal pull-request flow.

```
modules/
├── registry.json        # app-facing catalog
├── submissions.json     # CI-generated PR / contributor metadata
├── README.md            # contributor guide
└── <plugin-folder>/     # each plugin (plugin.json + main.js + …)
```

The app fetches both `registry.json` and `submissions.json` and only shows plugins present in both, keeping the in-app catalog aligned with actually-merged PRs. The submissions file also records every contributor per plugin, so the catalog shows stacked avatars and a contributors leaderboard. Catalog files and plugin icons route through a global mirror first, with `raw.githubusercontent.com` and jsDelivr as automatic fallbacks, so the store loads fast everywhere (including mainland China).

- Users open **Plugins** and tap the storefront icon.
- Contributors add a folder under `modules/`, update `registry.json`, and open a PR.
- The default client cache is one hour, so merged plugins propagate without an app update.

The high-level architecture lives here; the canonical submission rules, field schemas, reviewer checklist, and CI validation details live in [`modules/README.md`](modules/README.md).

The community market carries only JS/CSS extension modules. **Browser extensions (MV3)** are no longer a community catalog — instead the **Browser Extensions** tab searches the Chrome Web Store live: type a keyword, browse results, and install on demand through the existing CRX pipeline. Live search requires a network that can reach Google.

## Documentation

The official documentation site is published at **[shiaho777.github.io/web-to-app](https://shiaho777.github.io/web-to-app/)**, in English and 简体中文:

| Section | URL | Covers |
| --- | --- | --- |
| Guide | [/guide/introduction](https://shiaho777.github.io/web-to-app/guide/introduction) | Getting started, main screen, app types, per-app actions and common config, FAQ |
| Developer | [/developer/](https://shiaho777.github.io/web-to-app/developer/) | Architecture, export pipeline, shell sync, config drift, i18n, change recipes |
| Extensions | [/extensions/](https://shiaho777.github.io/web-to-app/extensions/) | JS/CSS modules, userscripts, Chrome MV3, API reference, publishing |
| 简体中文 | [/zh/](https://shiaho777.github.io/web-to-app/zh/) | Full Chinese mirror of every page above |
| Privacy | [/privacy](https://shiaho777.github.io/web-to-app/privacy) | Privacy policy for the builder app. Apps you build need their own |

## Repository layout

| Directory | What you’ll find |
| --- | --- |
| [`app/`](app/) | Android builder, editor, preview and export. Start with the [source map](app/README.md). |
| [`shell/`](shell/) | Runtime template embedded in the builder |
| [`modules/`](modules/) | Plugin catalog and submission guide |
| [`sample-bundles/`](sample-bundles/) | Sample dependencies downloaded on demand |
| [`examples/`](examples/) | [Remote activation worker](examples/remote-activation-worker/) and protocol tests |
| [`docs/`](docs/) | Documentation site in English and Chinese |
| [`scripts/`](scripts/) | Build tools, local checks and device tests |
| [`gradle/`](gradle/) | Gradle wrapper and repository settings |
| [`fastlane/`](fastlane/) | Store listings and release notes by language |
| [`metadata/`](metadata/) | [F-Droid build recipe](metadata/com.webtoapp.yml) |
| [`.github/`](.github/) | [Contributing](.github/CONTRIBUTING.md), [security policy](.github/SECURITY.md) and [workflows](.github/workflows/) |

## Architecture

Gradle selects shared runtime sources from `app/` to build the `shell/` template. On the phone, `ApkBuilder` embeds project settings and assets, patches the manifest and resource table, then signs the APK. The [cloning library](app/clone-host/) belongs to the builder. Its DEX asset task is disabled.

The cross-platform Flutter rewrite remains in development.

| Output | Android compatibility |
| --- | --- |
| WebToApp builder | Requires API 24 and targets API 36 |
| Standard APK export | Defaults to minimum API 23 and target API 35, configurable per project |
| Node.js, PHP, Python, Go and WordPress APKs | Target API 28 to run bundled binaries. These projects support APK distribution only. |
| Google Play AAB | Export sets the target to API 36. See the [Google Play guide](https://shiaho777.github.io/web-to-app/guide/more-features/google-play) for eligibility. |

## Tech stack

- **Interface and storage** use Kotlin, Jetpack Compose, Material 3, Koin, Room and DataStore. See [Editor cards and settings search](docs/developer/editor-ui.md).
- **Browsing and runtimes** use System WebView, optional GeckoView, OkHttp, JNI and native C++.
- **Packaging and verification** use Gson, apksig, Bouncy Castle, Protobuf and Robolectric.

See [app/build.gradle.kts](app/build.gradle.kts) and [shell/build.gradle.kts](shell/build.gradle.kts) for dependencies and versions.

## Build from source

Use JDK 17 and the included Gradle wrapper. See [local setup](.github/CONTRIBUTING.md#local-setup) for Android SDK, NDK and CMake requirements.

Windows builds use Git for Windows for the musl build's shell, tar, and patch commands. Add Git's `cmd` directory to `PATH`. The Android NDK supplies Clang and GNU Make.

For a local build without release credentials, use the test signing option below. Keep debug-signed builds local.

```bash
git clone https://github.com/shiaho777/web-to-app.git
cd web-to-app
./gradlew -PallowDebugSignedRelease=true :app:assembleStandardDebug
```

Two distribution flavors exist, sharing all code and build rules:

| Flavor | `applicationId` | Use |
| --- | --- | --- |
| `standard` | `com.webtoapp` | GitHub / sideloaded releases |
| `gplay` | `shiaho.webtoapp` | Google Play (`com.webtoapp` is already registered there by another party) |

```bash
./gradlew assembleStandardRelease
./gradlew bundleGplayRelease
./gradlew :app:assembleStandardRelease -Pfdroid=true
```

For signed GitHub/Play releases, configure signing through `local.properties` and `app/build.gradle.kts`. The F-Droid flavor leaves the APK unsigned. See [F-Droid](https://shiaho777.github.io/web-to-app/developer/fdroid).

## Contributing

| Lane | What you do | Guide |
| --- | --- | --- |
| `modules/` | Publish a community module to the in-app market | [modules/README.md](modules/README.md) |
| Issues | Report a bug or request a feature | [GitHub Issues](https://github.com/shiaho777/web-to-app/issues) |
| Code | Fix a bug or build a feature in the Android client | [CONTRIBUTING.md](.github/CONTRIBUTING.md) |
| `AGENTS.md` | Authoritative guide for AI coding agents and deep contributors (architecture, shell sync, export pipeline, config drift, packaging constraints) | [AGENTS.md](AGENTS.md) |

## Contact

Developed by **shiaho**.

| Platform | Link |
| --- | --- |
| GitHub | [github.com/shiaho777/web-to-app](https://github.com/shiaho777/web-to-app) |
| Telegram | [t.me/webtoapp777](https://t.me/webtoapp777) |
| X (Twitter) | [@shiaho777](https://x.com/shiaho777) |
| Bilibili | [b23.tv/8mGDo2N](https://b23.tv/8mGDo2N) |
| QQ Group | 1041130206 |

## Open source acknowledgements

Thank you to the maintainers and contributors whose work makes WebToApp possible.

- [AndroidX and Jetpack Compose](https://developer.android.com/jetpack) and [Material Components](https://github.com/material-components/material-components-android) power the editor and app interface.
- [Chromium](https://www.chromium.org/), [GeckoView](https://mozilla.github.io/geckoview/) and [OkHttp](https://square.github.io/okhttp/) support web browsing and networking.
- [Node.js Mobile](https://github.com/nodejs-mobile/nodejs-mobile), [PHP](https://www.php.net/), [Python](https://www.python.org/), [Go](https://go.dev/), [WordPress](https://wordpress.org/), [Godot](https://godotengine.org/) and [esbuild](https://esbuild.github.io/) make it possible to build and run different kinds of projects on Android.
- [React](https://react.dev/) and [Vue](https://vuejs.org/) power the frontend examples.

See the [third-party license catalog](app/src/main/assets/legal/third_party_licenses.json) or open **About → Privacy and licenses → Third-party licenses** in the builder. Components vary by build and export options. Each third-party component retains its own license.

## License

[The Unlicense](LICENSE).

---

<div align="center">

**Open source · Built for Android power users · Star to support the project**

</div>
