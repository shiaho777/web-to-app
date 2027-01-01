# 开发者文档

先根据你要改的行为选择入口。Kotlin 包路径相对于 `app/src/main/java/com/webtoapp/`，其余路径从仓库根目录开始。

- **规划通用功能或评审改动**<br>
  [四平台架构](/zh/developer/architecture) · [开发规范](/zh/developer/standards)
- **修改 Windows、macOS 或 Linux 应用**<br>
  `core/desktopbuilder/`、`app/src/main/assets/desktop/`、`desktop-shell/src/`<br>
  [桌面导出管线](/zh/developer/desktop-export) · [模板维护说明](https://github.com/shiaho777/web-to-app/blob/main/scripts/desktop/README.md)
- **调整界面、添加设置**<br>
  `ui/design/`、`ui/screens/`、`core/i18n/`<br>
  [编辑器卡片与设置搜索](/zh/developer/editor-ui) · [国际化](/zh/developer/i18n)
- **追踪项目保存和预览**<br>
  `data/model/WebApp.kt`、`data/repository/`、`ui/navigation/`<br>
  [架构](/zh/developer/architecture)
- **排查预览正常、独立 APK 失效**<br>
  `core/apkbuilder/`、`core/shell/`、`ui/shell/`<br>
  [Android 导出管线](/zh/developer/export-pipeline) · [配置字段检查](/zh/developer/config-drift)
- **修改共享运行时或打包规则**<br>
  `core/webview/`、仓库根目录下的 `shell/build.gradle.kts`<br>
  [Shell 同步与模板](/zh/developer/shell-sync) · [F-Droid](/zh/developer/fdroid)

## 从一个显示问题追到代码

![同一项目在宿主、Android 独立应用和桌面上的设置读取路径](../guide/diagrams/config.svg)

以「改了网页字号，重新打开却没变」为例。先在同一项目上用明显不同的两个字号对比同一段文字。

1. 退出编辑器再进入，检查值是否保存。若已恢复默认，先查编辑器绑定和 `WebAppRepository` 写入。
2. 预览正常时，重新构建并确认打开的是新包。只在独立 APK 失效，沿[配置字段检查](/zh/developer/config-drift)核对导出值、Shell 的默认值和引擎读取点。
3. 若只有桌面异常，用同一项目、同一平台分别记录系统内核和 Gecko 的结果，检查[桌面配置映射](/zh/developer/desktop-export)。区分手机端导出成功与电脑实际运行。

## 仓库结构

[构建器源码导航](https://github.com/shiaho777/web-to-app/tree/main/app) · [开发工具](https://github.com/shiaho777/web-to-app/tree/main/scripts)

- `:app` 是构建器，使用 Compose、Room 和 Koin。最低 API 24，目标 API 36。
- `:shell` 提供 Android 导出模板，最低 API 23，默认目标 API 35。共享运行时代码在 `app/` 维护，构建时按需同步。
- `desktop-shell/` 提供目标平台启动器和手机端 macOS 签名库。`scripts/desktop/` 维护启动器、运行包和工具链。
- `app/clone-host/`（`:clone-host`）提供应用克隆辅助代码。当前构建禁用了 `syncCloneHostDex`，不会自动生成该 DEX 资源。
- `modules/` 保存插件目录，`sample-bundles/` 存放按需下载的样例依赖，`scripts/` 提供构建和检查工具。

## 通过 USB 检查 WebView

Debug 构建在配置普通网页时启用 Android WebView 远程调试，覆盖宿主预览和
debug shell 构建。Release 构建不会启用它。应用内控制台与 Chrome DevTools
是不同的工具。

构建器导出的 APK 仍使用 release shell 模板；安装 debug 宿主不会为导出的
release 应用开启检查。这是构建时能力，不是编辑器设置项。

1. 安装 debug 构建，打开需要检查的网页应用。
2. 在 Android 设备上开启 USB 调试，连接电脑，并允许 USB 调试授权。
3. 在电脑 Chrome 中打开 `chrome://inspect/#devices`，勾选 **Discover USB
   devices**，点击目标网页旁的 **inspect**。

详细说明见 [Chrome WebView 调试文档](https://developer.chrome.com/docs/devtools/remote-debugging/webviews)。

## 开始贡献

查看[贡献指南](/zh/developer/contributing)和[常见开发任务](/zh/developer/recipes)。仓库中的 [AGENTS.md](https://github.com/shiaho777/web-to-app/blob/main/AGENTS.md) 记录了编码助手的操作与验证要求。
