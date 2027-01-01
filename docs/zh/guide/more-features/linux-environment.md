# 本地构建环境

管理服务端运行时应用类型([Node.js](/zh/guide/app-types/nodejs)、[PHP](/zh/guide/app-types/php)、[Python](/zh/guide/app-types/python))和[前端](/zh/guide/app-types/frontend)构建所用的设备端工具链与依赖。从 [工具箱 → 本地构建环境](/zh/guide/main-screen/more) 打开。该菜单项只在[关于](/zh/guide/more-features/about)页的 **高级功能** 开启时列出。

![在本地构建环境安装前端工具](../../../../.github/assets/screenshots/zh/14-build-environment.jpg)

## 从哪里开始

先打开项目目录。已有可用的 `dist/index.html` 时，可以直接[导入前端产物](/zh/guide/app-types/frontend)。只有源码且需要在手机上构建时，再安装相关工具，回到项目执行构建。若失败，按构建日志确认停在下载、安装依赖还是项目编译。

## 功能

- **工具链** —— 安装和更新每个运行时所需的构建工具(显示为就绪 / 未安装 / 安装中 / 下载中 / 失败)。
- **运行时** —— 直接安装 PHP 和 Python 运行时。
- **Composer** —— 安装 Composer(需要先有 PHP)。
- **前端构建** —— 打包器就绪后,环境可构建前端项目。
- **缓存** —— 查看缓存大小、清除缓存,以及重置环境以从损坏状态恢复。

## 说明

- 运行时类型的创建界面在需要安装时会自动链接到这里。
- 运行时*二进制*本身(下载、镜像)见[运行时管理](/zh/guide/more-features/runtime-management)。
