# 配置字段检查

如果预览生效，安装导出的 APK 后却恢复默认值，可以沿导出路径逐步检查。Gson 会忽略不认识的键。即使字段名只差一个字母，构建也可能成功，运行时却读不到期望的值。

这里的检查覆盖 Android。通用配置还需沿 [DesktopProject 到启动器](/zh/developer/desktop-export) 追踪桌面 JSON 字段、默认值和脚本或原生读取方。参见[下载位置示例](/zh/developer/standards)。

## 添加一个影响生成 APK 的设置

以「网页字体大小」为例，在 `app/src/main/java/com/webtoapp/` 下搜索 `textZoomPercent`。

1. `ui/screens/CreateAppWebViewCards.kt` 更新 `data/model/WebApp.kt` 中定义的 `WebViewConfig`。保存并重新打开项目，确认设置已保留。
2. `core/apkbuilder/ApkConfigMapper.kt` 将值映射到 `ApkConfig.kt` 的导出模型，`ApkConfigJsonFactory.kt` 写入 JSON 键 `textZoomPercent`。
3. `core/shell/ShellModeManager.kt` 通过 `@SerializedName("textZoomPercent")` 读入 `WebViewShellConfig`，`ui/shell/ShellWebViewConfig.kt` 再将值传入运行时配置。
4. 使用系统 WebView 时，`core/webview/WebViewManager.kt` 调用 `applyConfiguredTextZoom` 应用字号。其他受支持的内核需要分别验证。

## 运行检查

```bash
./gradlew :app:checkConfigFieldDrift --no-configuration-cache
./gradlew :app:testStandardDebugUnitTest --no-configuration-cache \
  --tests '*WebViewConfigBooleanCoverageTest' \
  --tests '*ShellUiParityTest'
```

第一条命令运行 `python3 scripts/check_config_field_drift.py`，比较导出键名与 Shell 注解，并考虑 `scripts/config_field_drift_allowlist.json` 中的例外。键名一致时，检查仍无法发现写入了错误的值，或运行时根本没有读取字段。

`WebViewConfig` 每新增一个布尔字段，都要更新 `flipAllBooleans()`。其他类型的字段在往返测试中增加样例。新增一对预览和导出播放器时，更新 `ShellUiParityTest` 中的配对列表。

## 验证安装后的效果

[重建模板](/zh/developer/shell-sync)并安装更新后的构建器。选择容易辨认的值，例如 125%，预览后再导出并安装。使用相同内核打开同一页面，对比文字大小。最后重置设置，重新构建并检查默认值能否恢复。
