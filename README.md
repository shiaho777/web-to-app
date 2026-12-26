<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="80" alt="WebToApp icon" />

# WebToApp

**Turn a website or local project into an Android app on your phone.**

[Download APK](https://github.com/shiaho777/web-to-app/releases/latest) · [Google Play](https://play.google.com/store/apps/details?id=shiaho.webtoapp) · [Documentation](https://shiaho777.github.io/web-to-app/) · [简体中文](.github/docs/README_CN.md)

<p align="center">
  <a href="https://github.com/shiaho777/web-to-app/releases/latest">
    <img src="https://img.shields.io/github/v/release/shiaho777/web-to-app" alt="Latest Version">
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-Unlicense-blue?style=flat" alt="License: Unlicense">
  </a>
  <a href="https://github.com/shiaho777/web-to-app/releases">
    <img src="https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=flat&logo=android&logoColor=white" alt="Android 7.0+">
  </a>
  <a href="https://github.com/shiaho777/web-to-app/actions/workflows/android-ci.yml">
    <img src="https://github.com/shiaho777/web-to-app/actions/workflows/android-ci.yml/badge.svg" alt="Android CI">
  </a>
</p>

</div>

WebToApp previews, packages and signs your app on the device. Give a website its own home screen icon, turn an HTML manual into an offline reader or run a Flask project on your phone. You can do all three without a PC or a remote build server.

## Quick start

Install WebToApp on **Android 7.0 (API 24) or newer**. On GitHub, open the latest release and download the file ending in `.apk` under **Assets**. The GitHub and Google Play editions store projects separately. [Back up your projects](https://shiaho777.github.io/web-to-app/guide/more-features/data-backup) before switching.

1. On **My Apps**, tap **Create App → Web**.
2. Enter `Example Site` for **App Name** and `https://example.com` for **Website URL**. Tap **Save**.
3. Tap the **Example Site** card to preview it. When you see **Example Domain**, return to **My Apps**.
4. Tap **⋮ → Build APK** on that card. Keep **Standalone APK** selected, tap **Build**, then **Install**. Open **Example Site** from your home screen and check for the same page.

**Which ⋮ menu?** The one on the card controls that project. The one in the top bar opens [global tools](https://shiaho777.github.io/web-to-app/guide/main-screen/more), including File Manager, Data Backup and About.

<table>
  <tr>
    <td align="center" width="25%"><img src=".github/assets/screenshots/02-app-types.jpg" width="200" alt="Choose a type"><br><sub>Choose a type</sub></td>
    <td align="center" width="25%"><img src=".github/assets/screenshots/05-editor-basic.jpg" width="200" alt="Name and URL"><br><sub>Name and URL</sub></td>
    <td align="center" width="25%"><img src=".github/assets/screenshots/01-home.jpg" width="200" alt="My Apps"><br><sub>My Apps</sub></td>
    <td align="center" width="25%"><img src=".github/assets/screenshots/03-app-actions.jpg" width="200" alt="Project menu"><br><sub>Project menu</sub></td>
  </tr>
</table>

<details>
<summary>View 12 more screenshots of the editor, plugins, Agent and build environment</summary>

<table>
  <tr>
    <td align="center" width="25%"><img src=".github/assets/screenshots/06-editor-activation.jpg" width="200" alt="Activation codes"><br><sub>Activation codes</sub></td>
    <td align="center" width="25%"><img src=".github/assets/screenshots/07-editor-fullscreen.jpg" width="200" alt="Fullscreen"><br><sub>Fullscreen</sub></td>
    <td align="center" width="25%"><img src=".github/assets/screenshots/08-editor-floating.jpg" width="200" alt="Floating window"><br><sub>Floating window</sub></td>
    <td align="center" width="25%"><img src=".github/assets/screenshots/09-editor-toggles.jpg" width="200" alt="Splash and translation"><br><sub>Splash and translation</sub></td>
  </tr>
  <tr>
    <td align="center" width="25%"><img src=".github/assets/screenshots/10-editor-more.jpg" width="200" alt="Plugins and filters"><br><sub>Plugins and filters</sub></td>
    <td align="center" width="25%"><img src=".github/assets/screenshots/11-editor-advanced.jpg" width="200" alt="Export settings"><br><sub>Export settings</sub></td>
    <td align="center" width="25%"><img src=".github/assets/screenshots/15-plugins.jpg" width="200" alt="Plugins"><br><sub>Plugins</sub></td>
    <td align="center" width="25%"><img src=".github/assets/screenshots/04-toolbox.jpg" width="200" alt="Tools"><br><sub>Tools</sub></td>
  </tr>
  <tr>
    <td align="center" width="25%"><img src=".github/assets/screenshots/12-agent.jpg" width="200" alt="Agent"><br><sub>Agent</sub></td>
    <td align="center" width="25%"><img src=".github/assets/screenshots/13-agent-chat.jpg" width="200" alt="Agent chat"><br><sub>Agent chat</sub></td>
    <td align="center" width="25%"><img src=".github/assets/screenshots/14-build-environment.jpg" width="200" alt="Build environment"><br><sub>Build environment</sub></td>
    <td align="center" width="25%"><img src=".github/assets/screenshots/16-about.jpg" width="200" alt="About"><br><sub>About</sub></td>
  </tr>
</table>

</details>

## What do you want to build?

| What you have in mind | Choose in Create App |
| --- | --- |
| Open the current version of a website | [Web](https://shiaho777.github.io/web-to-app/guide/app-types/web) |
| Switch between several sites in tabs | [Multi-Site](https://shiaho777.github.io/web-to-app/guide/app-types/multi-web) |
| Read online documentation without a connection | [Offline Pack](https://shiaho777.github.io/web-to-app/guide/app-types/offline-pack). Check the offline preview for missing resources before saving |
| Package `index.html` with its styles, scripts and images | [HTML](https://shiaho777.github.io/web-to-app/guide/app-types/html). Import the entire folder or ZIP |
| Package the `dist/` folder from a React, Vue or Vite project | [Frontend](https://shiaho777.github.io/web-to-app/guide/app-types/frontend) |
| Run a server on the phone | [Node.js](https://shiaho777.github.io/web-to-app/guide/app-types/nodejs), [PHP](https://shiaho777.github.io/web-to-app/guide/app-types/php), [Python](https://shiaho777.github.io/web-to-app/guide/app-types/python), [Go](https://shiaho777.github.io/web-to-app/guide/app-types/go) or [WordPress](https://shiaho777.github.io/web-to-app/guide/app-types/wordpress) |
| Make a photo portfolio or a video player | [Media Gallery](https://shiaho777.github.io/web-to-app/guide/app-types/gallery) for a single item or a collection |
| Show part of a page, HTML or photos on the home screen | [Home screen widget](https://shiaho777.github.io/web-to-app/guide/app-types/widget). WebToApp manages it directly, with no extra APK to install |

To see the server options, open **⋮ in the top bar → About → Advanced features**. The first run may download a runtime. [Compare all project types](https://shiaho777.github.io/web-to-app/guide/app-types/)

**Will it work offline?** A standalone APK runs without WebToApp. A Web project still needs to reach its website, and local pages may call remote APIs. Before relying on offline access, disconnect and try opening images, following links and searching.

## Install, share or move a project

| Goal | What to use |
| --- | --- |
| Send someone an app they can install | Choose **Standalone APK** in [Build APK](https://shiaho777.github.io/web-to-app/guide/app-actions/build-apk), test it, then [share the APK](https://shiaho777.github.io/web-to-app/guide/app-actions/share-apk) |
| Keep changing settings on your own phone | Choose [Launcher APK](https://shiaho777.github.io/web-to-app/guide/app-actions/build-apk#launcher-apk). Keep WebToApp and the saved project on your phone. Reopen the launcher after edits |
| Prepare a Google Play upload | Open [⋮ → Google Play](https://shiaho777.github.io/web-to-app/guide/more-features/google-play) in the top bar to export an AAB. Server projects and signature-bound resource encryption block export |
| Use Android Studio or move one project | [Export source](https://shiaho777.github.io/web-to-app/guide/app-actions/export-apk) creates a ZIP with a starter project and project data. It excludes the full runtime and signing keys |
| Move to another phone and keep shipping updates | Use [Data Backup](https://shiaho777.github.io/web-to-app/guide/more-features/data-backup) and keep your signing keys. Updates need the original package name and signature |

Changed the icon or fullscreen settings but still see the old app? Standalone APKs use the settings saved at build time. Rebuild and install the update. Find earlier APKs in **⋮ → [File Manager](https://shiaho777.github.io/web-to-app/guide/more-features/file-manager)** in the top bar.

## Settings and tools

For a Web project, tap **⋮ → Edit** on the card and search for a setting. For other projects, use [Edit Core Config](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-core-config) to replace files or change startup options and [Edit Common Config](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/) for appearance, permissions and export settings.

- **Go fullscreen.** [Fullscreen Mode](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/fullscreen) controls the Android status and navigation bars. If the address bar is still visible, check [Browser Toolbar](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/browser-toolbar).
- **Customize browsing.** Choose a [browser engine](https://shiaho777.github.io/web-to-app/guide/more-features/browser-kernel) and configure [proxies and DNS](https://shiaho777.github.io/web-to-app/guide/config/network), [ad blocking](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/ad-blocking) or a [splash screen](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/splash) for each app.
- **Reuse settings.** Save a [configuration template](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/config-templates). Applying one replaces all common settings in the destination project. Review them before saving.
- **Control access.** Set up [activation codes](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/activation) or use [File provider](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/apk-export#file-provider) to give a file manager access to selected folders.
- **Troubleshoot a local server.** Check [Runtime Manager](https://shiaho777.github.io/web-to-app/guide/more-features/runtime-management) for missing components, then look for conflicts in [Port Manager](https://shiaho777.github.io/web-to-app/guide/more-features/port-manager).
- **Reuse browser sign-in.** Choose Custom Tabs in [Web](https://shiaho777.github.io/web-to-app/guide/app-types/web). If you manage the website, you can also configure a Trusted Web Activity and verify the site association.
- **Monitor sites.** See response times and failed checks in [Usage Stats](https://shiaho777.github.io/web-to-app/guide/more-features/usage-stats). Adjust page zoom, navigation and downloads in [Advanced Settings](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/advanced-settings).
- **Change languages.** The builder supports [ten interface languages](https://shiaho777.github.io/web-to-app/guide/main-screen/language). Each generated app can use its own language.

### Agent

Configure a model under **⋮ → [AI Settings](https://shiaho777.github.io/web-to-app/guide/more-features/ai-settings)** in the top bar. Then open **⋮ → [Agent](https://shiaho777.github.io/web-to-app/guide/more-features/agent)** and try a request like this.

> Create a Web app named Project Docs for `https://shiaho777.github.io/web-to-app/`. Enable fullscreen and let me preview it first.

Agent can inspect projects, change settings, build APKs and manage runtimes. Check the target project when it asks for permission to make changes.

### Plugin market

Open **⋮ → [Manage Plugins](https://shiaho777.github.io/web-to-app/guide/more-features/extension-modules)** in the top bar to browse community modules or import [userscripts](https://shiaho777.github.io/web-to-app/extensions/userscript). The [Browser Extensions](https://shiaho777.github.io/web-to-app/extensions/chrome-mv3) tab lists compatible Chrome extensions. Enable the plugins you want on the project's [Plugins](https://shiaho777.github.io/web-to-app/guide/app-actions/edit-common-config/extension-modules) card.

[Getting started](https://shiaho777.github.io/web-to-app/guide/getting-started) · [FAQ](https://shiaho777.github.io/web-to-app/guide/faq) · [Release notes](https://github.com/shiaho777/web-to-app/releases) · [Privacy policy](https://shiaho777.github.io/web-to-app/privacy)

## Build from source

To compile WebToApp itself, install JDK 17, the Android SDK, the NDK and CMake. See the [contributor guide](.github/CONTRIBUTING.md#local-setup) for versions.

```bash
git clone https://github.com/shiaho777/web-to-app.git
cd web-to-app
./gradlew -PallowDebugSignedRelease=true :app:assembleStandardDebug
```

Find the debug APK at `app/build/outputs/apk/standard/debug/app-standard-debug.apk`. Keep test-signed builds local.

<details>
<summary>Build variants, Android compatibility and release commands</summary>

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

</details>

## Contributing

- **Report a problem.** Include the Android and WebToApp versions, project type, steps to reproduce and what happened in preview and after installation in your [issue](https://github.com/shiaho777/web-to-app/issues). For sensitive reports, follow the [security policy](.github/SECURITY.md).
- **Work on the Android app.** Start with the [source guide](app/README.md) and [architecture](https://shiaho777.github.io/web-to-app/developer/architecture). The editor uses Kotlin and Compose. Room stores projects. Gradle copies shared runtime code from [app/](app/) into [shell/](shell/) to build the template. When changing settings, check the [export pipeline](https://shiaho777.github.io/web-to-app/developer/export-pipeline) and [field mappings](https://shiaho777.github.io/web-to-app/developer/config-drift).
- **Submit a plugin.** Read the [extension guide](https://shiaho777.github.io/web-to-app/extensions/) and [market submission rules](modules/README.md).
- **Improve the docs.** Edit the English and Chinese pages in [docs/](docs/) and check the build with `npm --prefix docs run build`.

[Contributor guide](.github/CONTRIBUTING.md) · [Repository conventions](AGENTS.md) · [Build and test scripts](scripts/README.md) · [Examples](examples/)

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

<p align="center">
  <a href="https://trendshift.io/repositories/22597?utm_source=repository-badge&utm_medium=badge&utm_campaign=badge-repository-22597" target="_blank" rel="noopener noreferrer">
    <img src="https://trendshift.io/api/badge/repositories/22597" alt="shiaho777%2Fweb-to-app | Trendshift" width="250" height="55">
  </a>
</p>
