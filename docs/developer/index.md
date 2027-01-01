# Developer guide

Choose a starting point by the behavior you want to change. Kotlin package paths start at `app/src/main/java/com/webtoapp/`. Other paths start at the repository root.

- **Plan a shared feature or review a change**<br>
  [Architecture across four platforms](/developer/architecture) · [Development standards](/developer/standards)
- **Change a Windows, macOS or Linux export**<br>
  `core/desktopbuilder/`, `app/src/main/assets/desktop/`, `desktop-shell/src/`<br>
  [Desktop export pipeline](/developer/desktop-export) · [Template maintenance](https://github.com/shiaho777/web-to-app/blob/main/scripts/desktop/README.md)
- **Change a screen or add a setting**<br>
  `ui/design/`, `ui/screens/`, `core/i18n/`<br>
  [Editor cards and settings search](/developer/editor-ui) · [Localization](/developer/i18n)
- **Trace project storage and preview**<br>
  `data/model/WebApp.kt`, `data/repository/`, `ui/navigation/`<br>
  [Architecture](/developer/architecture)
- **Diagnose behavior missing from a standalone APK**<br>
  `core/apkbuilder/`, `core/shell/`, `ui/shell/`<br>
  [Android export pipeline](/developer/export-pipeline) · [Config field checks](/developer/config-drift)
- **Change shared runtime or packaging rules**<br>
  `core/webview/` and the root project’s `shell/build.gradle.kts`<br>
  [Shell sync and template](/developer/shell-sync) · [F-Droid](/developer/fdroid)

## Trace a display issue to the code

![Settings paths for the host, standalone Android and desktop](../guide/diagrams/config.svg)

Suppose a page ignores a text size change. Compare the same paragraph at two visibly different sizes in one project.

1. Close and reopen the editor. If the value reverted, inspect the editor binding and the write through `WebAppRepository`.
2. If preview works, rebuild and confirm you opened the new package. For a standalone-only failure, [trace the field](/developer/config-drift) through export, Shell defaults and the engine reader.
3. For a desktop-only failure, compare the system engine and Gecko on the same OS and project. Check the [desktop mapping](/developer/desktop-export). Record archive creation and target OS execution separately.

## Repository layout

[Builder source map](https://github.com/shiaho777/web-to-app/tree/main/app) · [Developer tools](https://github.com/shiaho777/web-to-app/tree/main/scripts)

- `:app` is the builder. It uses Compose, Room and Koin, requires API 24 and targets API 36.
- `:shell` supplies the Android export template. It requires API 23 and targets API 35 by default. Shared runtime sources live in `app/` and are selected at build time.
- `desktop-shell/` contains the native launchers and the Android macOS signer. `scripts/desktop/` maintains launchers, runtimes and toolchains.
- `app/clone-host/` (`:clone-host`) contains app cloning support. The build disables `syncCloneHostDex`, so it does not automatically generate the DEX asset.
- `modules/` holds the plugin catalog, `sample-bundles/` contains on-demand sample dependencies and `scripts/` provides build and verification tools.

## Inspect a WebView over USB

Debug builds enable Android WebView remote debugging when an ordinary app page
is configured, including host previews and debug shell builds. Release builds
do not enable it. The in-app console is separate from Chrome DevTools.

An APK exported by the builder still uses the release shell template; installing
a debug host does not enable inspection in exported release apps. This is a
build-time capability, not an editor setting.

1. Install a debug build and open the web app you want to inspect.
2. Enable USB debugging on the Android device, connect it to your computer,
   and accept the device's USB debugging authorization prompt.
3. Open `chrome://inspect/#devices` in desktop Chrome, enable **Discover USB
   devices**, and select **inspect** next to the page.

For a full setup guide, see [Chrome's WebView debugging documentation](https://developer.chrome.com/docs/devtools/remote-debugging/webviews).

## Start contributing

See [Contributing](/developer/contributing) and [Development tasks](/developer/recipes). [AGENTS.md](https://github.com/shiaho777/web-to-app/blob/main/AGENTS.md) records the workflow and verification requirements for coding agents.
