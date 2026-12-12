# 架构

每个项目都由 [WebApp](https://github.com/shiaho777/web-to-app/blob/main/app/src/main/java/com/webtoapp/data/model/WebApp.kt) 记录类型、应用标识、内容来源和功能设置。构建器通过 `WebAppRepository` 和 Room 保存项目。预览可以直接读取这份记录，导出的应用则使用打包时写入的配置和资源。

## 跟踪一个项目

1. **编辑**。`ui/navigation/AppNavigation.kt` 按项目类型选择编辑器。通用编辑器 `CreateAppScreen.kt` 将控件绑定到项目草稿。
2. **预览**。网页类项目打开 `WebViewActivity`，画廊打开 `GalleryPlayerActivity`，图片和视频打开 `MediaAppActivity`。
3. **构建**。[ApkBuilder](/zh/developer/export-pipeline) 将项目转换为 `ApkConfig`，把配置和资源写入 release 模板的副本，最后为产物签名。
4. **启动**。`ShellActivity` 通过 `ShellModeManager` 读取包内配置，按类型进入浏览器、本地服务或原生播放器。之后在构建器里修改项目，需要重新导出并安装才会生效。

## 如何选择修改位置

- **构建器偏好**。例如「显示说明文字」由宿主主题和页面处理。编辑器依赖应留在 [Shell 同步范围](/zh/developer/shell-sync)之外。
- **共用浏览器行为**。通常修改 `core/webview/`，并核对两个入口传入的配置。可参考[追踪一个设置的导出过程](/zh/developer/config-drift)。
- **画廊和媒体播放**。预览界面分别位于 `ui/gallery/` 和 `ui/media/`，导出界面位于 `ui/shell/`。两边都要更新，并运行 `ShellUiParityTest`。
- **编辑器控件**。核对可见条件、搜索路径和多语言标题，参见[编辑器卡片与设置搜索](/zh/developer/editor-ui)。
