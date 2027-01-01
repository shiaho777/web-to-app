# Google Play

To prepare a Google Play upload, open **[Toolbox → Google Play](/guide/main-screen/more)** in the top bar of My Apps and export a signed Android App Bundle (AAB). To send someone a file for direct installation, use [Build APK](/guide/app-actions/build-apk).

## Check your project first

| Project or setting | What to do |
| --- | --- |
| Web, Multi-Site, HTML, Offline Pack, Frontend, Media Gallery | Continue to the AAB checks for encryption and project settings |
| Node.js, PHP, Python, Go, WordPress | Distribute an APK. These types need to execute bundled server programs on the device |
| Resource encryption off | Leave the key source as it is |
| Resource encryption on | Select **Embedded key (store-safe)** under **Key Source**. Signature-bound encryption blocks export |

**Why does signature-bound encryption block export?** This mode depends on the certificate used at build time to decrypt resources. If the store signs the app with a different certificate, the installed app may be unable to read those resources. Open **Standalone APK → App features → Resource Encryption → Key Source**, choose the embedded key or turn off resource encryption, then return to Google Play to review the checks.

Multi-Site apps do not bundle server runtimes from other projects. If a site references a server project, export uses its URL. Check that another device can reach that address directly.

![Check the selected project before exporting an AAB](../screenshots/play.jpg "mark:19,356,320,50")

## Export an AAB

1. Check the project, package name, version and signing details. With several projects, tap the project name or arrows on the top card to open **Change app**. With one project, the card shows an AAB badge. You can also tap **AAB** at the bottom left of the project build screen.
2. Resolve any blocking issues and review the warnings. For an update, confirm that you have the app's upload key.
3. Tap **Export AAB**. WebToApp builds the APK if needed, then assembles and signs the bundle on your device. You can cancel during export.
4. Save or share the `.aab` file. Find it again in recent exports on this page or in [File Manager](/guide/more-features/file-manager).

A successful export means the file is ready. Upload it to Play Console to continue the store submission and review process.

## First submission and updates

1. For a new app, settle on a package name and back up the signing key and password. For updates, compare the previous upload, keep the package name, use the valid upload key and increase the version code.
2. In Play Console, choose the matching app and track. Upload the `.aab`, check the detected version and device coverage, and write release notes. Use a testing track for sign-in, purchases or links that depend on the signing identity.
3. Check pending changes and rollout scope in Publishing overview before submitting. **Changes in review** confirms submission. After approval, check the release status against the app's publishing settings.

For TWA, distinguish the upload key from the app signing certificate used on installed builds. See [website association](/guide/app-types/web).

## APK and AAB targets

Regular APKs default to `minSdk` 23 and `targetSdk` 35. You can raise the minimum or adjust the target in [APK Export Config](/guide/app-actions/edit-common-config/apk-export). Server projects use a fixed APK target of 28. WebToApp sets the AAB target to 36 during export, so you can leave the APK target unchanged.
