# Share an APK

## Send a tested build

Open **Build app** or **Build APK** for the project and tap the history icon at the top right. Check the version name and code. Tap the share button for that file, then select a destination in the Android share sheet.

The recipient sees a name such as `Demo_v1.0.apk`. The internal build ID stays on your device. If you built the same version twice, use the build time in history to pick the copy you tested.

![Share the verified build from its history row](../screenshots/pack-builds.jpg "mark:258,643,45,44")

## Build and share current changes

Tap **⋯ → Share APK** on the project card. Android opens the share sheet after the build succeeds. If the build fails, check the stage and cause in the diagnostic report. Hide sensitive details such as tokens in URLs before sharing logs.

![Share the installable APK](../screenshots/share.jpg)

Send a [standalone APK](./build-apk) to someone without WebToApp. To let them edit the project, [export the source](./export-apk).
