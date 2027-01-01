# Data Backup

## Back up selected projects

On [My Apps](/guide/main-screen/my-apps), tap **Select apps**, choose projects, tap the selected count to review the list and choose **Back up**. The archive includes the selected projects’ settings, files, linked assets and categories. If you plan to sign updates on another device, you can include signing keys. Keep archives containing keys private.

![Export all data or choose specific apps](../screenshots/backup.jpg)

## Back up the workspace

Before upgrading or changing devices, open [Toolbox → Data Backup](/guide/main-screen/more), choose **Export Data** and save the ZIP file off the device.

To keep publishing updates, include the signing keys and keep the backup password safe. After restoring, check the package name and signing identity and confirm an in-place update before deleting the original copy.

## Restore projects

1. In **Data Backup → Import Data**, select the ZIP file. **Review import** lists new and duplicate projects. WebToApp skips duplicates and their source files.
2. Choose which projects to restore. Check the scope before confirming a full restore, which can replace local settings and plugin data.
3. Confirm the import. If a new project needs a folder that already exists, WebToApp creates a separate folder. After restoring local settings, the app asks whether to restart.

Multi-Site projects reconnect to imported or matching local projects. If a source is missing, select it again in the editor.

## Source export archives

**Export source** on a single app produces an Android Studio project, and that zip is also a valid WebToApp backup for that one app. It carries `apps.json` (the full project configuration), `resources/` (icons and media), and `local/files/` (HTML, frontend, and Node.js / PHP / Python / Go / WordPress project sources). After reinstalling WebToApp, pick that zip from **Import Data** to restore the app.

A source bundle holds one app only. It does not include global settings, extension modules, ad-block rules, or signing keystores — use **Export Data** for a full snapshot.

## Older source exports

Source bundles exported before 2.8.8 have no `apps.json`, but Import Data can still restore them: the project is rebuilt from the runtime configuration (`app_config.json`), the local web content (`assets/www/`) and the media files the archive carries. URLs, feature settings, multi-site lists, HTML/frontend projects, icons, splash and BGM come back. Two limits are inherent to what old exports packaged: Node.js / PHP / Python / Go / WordPress project files and image/video app media were never included, so for those app types only the configuration is restored; and a few editor-only values (per-site feature overrides, parsed lyrics) fall back to defaults.

## Before uninstalling

WebToApp disables Android's system backup (`allowBackup="false"`), so uninstalling the builder permanently deletes every project, its source files, and its configuration. Export a backup before uninstalling, moving to a new device, or letting a device security scanner act on the app. An "uninstall" triggered by a virus scanner is not reversible.
