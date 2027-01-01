# Update an installed app

Finish the [offline checklist](/guide/offline-checklist) first. Keep `pack 1` and its installed APK. You will add **Umbrella** after **Charging cable** and keep a single launcher icon.

**[Download pack-2.zip](/examples/pack-2.zip)**. This is a complete replacement. For your own app, [back up the project and signing keys](/guide/more-features/data-backup) first. Any old files missing from the new archive will be removed.

## 1. Replace files in the original project

1. On **My Apps**, tap **⋯ → Edit Core Config** on the original card. A new project or duplicate gets a separate identity.
2. Under **Update project**, tap **ZIP Import → Select ZIP File** and choose `pack-2.zip`. Keep `index.html` as the entry file.
3. Tap **Update project** at the top right. Pause at the confirmation panel to compare the files.

![Open Edit Core Config on the original card](screenshots/pack-menu.jpg "mark:19,547,160,42")
![Switch to ZIP Import, then select a file](screenshots/pack-replace.jpg "mark:122,192,116,39|22,312,316,43")

## 2. Review and confirm the changes

Expect **Added 0 · Modified 2 · Removed 0**. The heading in `index.html` changes to `02` and `list.js` adds the umbrella. The stylesheet stays the same. If you see unexpected removals, close the panel and check the folder structure and contents of your ZIP.

Leave **Increment APK version** on. Here the version changes from `1.0.0 (1)` to `1.0.1 (2)`. Android uses the code in parentheses to compare versions. Tap **Update project** at the bottom. Reopen **Edit Core Config → Version history** to see both entries.

![Review changes and version, then confirm](screenshots/pack-diff.jpg "mark:21,292,255,42|21,372,310,60|21,547,318,39")
![The second entry is current. The first is still available.](screenshots/pack-versions.jpg "mark:27,432,305,87")

## 3. Install the update

Preview the project. You should see four items while the installed standalone app still has three. Return to **⋯ → Build app → Standalone APK**. Keep the same package name and signing key, then tap **Build**.

Check for `1.0.1 (2)` in the summary. Tap **Install** and confirm the update in Android. Leave the original app installed. Reopen the app from the launcher and check all four items. Look for `PACK LIGHT · 02` and `4 / 4`.

![Check the built version, then install](screenshots/pack-rebuilt.jpg "mark:19,217,320,32|139,727,208,43")
![Umbrella is now the fourth item](screenshots/pack-done.jpg "mark:20,207,318,47|21,438,317,56")

## 4. Recover an earlier version

In **Edit Core Config → Version history**, tap the first entry and review the changes. Use the back arrow to leave without applying them. To restore those files, tap **Branch from this version**. Existing branches stay available. With version increments on, this example would become `1.0.2 (3)`. Build and install again to return the installed app to three items.

![Branch from old files in Version history](screenshots/pack-branch.jpg "mark:21,555,317,41")
![The history button on the build screen lists generated APKs](screenshots/pack-builds.jpg "mark:11,632,338,140")

| Symptom | What to check |
| --- | --- |
| No changes to apply | Did you select the first ZIP again? Identical files and entry points produce no update. |
| Signature conflict | Stop and recover the original key. Uninstalling can erase app data. |
| Two launcher icons | Compare package names. Check for a new project or Launcher APK. |
| Four items in preview, three on the launcher | Find `1.0.1 (2)` in Build History and install that APK. |
| History missing on a new device | HTML history stays on the original device. Backups contain current files. Save older versions as separate ZIPs. |
