# Android builder

The `:app` module runs the editor and preview on the phone. It also builds a signed APK from the [shell template](../shell/) and the project’s settings.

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
| Debug an export | [ApkBuilder](src/main/java/com/webtoapp/core/apkbuilder/ApkBuilder.kt) · [Shell config](src/main/java/com/webtoapp/core/shell/ShellModeManager.kt) · [Exported UI](src/main/java/com/webtoapp/ui/shell/) |
| Verify a change | [Unit tests](src/test/) · [Device tests](src/androidTest/) · [Checks](../scripts/) |

## Module boundaries

Edit shared runtime code here. The [shell build](../shell/build.gradle.kts) selects the sources to include in exported apps. Check the [export pipeline](https://shiaho777.github.io/web-to-app/developer/export-pipeline) when a setting works in preview only.

[`clone-host/`](clone-host/) is a host-only library. Its Gradle name remains `:clone-host` and `syncCloneHostDex` stays disabled.

The [musl patches and compiler helper](src/main/cpp/musl/) are inputs to `:app:buildMuslBridge`. The helper supplies the `__mulxc3` routine missing from the Android NDK’s `x86_64` runtime.
