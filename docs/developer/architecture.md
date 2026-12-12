# Architecture

A project starts as a [WebApp](https://github.com/shiaho777/web-to-app/blob/main/app/src/main/java/com/webtoapp/data/model/WebApp.kt) with a type, identity, source and feature settings. The builder saves it through `WebAppRepository` and Room. A preview can read that record directly. An installed export has its own copy of the settings and assets.

## Follow a project

1. **Edit.** `ui/navigation/AppNavigation.kt` chooses an editor for the app type. The common editor in `CreateAppScreen.kt` binds controls to the project’s draft settings.
2. **Preview.** The home screen opens `WebViewActivity` for web-based projects, `GalleryPlayerActivity` for galleries and `MediaAppActivity` for images and video.
3. **Build.** [ApkBuilder](/developer/export-pipeline) converts the project to `ApkConfig`. It writes the configuration and assets into a copy of the release shell template and signs the output.
4. **Launch.** `ShellActivity` reads the packaged settings through `ShellModeManager`. The shell chooses the appropriate browser, local server or native player. Later edits in the builder take effect after the user installs a new export.

## Where to make a change

- **Builder-only preferences** such as showing descriptions belong in the host theme or screens. Keep editor dependencies outside the [shell source set](/developer/shell-sync).
- **Shared browser behavior** usually belongs in `core/webview/`. Verify that both entry points supply the correct configuration. [Trace a setting through export](/developer/config-drift) for a worked example.
- **Gallery and media playback** have separate preview and packaged composables in `ui/gallery/`, `ui/media/` and `ui/shell/`. Update each affected player and check `ShellUiParityTest`.
- **Editor controls** need matching visibility, search paths and localized titles. Follow [Editor cards and settings search](/developer/editor-ui).
