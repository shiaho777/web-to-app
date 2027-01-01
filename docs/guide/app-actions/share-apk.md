# Share APK

Builds the APK, then opens the system share sheet to send it. Tap ⋯ on an app card, then **Share APK**.

## How it works

1. WebToApp builds the APK (showing a "building" notice).
2. On success, it reports the incremental build mode used.
3. The system share sheet opens with the APK attached, ready to send to any app.

![Share the installable APK](../screenshots/share.jpg)

## If it fails

A diagnostic report is shown with:

- the failure stage and cause,
- the project details,
- the build-log tail,
- recent logs.

You can copy the report for troubleshooting.

## Notes

- To build without sharing, use [Build APK](/guide/app-actions/build-apk).
- To export the app's source instead of an APK, use [Export source](/guide/app-actions/export-apk).

## Send the tested build

Open history at the top right of the build screen. Search by version and use the share button on that row. Choose a standalone APK for someone without WebToApp. For editing, [export the source](/guide/app-actions/export-apk) and check for private settings before sharing.

![Share the verified build from its history row](../screenshots/pack-builds.jpg "mark:258,643,45,44")
