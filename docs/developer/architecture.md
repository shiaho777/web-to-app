# Architecture

WebToApp runs on Android. The phone stores the project, previews it and assembles exports. A desktop export combines a prebuilt launcher for the destination with the project's files and settings. The public template repository distributes reusable components. It never needs a copy of the user's project to build an app.

## From the editor to a running app

```text
AppNavigation → editor → WebAppRepository → Room
                              │
                       saved WebApp
                              ├─ preview → Android host
                              ├─ EntryBuilder → launcher APK → installed host
                              ├─ ApkBuilder → standalone APK → Android shell
                              └─ DesktopExporter → DesktopBuilder → target archive
                                                      ├─ Windows x64
                                                      ├─ macOS ARM64
                                                      └─ Linux x64
```

[WebApp](https://github.com/shiaho777/web-to-app/blob/main/app/src/main/java/com/webtoapp/data/model/WebApp.kt) holds the project type, identity, content references and configuration. Package paths below start at `app/src/main/java/com/webtoapp/`.

| Execution path | Source of settings | When edits take effect |
| --- | --- | --- |
| Preview | The host opens a web, gallery or media activity with the project | Reopen the preview |
| Launcher APK | A small launcher resolves the saved project through the installed builder | Reopen the entry. Rebuild it for changes to the launcher name or icon |
| Standalone APK | The release shell reads packaged JSON and assets through `ShellModeManager` | Rebuild and install the new APK |
| Desktop archive | The target launcher reads its packaged configuration, scripts and content | Export for the target again and run the new copy |

AAB is an Android distribution format. A home screen widget runs on Android. Neither is a desktop target.

## Updating an open preview

`WebViewActivity` checks saved settings when the same project opens again. A database observer also covers returning through Recents. `PreviewSettings.kt` lists the orientation, brightness, keep-awake and pull-to-refresh settings that can change in place. New settings recreate the preview when it returns to the foreground by default. Add a setting to the live list only when all consumers can receive the update.

Web, media, gallery and shell activities share `projectOrientation`. Keep the Android 16 large-screen compatibility property on activities that control orientation. Retest large windows before targeting API 37, when [Android stops honoring the property](https://developer.android.com/about/versions/16/behavior-changes-16).

## Choose the right code path

1. **Edit and save.** `ui/navigation/AppNavigation.kt` routes by project type. `CreateAppScreen.kt` hosts common settings. Keep draft state, persisted project settings and options for a single build separate. Loading an old project must preserve explicit choices.
2. **Choose an output.** In `ui/screens/`, `HomeProjectCard.kt` uses the project type to label the build action. `BuildModeRow` in `EntryBuildScreen.kt` offers Standalone APK, Launcher APK and, for eligible projects, Desktop. `BuildApkScreen.kt` routes the selected mode. The full project can still lack required source configuration.
3. **Follow Android behavior.** Preview uses `WebViewActivity`, `GalleryPlayerActivity` or `MediaAppActivity`. [Android export](/developer/export-pipeline) writes a snapshot. The [shell build](/developer/shell-sync) selects shared Kotlin sources and generates a smaller string set. Preview and shell players have separate composables.
4. **Follow desktop behavior.** [Desktop export](/developer/desktop-export) maps the saved project in Kotlin, injects browser scripts when applicable and packages Rust/Tauri code already compiled for the target. The launcher handles OS integration. Android services and Compose screens stay on Android.

## Decide who owns a change

| Example | Owner and downstream readers |
| --- | --- |
| Hide helper text in the builder | Host theme and screens. Keep the preference out of exported apps |
| Remember a download destination | Persist the policy in the project. Android resolves its own storage permissions. Desktop resolves a folder on the destination computer |
| Add a gallery control | Check `ui/gallery/` or `ui/media/`, `ui/shell/` and desktop content generation plus the player script |
| Change a browser setting | Check model normalization, [Android field mapping](/developer/config-drift), desktop JSON and the actual reader for each relevant engine |
| Change native desktop window behavior | Start in `desktop-shell/src/`. Identify the affected OS implementations and the launcher release that will carry them |

Use the [development standards](/developer/standards) to decide which outputs need a change. Keep [editor search](/developer/editor-ui) and the [translated labels](/developer/i18n) aligned with the controls users can actually reach.
