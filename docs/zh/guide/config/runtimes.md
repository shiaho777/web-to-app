# 本地服务运行时

WebToApp 在设备端运行真实的服务运行时，并打包成可安装的 APK。按运行时不同，这可能是从应用存储 fork+exec 原生二进制(如同 Termux)、JNI 内嵌引擎(Node.js),或直驱构建加载通道(受限宿主上的 Go)。生成应用中的 WebView 指向由运行时提供的本地端口。

## 第一次启动卡在哪一步？

![从入口和依赖到启动服务、监听端口和显示网页](../diagrams/runtime.svg)

先开 **工具箱 → 关于 → 高级功能**。如果后端已经放在服务器上，直接用[网页](/zh/guide/app-types/web)访问网址即可。要在手机本地运行，按项目进入 [Node.js](/zh/guide/app-types/nodejs)、[Python](/zh/guide/app-types/python)、[PHP](/zh/guide/app-types/php)、[WordPress](/zh/guide/app-types/wordpress) 或 [Go](/zh/guide/app-types/go)。

| 现象 | 先做什么 |
| --- | --- |
| 没有可选环境 | 在[运行时管理](/zh/guide/more-features/runtime-management)查看对应组件，首次下载保持联网 |
| 报找不到模块 | 检查选中的目录和依赖清单，记录第一个缺失包的名称 |
| 连接被拒绝 | 查启动日志，核对[端口管理](/zh/guide/more-features/port-manager)中的端口与服务监听值 |
| 首页可见，图片或接口 404 | 对照请求路径与静态目录、路由前缀，确认文件一同打包 |

## 支持的运行时

| 运行时 | 版本 | 说明 |
| --- | --- | --- |
| **Node.js** | 18.20.x（完整 ICU） | 通过加载 `libnode.so` 的原生 `node_launcher` 包装器，在独立的 `:nodejs` 操作系统进程中运行。支持自定义原生 `.node` 扩展。完整 ICU 才能编译 `\p{ID_Start}` 这类 Unicode 属性转义。 |
| **PHP** | 8.4 | 基于 `pmmp/PHP-Binaries` 构建(去除 `pmmpthread`,支持内置 Web 服务器和原生上传),首次使用下载一次。Composer 2.10.x。自定义原生扩展(`zend_extension`、`.so`)。 |
| **Python** | 3.14 | Flask、Django、FastAPI(uvicorn)、Tornado、内置 HTTP 服务器。pip 依赖解析进 `.pypackages`。二进制名带版本号。 |
| **Go** | 1.26.10 | 官方 Linux arm64 工具链(国内用 USTC 镜像)。设备端 `go build` / `go mod` / `go run`、`vendor/` 离线构建、通过 `go_exec_loader` 提供静态服务。已解压的更旧目录会重新下载。 |
| **WordPress** | 7.x | 基于本地 PHP + SQLite(`sqlite-database-integration`)。主题与插件导入。 |

**本地构建环境** 界面管理 Node、PHP、Python 和 Go 的工具链与依赖。

![在本地构建环境安装前端工具](../../../../.github/assets/screenshots/zh/14-build-environment.jpg)
![选择要安装的运行时组件](../screenshots/runtimes.jpg)

## 运行时如何协调

- **端口管理器**　通过广播接收器在多个生成应用间协调运行时端口，冲突时重分配、自动杀掉冲突方或弹窗提醒。运行时通过端口管理器分配端口，并在停止时清理。
- **本地 DNS 桥代理**　Android JVM 中的 HTTP CONNECT 代理，为那些 musl/打包二进制无法触达系统解析器的运行时，提供可用的 DNS 解析和出站 HTTP。
- **下载**　大型运行时下载使用延长超时的下载客户端，而非默认的短超时客户端。

## 导出要求

导出运行时应用时，所需的原生库会被嵌入 APK:

- **Node.js** → `libnode_bridge.so` + `libnode.so`(16KB 对齐)+ `libc++_shared.so`
- **Go** → `libgo_exec_loader.so`

::: info 16KB 页对齐
`libnode.so` 和其他大型 ELF 原生库为 Android 15+ 设备做了 16KB 对齐。原生启动器在 `dlopen` 之前启用 16KB 应用兼容。
:::

---

::: info 宿主预览与生成应用的区别
Node.js 预览通过 JNI 启动，Go 支持在构建器内直接构建和预览。PHP 和 WordPress 在无法直接运行应用目录下的程序时会检查静态执行桥，Python 则检查 musl 执行桥。若当前设备和发行版都没有可用的启动方式，预览会提示受限。先保留具体错误，再单独检查导出的服务端 APK。服务端 APK 的 `targetSdk` 固定为 28。

::: tip 各运行时的安装指南即将推出
每个运行时的详细首次安装、依赖安装与故障排除正在编写中。
:::
