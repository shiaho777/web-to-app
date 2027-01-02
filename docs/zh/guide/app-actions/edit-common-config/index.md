# 编辑通用配置

在「我的应用」点项目卡片上的 **⋯**。网页项目选「编辑」，其他类型选「编辑通用配置」。要更换工程文件、媒体或服务器设置，请打开[编辑核心配置](/zh/guide/app-actions/edit-core-config)。

页面从上到下分为 **基本、显示、功能、浏览器、导出**。上下滑动时，顶部会标出当前分类。点分类名可以直接跳到那一段。开关旁的选项在开启后显示，带箭头的分组可以分别展开。

![图片项目的通用配置与顶部分类](../../screenshots/common-editor.jpg "mark:7,99,312,42")

## 顶部工具

- [搜索设置](./search-settings) 打开后输入「网页字体大小」或「相机」，点结果即可定位。搜索不会替你开启功能。
- [网页运行模式](./web-launch-mode) 只在网页项目中显示。点搜索和模板之间的地球图标，对比内嵌、TWA 与 Custom Tabs。切换模式后，可用设置会随之变化。
- [配置模板](./config-templates) 可保存、导入或导出浏览器设置。套用前先核对要替换的选项。

<span id="启动内容"></span>

## 基本

设置应用在桌面上显示的名称和图标，以及打开应用时看到和听到的内容。选好图标后才会出现图标样式选项。

[应用图标](./app-icon) · [应用名称](./app-name) · 网页项目的[网站地址与 PWA 分析](./url-webpage) · [启动画面](./splash) · [背景音乐](./bgm) · [弹窗公告](./announcement)

<span id="浏览显示"></span>

## 显示

只想隐藏网址时，取消勾选 **工具栏** 里的 **网址**。要隐藏整栏，请关闭 **工具栏**。要隐藏系统状态栏或导航栏，请调整 **全屏模式**。

[工具栏](./browser-toolbar) · [全屏模式](./fullscreen) · [屏幕方向](./orientation) · [屏幕常亮](./keep-screen-on) · [系统控件强调色](/zh/guide/config/appearance#control-accent) · [虚拟控制器](./virtual-controller) · [悬浮小窗](./floating-window) · [长按菜单](./long-press-menu)

<span id="扩展网络"></span>

## 功能

在这里开启翻译、插件或通知。要让提醒直接打开消息页面，开启 **智能通知**，勾选 **点击跳转**。

[自动翻译](./translate) · [插件](./extension-modules) · [广告拦截](./ad-blocking) · [激活码](./activation) · [自启动设置](./auto-start) · [智能通知](./smart-notifications)

## 浏览器

修改网页字号、缩放或代理，展开 **高级设置**。调整网页与系统的交互、媒体播放或接收分享，展开下方的 **特殊设置**。

[自定义 DNS](./custom-dns) · [设备伪装](./device-disguise) · [高级设置](./advanced-settings) · [特殊设置](./special-settings)

## 导出

两组设置可以同时展开。要更新应用，先检查第一组的包名、版本和签名，再检查第二组需要的权限。

| 分组 | 可以设置 |
| --- | --- |
| [应用与构建](./app-build) | 应用标识、设备兼容、构建选项和签名 |
| [运行与权限](./runtime-permissions) | 文件与日志、网络信任、性能优化和权限配置 |

![浏览器设置下方的两组导出选项](../../screenshots/export-groups.jpg)

[按任务查找 APK 导出配置](./apk-export) · [构建 APK](../build-apk) · [导出桌面应用](../export-desktop)

## 检查更改并预览

用底部的撤销和重做按钮逐步回退或恢复。编辑非网页项目的通用配置时，改动后还可以点顶栏搜索左侧的 **未保存的更改** 图标，单独还原一组设置。

![查看并按组还原未保存的更改](../../screenshots/review-groups.jpg)

**保存并预览** 会先写入当前项目，再打开网页或播放器。想保留原项目，先在[我的应用](../../main-screen/my-apps)创建副本。轻入口会打开保存的项目。已安装的独立 APK 和桌面应用需要重新导出并更新。
