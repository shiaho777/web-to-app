# Getting started

Turn a website into an installable APK. You need an Android device running **Android 7.0 (API 24) or later** and a website you can open on that device.

## 1. Install WebToApp

<div class="wta-install">

<LatestRelease variant="install" />

</div>

- On **Google Play**, check that the developer is shiaho and tap **Install**.
- On **GitHub Releases**, download the `.apk` file under **Assets**.
- If GitHub is slow, use **APK mirror** to download the same file.

The GitHub and Google Play editions store projects separately. Update through the same channel, or [back up your projects](/guide/more-features/data-backup) before switching.

Choose your preferred language when you first open WebToApp. During the tour, choose any theme and color you like or keep the defaults. You can change them later in [Toolbox → Appearance](/guide/main-screen/dark-light).

![Choose a language and tap the button at the bottom](screenshots/language.jpg "mark:12,722,336,50")
![Choose your preferred display mode and theme color](screenshots/tour.jpg)

Tap **Skip** at the top right to go straight to **My Apps**, or tap **Next** to explore the project types. To adjust notification permissions later, open [About → App permissions](/guide/more-features/about).

![You can decide about notifications later](screenshots/pack-home.jpg "mark:99,519,71,43")

Notifications can show build or download progress. Tap **Later** to try the tutorial first. Tap a marked screenshot to enlarge it or hide the marks.

## 2. Save a web project

1. On **My Apps**, tap **Create App → Web**.
2. Enter `Example Site` for **App Name** and `https://example.com` for **Website URL**. You can choose an icon or keep the default.
3. Tap **Save**. Your project appears on **My Apps**.

![Use Web under From a URL for this exercise](screenshots/pack-choose.jpg "mark:18,373,321,49")

For this example choose **Web** in the first group. If you have a local ZIP, try the [offline checklist](/guide/offline-checklist) instead.

![Enter a name and the full website URL](../../.github/assets/screenshots/23-web-form.jpg "mark:84,163,250,55|25,225,310,55|248,714,94,48")
![Tap the card to preview or the menu to edit and build](screenshots/saved.jpg "mark:299,162,49,43")

## 3. Preview and adjust

Tap the **Example Site** card. The page explains that the domain is for documentation examples. When you use your own site, try signing in, opening a link and going back. To change a setting, return to **My Apps** and tap **⋯ → Edit** on the card. Try searching for **Webpage Text Size** in the [editor](./app-actions/edit-common-config/search-settings). Save your changes and preview again.

![Preview the example before building](screenshots/preview.jpg)
![Find Webpage Text Size in the editor](screenshots/editor-search.jpg "mark:11,114,338,64")

## 4. Build and install

1. Tap **⋯ → Build app** on the project card. Keep **Standalone APK** for this example.
2. Tap **Build**. If a check fails, fix the reported setting and try again.
3. Tap **Install**. If Android asks, allow WebToApp to install apps from this source, return and tap **Install** again. Confirm the app name in the system prompt.
4. Open the installed app from the launcher. Check the same page and links you tried in preview.

![Leave Standalone APK selected and tap Build](../../.github/assets/screenshots/17-build.jpg "mark:11,102,115,39|96,728,251,42")
![Tap Install once the build succeeds](../../.github/assets/screenshots/18-success.jpg "mark:96,728,251,42")

**How can I tell it installed?** Look for Example Site in the Android app drawer. If you only see the card in WebToApp, return to the build screen and check that you confirmed the Android installation prompt.

The standalone app runs without WebToApp. This example still needs a connection to reach the site. To save pages for offline reading, use [Offline Pack](/guide/app-types/offline-pack). After editing the project, rebuild and reinstall the APK. You can find previous builds under **My Apps → Toolbox → [File Manager](/guide/more-features/file-manager)**.

If you use the project on a device with WebToApp installed, you can also build a [Launcher APK](/guide/app-actions/build-apk#launcher-apk). Its icon opens the saved project in WebToApp. Reopen it to pick up changes to project settings.

![Confirm installation in Android](../../.github/assets/screenshots/19-install.jpg "mark:291,442,59,50")
![Example Site running as an installed app](../../.github/assets/screenshots/20-running.jpg)

## Run the same project on a computer

Return to **Build app → Desktop**, select the target and export. Transfer the whole archive and follow the [desktop guide](/guide/app-actions/export-desktop) to extract and run it.

![Choose Windows, macOS or Linux and a browser engine](../../.github/assets/screenshots/21-desktop.jpg "mark:232,102,117,39|11,217,336,63")

## Next steps

- [Build options](/guide/app-actions/build-apk) covers browser engines, signing and rebuilds.
- [Share an APK](/guide/app-actions/share-apk) to send an installable app.
- [Export source](/guide/app-actions/export-apk) to move one project, or [back up the workspace](/guide/more-features/data-backup).
- To build WebToApp itself, see the [contributor guide](https://github.com/shiaho777/web-to-app/blob/main/.github/CONTRIBUTING.md#local-setup).
