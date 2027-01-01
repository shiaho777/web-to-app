# Introduction

Start with a URL, local files or a server project. Preview it on Android, then build a signed APK or export a desktop app directly on your phone. See the [desktop export guide](/guide/app-actions/export-desktop).

::: tip Building your first app?
Follow [Getting started](/guide/getting-started) with a website you can open on your phone. You need Android 7.0 or later to run the builder.
:::

## Pick a walkthrough

| Starting point | Follow along | Check the result |
| --- | --- | --- |
| A working URL | [Turn a site into an APK](/guide/getting-started) | Open the same site from the launcher |
| No website yet | [Download and build a checklist](/guide/offline-checklist) | Check items offline |
| First version installed | [Update the original app](/guide/update-app) | One extra item, still one launcher icon |
| Ready to share | [Choose an export](/guide/app-actions/build-apk) | Pick an APK, AAB, desktop archive or editable project |

## Find the two menus

Use **⋯** on a card for that project. The briefcase at the top right opens the global toolbox, including backup and file management.

![My Apps with saved web projects](../../.github/assets/screenshots/01-home.jpg "mark:316,51,40,40|302,161,43,42")
![File Manager and Data Backup in Toolbox](screenshots/pack-tools.jpg "mark:17,678,325,45")

## Start with what you have

- **One website** · Choose [Web](/guide/app-types/web) to open a URL. To group several sites in tabs or a feed, choose [Multi-Site](/guide/app-types/multi-web).
- **Local files** · Use [HTML](/guide/app-types/html) for an HTML page or ZIP archive. Choose [Frontend](/guide/app-types/frontend) for a built React, Vue or Vite project.
- **A site you need offline** · Try [Offline Pack](/guide/app-types/offline-pack). Test with the network off, especially if the site loads data from a remote API.
- **A backend** · Run [Node.js](/guide/app-types/nodejs), [Python](/guide/app-types/python), [PHP](/guide/app-types/php), [Go](/guide/app-types/go) or [WordPress](/guide/app-types/wordpress) on the device.
- **Images and videos** · Choose [Media Gallery](/guide/app-types/gallery) for single files and albums.
- **Home screen cards** · Crop websites, HTML or images in [Home screen widget](/guide/app-types/widget).

To see server projects in Create App, enable **Advanced features** in [About](/guide/more-features/about). [Compare all 12 types](/guide/app-types/) for details.

## Find the right controls

| I want to… | Where to go |
| --- | --- |
| Create or organize projects | [My Apps](/guide/main-screen/my-apps) |
| Change the URL or icon of a Web project | Card ⋯ → **Edit** |
| Replace local files or change server startup options | Card ⋯ → [Edit Core Config](/guide/app-actions/edit-core-config) |
| Adjust the icon, toolbar or permissions for other types | Card ⋯ → [Edit Common Config](/guide/app-actions/edit-common-config/) |
| Install or share an app | On the card, tap **⋯ → [Build app](./app-actions/build-apk)**. APK-only projects show **Build APK** |
| Move a project to another phone | [Export source](/guide/app-actions/export-apk) or [back up your workspace](/guide/more-features/data-backup) |

The [language selector](/guide/main-screen/language) changes the builder interface. Configure the language of each app separately.

## Preview and installation

Tap a saved project to preview it inside WebToApp. A standalone APK runs independently and uses the settings you included at build time. If you change those settings, rebuild and install the update. Test the installed app on its own before sharing it. A [Launcher APK](/guide/app-actions/build-apk#launcher-apk) requires WebToApp and the saved project.

## Explore further

- [FAQ](/guide/faq) covers signing, updates and troubleshooting.
- [Plugin guides](/extensions/) explain how to add scripts, styles and Chrome MV3 extensions.
- [Developer docs](/developer/) cover the [architecture](/developer/architecture), [export pipeline](/developer/export-pipeline) and [differences between preview and export](/developer/config-drift).
