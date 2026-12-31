# Android builder

The `:app` module runs the editor and preview on the phone. It builds Android APKs and assembles Windows, macOS and Linux archives from the saved project and reusable templates.

构建器在手机上保存和预览项目，构建 Android 应用，并组装 Windows、macOS 和 Linux 归档。

[Build locally](../.github/CONTRIBUTING.md#local-setup) · [开发者指南](https://shiaho777.github.io/web-to-app/zh/developer/)

## Find the code

| Task | Start here |
| --- | --- |
| Follow startup and navigation | [Application](src/main/java/com/webtoapp/WebToAppApplication.kt) · [Dependency injection](src/main/java/com/webtoapp/di/) · [Navigation](src/main/java/com/webtoapp/ui/navigation/AppNavigation.kt) |
| Change the editor | [CreateAppScreen](src/main/java/com/webtoapp/ui/screens/CreateAppScreen.kt) · [Components](src/main/java/com/webtoapp/ui/design/) · [Translations](src/main/java/com/webtoapp/core/i18n/) |
| Change a saved setting | [WebApp](src/main/java/com/webtoapp/data/model/WebApp.kt) · [Repositories](src/main/java/com/webtoapp/data/repository/) · [Room schemas](schemas/) |
| Trace browser behavior | [WebView](src/main/java/com/webtoapp/core/webview/) · [Engine](src/main/java/com/webtoapp/core/engine/) · [Native code](src/main/cpp/) |
| Work on a local runtime | [Node.js](src/main/java/com/webtoapp/core/nodejs/) · [PHP](src/main/java/com/webtoapp/core/php/) · [Python](src/main/java/com/webtoapp/core/python/) · [Go](src/main/java/com/webtoapp/core/golang/) · [WordPress](src/main/java/com/webtoapp/core/wordpress/) |
| Change plugins or automation | [Extensions](src/main/java/com/webtoapp/core/extension/) · [Market](src/main/java/com/webtoapp/core/market/) · [Agent](src/main/java/com/webtoapp/core/agent/) |
| Debug an Android export | [ApkBuilder](src/main/java/com/webtoapp/core/apkbuilder/ApkBuilder.kt) · [Shell config](src/main/java/com/webtoapp/core/shell/ShellModeManager.kt) · [Exported UI](src/main/java/com/webtoapp/ui/shell/) |
| Desktop export / 桌面导出 | [Build screen](src/main/java/com/webtoapp/ui/screens/DesktopBuildScreen.kt) · [Project mapping](src/main/java/com/webtoapp/core/desktopbuilder/DesktopProject.kt) · [Assembler](src/main/java/com/webtoapp/core/desktopbuilder/DesktopBuilder.kt) |
| Desktop runtime / 桌面运行时 | [Bundled scripts](src/main/assets/desktop/) · [Manifest](src/main/assets/desktop/templates.json) · [Native launcher](../desktop-shell/src/) |
| Verify a change | [Unit tests](src/test/) · [Device tests](src/androidTest/) · [Checks](../scripts/) |

[Four-platform architecture](../docs/developer/architecture.md) · [四平台架构](../docs/zh/developer/architecture.md) · [Desktop export](../docs/developer/desktop-export.md) · [桌面导出管线](../docs/zh/developer/desktop-export.md)

## Module boundaries

Edit shared Android runtime code here. The [shell build](../shell/build.gradle.kts) selects the sources to include in standalone APKs. Check the [export pipeline](https://shiaho777.github.io/web-to-app/developer/export-pipeline) when a setting works in preview only.

[`clone-host/`](clone-host/) is a host-only library. Its Gradle name remains `:clone-host` and `syncCloneHostDex` stays disabled.

The [musl patches and compiler helper](src/main/cpp/musl/) are inputs to `:app:buildMuslBridge`. The helper supplies the `__mulxc3` routine missing from the Android NDK’s `x86_64` runtime.

## Sample projects

[SamplePage](src/main/java/com/webtoapp/core/sample/SamplePage.kt) assembles each project from [shared UI files](src/main/assets/sample_projects/ui/) and the runtime files under its original ID. The default page language is Chinese. IDs ending in `-en` or `-ar` select English or right-to-left Arabic. The same extracted directory feeds preview and export.

Edit the file named after the sample ID for its behavior and `ivory.css` for shared styles. Frontend samples include a ready-to-open `dist/index.html` and editable Vite sources. After changing the Vue or React lockfile, run `python3 scripts/build_sample_frontends.py` from the repository root to refresh the offline runtimes and notices.

Increment `SAMPLE_CONTENT_VERSION` in [SampleProjectExtractor](src/main/java/com/webtoapp/core/sample/SampleProjectExtractor.kt) when shipping new sample content. Each version gets a separate directory to preserve earlier projects. Run `./gradlew :app:testStandardDebugUnitTest --tests '*SampleProjectExtractorTest'` to check all languages, cache repair and concurrent imports.
