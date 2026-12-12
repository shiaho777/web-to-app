# Export runtime

WebToApp embeds one template, `webview_shell.apk`, in the Android builder. On the phone, [ApkBuilder](../app/src/main/java/com/webtoapp/core/apkbuilder/ApkBuilder.kt) writes the project configuration and assets, updates the manifest and resources, then signs the result.

[Shell sync guide](https://shiaho777.github.io/web-to-app/developer/shell-sync) · [Shell 同步与模板](https://shiaho777.github.io/web-to-app/zh/developer/shell-sync)

## Where to edit

| Change | Source |
| --- | --- |
| Shared runtime behavior | [Builder sources](../app/src/main/java/com/webtoapp/) |
| Runtime source selection and string generation | [Gradle tasks](build.gradle.kts) |
| Shell entry points | [Overrides](src/main/java-overrides/) · [Manifest](src/main/AndroidManifest.xml) |
| Release shrinking and name preservation | [R8 rules](proguard-rules.pro) |

Gradle generates the runtime and translations under `shell/build/generated/`. Make changes in the source locations above.

## Rebuild the template

Run from the repository root. This example uses the local test signing option for contributors without release credentials.

```bash
./gradlew -PallowDebugSignedRelease=true --no-configuration-cache :shell:assembleRelease :app:syncShellTemplateApk
```

The sync task copies `shell/build/outputs/apk/release/shell-release.apk` to `app/src/main/assets/template/webview_shell.apk`. Both files are local build outputs. Keep the original release template as the input for every export.

The builder normally syncs the template during `preBuild`. CI checks using `-PskipShellTemplateSync=true` skip that step. To test an export, install the rebuilt debug builder and create a fresh APK on the device. Keep debug-signed builds local.
