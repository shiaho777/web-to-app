# Shell sync and template

WebToApp builds one release template, `webview_shell.apk`. A newly exported APK uses the template embedded in the installed builder. Rebuilding the template on your computer alone leaves that installed copy unchanged.

## Which source should I edit?

- Edit shared Kotlin in `app/src/main/java/`. In [shell/build.gradle.kts](https://github.com/shiaho777/web-to-app/blob/main/shell/build.gradle.kts), `syncShellRuntimeSources` selects the files and copies them to `shell/build/generated/shellRuntimeSrc/`.
- Edit shell-specific entry points such as `WebToAppApplication.kt` in `shell/src/main/java-overrides/`. The shell also has its own manifest and R8 rules.
- Edit localized text in `app/`. [Shell string generation](/developer/i18n) selects members used by the synced runtime. Keep generated directories free of hand edits.

## Rebuild and verify

Without release credentials, add `-PallowDebugSignedRelease=true` to the standard Gradle commands below for local testing. Keep debug-signed builds local.

```bash
./gradlew :shell:assembleRelease :app:syncShellTemplateApk --no-configuration-cache
./gradlew :app:installStandardDebug --no-configuration-cache
```

The first command copies `shell/build/outputs/apk/release/shell-release.apk` to `app/src/main/assets/template/webview_shell.apk`. This local build output stays out of Git. The second command installs the builder on a connected device or emulator. Export and install a test project from that builder.

The host’s `preBuild` normally syncs the template. For PRs changing host main sources, the shell, export tests or selected build files, CI builds the release template, compares the synced bytes and verifies signatures on the template and three demo APKs. Checks using `-PskipShellTemplateSync=true` skip the template build.

## Trace startup

The template starts `ShellActivity`. `ShellModeManager.getConfig()` reads `app_config.json` from assets, decrypting it when required, then parses and validates the configuration. If a feature is missing, [check its JSON key and runtime use](/developer/config-drift).

The template has `minSdk 23` and `targetSdk 35`. `GeneratedSdkLevels` handles per-project overrides and pins process-based runtimes to target 28. Keep host-only dependencies out of the template.
