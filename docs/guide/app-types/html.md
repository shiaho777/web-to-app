# HTML

Packages local HTML into the APK and serves it from local files — no remote URL required.

## Try it step by step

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

## Core config

Backed by `HtmlConfig`.

### Source

- **Project directory** (`projectDir`) — the folder of HTML/CSS/JS, or a `.zip` extracted on import.
- **Files** (`files`) — the packaged files, typed as HTML/CSS/JS/image/font/other.

### Entry

- **Entry file** (`entryFile`) — defaults to `index.html`.

### Loading

- **Load mode** (`loadMode`) — `AUTO` (the default for a new app), `FILE` (file scheme), or `LOCAL_HTTP` (local server).
- **Port** (`port`) — the local server port (for `LOCAL_HTTP`).
- **Port-conflict mode** (`portConflictMode`) — `AUTO_KILL` or `ALERT`.

### Capabilities

- **Enable JavaScript** (`enableJavaScript`).
- **Enable local storage** (`enableLocalStorage`).
- **Allow file access** (`allowFileAccess`) — required for pure file-based loads.

### Appearance

- **Background color** (`backgroundColor`).

## Updating packaged pages

You can export the updated project again. For **unencrypted** pages in your own APK, you can also replace files with a tool such as MT Manager. Keep the entry filename and relative paths, then sign the APK again. To update an existing installation, use the same package name and signing key.

If an older APK still shows the previous page or reports `ERR_CONTENT_LENGTH_MISMATCH` after a replacement, export it once with a version of WebToApp that includes this fix. Future replacements at the same path are detected even when the file size stays the same. The page still manages any service worker it registers itself.

For encrypted projects, update the source and export again with your encryption and signing settings.

## Notes

- The generated app gets `allowFileAccess` so pure file-based loads work offline.
- A Godot web export starts on System WebView. The `Version/4.0` token is removed only when the user agent also contains Chrome, so the engine is not treated as Safari 4. A real Safari version string is left as it is.
- **Folder access** — in [Special settings](/guide/app-actions/edit-common-config/special-settings), turn on the Native Bridge folder capability. The page picks one directory and can list, read, and write it through `WtaDirectory` on the system WebView. The grant stays on that device, so an exported app asks again. GeckoView does not expose these methods.
- **Local file** does not request the `INTERNET` permission when the page can stay on disk. Automatic does the same for a plain page. A page that needs a CDN, ES modules, or WASM still uses the local server and keeps the permission, as does **Local server**.
- `AUTO` uses the file scheme for a plain page. A page that needs a real origin is served from the local HTTP server: a CDN URL, an ES module (`type=module` or a dynamic `import(`), `.mjs`, `.wasm`, a service worker, a web manifest, or cross-origin isolation. A saved `FILE` page stays on the file scheme unless it needs that origin. `fetch` or `localStorage` alone does not force the server. `LOCAL_HTTP` always uses it. The built-in code editor soft-wraps by default, with a toggle, and highlights HTML.
- **HTML vs Frontend vs Offline Pack:**
  - **HTML** — you already have static files.
  - [Frontend](/guide/app-types/frontend) — you have a framework project whose build output you package.
  - [Offline Pack](/guide/app-types/offline-pack) — you start from a remote URL and scrape it down.
