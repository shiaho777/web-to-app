# HTML

Packages local HTML into the APK and serves it from local files — no remote URL required.

## Import the page and its assets

1. Open **Create App → HTML**. Use manual selection for one page. Choose **ZIP Import** or **Folder Import** to preserve relative paths to scripts, images and subfolders.
2. Check the entry page and file count, enter a name and keep **Automatic** load mode. Tap **Create App** at the top right.
3. Preview the app and reopen it offline. For missing images, check external URLs and the exact case of filenames.

Need sample files? Build the [offline checklist](/guide/offline-checklist), then try [updates and recovery](/guide/update-app).

![Select files, a ZIP archive or a folder](../screenshots/html.jpg)

## Update a project or recover an earlier version

1. On the home screen, open **Edit Core Config** for the HTML project. Under **Update project**, choose **ZIP Import** or **Folder Import**. Save or discard manual file edits first.
2. Select the complete replacement project. The editor keeps the previous entry file if available. You can choose another one. Tap **Update project** in the toolbar and review the entry and file list. Files missing from the replacement will be removed.
3. Optionally enter release notes, check the APK version and tap **Update project** to confirm. The package name, signing settings and common configuration stay in place. Export and install a new APK to update an installed app.

With **Increment APK version** enabled, the new version code exceeds the configured code, the codes in retained history and any installed code the device reports for the same package. A numeric suffix in the version name increments, for example from `1.0.9` to `1.0.10`. Identical files and entry points do not create another update. Saving manual file edits also records history and leaves version numbering to you.

In **Version history**, numbers and arrows show each revision and its parent. Select an earlier revision to compare it with the current files. **Branch from this version** makes its files and entry point current while keeping the previous branch available. This keeps current app settings and does not restore data from an installed app.

History stays on this device. Identical files share storage. APKs, project copies and project backups contain only the current content. Clearing history removes all branches and keeps the current files. Deleting the project also deletes its history.

## Choose a load mode

- **Automatic** works for most projects. Plain pages load from files. ES modules, WASM and service workers may require a local HTTP server.
- **Local file** suits simple static pages. Content requiring a browser origin may still use the local server.
- **Local server** serves the project over HTTP. Use [Port Manager](../more-features/port-manager) to find a free port if needed.

Enable JavaScript for scripted buttons and local storage for pages using `localStorage`. Check that the actual scripts and data files are included too.

## Updating packaged pages

You can export the updated project again. For **unencrypted** pages in your own APK, you can also replace files with a tool such as MT Manager. Keep the entry filename and relative paths, then sign the APK again. To update an existing installation, use the same package name and signing key.

If the old page persists or you see `ERR_CONTENT_LENGTH_MISMATCH`, rebuild from the original project with the latest WebToApp and install the updated APK. If the page registers a service worker, check its cache and update logic too.

For encrypted projects, update the source and export again with your encryption and signing settings.

## Notes

- **Folder access** — in [Special settings](/guide/app-actions/edit-common-config/special-settings), turn on the Native Bridge folder capability. The page picks one directory and can list, read, and write it through `WtaDirectory` on the system WebView. The grant stays on that device, so an exported app asks again. GeckoView does not expose these methods.
- **Local file** does not request the `INTERNET` permission when the page can stay on disk. Automatic does the same for a plain page. A page that needs a CDN, ES modules, or WASM still uses the local server and keeps the permission, as does **Local server**.
- **HTML vs Frontend vs Offline Pack:**
  - **HTML** — you already have static files.
  - [Frontend](/guide/app-types/frontend) — you have a framework project whose build output you package.
  - [Offline Pack](/guide/app-types/offline-pack) — you start from a remote URL and scrape it down.
