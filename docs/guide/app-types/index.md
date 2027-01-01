# Create App

Open **[My Apps](/guide/main-screen/my-apps) → Create App**. The picker groups options by source. If you're unsure where to start, try searching for a filename such as `index.html`, `photo.jpg` or `main.py`. For server projects, enable [Advanced features](/guide/more-features/about) first.

![Choose what to build from a URL or local files](../../../.github/assets/screenshots/02-app-types.jpg)

For sample files, download the [offline checklist](/guide/offline-checklist) or import the built-in JSON Tools example under [Frontend](/guide/app-types/frontend).

## From a URL

| What should the app show? | Choose |
| --- | --- |
| Current data from a website, such as orders or inventory | [Web](/guide/app-types/web) |
| Several sites you can switch between, such as docs, tickets and a dashboard | [Multi-Site](/guide/app-types/multi-web) |
| Saved pages, such as a manual you can read without a signal | [Offline Pack](/guide/app-types/offline-pack) |

**Web or Offline Pack?** Web visits the original site, which suits sign-in, queries and forms. Offline Pack saves the pages and resources it can fetch. Check the offline preview for missing files, then disconnect and follow a few links. Search, sign-in and data refreshes that call remote APIs still need a connection.

## From files or projects

| What do you have? | Choose |
| --- | --- |
| An HTML file, folder or ZIP with styles, scripts and images | [HTML](/guide/app-types/html) |
| Build output from React, Vue, Vite or another frontend project | [Frontend](/guide/app-types/frontend) |
| Photos, videos or a video folder on the device | [Media Gallery](/guide/app-types/gallery) |
| Part of a website, HTML or photos to display on the home screen | [Home screen widget](/guide/app-types/widget) |

- **Only have source files?** If your folder contains `package.json` and `src/`, check the [frontend build steps](/guide/app-types/frontend). If the app needs Express or another server at runtime, see [Node.js](/guide/app-types/nodejs).
- **Playing one video?** Add a single file with no folders and select [single-item playback](/guide/app-types/media). Multiple items or folders use gallery mode.
- **Just want a home screen card?** WebToApp manages widgets directly. You can skip the APK build.

## Server projects

Open **Toolbox → About → Advanced features** in the top bar, then return to **Create App**. These projects can run a server on your phone. When prompted, install the [runtime](/guide/more-features/runtime-management) or set up the [Local Build Environment](/guide/more-features/linux-environment).

| Examples | Choose | Check first |
| --- | --- | --- |
| PHP sites, Laravel | [PHP](/guide/app-types/php) | Web root, entry file and Composer dependencies |
| Local blogs, theme demos | [WordPress](/guide/app-types/wordpress) | Site source, admin account and plugins |
| Express, Fastify, Koa | [Node.js](/guide/app-types/nodejs) | Start command, entry file and listening port |
| Flask, Django, FastAPI | [Python](/guide/app-types/python) | Startup method and dependencies |
| Gin, Echo, Fiber | [Go](/guide/app-types/go) | Go module, target architecture and static files |

You can distribute these projects as standalone APKs. They cannot export a [Google Play AAB](/guide/more-features/google-play). If your backend is already hosted and the phone only needs to open its URL, choose **Web**.

![Turn on Advanced features in About](../screenshots/advanced.jpg "mark:10,485,338,82")
![Server projects after enabling Advanced features](../screenshots/servers.jpg "mark:173,297,168,43")

## Edit a saved project

Tap a project card to preview it. Tap **⋯** on the card to open its menu.

- For Web projects, **Edit** lets you change the URL, icon and browser settings together.
- For other projects, use [Edit Core Config](/guide/app-actions/edit-core-config) to replace files or change startup options. Use [Edit Common Config](/guide/app-actions/edit-common-config/) for appearance, permissions and export settings.

When the preview looks right, follow [Getting started](/guide/getting-started) to build and install your first APK.
