# 前端

打包一个*已构建*的前端项目 —— React、Vue、Vite 等框架的生产输出。

## 适用场景

你有一个框架项目,想把它的构建输出作为应用发布。

## 核心配置

### 来源

- **构建输出** —— 要打包的生产构建目录(创建页字段;保存后的配置与 HTML 类型一样只保留导入的文件)。
- **框架** —— 被识别或选择(React、Vue、Vite 等)。

### 工具链

- 当需要设备端构建步骤时,界面会链接到 [Linux 环境](/zh/guide/more-features/linux-environment)安装 Node 和构建工具。

## APK 运行引擎

普通前端项目可在构建 APK 时选择可用的浏览器引擎。若导入的是兼容的 Godot Web 导出目录，并包含同一工程的 Android 项目包，还可选择 **Godot 原生**。项目包命名和设备要求见 [Godot 原生 Android 导出配方](/zh/developer/recipes#导出-godot-原生-android-apk)。

## 说明

- **前端 vs HTML:** 前端用于框架项目的构建输出;[HTML](/zh/guide/app-types/html) 用于你已有的纯静态文件。
- 打包的前端在本地提供服务,因此离线可用的 SPA 表现良好。
