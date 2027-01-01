# Export source

Packages a compilable Android Studio project for the app and opens the system share sheet so you can save or send the zip.

## Where

- On the home screen, tap ⋯ on an app card, then **Export source**.
- On the build page, after a successful build, tap **Export source** on the build summary.

![Android shares the project as a ZIP archive](../screenshots/export.jpg)

## What is in the zip

Open the folder in Android Studio to sync and build it.

- `settings.gradle.kts`, `build.gradle.kts`, and `app/build.gradle.kts` are the Gradle project.
- `app/src/main/java/.../MainActivity.kt` opens the app's page or local files in a WebView.
- `app/src/main/AndroidManifest.xml` holds the package name, permissions, and icon.
- `app/src/main/assets/app_config.json` is the runtime configuration embedded in a WebToApp APK. An encrypted build stores that file as ciphertext inside the APK; this copy is plaintext.
- `app/src/main/res/xml/network_security_config.xml` and `res/raw/` are the network-trust settings.
- `app/src/main/assets/www/` and `assets/files/` hold local HTML, frontend, gallery, splash, and audio. `node_modules` and `.git` are left out.

## Restore or install

- Select the complete ZIP in [Data Backup → Restore from backup → Select ZIP File](/guide/more-features/data-backup) to restore one project. Current exports include `apps.json` and project resources. Use Export Data to migrate the whole workspace.
- Use [Build APK](/guide/app-actions/build-apk) for direct installation or [AAB export](/guide/more-features/google-play) for Google Play. The source project builds a basic WebView app and omits the full shell runtime and signing keystore.

::: warning Before sharing
The archive stores configuration in plain text and can include activation secrets and proxy credentials. If `app/src/main/assets/TRUNCATED.txt` is present, the size limit prevented some files from being exported.
:::
