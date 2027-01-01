---
layout: home

hero:
  name: WebToApp
  text: Build for four platforms on Android
  tagline: Turn websites, local files and server projects into Android, Windows, macOS and Linux apps.
  image:
    src: /logo.png
    alt: WebToApp
  actions:
    - theme: brand
      text: Get Started
      link: /guide/getting-started
    - theme: alt
      text: Desktop export
      link: /guide/app-actions/export-desktop
    - theme: alt
      text: Developer Docs
      link: /developer/
    - theme: alt
      text: View on GitHub
      link: https://github.com/shiaho777/web-to-app

features:
  - icon: <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="4" y="4" width="16" height="16" rx="2"/><path d="M9 4v16"/><path d="M4 9h5"/></svg>
    title: Choose a project type
    details: Find the right starting point for a URL, HTML files, a frontend build, photos or videos.
    link: /guide/app-types/
  - icon: <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M10 2v4M14 2v4M10 18v4M14 18v4M2 10h4M2 14h4M18 10h4M18 14h4"/><rect x="8" y="8" width="8" height="8" rx="1.5"/></svg>
    title: Customize your app
    details: Change the icon, hide system bars, adjust the browser toolbar or reuse settings across projects.
    link: /guide/app-actions/edit-common-config/
  - icon: <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M21 8l-9-5-9 5 9 5z"/><path d="M3 8v8l9 5 9-5V8"/><path d="M12 13v8"/></svg>
    title: Choose an APK
    details: Share a standalone app or use a launcher on your own phone to pick up changes as you edit.
    link: /guide/app-actions/build-apk
---

<div class="wta-home">

## Build your first app from a URL

<div class="wta-steps">

1. **Create a Web project**

   On My Apps, tap **Create App → Web**. Enter a name and the website URL, then tap **Save**.

2. **Preview the site**

   Tap the project card. Try the home page and a link, then return to the card and tap **⋯ → Edit** to make changes.

3. **Install your app**

   Tap **⋯ → [Build app](/guide/app-actions/build-apk)** on the card. Keep Standalone APK selected. Tap **Build**, then **Install**.

</div>

## Guides by project

<div class="wta-types">

<div class="wta-tile">

[**Web and Multi-Site**](/guide/app-types/web)

Open a single URL or use [Multi-Site](/guide/app-types/multi-web) to switch between websites in tabs.

</div>

<div class="wta-tile">

[**HTML and Offline Pack**](/guide/app-types/html)

Build an [offline checklist](/guide/offline-checklist), then [update it](/guide/update-app). For a URL, try [Offline Pack](/guide/app-types/offline-pack).

</div>

<div class="wta-tile">

[**Frontend**](/guide/app-types/frontend)

Follow a Vite example to package the pages, scripts, styles and images in a dist folder.

</div>

<div class="wta-tile">

[**Server projects**](/guide/config/runtimes)

Turn on Advanced features in About to run Node.js, PHP, Python, Go or WordPress on your phone.

</div>

<div class="wta-tile">

[**Media Gallery**](/guide/app-types/gallery)

Group photos and videos into an album or build a player for a single file.

</div>

<div class="wta-tile">

[**Home screen widget**](/guide/app-types/widget)

Show part of a page, HTML or photos on the Android home screen without installing another APK.

</div>

</div>

## Updating to WebToApp 3.2.1

If an engine download stops, reconnect and retry the build. WebToApp can resume a verified download from the last usable byte. Keep the app cache until the build finishes.

- **Preview and launcher APKs** use the updated WebToApp installation. Try saving the attachment again.
- **Standalone APKs** need a [new build](/guide/app-actions/build-apk) to pick up the download fixes. Keep the package name and signing key to update an existing installation.
- **Desktop apps** with a blank window need a [fresh export](/guide/app-actions/export-desktop). Keep your preferred engine and unpack the new archive into a separate folder.

## After your first build

<div class="wta-types">

<div class="wta-tile">

[**Share an APK**](/guide/app-actions/share-apk)

Install the standalone app and check sign-in, navigation and downloads before sending it.

</div>

<div class="wta-tile">

[**Export a Google Play AAB**](/guide/more-features/google-play)

Check your project type, encryption mode and signing choices for issues that block export.

</div>

<div class="wta-tile">

[**Move to a new phone**](/guide/more-features/data-backup)

Back up your projects and signing keys. To work on a single app, you can also [export source](/guide/app-actions/export-apk).

</div>

<div class="wta-tile">

[**Use Agent**](/guide/more-features/agent)

Configure a model, then ask Agent to create a project, check settings or build an APK.

</div>

<div class="wta-tile">

[**Install plugins**](/guide/more-features/extension-modules)

Browse community modules, import userscripts or install compatible Chrome extensions.

</div>

<div class="wta-tile">

[**Troubleshoot a build**](/guide/faq)

If the installed app behaves differently from the preview, find the logs and check permissions and export settings.

</div>

</div>

<div class="wta-cta">

Ready to follow a complete example?

[Install WebToApp and build your first APK](/guide/getting-started)

</div>

</div>
