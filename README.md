<h1 align="center">
  <a name="webtoapp" href="https://shiaho777.github.io/web-to-app/"><img src=".github/assets/readme/webtoapp.svg" width="100%" alt="WebToApp"></a>
</h1>

<div align="center">

### Build Android, Windows, macOS and Linux apps on your phone

Start with a URL, local files or a server project. Preview it on Android, then build a signed APK or export a desktop app directly on your phone.

<p align="center">
  <a href=".github/docs/README_CN.md"><img src=".github/assets/readme/languages.svg" width="22" height="22" align="absmiddle" alt="切换至简体中文"></a>&nbsp; <b>English &nbsp;·&nbsp; <a href=".github/docs/README_CN.md">简体中文</a></b>
</p>

<p align="center">
  <a href="https://github.com/shiaho777/web-to-app/stargazers"><img src="https://img.shields.io/github/stars/shiaho777/web-to-app?style=flat&logo=github" width="94" alt="Stars"></a>
  <a href="https://github.com/shiaho777/web-to-app/network/members"><img src="https://img.shields.io/github/forks/shiaho777/web-to-app?style=flat" width="75" alt="Forks"></a>
  <a href="https://github.com/shiaho777/web-to-app/actions/workflows/android-ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/shiaho777/web-to-app/android-ci.yml?branch=main&style=flat&label=CI" width="78" alt="Android CI"></a>
  <a href="https://shiaho777.github.io/web-to-app/"><img src="https://img.shields.io/badge/docs-online-blue?style=flat" width="81" alt="Documentation"></a>
  <a href="https://github.com/shiaho777/web-to-app/releases/latest"><img src="https://img.shields.io/github/v/release/shiaho777/web-to-app?style=flat" width="98" alt="Latest Version"></a>
  <a href="https://github.com/shiaho777/web-to-app/releases"><img src="https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=flat&logo=android&logoColor=white" width="112" alt="Android 7.0+"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Unlicense-blue?style=flat" width="119" alt="License: Unlicense"></a>
</p>

<p align="center">
  <a href="https://trendshift.io/repositories/22597?utm_source=repository-badge&utm_medium=badge&utm_campaign=badge-repository-22597"><img src="https://trendshift.io/api/badge/repositories/22597" width="338" alt="GitHub Trending · Repository of the Day"></a>
  <a href="https://trendshift.io/repositories/22597?utm_source=trendshift-badge&utm_medium=badge&utm_campaign=badge-trendshift-22597"><img src="https://trendshift.io/api/badge/trendshift/repositories/22597/weekly?language=Kotlin" width="338" alt="Trendshift · Kotlin Repository of the Week"></a>
</p>

<p align="center">
  <a href="https://play.google.com/store/apps/details?id=shiaho.webtoapp"><img src="docs/public/google-play-en.png" width="47%" alt="Get WebToApp on Google Play"></a>
  <a href="https://github.com/shiaho777/web-to-app/releases/latest"><img src=".github/assets/readme/github-releases-en.svg" width="47%" alt="Download the APK from GitHub Releases"></a>
</p>

<p align="center">
  <a href="https://shiaho777.github.io/web-to-app/"><img src=".github/assets/readme/guide.svg" width="23" height="23" align="absmiddle" alt="">&nbsp;<b>User&nbsp;guide</b></a> &nbsp;
  <a href="https://shiaho777.github.io/web-to-app/guide/faq"><img src=".github/assets/readme/help.svg" width="23" height="23" align="absmiddle" alt="">&nbsp;<b>FAQ</b></a> &nbsp;
  <a href="https://shiaho777.github.io/web-to-app/developer/"><img src=".github/assets/readme/code.svg" width="23" height="23" align="absmiddle" alt="">&nbsp;<b>Developer&nbsp;docs</b></a>
</p>

</div>

---

<p align="center">
  <a href="#quick-start"><img src=".github/assets/readme/start-en.svg" alt="Quick start" width="125" height="34"></a>
  <a href="#projects"><img src=".github/assets/readme/projects-en.svg" alt="Projects" width="108" height="34"></a>
  <a href="#settings"><img src=".github/assets/readme/editor-en.svg" alt="Settings" width="106" height="34"></a>
  <a href="#extensions-and-ai"><img src=".github/assets/readme/tools-en.svg" alt="Extensions and AI" width="130" height="34"></a>
  <a href="#export"><img src=".github/assets/readme/export-en.svg" alt="Export" width="96" height="34"></a>
</p>

## Quick start

Install WebToApp on **Android 7.0 (API 24) or newer**. On GitHub, open the latest release and download the file ending in `.apk` under **Assets**.

The GitHub and Google Play editions store projects separately. [Back up your projects](https://shiaho777.github.io/web-to-app/guide/more-features/data-backup) before switching.

1. On **My Apps**, tap **Create App → Web**.
2. Enter `Example Site` for **App Name** and `https://example.com` for **Website URL**. [Check the two fields](.github/assets/screenshots/23-web-form.jpg), then tap **Save**.
3. Tap the **Example Site** card to preview it. When the page explains that this domain is for documentation examples, press Back. Press it again if prompted.
4. Tap **⋯ → Build app** on that card. Keep **Standalone APK** selected, tap **Build**, then **Install**. If Android asks, allow WebToApp to install apps from this source, return and tap **Install** again. Tap **Open** and compare the page with the preview.

**Want to run it on a computer?** Switch to [Desktop](https://shiaho777.github.io/web-to-app/guide/app-actions/export-desktop) on the same build screen, choose a target under [Platform](.github/assets/screenshots/21-desktop.jpg) and tap the export button. Transfer and extract the complete archive.

Use **⋯** on a card for project actions. Tap the briefcase in the top right of **My Apps** to open the [Toolbox](https://shiaho777.github.io/web-to-app/guide/main-screen/more) for File Manager, Data Backup and About.

<table>
  <tr>
    <td align="center" width="25%"><a href=".github/assets/screenshots/01-home.jpg"><img src=".github/assets/screenshots/01-home.jpg" width="210" alt="My Apps"></a><br><sub><b>My Apps</b></sub></td>
    <td align="center" width="25%"><a href=".github/assets/screenshots/02-app-types.jpg"><img src=".github/assets/screenshots/02-app-types.jpg" width="210" alt="App types"></a><br><sub><b>App types</b></sub></td>
    <td align="center" width="25%"><a href=".github/assets/screenshots/03-app-actions.jpg"><img src=".github/assets/screenshots/03-app-actions.jpg" width="210" alt="Project menu"></a><br><sub><b>Project menu</b></sub></td>
    <td align="center" width="25%"><a href=".github/assets/screenshots/04-toolbox.jpg"><img src=".github/assets/screenshots/04-toolbox.jpg" width="210" alt="Toolbox"></a><br><sub><b>Toolbox</b></sub></td>
  </tr>
</table>

Choose a theme and colors you like in [Toolbox → Appearance](https://shiaho777.github.io/web-to-app/guide/main-screen/dark-light), or keep your system settings.

If you prefer project icons to page previews, turn off **Show list thumbnails** in **Toolbox → About**. For server projects and Local Build Environment, enable **Advanced features** on that screen.

<details>
<summary>See the four steps from building Example Site to opening the installed app</summary>

<table>
  <tr>
    <td align="center" width="25%"><a href=".github/assets/screenshots/17-build.jpg"><img src=".github/assets/screenshots/17-build.jpg" width="210" alt="Standalone APK"></a><br><sub><b>Standalone APK</b></sub></td>
    <td align="center" width="25%"><a href=".github/assets/screenshots/18-success.jpg"><img src=".github/assets/screenshots/18-success.jpg" width="210" alt="Build succeeded"></a><br><sub><b>Build succeeded</b></sub></td>
    <td align="center" width="25%"><a href=".github/assets/screenshots/19-install.jpg"><img src=".github/assets/screenshots/19-install.jpg" width="210" alt="Confirm installation"></a><br><sub><b>Confirm installation</b></sub></td>
    <td align="center" width="25%"><a href=".github/assets/screenshots/20-running.jpg"><img src=".github/assets/screenshots/20-running.jpg" width="210" alt="Installed app"></a><br><sub><b>Installed app</b></sub></td>
  </tr>
</table>

</details>

### Try your own website

Tap **⋯ → Edit** on the card and replace the example URL with your home page. Keep the site icon or tap the square to the left of **App Name** and choose [Upload Image](docs/guide/screenshots/icon-library.jpg). Tap **Save & preview**. Sign in, follow a link within the site and press Android's Back button once. Check that you land on the page you expected.

| Goal | Where to start |
| --- | --- |
| Open a favorite site from the home screen | Create a [Web](https://shiaho777.github.io/web-to-app/guide/app-types/web) project, choose a name and icon, then build a standalone APK |
| Keep docs, tickets and a dashboard together | Create a [Multi-Site](https://shiaho777.github.io/web-to-app/guide/app-types/multi-web) project and set the most useful site as the starting tab |
| Read a manual without a connection | Use [Offline Pack](https://shiaho777.github.io/web-to-app/guide/app-types/offline-pack) for a URL or [HTML](https://shiaho777.github.io/web-to-app/guide/app-types/html) if you have the files |
| Run a Flask service on your phone | Enable Advanced features, import a [Python](https://shiaho777.github.io/web-to-app/guide/app-types/python) project and check its entry point and dependencies |

> [!TIP]
> A standalone APK runs without WebToApp. Offline access depends on where the content comes from. Disconnect and try following links, searching and opening images before relying on it offline.

[Getting started](https://shiaho777.github.io/web-to-app/guide/getting-started) · [Manage saved projects](https://shiaho777.github.io/web-to-app/guide/main-screen/my-apps) · [Compare all project types](https://shiaho777.github.io/web-to-app/guide/app-types/)

## Projects

Open **My Apps → Create App** and choose by source. The search box recognizes filenames such as `index.html`, `photo.jpg` and `main.py`. For server projects, first enable **Toolbox → About → Advanced features** in the top bar.

### From a URL

| Type | How to set it up | What to test |
| --- | --- | --- |
| [Web](https://shiaho777.github.io/web-to-app/guide/app-types/web) | Enter the full URL and choose embedded browsing, Custom Tabs or TWA | Sign-in, external links and Back |
| [Multi-Site](https://shiaho777.github.io/web-to-app/guide/app-types/multi-web) | Add URLs, local content or saved projects. Set a name and icon for each site | The starting site, tab order and per-site settings |
| [Offline Pack](https://shiaho777.github.io/web-to-app/guide/app-types/offline-pack) | Set limits for depth, file count and total size. Include CDN assets as needed | Open the offline preview and check for missing scripts, fonts and images |

For a few sites, try top or bottom tabs. For longer lists, arrange cards or use a drawer. To bring content from several pages into one feed, set the extraction selector and refresh interval for each site.

### From files or projects

| Type | Input | What you get |
| --- | --- | --- |
| [HTML](https://shiaho777.github.io/web-to-app/guide/app-types/html) | A single HTML file, folder or ZIP | A packaged page with its assets, useful for manuals, lessons and small tools |
| [Frontend](https://shiaho777.github.io/web-to-app/guide/app-types/frontend) | Production output from React, Vue, Vite or another framework | Locally served pages. Compatible Godot projects can also use [native export](https://shiaho777.github.io/web-to-app/developer/recipes#export-a-native-godot-android-apk) |
| [Media Gallery](https://shiaho777.github.io/web-to-app/guide/app-types/gallery) | Images, videos or a video folder on the device | A [single-file player](https://shiaho777.github.io/web-to-app/guide/app-types/media), photo album or course library |
| [Home screen widget](https://shiaho777.github.io/web-to-app/guide/app-types/widget) | A website region, HTML or photos | A home screen card managed by WebToApp, with no extra APK to install |

**Example · Package a Vite project**

1. Check that `dist/` contains `index.html` and the files it references. If you only have source files, run your project's build command first, such as `npm run build`.
2. Choose **Frontend → Select Project Folder** and select the whole `dist/` directory. You can also import a ZIP that keeps the same folder structure.
3. Tap **Import Project**. Preview the home page and follow a link to another page. If text loads without styles, check that you included `assets/` and that paths match the filenames, including case.
4. When a GitHub import reports a missing output directory, the screen switches to **Build Project**. If the button is unavailable, check the [Local Build Environment](https://shiaho777.github.io/web-to-app/guide/more-features/linux-environment).

```text
dist/
├── index.html
└── assets/
    ├── index.js
    └── index.css
```

**Updating an HTML project?** Open **Edit Core Config → Update project** and import the complete new folder or ZIP. Review the entry file and changes first. Files missing from the new version will be removed. To continue from an earlier version, create a branch in version history. History stays on this device. Exports and backups include the current files only.

### Run a server on the phone

If your backend is already hosted and the phone only needs its URL, choose Web. If the device needs to handle requests itself, choose a runtime below. Install the components when prompted. WebToApp starts the server on the device and opens its local port in the app.

| Runtime | Projects | Check first |
| --- | --- | --- |
| [Node.js](https://shiaho777.github.io/web-to-app/guide/app-types/nodejs) | Express, Fastify, Koa and native `.node` add-ons | Entry point, start command, dependencies and listening port |
| [PHP](https://shiaho777.github.io/web-to-app/guide/app-types/php) | PHP sites, Laravel and file upload forms | Document root, entry file, Composer dependencies and extensions |
| [WordPress](https://shiaho777.github.io/web-to-app/guide/app-types/wordpress) | Local blogs, theme and plugin demos using PHP and SQLite | Site source, administrator account, themes and plugins |
| [Python](https://shiaho777.github.io/web-to-app/guide/app-types/python) | Flask, Django, FastAPI and Tornado | Startup module, port and dependency list |
| [Go](https://shiaho777.github.io/web-to-app/guide/app-types/go) | Gin, Echo, Fiber and offline builds using `vendor/` | Go module, target architecture and static assets |

- **Components and dependencies.** Use [Runtime Manager](https://shiaho777.github.io/web-to-app/guide/more-features/runtime-management) to install or remove runtimes and the [Local Build Environment](https://shiaho777.github.io/web-to-app/guide/more-features/linux-environment) to set up tools and dependencies.
- **Ports and networking.** [Port Manager](https://shiaho777.github.io/web-to-app/guide/more-features/port-manager) lists active ports. On a conflict, you can use a different port, stop the conflicting service or receive a notification. A local DNS bridge connects runtimes to Android's resolver when needed.
- **Persistent data.** Node.js, PHP, Python and Go projects can read the private data directory from `WTA_DATA_DIR`. Store databases, uploads and user settings there to keep them across in-place updates. Clearing app data or uninstalling removes those files.

[Runtime versions and export requirements](https://shiaho777.github.io/web-to-app/guide/config/runtimes) · [Sample dependencies](sample-bundles/) · [↑ Back to top](#webtoapp)

## Settings

For a Web project, tap **⋯ → Edit** on the card. For other projects, use [Edit Core Config](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-core-config) to replace files, media or startup options. Use [Edit Common Config](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/) for appearance, networking, permissions and export settings.

Scroll through **Basic, Display, Features, Browser and Export** on one page. The top row tracks your position. Tap a section to jump to it. To compare two configurations, [duplicate the project](https://shiaho777.github.io/web-to-app/guide/main-screen/my-apps) first. The copy gets a new package name.

| Goal | Where to go |
| --- | --- |
| Enlarge webpage text | Open [Search settings](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/search-settings) in the top bar, type **Webpage Text Size** and tap the result |
| Choose Embedded, TWA or Custom Tabs | In a Web project, tap the [globe between Search and Templates](.github/assets/screenshots/23-web-form.jpg) to [compare modes](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/web-launch-mode) |
| Upload or replace an icon | Under **Basic**, tap the square with a plus or pencil beside the name. If you already have an image, you can also expand **App Icon** and tap [Change Icon](docs/guide/screenshots/common-icon.jpg) |
| Customize the toolbar | Under **Display**, turn on **Toolbar** and choose which buttons to show |
| Receive website messages | Enable [Smart notifications](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/smart-notifications) under **Features** and choose background delivery and tap behavior |
| Configure the browser | Under **Browser**, expand [Advanced Settings](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/advanced-settings) for page layout and proxies or [Special Settings](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/special-settings) for system integration and sharing |
| Prepare an APK | Under **Export**, open [App & build](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/app-build) for package name, version and signing. Open [Runtime & permissions](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/runtime-permissions) for logs, network trust, performance and permissions |

<table>
  <tr>
    <td align="center" width="25%"><a href=".github/assets/screenshots/05-editor-basic.jpg"><img src=".github/assets/screenshots/05-editor-basic.jpg" width="210" alt="Change icon and style"></a><br><sub><b>Change icon and style</b></sub></td>
    <td align="center" width="25%"><a href=".github/assets/screenshots/07-editor-fullscreen.jpg"><img src=".github/assets/screenshots/07-editor-fullscreen.jpg" width="210" alt="Fullscreen"></a><br><sub><b>Fullscreen</b></sub></td>
    <td align="center" width="25%"><a href=".github/assets/screenshots/08-editor-floating.jpg"><img src=".github/assets/screenshots/08-editor-floating.jpg" width="210" alt="Floating Window"></a><br><sub><b>Floating Window</b></sub></td>
    <td align="center" width="25%"><a href=".github/assets/screenshots/09-editor-toggles.jpg"><img src=".github/assets/screenshots/09-editor-toggles.jpg" width="210" alt="Splash Screen"></a><br><sub><b>Splash Screen</b></sub></td>
  </tr>
  <tr>
    <td align="center" width="25%"><a href="docs/guide/screenshots/launch-mode.jpg"><img src="docs/guide/screenshots/launch-mode.jpg" width="210" alt="Web launch mode"></a><br><sub><b>Web launch mode</b></sub></td>
    <td align="center" width="25%"><a href="docs/guide/screenshots/notifications.jpg"><img src="docs/guide/screenshots/notifications.jpg" width="210" alt="Smart notifications"></a><br><sub><b>Smart notifications</b></sub></td>
    <td align="center" width="25%"><a href="docs/guide/screenshots/export-groups.jpg"><img src="docs/guide/screenshots/export-groups.jpg" width="210" alt="Browser and Export"></a><br><sub><b>Browser and Export</b></sub></td>
    <td align="center" width="25%"><a href="docs/guide/screenshots/apk.jpg"><img src="docs/guide/screenshots/apk.jpg" width="210" alt="Export settings"></a><br><sub><b>Export settings</b></sub></td>
  </tr>
</table>

### Icons, startup and display

| What to change | Where to look |
| --- | --- |
| [App icon](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/app-icon) | Use a detected site or project icon, upload an image or create one in the library. Expand **App Icon** to choose **Adaptive** or **Original** |
| [Splash screen](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/splash) and [announcements](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/announcement) | Adjust image or video duration and skipping. Show messages at startup, at intervals or when offline |
| [Fullscreen Mode](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/fullscreen) and [Browser Toolbar](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/browser-toolbar) | Fullscreen controls the system bars. Turn off the toolbar separately to hide the address. Use the toolbar for find-in-page and the console |
| [Orientation](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/orientation) and [Keep Screen On](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/keep-screen-on) | Choose portrait or landscape for dashboards, slides and videos and keep the display awake as needed |
| [Floating window](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/floating-window) and [long-press menu](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/long-press-menu) | Keep a tool above other apps and choose the actions available for links, text and images |
| [Background music](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/bgm) and gallery | Set up playlists, timed lyrics and a floating player. Configure thumbnails, sorting, looping and playback position in the gallery |

**Text size or page zoom?** If only the text is too small, adjust **Webpage Text Size** from 50% to 200% in [Advanced Settings](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/advanced-settings). To scale buttons, charts and text together, set the initial page zoom between 25% and 500%.

**Using a TV remote?** Enable Android TV compatibility for a web project. The same APK provides a landscape TV entry. Move the cursor with the directional pad and press Select to click. In a Multi-Site app with tabs or a drawer, hold and release Select to switch sites.

### Browser, sign-in and navigation

| Goal | Suggested settings |
| --- | --- |
| Use scripts, plugins or ad blocking | Choose embedded browsing. System WebView is the default. Editions with GeckoView let you install and select it in [Browser Kernel](https://shiaho777.github.io/web-to-app/guide/more-features/browser-kernel) |
| Reuse a browser session | Choose [Custom Tabs](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/web-launch-mode) and use the same browser and profile |
| Hide browser controls on a site you own | Select [TWA](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/web-launch-mode). Configure `assetlinks.json` for the package and signing certificate. Preview uses Custom Tabs, so verify the installed app too |
| Open dashboard links in a browser | Choose to open only external links in the browser. For pop-up sign-in, check that the child window can return its result to the original page |
| Show something useful while the site loads | Import [public native launch content](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/app-build#public-native-launch-content) for a Web or Multi-Site app so users can follow links during startup |

The [builder interface](https://shiaho777.github.io/web-to-app/guide/main-screen/language) supports 中文, English, العربية, Português, Español, Français, Deutsch, Русский, 日本語 and 한국어. Arabic uses a right-to-left layout. Configure [webpage translation](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/translate) separately for the content of a generated app.

### Networking, permissions and files

- **Connections.** Set [Custom DNS](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/custom-dns), DoH, HTTP, HTTPS, SOCKS5 or PAC proxies per project. You can also configure host overrides, backup URLs and offline caching. See [network settings](https://shiaho777.github.io/web-to-app/guide/config/network) for browser differences and ECH.
- **Filtering.** Manage subscriptions in [Hosts Blocking](https://shiaho777.github.io/web-to-app/guide/more-features/hosts-adblock), then choose [ad blocking rules](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/ad-blocking) for each project. Standalone APKs carry the rules compiled at build time. Rebuild after updating subscriptions.
- **Privacy and isolation.** Configure storage isolation, browser fingerprint settings and resource encryption per project. Review [privacy options](https://shiaho777.github.io/web-to-app/guide/config/privacy) and check the permissions under [Runtime & permissions](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/runtime-permissions).
- **Downloads and printing.** Use the system Downloads folder, private storage, a selected directory or a prompt for each download. A page can use `window.print()` to open Android printing or save a PDF.
- **Directory sharing.** [File provider](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/runtime-permissions#file-provider) lets a file manager access selected app directories. Sharing starts read-only and you can revoke access. For a page that needs a user-selected directory, see the [Native Bridge](https://shiaho777.github.io/web-to-app/extensions/native-bridge).
- **Notifications and background tasks.** Enable [Smart notifications](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/smart-notifications) and configure reminders, deep links and [auto-start](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/auto-start). Media sessions can put playback controls in notifications and on the lock screen.

### Activation and access

[Activation codes](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/activation) support local or remote checks. Local codes can limit the time or number of launches. To enforce redemption limits across devices, connect your own HTTPS service, enable device binding and choose an offline policy.

Test device binding with the exported APK. Preview and standalone builds use different signing keys, so the service may receive different device identifiers.

[Remote activation protocol](.github/docs/remote-activation.md) · [Example service](examples/remote-activation-worker/) · [↑ Back to top](#webtoapp)

## Extensions and AI

<table>
  <tr>
    <td align="center" width="25%"><a href=".github/assets/screenshots/06-editor-activation.jpg"><img src=".github/assets/screenshots/06-editor-activation.jpg" width="210" alt="Activation"></a><br><sub><b>Activation</b></sub></td>
    <td align="center" width="25%"><a href=".github/assets/screenshots/10-editor-more.jpg"><img src=".github/assets/screenshots/10-editor-more.jpg" width="210" alt="Ad Blocking"></a><br><sub><b>Ad Blocking</b></sub></td>
    <td align="center" width="25%"><a href=".github/assets/screenshots/11-editor-advanced.jpg"><img src=".github/assets/screenshots/11-editor-advanced.jpg" width="210" alt="Advanced"></a><br><sub><b>Advanced</b></sub></td>
    <td align="center" width="25%"><a href=".github/assets/screenshots/15-plugins.jpg"><img src=".github/assets/screenshots/15-plugins.jpg" width="210" alt="Plugins"></a><br><sub><b>Plugins</b></sub></td>
  </tr>
</table>

### Plugin market

Open **Toolbox → [Manage Plugins](https://shiaho777.github.io/web-to-app/guide/more-features/extension-modules)** and choose [Plugin Market → Discover](.github/assets/screenshots/22-market.jpg) to browse community plugins. You can also import [userscripts](https://shiaho777.github.io/web-to-app/extensions/userscript). The [Browser Extensions](https://shiaho777.github.io/web-to-app/extensions/chrome-mv3) tab lists compatible Chrome extensions. Enable the plugins you want on the project's [Plugins](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/extension-modules) card.

| Extension | Format and API | When to use it |
| --- | --- | --- |
| [JS modules](https://shiaho777.github.io/web-to-app/extensions/js-module) and [CSS modules](https://shiaho777.github.io/web-to-app/extensions/css-module) | JavaScript, CSS, settings and panels | Add buttons, change page styles or create configurable tools |
| [Userscripts](https://shiaho777.github.io/web-to-app/extensions/userscript) | `.user.js` and `GM_*` APIs | Run a script on matching URLs |
| [Chrome MV3](https://shiaho777.github.io/web-to-app/extensions/chrome-mv3) | `.crx`, `.zip` or a store link | Reuse compatible extensions. Check API support before installing |

The community market reads [modules/registry.json](modules/registry.json) and [modules/submissions.json](modules/submissions.json). Contributors submit a module folder and a registry entry. The workflow generates submission records after merge. Browser extensions use Chrome Web Store search, with local import available when the store is unreachable.

[Extension APIs](https://shiaho777.github.io/web-to-app/extensions/api-reference) · [Publish to the market](https://shiaho777.github.io/web-to-app/extensions/publish) · [Submission rules](modules/README.md)

<table>
  <tr>
    <td align="center" width="25%"><a href=".github/assets/screenshots/12-agent.jpg"><img src=".github/assets/screenshots/12-agent.jpg" width="210" alt="Agent"></a><br><sub><b>Agent</b></sub></td>
    <td align="center" width="25%"><a href=".github/assets/screenshots/13-agent-chat.jpg"><img src=".github/assets/screenshots/13-agent-chat.jpg" width="210" alt="Agent chat"></a><br><sub><b>Agent chat</b></sub></td>
    <td align="center" width="25%"><a href=".github/assets/screenshots/14-build-environment.jpg"><img src=".github/assets/screenshots/14-build-environment.jpg" width="210" alt="Build tools"></a><br><sub><b>Build tools</b></sub></td>
    <td align="center" width="25%"><a href=".github/assets/screenshots/16-about.jpg"><img src=".github/assets/screenshots/16-about.jpg" width="210" alt="About"></a><br><sub><b>About</b></sub></td>
  </tr>
</table>

### Agent

The chat uses scripted replies from a local demo endpoint. Agent ran `ListApps` on the emulator to find the saved OpenAI project.

Configure a model under **Toolbox → [AI Settings](https://shiaho777.github.io/web-to-app/guide/more-features/ai-settings)** in the top bar. Then open **Toolbox → [Agent](https://shiaho777.github.io/web-to-app/guide/more-features/agent)** and try a request like this.

> Create a Web app named Project Docs for `https://shiaho777.github.io/web-to-app/`. Enable fullscreen and let me preview it first.

Agent can inspect projects, change settings, build APKs and manage runtimes. Check the target project when it asks for permission to make changes.

| Task | Example request |
| --- | --- |
| Review settings | “List the apps with custom DNS. Leave them unchanged.” |
| Reuse a template | “Save this project's common settings as Internal Tools and list the projects I could apply it to.” |
| Troubleshoot a server | “Check the Python runtime and active ports. Why won't my service start?” |
| Prepare a release | “Check whether I can export an AAB and list any problems I need to fix.” |

Connect services such as Gemini, OpenAI and Anthropic or use Ollama, LM Studio or vLLM. For a custom endpoint, choose its API format and test the connection first.

Plan mode proposes steps for approval before execution. To use the tools from a computer, enable [local MCP](https://shiaho777.github.io/web-to-app/guide/more-features/agent) in About. Write operations still require confirmation on the phone.

## Export

### Choose your output

| Goal | What to use |
| --- | --- |
| Run on a computer | Choose **Build app → [Desktop](https://shiaho777.github.io/web-to-app/guide/app-actions/export-desktop)** and export for Windows x64, macOS ARM64 or Linux x64. The phone downloads templates, engines and runtimes as needed |
| Send someone an app they can install | Choose **Standalone APK** in [Build APK](https://shiaho777.github.io/web-to-app/guide/app-actions/build-apk), test it, then [share the APK](https://shiaho777.github.io/web-to-app/guide/app-actions/share-apk) |
| Keep changing settings on your own phone | Choose [Launcher APK](https://shiaho777.github.io/web-to-app/guide/app-actions/build-apk#launcher-apk). Keep WebToApp and the saved project on your phone. Reopen the launcher after edits |
| Prepare a Google Play upload | Open [Toolbox → Google Play](https://shiaho777.github.io/web-to-app/guide/more-features/google-play) in the top bar to export an AAB. Server projects and signature-bound resource encryption block export |
| Use Android Studio or move one project | [Export source](https://shiaho777.github.io/web-to-app/guide/app-actions/export-apk) creates a ZIP with a starter project and project data. It excludes the full runtime and signing keys |
| Move to another phone and keep shipping updates | Use [Data Backup](https://shiaho777.github.io/web-to-app/guide/more-features/data-backup) and keep your signing keys. Updates need the original package name and signature |

To keep a copy of a launcher APK, a ZIP of launchers or a desktop archive, tap **Save** on the result screen and choose a location in Android. To send it to another app, tap **Share**.

Changed the icon or fullscreen settings but still see the old app? Standalone APKs use the settings saved at build time. Rebuild and install the update. Find earlier APKs in **Toolbox → [File Manager](https://shiaho777.github.io/web-to-app/guide/more-features/file-manager)** in the top bar.

### Package names, signing and updates

1. **Confirm the app identity.** New projects receive a package name. To install two copies side by side, duplicate the project and use different package names. For an update, keep the original package name and signing key.
2. **Keep the signing key.** Create or import a PKCS12, PFX, JKS or BKS keystore. Select V1, V2 and V3 signing as needed. Back up the key before switching devices. The source ZIP excludes it.
3. **Check the version.** Review the version name and code, CPU architectures and minimum Android version. Make sure the version code is high enough to update the installed app.
4. **Test the installed build.** Review the checks, install the APK and try sign-in, notifications, camera access, downloads and external links. Grant folder access separately in the installed app.

> [!IMPORTANT]
> For Google Play, check **Build APK → App features → Resource Encryption → Key Source**. Signature-bound encryption may prevent the app from reading its resources after store signing. Choose **Embedded key (store-safe)** or turn encryption off. The five server project types require APK distribution.

### Build history and troubleshooting

| Symptom | Where to start |
| --- | --- |
| Preview changed but the installed app looks the same | Check the build time and package name, install the latest APK and check the app's own permissions |
| Android won't install an update | Compare package names, signing certificates and version codes. Preserve the original app's data and keys |
| Build failed | Open the failed entry in build history for the stage and original report. The previous successful APK is still available |
| Blank page or missing assets | Check URL, proxy and DNS for live sites. Check the entry file, relative paths and loading mode for local projects |
| The APK grew unexpectedly | Open the size breakdown and check the browser engine, CPU architectures, runtime and media files |

[More answers](https://shiaho777.github.io/web-to-app/guide/faq) · [File Manager](https://shiaho777.github.io/web-to-app/guide/more-features/file-manager) · [Google Play export](https://shiaho777.github.io/web-to-app/guide/more-features/google-play)

### Project management and migration

- In My Apps, filter by type, category or enabled features. Select projects across categories to move, back up or delete them. [Usage Stats](https://shiaho777.github.io/web-to-app/guide/more-features/usage-stats) shows time spent, response times and site health checks.
- Reuse browser settings with [Config Templates](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/config-templates). Applying a template replaces the browser configuration, including toolbar, network and privacy options. The project keeps its name, URL, icon, entry file, runtime dependencies and APK export settings.
- Use [Data Backup](https://shiaho777.github.io/web-to-app/guide/more-features/data-backup) to move a workspace. Review duplicates and select the projects to restore. Save a copy off the phone before switching editions or uninstalling.
- [Export source](https://shiaho777.github.io/web-to-app/guide/app-actions/export-apk) creates a starter Android Studio project. The complete ZIP also restores one project. Before sharing, review the plain-text configuration for credentials and check `TRUNCATED.txt` for omitted files.
- For shortcuts or repackaging an app you maintain, check the scope and signing limitations in [App Modifier](https://shiaho777.github.io/web-to-app/guide/more-features/app-modifier).

## Update WebToApp and your exported apps

Update WebToApp through the channel you installed it from. For the GitHub edition, see the [latest release](https://github.com/shiaho777/web-to-app/releases/latest) for the version, changes and APK.

- **Preview, shortcuts and launcher APKs** use WebToApp on your phone. Reopen the project after updating.
- **Standalone APKs** include their own runtime. To get startup, recovery or download improvements, [build and install an update](https://shiaho777.github.io/web-to-app/guide/update-app) using the original project, package name and signing key.
- **Desktop apps** need a [fresh export](https://shiaho777.github.io/web-to-app/guide/app-actions/export-desktop) for each target. Extract the complete archive into a new folder and test it before replacing the previous copy.

[All releases](https://github.com/shiaho777/web-to-app/releases) · [Privacy policy](https://shiaho777.github.io/web-to-app/privacy) · [↑ Back to top](#webtoapp)

## Developer guide

[Build from source](#build-from-source) · [Compatibility](#build-variants-and-compatibility) · [Repository layout](#repository-layout) · [Contributing](#contributing)

### From a saved project to an APK

The editor uses Kotlin and Jetpack Compose. Koin supplies dependencies and Room stores projects. Preview reads the project record directly. Standalone APKs read configuration and assets from the package at launch.

```text
WebApp → ApkConfigMapper → ApkConfigJsonFactory → assets/app_config.json
app/   → syncShellRuntimeSources → shell/ → webview_shell.apk
```

Gradle builds the runtime template first. During on-device export, `ApkBuilder` writes configuration and assets into a copy of the template, updates the manifest and resource table, adds the required native libraries, then aligns and signs the APK.

| Build mode | When it applies |
| --- | --- |
| `FULL` | Rebuild from the original template. Encrypted builds always use this mode |
| `CONTENT_OVERLAY` | Update the affected files when only project content changed |
| `REUSE_UNSIGNED` | Sign the previous unsigned APK again |

Edit shared runtime sources in `app/`. For a new setting, trace the model, export configuration, JSON field and runtime reader. Gallery and media also have separate players to verify in preview and in the installed APK.

[Architecture](https://shiaho777.github.io/web-to-app/developer/architecture) · [Export pipeline](https://shiaho777.github.io/web-to-app/developer/export-pipeline) · [Shell sync](https://shiaho777.github.io/web-to-app/developer/shell-sync) · [Config checks](https://shiaho777.github.io/web-to-app/developer/config-drift) · [Editor guide](https://shiaho777.github.io/web-to-app/developer/editor-ui)

### Build from source

To compile WebToApp itself, install JDK 17, the Android SDK, the NDK and CMake. See the [contributor guide](.github/CONTRIBUTING.md#local-setup) for versions.

```bash
git clone https://github.com/shiaho777/web-to-app.git
cd web-to-app
./gradlew -PallowDebugSignedRelease=true :app:assembleStandardDebug
```

Find the debug APK at `app/build/outputs/apk/standard/debug/app-standard-debug.apk`. Keep test-signed builds local.

### Build variants and compatibility

| Target | Package or SDK settings |
| --- | --- |
| GitHub edition, `standard` | `com.webtoapp`, minimum API 24, target API 36 |
| Google Play edition, `gplay` | `shiaho.webtoapp`, minimum API 24, target API 36 |
| Regular standalone APK | Defaults to minimum API 23 and target API 35 |
| Server project APK | Targets API 28 to run the bundled server on the device |
| Exported AAB | Targets API 36 |

Configure release signing locally as described in [app/build.gradle.kts](app/build.gradle.kts). [F-Droid builds](https://shiaho777.github.io/web-to-app/developer/fdroid) remain unsigned.

```bash
./gradlew :app:assembleStandardRelease
./gradlew :app:bundleGplayRelease
./gradlew :app:assembleStandardRelease -Pfdroid=true
```

### Repository layout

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

## Contributing

- **Report a problem.** Include the Android and WebToApp versions, project type, steps to reproduce and what happened in preview and after installation in your [issue](https://github.com/shiaho777/web-to-app/issues). For sensitive reports, follow the [security policy](.github/SECURITY.md).
- **Work on the Android app.** Start with the [source guide](app/README.md) and [architecture](https://shiaho777.github.io/web-to-app/developer/architecture). The editor uses Kotlin and Compose. Room stores projects. Gradle copies shared runtime code from [app/](app/) into [shell/](shell/) to build the template. When changing settings, check the [export pipeline](https://shiaho777.github.io/web-to-app/developer/export-pipeline) and [field mappings](https://shiaho777.github.io/web-to-app/developer/config-drift).
- **Submit a plugin.** Read the [extension guide](https://shiaho777.github.io/web-to-app/extensions/) and [market submission rules](modules/README.md).
- **Improve the docs.** Edit the English and Chinese pages in [docs/](docs/) and check the build with `npm --prefix docs run build`.

[Contributor guide](.github/CONTRIBUTING.md) · [Repository conventions](AGENTS.md) · [Build and test scripts](scripts/README.md) · [Examples](examples/)

## Contact

<p align="center">
  <a href="https://github.com/shiaho777/web-to-app"><img src=".github/assets/readme/github.svg" width="28" height="28" align="absmiddle" alt="">&nbsp;<b>GitHub</b></a> &nbsp; &nbsp;
  <a href="https://t.me/webtoapp777"><img src=".github/assets/readme/telegram.svg" width="28" height="28" align="absmiddle" alt="">&nbsp;<b>Telegram</b></a> &nbsp; &nbsp;
  <a href="https://x.com/shiaho777"><img src=".github/assets/readme/x.svg" width="28" height="28" align="absmiddle" alt="">&nbsp;<b>@shiaho777</b></a> &nbsp; &nbsp;
  <a href="https://b23.tv/8mGDo2N"><img src=".github/assets/readme/bilibili.svg" width="28" height="28" align="absmiddle" alt="">&nbsp;<b>Bilibili</b></a>
</p>

<p align="center">Developed by <b>shiaho</b> &nbsp; · &nbsp; QQ group <b>1041130206</b></p>

## Contributors

Thank you to the maintainers and contributors whose work makes WebToApp possible.

<p align="center">
  <picture>
    <source media="(max-width: 580px)" srcset="https://contrib.rocks/image?repo=shiaho777/web-to-app&amp;max=1000&amp;columns=7">
    <img src="https://contrib.rocks/image?repo=shiaho777/web-to-app&amp;max=1000&amp;columns=13" width="660" alt="WebToApp contributors">
  </picture>
</p>

<p align="center">
  <a href="https://github.com/shiaho777/web-to-app/commits/main/">View all commits →</a>
</p>

## Open source acknowledgements

We also thank the teams behind the open source projects that WebToApp uses.

- [AndroidX and Jetpack Compose](https://developer.android.com/jetpack) and [Material Components](https://github.com/material-components/material-components-android) power the editor and app interface.
- [Chromium](https://www.chromium.org/), [GeckoView](https://mozilla.github.io/geckoview/) and [OkHttp](https://square.github.io/okhttp/) support web browsing and networking.
- [Node.js Mobile](https://github.com/nodejs-mobile/nodejs-mobile), [PHP](https://www.php.net/), [Python](https://www.python.org/), [Go](https://go.dev/), [WordPress](https://wordpress.org/), [Godot](https://godotengine.org/) and [esbuild](https://esbuild.github.io/) make it possible to build and run different kinds of projects on Android.
- [React](https://react.dev/) and [Vue](https://vuejs.org/) power the frontend examples.
- [Simple Icons](https://simpleicons.org/) supplies the brand marks for GitHub and the community links.

See the [third-party license catalog](app/src/main/assets/legal/third_party_licenses.json) or open **About → Privacy and licenses → Third-party licenses** in the builder. Components vary by build and export options. Each third-party component retains its own license.

## License

[The Unlicense](LICENSE).

[↑ Back to top](#webtoapp)
