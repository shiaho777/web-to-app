# Data Backup

When changing devices, take your editable projects and the keys needed for updates. To give a friend an installable app, [share the APK](/guide/app-actions/share-apk) and keep your backup private.

## On the old phone

1. Open **My Apps → Toolbox → Data Backup** and check the full backup count. This example has one [checklist project](/guide/offline-checklist).
2. Tap **Export Data**. If prompted to back up signing keys, enter a password of at least 12 characters twice and tap **Back up with keys**. Keep the password separately.
3. Choose a destination. Check the counts on **Export complete** and keep a copy of the ZIP in a secure location you control. The password protects only the signing keys. Other files may contain private data.

![Check the count and export data](../screenshots/pack-data.jpg "mark:22,251,316,44")
![Enter and confirm the password to include keys](../screenshots/pack-keys.jpg "mark:68,372,224,110|159,491,135,47")

### Two messages worth checking

![Skip keys leaves signing keys out of the backup](../screenshots/pack-skip.jpg "mark:23,224,238,39")
![The project already exists on the original phone](../screenshots/pack-restore.jpg "mark:20,178,241,30|14,248,331,66")

- **Signing keys were not backed up**. The first image shows the result of choosing **Skip keys**. Unless you have the original key stored separately, repeat the export on the old phone with keys included.
- **0 new · 1 duplicates**. The second image shows the same ZIP on the original phone. Tap **Cancel**. On the new phone, check the list again before importing.

## Back up selected projects

On [My Apps](/guide/main-screen/my-apps), tap **Select apps**, choose projects, tap the selected count to review the list and choose **Back up**. The archive includes the selected projects’ settings, files, linked assets and categories. If you plan to sign updates on another device, you can include signing keys. Keep archives containing keys private.

![Export all data or choose specific apps](../screenshots/backup.jpg)

## Back up the workspace

Before upgrading or changing devices, open [Toolbox → Data Backup](/guide/main-screen/more), choose **Export Data** and save the ZIP file off the device.

To keep publishing updates, include the signing keys and keep the backup password safe. After restoring, check the package name and signing identity and confirm an in-place update before deleting the original copy.

## Restore projects

1. In **Data Backup → Restore from backup → Select ZIP File**, select the ZIP file. **Review import** lists new and duplicate projects. WebToApp skips duplicates and their source files.
2. Choose which projects to restore. Check the scope before confirming a full restore, which can replace local settings and plugin data.
3. Confirm the import. If a new project needs a folder that already exists, WebToApp creates a separate folder. After restoring local settings, the app asks whether to restart.

Multi-Site projects reconnect to imported or matching local projects. If a source is missing, select it again in the editor.

## Source export archives

**Export source** on a single app produces an Android Studio project, and that zip is also a valid WebToApp backup for that one app. It carries `apps.json` (the full project configuration), `resources/` (icons and media), and `local/files/` (HTML, frontend, and Node.js / PHP / Python / Go / WordPress project sources). After reinstalling WebToApp, pick that zip under **Restore from backup** to restore the app.

A source bundle holds one app only. It does not include global settings, extension modules, ad-block rules, or signing keystores — use **Export Data** for a full snapshot.

## What if the source ZIP has no `apps.json`?

For an older WebToApp source export, select the original ZIP under **Data Backup → Restore from backup**. WebToApp reconstructs projects from `app_config.json`, `assets/www/` and the bundled assets. Check the import preview before confirming.

- URLs, feature settings, site lists, HTML or frontend content and bundled icons, splash screens and background music can be restored.
- The old format omitted Node.js, PHP, Python, Go and WordPress source files and the original media for image and video apps. Only settings can be restored for those projects. Locate the original files separately.
- Editor data such as per-site overrides and parsed lyrics may revert to defaults.

## Before uninstalling

WebToApp disables Android's system backup (`allowBackup="false"`), so uninstalling the builder permanently deletes every project, its source files, and its configuration. Export a backup before uninstalling, moving to a new device, or letting a device security scanner act on the app. An "uninstall" triggered by a virus scanner is not reversible.
