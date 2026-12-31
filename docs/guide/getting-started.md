# Getting started

Turn a website into an installable APK. You need an Android device running **Android 7.0 (API 24) or later** and a website you can open on that device.

## 1. Install WebToApp

<div class="wta-install">

<LatestRelease variant="install" />

If Google Play is unavailable, download the APK from [GitHub Releases](https://github.com/shiaho777/web-to-app/releases). For updates, use the same source you installed from. The two editions store projects separately.

</div>

Preview and confirm your language, then choose the appearance. Pick a project type in the tour to open its editor or continue to **My Apps**. If you defer a permission, you can review it later in [About → App permissions](/guide/more-features/about).

## 2. Save a web project

1. On **My Apps**, tap **Create App → Web**.
2. Enter `Example Site` for **App Name** and `https://example.com` for **Website URL**. You can choose an icon or keep the default.
3. Tap **Save**. Your project appears on **My Apps**.

Already have local files? The [app type guide](/guide/app-types/) covers HTML, frontend projects and other inputs.

## 3. Preview and adjust

Tap the **Example Site** card. The page explains that the domain is for documentation examples. When you use your own site, try signing in, opening a link and going back. To change a setting, return to **My Apps** and tap **⋯ → Edit** on the card. Try searching for **Webpage Text Size** in the [editor](/guide/app-actions/edit-common-config/). Save your changes and preview again.

## 4. Build and install

1. Tap **⋯ → Build app** on the project card. The briefcase in the top bar opens the Toolbox. Keep **Standalone APK** for this example.
2. Tap **Build**. If a check fails, fix the reported setting and try again.
3. When the button changes to **Install**, tap it and follow the Android installation prompts.
4. Open the installed app from the launcher. Check the same page and links you tried in preview.

The standalone app runs without WebToApp. This example still needs a connection to reach the site. To save pages for offline reading, use [Offline Pack](/guide/app-types/offline-pack). After editing the project, rebuild and reinstall the APK. You can find previous builds under **My Apps → Toolbox → [File Manager](/guide/more-features/file-manager)**.

If you use the project on a device with WebToApp installed, you can also build a [Launcher APK](/guide/app-actions/build-apk#launcher-apk). Its icon opens the saved project in WebToApp. Reopen it to pick up changes to project settings.

## Run the same project on a computer

Return to **Build app → Desktop**, select the target and export. Transfer the whole archive and follow the [desktop guide](/guide/app-actions/export-desktop) to extract and run it.

## Next steps

- [Build options](/guide/app-actions/build-apk) covers browser engines, signing and rebuilds.
- [Share an APK](/guide/app-actions/share-apk) to send an installable app.
- [Export source](/guide/app-actions/export-apk) to move one project, or [back up the workspace](/guide/more-features/data-backup).
- To build WebToApp itself, see the [contributor guide](https://github.com/shiaho777/web-to-app/blob/main/.github/CONTRIBUTING.md#local-setup).
