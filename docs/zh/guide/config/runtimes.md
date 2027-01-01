# 本地服务运行时

项目自带后端时，WebToApp 在设备上启动服务，再用内置浏览器打开本机地址。先确认服务已经启动，再检查网页内容。

## 第一次启动卡在哪一步？

![从入口和依赖到启动服务、监听端口和显示网页](../diagrams/runtime.svg)

先开 **工具箱 → 关于 → 高级功能**。如果后端已经放在服务器上，直接用[网页](/zh/guide/app-types/web)访问网址即可。要在手机本地运行，按项目进入 [Node.js](/zh/guide/app-types/nodejs)、[Python](/zh/guide/app-types/python)、[PHP](/zh/guide/app-types/php)、[WordPress](/zh/guide/app-types/wordpress) 或 [Go](/zh/guide/app-types/go)。

| 现象 | 先做什么 |
| --- | --- |
| 没有可选环境 | 在[运行时管理](/zh/guide/more-features/runtime-management)查看对应组件，首次下载保持联网 |
| 报找不到模块 | 检查选中的目录和依赖清单，记录第一个缺失包的名称 |
| 连接被拒绝 | 查启动日志，核对[端口管理](/zh/guide/more-features/port-manager)中的端口与服务监听值 |
| 首页可见，图片或接口 404 | 对照请求路径与静态目录、路由前缀，确认文件一同打包 |

## 选对安装入口

在[运行时管理](../more-features/runtime-management)安装运行组件，在[本地构建环境](../more-features/linux-environment)准备构建工具。项目依赖需要按项目单独安装。

| 项目 | 先检查 | 启动失败时再查 |
| --- | --- | --- |
| [Node.js](../app-types/nodejs) | `package.json` 和启动文件 | 依赖是否安装，服务是否读取 `process.env.PORT` |
| [PHP](../app-types/php) | 入口文件和网站根目录 | Composer 依赖、扩展和路由规则 |
| [Python](../app-types/python) | 启动模块和框架 | 依赖清单及原生库的设备架构 |
| [Go](../app-types/go) | `go.mod` 和主程序 | 编译日志、模块下载及静态目录 |
| [WordPress](../app-types/wordpress) | PHP、WordPress 核心和 SQLite 插件 | 先打开空站，再逐个启用主题和插件 |

![在本地构建环境安装前端工具](../../../../.github/assets/screenshots/zh/14-build-environment.jpg)
![选择要安装的运行时组件](../screenshots/runtimes.jpg)

::: info 预览和独立 APK 请分别验证
Node.js 预览通过 JNI 启动，Go 支持在构建器内直接构建和预览。PHP 和 WordPress 在无法直接运行应用目录下的程序时会检查静态执行桥，Python 则检查 musl 执行桥。若当前设备和发行版都没有可用的启动方式，预览会提示受限。先保留具体错误，再单独检查导出的服务端 APK。服务端 APK 的 `targetSdk` 固定为 28。
:::
