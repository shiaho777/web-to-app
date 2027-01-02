# 架构

WebToApp 运行在 Android 上。手机负责保存项目、预览和组装导出文件。导出桌面应用时，手机把目标平台的预编译启动器、项目文件和设置打进同一个归档。公开模板仓库负责分发通用组件，打包时无需将用户项目上传到仓库。

## 从编辑器到运行中的应用

```text
AppNavigation → 编辑器 → WebAppRepository → Room
                              │
                         已保存的 WebApp
                              ├─ 预览 → Android 宿主
                              ├─ EntryBuilder → 轻入口 APK → 已安装的宿主
                              ├─ ApkBuilder → 独立 APK → Android Shell
                              └─ DesktopExporter → DesktopBuilder → 目标平台归档
                                                      ├─ Windows x64
                                                      ├─ macOS ARM64
                                                      └─ Linux x64
```

[WebApp](https://github.com/shiaho777/web-to-app/blob/main/app/src/main/java/com/webtoapp/data/model/WebApp.kt) 保存项目类型、身份、内容引用和配置。下文的包路径均相对于 `app/src/main/java/com/webtoapp/`。

| 运行方式 | 从哪里读设置 | 修改何时生效 |
| --- | --- | --- |
| 预览 | 宿主根据项目打开网页、画廊或媒体页面 | 重新打开预览 |
| 轻入口 APK | 入口通过已安装的 WebToApp 找到保存的项目 | 重新打开入口。更改入口名称或图标时要重新构建入口 |
| 独立 APK | 发布版 Shell 通过 `ShellModeManager` 读取包内 JSON 和资源 | 重新构建并安装新 APK |
| 桌面应用 | 目标平台启动器读取随包配置、脚本和内容 | 为对应平台重新导出并运行新副本 |

AAB 是 Android 的分发格式。「桌面小组件」运行在 Android 主屏幕上。二者都不属于电脑端导出目标。

## 更新已打开的预览

同一项目再次打开时，`WebViewActivity` 会检查最新保存的配置。从最近任务切回时，数据库监听也会触发检查。`PreviewSettings.kt` 列出了可直接更新的方向、亮度、常亮和下拉刷新设置。新增设置默认会在预览回到前台时重建页面。只有所有使用方都能接收新值时，才将设置加入直接更新的列表。

网页、媒体、画廊和 Shell 共用 `projectOrientation`。Android 16 的大屏兼容属性只放在需要控制方向的 Activity 上。升级到目标 API 37 前，需重新验证大屏窗口行为，届时[系统不再接受该属性](https://developer.android.com/about/versions/16/behavior-changes-16)。

## 沿着功能找到代码

1. **编辑与保存。** `ui/navigation/AppNavigation.kt` 按项目类型选择编辑器，`CreateAppScreen.kt` 承载通用配置。区分编辑草稿、已保存的项目设置和一次构建的临时选项。加载旧项目时保留用户已明确选择的值。
2. **选择产物。** 在 `ui/screens/` 下，`HomeProjectCard.kt` 按项目类型决定构建按钮的名称。`EntryBuildScreen.kt` 中的 `BuildModeRow` 提供「独立 APK」「轻入口 APK」，符合条件的项目还会显示「桌面应用」。`BuildApkScreen.kt` 根据选择切换页面。即使项目类型符合条件，实际项目仍可能缺少必要的源配置。
3. **追踪 Android 行为。** 预览通过 `WebViewActivity`、`GalleryPlayerActivity` 或 `MediaAppActivity` 打开。[Android 导出](/zh/developer/export-pipeline)保存构建时的配置和内容。[Shell 构建](/zh/developer/shell-sync)选取共享 Kotlin 源码并生成精简文案。预览和 Shell 的播放器分别使用各自的 Compose 实现。
4. **追踪桌面行为。** [桌面导出](/zh/developer/desktop-export)通过 Kotlin 映射保存的项目，按需注入浏览器脚本，组装已为目标平台编译好的 Rust/Tauri 启动器。启动器负责系统集成，Android 服务和 Compose 界面只在 Android 上运行。

## 判断改动落在哪里

| 需求 | 负责的代码与下游读取位置 |
| --- | --- |
| 隐藏构建器内的说明文字 | 宿主主题和页面处理，导出应用不读取这个偏好 |
| 记住下载位置 | 项目保存位置策略。Android 处理自己的存储授权，桌面应用在目标电脑上选择目录 |
| 添加画廊控制项 | 同时看 `ui/gallery/` 或 `ui/media/`、`ui/shell/`、桌面内容生成和播放器脚本 |
| 修改浏览器设置 | 检查模型归一化、[Android 字段映射](/zh/developer/config-drift)、桌面 JSON 和各相关内核实际读取的位置 |
| 修改桌面原生窗口行为 | 从 `desktop-shell/src/` 开始，找出受影响的系统实现和需要包含改动的启动器版本 |

按[开发规范](/zh/developer/standards)判断需要处理哪些产物。让[编辑器搜索](/zh/developer/editor-ui)和[多语言标题](/zh/developer/i18n)与用户实际能操作的控件保持一致。
