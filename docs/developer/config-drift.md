# Config field checks

When preview works but the installed APK behaves as if a setting were off, trace the value across the export boundary. Gson ignores unknown keys. A spelling mismatch can leave the shell using a default value without a build error.

These checks cover Android. For shared settings, trace desktop JSON fields, defaults and script or native readers from [DesktopProject to the launcher](/developer/desktop-export). See the [download destination example](/developer/standards).

## Adding a setting that affects the generated APK

Follow the existing **Webpage Text Size** setting. Search for `textZoomPercent` under `app/src/main/java/com/webtoapp/`.

1. `ui/screens/CreateAppWebViewCards.kt` updates `WebViewConfig` in `data/model/WebApp.kt`. Save and reopen the project to check persistence.
2. `core/apkbuilder/ApkConfigMapper.kt` maps the value into the export model in `ApkConfig.kt`. `ApkConfigJsonFactory.kt` writes the JSON key `textZoomPercent`.
3. `core/shell/ShellModeManager.kt` maps `@SerializedName("textZoomPercent")` to `WebViewShellConfig`. `ui/shell/ShellWebViewConfig.kt` passes the value back into the runtime configuration.
4. For System WebView, `core/webview/WebViewManager.kt` calls `applyConfiguredTextZoom`. Check other supported engines separately.

## Run the checks

```bash
./gradlew :app:checkConfigFieldDrift --no-configuration-cache
./gradlew :app:testStandardDebugUnitTest --no-configuration-cache \
  --tests '*WebViewConfigBooleanCoverageTest' \
  --tests '*ShellUiParityTest'
```

The first task runs `python3 scripts/check_config_field_drift.py`. It compares payload keys with shell annotations, accounting for exceptions in `scripts/config_field_drift_allowlist.json`. It cannot detect a correct key paired with the wrong value or an unused runtime field.

For each new `WebViewConfig` Boolean, update `flipAllBooleans()`. Add non-Boolean examples to the round-trip test. For a new pair of preview and packaged players, extend the pairs in `ShellUiParityTest`.

## Verify the installed APK

[Rebuild the template](/developer/shell-sync) and install the updated builder. Choose a distinctive value such as 125%, preview the project, then export and install it. Check the same page with the same engine. Reset the setting, rebuild and check the default too.
