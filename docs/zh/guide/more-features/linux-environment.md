# 本地构建环境

管理服务端运行时应用类型([Node.js](/zh/guide/app-types/nodejs)、[PHP](/zh/guide/app-types/php)、[Python](/zh/guide/app-types/python))和[前端](/zh/guide/app-types/frontend)构建所用的设备端工具链与依赖。从 [工具箱 → 本地构建环境](/zh/guide/main-screen/more) 打开。该菜单项只在[关于](/zh/guide/more-features/about)页的 **高级功能** 开启时列出。

![在本地构建环境安装前端工具](../../../../.github/assets/screenshots/zh/14-build-environment.jpg)

## 判断是否需要本机编译

先打开项目目录。已有可用的 `dist/index.html` 时，可以直接[导入前端产物](/zh/guide/app-types/frontend)。只有源码且需要在手机上构建时，再安装相关工具，回到项目执行构建。若失败，按构建日志确认停在下载、安装依赖还是项目编译。

## 选择构建工具

- **前端**。先安装 Node.js 和 npm。按工程的锁文件选择 pnpm 或 Yarn，构建需要 esbuild 时再安装。
- **PHP**。先装 PHP，再安装 Composer。回到项目目录检查 `composer.json`，安装依赖。
- **Python**。准备运行环境和依赖工具，再回到项目检查 `requirements.txt`。

下载失败时，检查网络、镜像源和剩余空间。构建工具就绪但服务仍无法启动时，到[运行时管理](./runtime-management)检查组件状态，并按[启动日志](../config/runtimes)排查。
