# Build APK

On the project card, choose **⋯ → Build app**, then **Standalone APK** or **Launcher APK**. Eligible projects also offer [Desktop](/guide/app-actions/export-desktop). Projects limited to APKs still show **Build APK**.

## Which file should I send?

![Launchers read the saved project. Standalone APKs and desktop apps use an exported copy.](../diagrams/outputs.svg)

| Goal | Choose | What the recipient needs |
| --- | --- | --- |
| Install directly | **Standalone APK → Build → Share** | Android and the APK. Online sites still need a connection. |
| Change settings often | **Launcher APK** | The same edition of WebToApp and the original project |
| Submit to Google Play | [Export AAB](/guide/more-features/google-play) | Send the AAB to Play Console. Use an APK for a direct test. |
| Run on a computer | [Desktop](/guide/app-actions/export-desktop) | Complete archive for the target OS and processor |
| Keep editing on a new phone | [Back up the project and keys](/guide/more-features/data-backup) | Restore the backup on the new device. An APK alone cannot restore the project. |

## First build

1. Open the project menu shown below and tap **Build app**. Check the name in the header and keep **Standalone APK**.
2. Open the checks in the summary. The missing icon in this example is an advisory. Fix any blocking issues listed for your project.
3. Tap **Build**, then **Install** and confirm. To keep this exact build, use **Save as**.

![Project actions on the OpenAI card](../../../.github/assets/screenshots/03-app-actions.jpg "mark:181,496,168,45")
![Choose Standalone APK and review app features](../../../.github/assets/screenshots/17-build.jpg "mark:12,100,113,42|96,727,251,44")

## Launcher APK

Choose **Launcher APK** for a project you use on a device with WebToApp installed. Keep **Standalone APK** for an app that must run without WebToApp.

1. Choose the version name and code, tap **Build**, then install the APK. It has its own icon, package and signing key and can coexist with a standalone build.
2. Tap the icon to open the saved project in WebToApp. It uses the same runtime, permissions and storage as the project’s home screen shortcut. Reopen the project after editing its settings. Rebuild the launcher to update its installed name, icon or version.
3. To save several launchers, turn on **Export multiple launchers**, select at least two projects and export the ZIP. Each APK uses its project’s version settings. Extract the ZIP before installing the individual APKs.

On the result screen, tap **Save** and choose a folder in the Android file picker. You can change the suggested name before saving. For a batch export, save the ZIP once. If two APKs inside it have the same name, the second gets a number such as ` (1)` before `.apk`.

For a new device, save the APKs and separately back up your WebToApp projects with their signing keys. Install the same WebToApp edition and restore the backup. The launcher looks up the saved project even if its database ID changes. If the original project is missing, restore a backup or explicitly link a trusted launcher to another project. A copy has its own identity. Keep the signing key to install future updates over the existing APK.

![Set the launcher APK version](../screenshots/launcher.jpg)

## Standalone APK

Each new project gets its own package name. Renaming a project keeps that name. A valid custom package name takes precedence. If the build checks flag a shared package name, keep the original package name and signing key for updates. Choose a different package name for a separate app.

Each successful build has its own APK and metadata file in build history. Rebuilding the same version or cancelling a build leaves previous APKs available.

## Review checks and history

Check the effective settings and resolve any blocking issues before building. Follow the current stage during the build. On success, save or share the APK or inspect its size breakdown. If a build fails, search the build history for that attempt to open the original error report.

![A missing icon is an advisory](../screenshots/pack-preflight.jpg "mark:14,698,333,76")
![Open history at the top right and search by version](../screenshots/pack-builds.jpg "mark:13,571,334,52")

For an update, verify the original package and key, then increase the version code. Try the [checklist update](/guide/update-app).

## Build options

![Select a browser engine in Build options](../screenshots/pack-options.jpg "mark:109,268,96,37|21,367,319,72")

- **Browser engine** — Web, Multi-Site, HTML, and Frontend projects can use System WebView or GeckoView on builder editions that include GeckoView. GeckoView downloads on first use. The F-Droid edition uses System WebView for browser-based APKs.
- **APK Runtime** — Frontend projects can also use [Native Godot](/developer/recipes#export-a-native-godot-android-apk) when the imported files include the matching Android project pack.
- **Resource encryption** — PBKDF2 + AES-256-GCM for packaged config/HTML/media/BGM, with an optional custom password. Enabling it activates runtime hardening (anti-debug, anti-Frida, DEX-tamper) and always forces a full rebuild. An encrypted HTML site stays ciphertext in the APK and is decrypted in memory for each request, so the plaintext site folder is not kept.
- **Isolation** — per-app isolation of storage, WebRTC, Canvas, Audio, WebGL, fonts, headers, and IP. Generated fingerprints identify as a phone (Android Chrome, Edge, Firefox, Samsung Internet, or iPhone Safari), and the request User-Agent matches the client hints. A saved desktop fingerprint is replaced on the next launch. A custom User-Agent, desktop mode, and a desktop kernel flavor stay as you set them.
- **Background run** — keep the app's service alive in the background.
- **Smart Notifications** shares the editor setting for web notifications, reminders and background delivery. See [Smart notifications](./edit-common-config/smart-notifications).
- Under **App features**, enable [File provider](/guide/app-actions/edit-common-config/runtime-permissions#file-provider) to let file managers such as MT Manager access selected app folders without root. Choose read-only or read/write access, or revoke existing grants.
- **Force full rebuild** — skip incremental caching.
- **Version code** Check **Auto-bump version** in App & build. For an update, confirm a higher version code in the build summary and keep the existing package name and signing key.

A **preflight check** runs first and reports blocking errors. After a successful build the summary offers [Export source](/guide/app-actions/export-apk), and you can jump to [AAB export](/guide/more-features/google-play).

When this package is already installed, **Launch** sits between AAB and the main build/install button, and the header card opens the same package. The action appears again when you return from the system installer. A package with no launcher icon shows a toast instead of doing nothing.

![Build succeeded. Tap Install to continue.](../../../.github/assets/screenshots/18-success.jpg "mark:96,727,251,44")
![Confirm installation in Android](../../../.github/assets/screenshots/19-install.jpg "mark:291,442,59,50")

## Use a TV remote

**Android TV compatibility** adds a TV launcher entry and banner to the same APK. Phones and tablets keep the regular launcher, browser engine, orientation and touch settings. On Android TV, web pages open fullscreen in landscape using System WebView and JavaScript. Use the D-pad to move the cursor and press Center to click. The cursor is bundled with the APK.

In a Multi-Site app that uses tabs or a drawer, hold and release Center while viewing a page to open the site list. Use the D-pad to select a site. Press Back to close the cursor settings before navigating away from the page.

On TV the app disables pull-to-refresh, the floating window, the touch toolbar, the floating Back button and the long-press menu. The remote Back button still works. GeckoView's ECH setting applies only on devices using GeckoView. Ad blocking, host mappings, scripts and other plugins keep their configured settings. The compatibility option is available for web-based projects. Native image, video and gallery projects use their own players.

WebToApp patches the shell template, embeds your config and content, prunes unused permissions, and signs the result (V1/V2/V3).

## Updating local server apps

Generated apps compare a digest of the bundled project files at startup. Installing a build with the same version picks up changed files. Extraction and migration take place in a staging directory. A failed extraction leaves the previous project intact.

Node.js, PHP, Python and Go servers can read the private directory path from `WTA_DATA_DIR`. Use it for databases, uploads and user settings. This directory survives app updates. Uninstalling the app or clearing its data removes it. Host previews can continue to use a development directory.

On the first upgrade from an older build, the app keeps common SQLite files, files in `uploads`, and WordPress databases and uploads. New bundled code takes precedence. Files that cannot be merged are backed up in `backups` beside `WTA_DATA_DIR`. Back up custom storage locations before upgrading and check the result. Existing databases stay at their original paths until your project moves them.

## Incremental rebuilds

When ad blocking is enabled, the build cache includes the compiled rules. After you refresh a local subscription, a normal rebuild picks up changed rules even if the subscription URL stays the same.

| Mode | When |
| --- | --- |
| `FULL` | Template or identity changed; always for encrypted builds |
| `CONTENT_OVERLAY` | Only app content changed |
| `REUSE_UNSIGNED` | Re-sign a previously built unsigned APK |

Cache keys are content hashes, never timestamps. Never feed a signed/renamed APK back as a template.

## Signing

- **Keystore** — create/import/manage keys (PKCS12/PFX/JKS/BKS).
- **Schemes** — V1/V2/V3 independently controlled, with legacy auto-fallback and a custom V1 signer filename.

Outputs land in the [File Manager](/guide/more-features/file-manager).

![Choose APK signing schemes](../screenshots/schemes.jpg)
