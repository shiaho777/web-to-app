# Go

在设备上构建并运行 Go 项目。WebView 指向本地端口。

## 跟着做一次

1. 开启[高级功能](/zh/guide/more-features/about)，选 **创建应用 → Go**，选择含 `go.mod` 的模块目录。确认要编译的入口属于 `package main`，且含 `func main()`。
2. 首次构建预留工具链和模块下载空间。离线编译前检查 `vendor/` 与依赖清单一致。确认目标架构与运行设备匹配。
3. 在预览中打开首页和一个静态资源。编译失败先处理日志里第一条编译错误。构建成功却连接不上，再核对监听端口。

![选择 Go 项目或展开示例列表](../screenshots/go.jpg "mark:20,176,320,51")

## 运行时

- **工具链**　官方 Go 1.26.10 Linux arm64(从 `dl.google.com` 下载 `.tar.gz`,国内用 USTC 镜像)。1.26.10 是 1.26 上 GO-2026-6809 的修复。已解压目录的 `VERSION` 更旧时会重新下载。
- **设备端**　`go build` / `go mod` / `go run`、`vendor/` 离线构建，以及通过原生 `go_exec_loader` 包装器提供静态服务。在禁止 fork+exec 的宿主上，工具链走直驱通道(单发编译/汇编/链接 + 内容缓存),不拉起进程。
- 在 [本地构建环境](/zh/guide/more-features/linux-environment)和[运行时管理](/zh/guide/more-features/runtime-management)界面管理。

## 导出要求

导出的 APK 嵌入 `libgo_exec_loader.so`。

## 核心配置

由 `GoAppConfig` 支撑。

### 项目

- **项目**(`projectId`/`projectName`)—— Go 模块。
- **框架**(`framework`)—— 识别出的框架(若有)。

### 构建

- **二进制名**(`binaryName`)—— 输出二进制。
- **目标架构**(`targetArch`)—— 例如 `arm64`。
- `vendor/` 启用离线构建。

### 服务器

- **端口**(`serverPort`)—— 通过[端口管理](/zh/guide/more-features/port-manager)分配。
- **静态目录**(`staticDir`)—— 静态提供服务的目录。
- **环境变量**(`envVars`)—— 传给进程的键值对。

## 说明

Go 工具链的 DNS 和 CA 信任经由 PHP 所用的同一个本地 JVM 桥。
