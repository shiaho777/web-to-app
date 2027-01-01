# Build an offline checklist

Make a packing list that works in airplane mode. Checking an item advances the progress bar. All you need is an Android device with [WebToApp](/guide/getting-started).

**[Download pack-1.zip](/examples/pack-1.zip)** · About 1.6 KB. Leave it zipped. You can disconnect after downloading it. Tap a screenshot to enlarge it or hide its marks.

## 1. Import the ZIP

On **My Apps**, tap **Create App → HTML** under **From files or projects**. Switch to **ZIP Import** and tap **Select ZIP File**. Pick `pack-1.zip` in the system picker. If it is missing from Recent, open the menu at the top left and choose Downloads.

![Select ZIP Import, then open the picker](screenshots/pack-zip.jpg "mark:122,131,116,39|22,251,316,43")
![Choose pack-1.zip in Recent](screenshots/pack-pick.jpg "mark:14,262,203,58")

## 2. Check the three files and create the app

**Project Check** should show `index.html` as the entry file and **3 files** in total. Tap **File List** to check their names.

| File | Purpose | What you see if it is missing |
| --- | --- | --- |
| `index.html` | Heading, counter, list container and button | No entry file or home page |
| `style.css` | Ivory background, spacing and button colors | Default browser styling |
| `list.js` | Creates the items, counts them and resets the list | A heading with no checkboxes |

Keep the suggested name `pack 1` and **Automatic** load mode. Leave **Enable JavaScript** on. Tap **Create App** at the top right. Back on My Apps, tap the left side of the card to preview it.

![Check the entry and file count, then create the app](screenshots/pack-check.jpg "mark:21,235,317,125|259,52,98,38")
![Tap the left side of the card to preview](screenshots/pack-card.jpg "mark:15,149,203,73")

## 3. Try it offline

Turn on airplane mode and check that Wi-Fi is off. The checklist works even if you decline the notification prompt. Check **Water bottle** and **Keys**. The counter should change from `0 / 3` to `2 / 3`. Tap **Start over** to clear all three boxes.

![Check the first two items in preview](screenshots/pack-zero.jpg "mark:23,265,314,114")
![The installed app shows two packed items. Start over resets it.](screenshots/pack-installed.jpg "mark:21,207,317,47|22,452,149,49")

The sample uses the browser language. A Chinese browser shows **出行清单**. The selections only last until the page reloads. For your own project, reopen it offline and check images, fonts and data requests too.

## 4. Install a standalone APK

1. Return to **My Apps** and tap **⋯ → Build app** on `pack 1`.
2. Keep **Standalone APK** and System WebView. Tap the advisory in the summary. **Icon Missing** means this example can use a default icon. Resolve any blocking issues before continuing.
3. Close the check panel and tap **Build**. When you see **Build succeeded**, tap **Install** and check the name in the system prompt. See [Getting started](/guide/getting-started) for installation permissions.
4. Open `pack 1` from the Android launcher. Check the first two items again. Look for `PACK LIGHT · 01` and `2 / 3` while still offline.

![Choose Standalone APK and tap Build at the bottom](screenshots/pack-build.jpg "mark:11,102,115,39|96,728,251,42")
![Check 1.0.0 (1) and tap Install](screenshots/pack-result.jpg "mark:20,217,320,32|96,728,251,42")

Keep the project and the installed app. Next, [add an umbrella and install an update](/guide/update-app) or [export the checklist for a computer](/guide/app-actions/export-desktop).
