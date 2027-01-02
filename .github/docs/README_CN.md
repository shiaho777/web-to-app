<h1 align="center">
  <a name="webtoapp" href="https://shiaho777.github.io/web-to-app/zh/"><img src="../assets/readme/webtoapp.svg" width="100%" alt="WebToApp"></a>
</h1>

<div align="center">

### 在手机上构建 Android、Windows、macOS 和 Linux 应用

输入网址或导入本地文件、服务端项目，在安卓手机上预览并打包。可以生成签名 APK，也可以直接导出电脑上运行的应用。

<p align="center">
  <a href="../../README.md"><img src="../assets/readme/languages.svg" width="22" height="22" align="absmiddle" alt="Switch to English"></a>&nbsp; <b><a href="../../README.md">English</a> &nbsp;·&nbsp; 简体中文</b>
</p>

<p align="center">
  <a href="https://github.com/shiaho777/web-to-app/stargazers"><img src="https://img.shields.io/github/stars/shiaho777/web-to-app?style=flat&logo=github" width="94" alt="Stars"></a>
  <a href="https://github.com/shiaho777/web-to-app/network/members"><img src="https://img.shields.io/github/forks/shiaho777/web-to-app?style=flat" width="75" alt="Forks"></a>
  <a href="https://github.com/shiaho777/web-to-app/actions/workflows/android-ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/shiaho777/web-to-app/android-ci.yml?branch=main&style=flat&label=CI" width="78" alt="Android CI"></a>
  <a href="https://shiaho777.github.io/web-to-app/zh/"><img src="https://img.shields.io/badge/docs-online-blue?style=flat" width="81" alt="文档站点"></a>
  <a href="https://github.com/shiaho777/web-to-app/releases/latest"><img src="https://img.shields.io/github/v/release/shiaho777/web-to-app?style=flat" width="98" alt="最新版本"></a>
  <a href="https://github.com/shiaho777/web-to-app/releases"><img src="https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=flat&logo=android&logoColor=white" width="112" alt="Android 7.0+"></a>
  <a href="../../LICENSE"><img src="https://img.shields.io/badge/License-Unlicense-blue?style=flat" width="119" alt="License: Unlicense"></a>
</p>

<p align="center">
  <a href="https://trendshift.io/repositories/22597?utm_source=repository-badge&utm_medium=badge&utm_campaign=badge-repository-22597"><img src="https://trendshift.io/api/badge/repositories/22597" width="338" alt="GitHub Trending 日榜"></a>
  <a href="https://trendshift.io/repositories/22597?utm_source=trendshift-badge&utm_medium=badge&utm_campaign=badge-trendshift-22597"><img src="https://trendshift.io/api/badge/trendshift/repositories/22597/weekly?language=Kotlin" width="338" alt="Trendshift Kotlin 周榜"></a>
</p>

<p align="center">
  <a href="https://play.google.com/store/apps/details?id=shiaho.webtoapp"><img src="../../docs/public/google-play-zh-cn.png" width="42%" alt="在 Google Play 下载 WebToApp"></a> &nbsp;
  <a href="https://github.com/shiaho777/web-to-app/releases/latest"><img src="../assets/readme/github-releases-zh-cn.svg" width="42%" alt="从 GitHub Releases 下载 APK"></a>
</p>

<p align="center">
  <a href="https://shiaho777.github.io/web-to-app/zh/"><img src="../assets/readme/guide.svg" width="23" height="23" align="absmiddle" alt="">&nbsp;<b>使用文档</b></a> &nbsp;
  <a href="https://shiaho777.github.io/web-to-app/zh/guide/faq"><img src="../assets/readme/help.svg" width="23" height="23" align="absmiddle" alt="">&nbsp;<b>常见问题</b></a> &nbsp;
  <a href="https://shiaho777.github.io/web-to-app/zh/developer/"><img src="../assets/readme/code.svg" width="23" height="23" align="absmiddle" alt="">&nbsp;<b>开发者文档</b></a>
</p>

</div>

---

<p align="center">
  <a href="#快速上手"><img src="../assets/readme/start-zh.svg" alt="快速上手" width="112" height="34"></a>
  <a href="#项目类型"><img src="../assets/readme/projects-zh.svg" alt="项目类型" width="112" height="34"></a>
  <a href="#应用设置"><img src="../assets/readme/editor-zh.svg" alt="应用设置" width="112" height="34"></a>
  <a href="#插件与助手"><img src="../assets/readme/tools-zh.svg" alt="插件与助手" width="112" height="34"></a>
  <a href="#构建与发布"><img src="../assets/readme/export-zh.svg" alt="构建与发布" width="112" height="34"></a>
</p>

## 快速上手

安装 WebToApp 需要 **Android 7.0（API 24）或更高版本**。可以从 Google Play 安装，或点上方的 GitHub Releases，在 **Assets** 中下载 `.apk` 文件。

GitHub 版和 Google Play 版分别保存项目，换渠道前请先[备份](https://shiaho777.github.io/web-to-app/zh/guide/more-features/data-backup)。

1. 打开「我的应用」，点 **创建应用 → 网页**。
2. 在「应用名称」填入 `示例网站`，在「网站地址」填入 `https://example.com`。[核对名称和网址](../assets/screenshots/zh/23-web-form.jpg)后点 **保存**。
3. 点「示例网站」卡片预览。看到页面上写着「该域名仅用于文档示例」后，按系统返回键。若出现提示，再按一次。
4. 点这张卡片上的 **⋯ → 构建应用**，保留 **独立 APK**。点 **构建**，完成后点 **安装**。若系统要求授权，请允许 WebToApp 安装应用，返回后再点 **安装**。安装完成后点 **打开**，对照刚才的预览。

**想在电脑上打开？** 在同一构建页切换到[桌面应用](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/export-desktop)，在[平台选项](../assets/screenshots/zh/21-desktop.jpg)选好目标系统，再点底部的导出按钮。把完整归档传到电脑并解压。

卡片右侧的 **⋯** 管理单个项目。首页右上角的公文包图标打开[工具箱](https://shiaho777.github.io/web-to-app/zh/guide/main-screen/more)，文件管理、数据备份和关于都在这里。

<table>
  <tr>
    <td align="center" width="25%"><a href="../assets/screenshots/zh/01-home.jpg"><img src="../assets/screenshots/zh/01-home.jpg" width="210" alt="我的应用"></a><br><sub><b>我的应用</b></sub></td>
    <td align="center" width="25%"><a href="../assets/screenshots/zh/02-app-types.jpg"><img src="../assets/screenshots/zh/02-app-types.jpg" width="210" alt="选择类型"></a><br><sub><b>选择类型</b></sub></td>
    <td align="center" width="25%"><a href="../assets/screenshots/zh/03-app-actions.jpg"><img src="../assets/screenshots/zh/03-app-actions.jpg" width="210" alt="项目菜单"></a><br><sub><b>项目菜单</b></sub></td>
    <td align="center" width="25%"><a href="../assets/screenshots/zh/04-toolbox.jpg"><img src="../assets/screenshots/zh/04-toolbox.jpg" width="210" alt="工具箱"></a><br><sub><b>工具箱</b></sub></td>
  </tr>
</table>

你可以在 [工具箱 → 外观](https://shiaho777.github.io/web-to-app/zh/guide/main-screen/dark-light) 选择喜欢的主题和配色，也可以沿用系统设置。

想在列表里只看项目图标，可以在 **工具箱 → 关于** 关闭 **显示列表缩略图**。要创建服务端项目或使用本地构建环境，在同一页打开 **高级功能**。

<details>
<summary>查看「示例网站」从构建到运行的四步截图</summary>

<table>
  <tr>
    <td align="center" width="25%"><a href="../assets/screenshots/zh/17-build.jpg"><img src="../assets/screenshots/zh/17-build.jpg" width="210" alt="选择独立 APK"></a><br><sub><b>选择独立 APK</b></sub></td>
    <td align="center" width="25%"><a href="../assets/screenshots/zh/18-success.jpg"><img src="../assets/screenshots/zh/18-success.jpg" width="210" alt="构建成功"></a><br><sub><b>构建成功</b></sub></td>
    <td align="center" width="25%"><a href="../assets/screenshots/zh/19-install.jpg"><img src="../assets/screenshots/zh/19-install.jpg" width="210" alt="确认安装"></a><br><sub><b>确认安装</b></sub></td>
    <td align="center" width="25%"><a href="../assets/screenshots/zh/20-running.jpg"><img src="../assets/screenshots/zh/20-running.jpg" width="210" alt="独立应用"></a><br><sub><b>独立应用</b></sub></td>
  </tr>
</table>

</details>

### 从示例换成自己的网站

打开 **卡片 ⋯ → 编辑**，把示例网址换成自己的首页。可以直接用网站图标，也可以点应用名称左边的方块，在图标库里选 [上传图片](../../docs/zh/guide/screenshots/icon-library.jpg)。选好后点 **保存并预览**。试着登录、打开站内链接，最后按一次系统返回键，看看是否回到预期的页面。

| 你想要的效果 | 下一步 |
| --- | --- |
| 从桌面直接打开常用网站 | 用[网页](https://shiaho777.github.io/web-to-app/zh/guide/app-types/web)项目，设置名称和图标，构建独立 APK |
| 把文档、工单和管理后台放在一起 | 用[多站点](https://shiaho777.github.io/web-to-app/zh/guide/app-types/multi-web)项目，把最常用的网站设为启动页 |
| 没有网络也能查阅操作手册 | 有网址时用[离线包](https://shiaho777.github.io/web-to-app/zh/guide/app-types/offline-pack)，已有整套文件时用 [HTML](https://shiaho777.github.io/web-to-app/zh/guide/app-types/html) |
| 手机上运行自己的 Flask 服务 | 打开高级功能，导入 [Python](https://shiaho777.github.io/web-to-app/zh/guide/app-types/python) 项目，检查入口和依赖 |

> [!TIP]
> 独立 APK 可以在没有 WebToApp 的设备上运行。能否离线使用取决于内容来源。准备离线阅读时，请断网试试翻页、搜索和图片加载。

[快速开始](https://shiaho777.github.io/web-to-app/zh/guide/getting-started) · [管理已保存的项目](https://shiaho777.github.io/web-to-app/zh/guide/main-screen/my-apps) · [查看所有创建入口](https://shiaho777.github.io/web-to-app/zh/guide/app-types/)

## 项目类型

在 **我的应用 → 创建应用** 中按来源选择。搜索框也能识别文件名，例如 `index.html`、`photo.jpg` 和 `main.py`。服务端项目需要先打开 **工具箱 → 关于 → 高级功能**。

### 从网址创建

| 类型 | 如何准备 | 打包前检查 |
| --- | --- | --- |
| [网页](https://shiaho777.github.io/web-to-app/zh/guide/app-types/web) | 输入完整网址，选择内嵌浏览器、Custom Tabs 或 TWA | 登录、外部链接和返回操作 |
| [多站点](https://shiaho777.github.io/web-to-app/zh/guide/app-types/multi-web) | 添加网址、本地内容或已有项目，给每项设置名称和图标 | 启动站点、切换顺序、每站点的独立设置 |
| [离线包](https://shiaho777.github.io/web-to-app/zh/guide/app-types/offline-pack) | 设置抓取深度、文件数和体积上限，按需下载 CDN 资源 | 打开「离线预览」，检查缺失的脚本、字体和图片 |

做导航应用时，少量网站可以用顶部或底部标签。站点多时，可以排列成卡片或放进抽屉。需要把多个页面的内容汇总展示时，选择信息流，再分别设置提取范围和刷新间隔。

### 从文件或项目创建

| 类型 | 输入 | 输出与用途 |
| --- | --- | --- |
| [HTML](https://shiaho777.github.io/web-to-app/zh/guide/app-types/html) | 单个 HTML、文件夹或 ZIP | 把入口页面和资源一起打包，适合手册、课件和小工具 |
| [前端](https://shiaho777.github.io/web-to-app/zh/guide/app-types/frontend) | React、Vue、Vite 等工程的构建产物 | 在本地加载构建好的页面。兼容的 Godot 工程还可选[原生导出](https://shiaho777.github.io/web-to-app/zh/developer/recipes#导出-godot-原生-android-apk) |
| [媒体画廊](https://shiaho777.github.io/web-to-app/zh/guide/app-types/gallery) | 图片、视频或本机视频目录 | 一个文件可选[单项播放](https://shiaho777.github.io/web-to-app/zh/guide/app-types/media)，多个文件可以组成相册或课程 |
| [桌面小组件](https://shiaho777.github.io/web-to-app/zh/guide/app-types/widget) | 网页选区、HTML 或图片 | 由 WebToApp 管理桌面卡片，无需另装 APK |

**示例 · 把 Vite 项目装进手机**

1. 如果已经有 `dist/`，确认其中包含 `index.html` 和它引用的资源。只有源码时，先运行项目的构建命令，例如 `npm run build`。
2. 选择 **前端 → 选择项目文件夹**，导入整个 `dist/`。也可以导入 ZIP，保留原有目录结构。
3. 点 **导入项目**，预览首页和二级页面。首页有文字却没有样式时，检查 `assets/` 是否一并导入，路径和文件名大小写是否一致。
4. 从 GitHub 导入时，如果检测到缺少构建目录，界面会切换到 **构建项目**。按钮不可用时，检查[本地构建环境](https://shiaho777.github.io/web-to-app/zh/guide/more-features/linux-environment)。

```text
dist/
├── index.html
└── assets/
    ├── index.js
    └── index.css
```

**如何更新 HTML 项目？** 打开 **编辑核心配置 → 更新项目**，导入完整的新目录或 ZIP。先核对入口和文件差异，缺少的旧文件会被删除。需要沿用旧版继续修改时，可以从「版本历史」新建分支。历史保存在本机，导出和备份只包含当前内容。

### 让服务在手机上运行

如果后端已经部署，手机只需访问它的网址，选「网页」即可。需要设备自己处理请求时，再选择下面的运行时。首次使用按提示下载组件，WebToApp 会在本机启动服务，让应用访问本地端口。

| 运行时 | 适合的项目 | 先核对 |
| --- | --- | --- |
| [Node.js](https://shiaho777.github.io/web-to-app/zh/guide/app-types/nodejs) | Express、Fastify、Koa，支持原生 `.node` 扩展 | 入口、启动命令、依赖和监听端口 |
| [PHP](https://shiaho777.github.io/web-to-app/zh/guide/app-types/php) | PHP 网站、Laravel、带上传功能的表单 | 文档根目录、入口、Composer 依赖和扩展 |
| [WordPress](https://shiaho777.github.io/web-to-app/zh/guide/app-types/wordpress) | 本地博客、主题和插件演示，使用 PHP 与 SQLite | 站点来源、管理员账号、主题和插件 |
| [Python](https://shiaho777.github.io/web-to-app/zh/guide/app-types/python) | Flask、Django、FastAPI、Tornado | 启动模块、端口和依赖清单 |
| [Go](https://shiaho777.github.io/web-to-app/zh/guide/app-types/go) | Gin、Echo、Fiber，支持 `vendor/` 离线依赖 | Go 模块、目标架构和静态资源路径 |

- **组件与依赖**　[运行时管理](https://shiaho777.github.io/web-to-app/zh/guide/more-features/runtime-management)用于安装和清理运行时。[本地构建环境](https://shiaho777.github.io/web-to-app/zh/guide/more-features/linux-environment)用于准备工具链和依赖。
- **端口与网络**　[端口管理](https://shiaho777.github.io/web-to-app/zh/guide/more-features/port-manager)可以查看占用情况，遇到冲突时可换端口、停止冲突服务或提示。需要使用系统 DNS 的本地服务可通过内置代理解析域名。
- **持久数据**　Node.js、PHP、Python 和 Go 项目可以从环境变量 `WTA_DATA_DIR` 读取私有数据目录。把数据库、上传文件和用户设置放在这里，覆盖安装时可以保留。卸载或清除应用数据仍会删除这些文件。

[运行时版本与导出要求](https://shiaho777.github.io/web-to-app/zh/guide/config/runtimes) · [示例依赖包](../../sample-bundles/) · [↑ 返回顶部](#webtoapp)

## 应用设置

网页项目点 **卡片 ⋯ → 编辑**。其他项目用[编辑核心配置](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-core-config)更换文件、媒体或启动参数，用[编辑通用配置](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/)调整外观、网络、权限和导出选项。

**基本、显示、功能、浏览器、导出** 在同一页。上下滑动时顶部分类会跟着变化，点分类名即可跳到对应位置。想对比两套配置，先[复制项目](https://shiaho777.github.io/web-to-app/zh/guide/main-screen/my-apps)，副本会使用新包名。

| 想做什么 | 在哪里改 |
| --- | --- |
| 调大网页文字 | 点顶栏的[搜索设置](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/search-settings)，输入「网页字体大小」，点结果直接定位 |
| 选择内嵌、TWA 或 Custom Tabs | 在网页项目中，点[搜索和模板之间的地球图标](../assets/screenshots/zh/23-web-form.jpg)，[对比三种模式](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/web-launch-mode) |
| 上传或更换图标 | 在 **基本** 中点名称左边带加号或铅笔的方块。已有图片时，也可展开 **应用图标**，点 [更换图标](../../docs/zh/guide/screenshots/common-icon.jpg) |
| 自定义工具栏 | 在 **显示** 中开启 **工具栏**，选择要显示的按钮 |
| 接收网页消息 | 在 **功能** 中开启[智能通知](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/smart-notifications)，设置后台接收和点击跳转 |
| 配置浏览器 | 在 **浏览器** 底部展开[高级设置](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/advanced-settings)调整字号或代理，展开[特殊设置](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/special-settings)管理系统桥接或接收分享 |
| 准备导出 APK | 在 **导出** 中展开[应用与构建](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/app-build)核对包名、版本和签名，展开[运行与权限](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/runtime-permissions)检查日志、网络信任、性能和权限 |

<table>
  <tr>
    <td align="center" width="25%"><a href="../assets/screenshots/zh/05-editor-basic.jpg"><img src="../assets/screenshots/zh/05-editor-basic.jpg" width="210" alt="更换图标与调整样式"></a><br><sub><b>更换图标与调整样式</b></sub></td>
    <td align="center" width="25%"><a href="../assets/screenshots/zh/07-editor-fullscreen.jpg"><img src="../assets/screenshots/zh/07-editor-fullscreen.jpg" width="210" alt="全屏模式"></a><br><sub><b>全屏模式</b></sub></td>
    <td align="center" width="25%"><a href="../assets/screenshots/zh/08-editor-floating.jpg"><img src="../assets/screenshots/zh/08-editor-floating.jpg" width="210" alt="悬浮小窗"></a><br><sub><b>悬浮小窗</b></sub></td>
    <td align="center" width="25%"><a href="../assets/screenshots/zh/09-editor-toggles.jpg"><img src="../assets/screenshots/zh/09-editor-toggles.jpg" width="210" alt="启动画面"></a><br><sub><b>启动画面</b></sub></td>
  </tr>
  <tr>
    <td align="center" width="25%"><a href="../../docs/zh/guide/screenshots/launch-mode.jpg"><img src="../../docs/zh/guide/screenshots/launch-mode.jpg" width="210" alt="网页运行模式"></a><br><sub><b>网页运行模式</b></sub></td>
    <td align="center" width="25%"><a href="../../docs/zh/guide/screenshots/notifications.jpg"><img src="../../docs/zh/guide/screenshots/notifications.jpg" width="210" alt="智能通知"></a><br><sub><b>智能通知</b></sub></td>
    <td align="center" width="25%"><a href="../../docs/zh/guide/screenshots/export-groups.jpg"><img src="../../docs/zh/guide/screenshots/export-groups.jpg" width="210" alt="浏览器与导出"></a><br><sub><b>浏览器与导出</b></sub></td>
    <td align="center" width="25%"><a href="../../docs/zh/guide/screenshots/apk.jpg"><img src="../../docs/zh/guide/screenshots/apk.jpg" width="210" alt="两组导出设置"></a><br><sub><b>两组导出设置</b></sub></td>
  </tr>
</table>

### 图标、启动和显示

| 想调整的部分 | 设置方法 |
| --- | --- |
| [应用图标](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/app-icon) | 可识别网站或本地项目的图标，也可上传图片或在图标库创建图标。选好后展开 **应用图标**，选择 **自适应** 或 **保留原图** |
| [启动动画](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/splash)与[弹窗公告](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/announcement) | 为图片或视频设置时长和跳过方式，按启动、间隔或无网络等条件显示提醒 |
| [全屏模式](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/fullscreen)与[浏览器工具栏](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/browser-toolbar) | 全屏控制系统状态栏和导航栏。要隐藏网址，另行关闭工具栏。需要时可打开页内查找和控制台 |
| [屏幕方向](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/orientation)与[保持常亮](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/keep-screen-on) | 为展板、课件和视频选择横竖屏，按需保持屏幕点亮 |
| [悬浮小窗](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/floating-window)与[长按菜单](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/long-press-menu) | 让工具悬浮在其他应用上方，控制长按链接、文字和图片时出现的操作 |
| [背景音乐](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/bgm)与画廊 | 设置播放列表、同步歌词和悬浮播放器。画廊可调整缩略图、排序、循环和播放记忆 |

**字号和缩放怎么选？** 如果只有字小，在[高级设置](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/advanced-settings)里调「网页字体大小」，范围为 50% 至 200%。如果按钮、图表和文字都需要变大，调「初始页面缩放」，范围为 25% 至 500%。

**需要电视遥控器操作？** 为网页类项目开启「兼容 Android TV」。同一 APK 在电视上提供横屏入口，可以用方向键移动光标、确认键点击。多站点应用使用标签栏或抽屉时，长按确认键后松开可切换站点。

### 浏览器、登录和导航

| 使用场景 | 建议设置 |
| --- | --- |
| 需要网页脚本、插件或广告拦截 | 选内嵌模式。默认使用系统 WebView，支持 GeckoView 的版本可在[浏览器内核](https://shiaho777.github.io/web-to-app/zh/guide/more-features/browser-kernel)中安装并切换 |
| 希望沿用浏览器里的登录状态 | 选 [Custom Tabs](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/web-launch-mode)，确认使用的是同一浏览器和用户配置 |
| 自己管理网站，想隐藏浏览器工具栏 | 选 [TWA](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/web-launch-mode)，按包名和签名证书配置 `assetlinks.json`。预览使用 Custom Tabs，安装后再验证 |
| 仪表盘里的外链要单独打开 | 在「链接打开方式」里选择仅外部链接用浏览器打开。登录依赖弹窗时，确认子窗口能把结果传回原页面 |
| 网站加载较慢 | 为网页或多站点项目导入[公开原生首屏](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/app-build#公开原生首屏)，让用户在等待网页期间先看到可点击的内容 |

[界面语言](https://shiaho777.github.io/web-to-app/zh/guide/main-screen/language)支持中文、English、العربية、Português、Español、Français、Deutsch、Русский、日本語和 한국어。阿拉伯语使用从右到左布局。要翻译应用里的网页内容，请单独设置[网页自动翻译](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/translate)。

### 网络、权限和文件

- **网络连接**　为每个项目选择[自定义 DNS](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/custom-dns)、DoH、HTTP、HTTPS、SOCKS5 或 PAC 代理。还可以设置主机映射、备用网址和离线缓存策略。内核差异和 ECH 配置见[网络设置](https://shiaho777.github.io/web-to-app/zh/guide/config/network)。
- **内容过滤**　在 [Hosts 拦截](https://shiaho777.github.io/web-to-app/zh/guide/more-features/hosts-adblock)中管理订阅，再为项目选择[广告拦截规则](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/ad-blocking)。独立 APK 带有构建时的规则，更新订阅后要重新构建。
- **隐私和隔离**　按项目设置存储隔离、浏览器指纹和资源加密。通过[隐私设置](https://shiaho777.github.io/web-to-app/zh/guide/config/privacy)了解作用范围，再到[运行与权限](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/runtime-permissions)核对实际声明的权限。
- **下载与打印**　下载可保存到系统目录、应用私有目录、指定文件夹，或每次询问保存位置。网页调用 `window.print()` 时可以交给 Android 打印或保存为 PDF。
- **目录共享**　用[文件提供器](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/runtime-permissions#文件提供器)让文件管理器访问选定的应用目录。首次开启默认只读，读写授权可撤销。要让网页访问用户选择的目录，请查看[原生桥](https://shiaho777.github.io/web-to-app/zh/extensions/native-bridge)。
- **通知与后台**　开启[智能通知](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/smart-notifications)，按需配置提醒、点击跳转和[自启动](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/auto-start)。媒体会话可把播放控制放到系统通知和锁屏上。

### 激活与访问限制

[激活码](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/activation)支持本地验证和远程验证。本地码适合按时间或启动次数限制使用。需要跨设备限制兑换次数时，可接入自己的 HTTPS 验证服务，启用设备绑定并设置离线策略。

请用导出的 APK 测试设备绑定。预览和独立 APK 的签名不同，服务端收到的设备标识可能不同。

[远程激活协议](../../.github/docs/remote-activation.md) · [示例服务](../../examples/remote-activation-worker/) · [↑ 返回顶部](#webtoapp)

## 插件与助手

<table>
  <tr>
    <td align="center" width="25%"><a href="../assets/screenshots/zh/06-editor-activation.jpg"><img src="../assets/screenshots/zh/06-editor-activation.jpg" width="210" alt="激活码"></a><br><sub><b>激活码</b></sub></td>
    <td align="center" width="25%"><a href="../assets/screenshots/zh/10-editor-more.jpg"><img src="../assets/screenshots/zh/10-editor-more.jpg" width="210" alt="广告拦截"></a><br><sub><b>广告拦截</b></sub></td>
    <td align="center" width="25%"><a href="../assets/screenshots/zh/11-editor-advanced.jpg"><img src="../assets/screenshots/zh/11-editor-advanced.jpg" width="210" alt="高级设置"></a><br><sub><b>高级设置</b></sub></td>
    <td align="center" width="25%"><a href="../assets/screenshots/zh/15-plugins.jpg"><img src="../assets/screenshots/zh/15-plugins.jpg" width="210" alt="插件列表"></a><br><sub><b>插件列表</b></sub></td>
  </tr>
</table>

### 插件市场

打开 **工具箱 → [管理插件](https://shiaho777.github.io/web-to-app/zh/guide/more-features/extension-modules)**，点[插件市场 → 发现](../assets/screenshots/zh/22-market.jpg)浏览社区插件，也可以导入[用户脚本](https://shiaho777.github.io/web-to-app/zh/extensions/userscript)。要查找兼容的 Chrome 扩展，请切到[浏览器扩展](https://shiaho777.github.io/web-to-app/zh/extensions/chrome-mv3)。安装后，在项目的[插件](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/extension-modules)卡片中选择要启用的插件。

| 扩展方式 | 文件与接口 | 适合做什么 |
| --- | --- | --- |
| [JS 模块](https://shiaho777.github.io/web-to-app/zh/extensions/js-module)和 [CSS 模块](https://shiaho777.github.io/web-to-app/zh/extensions/css-module) | JavaScript、CSS、配置和面板 | 增加操作按钮、调整页面样式、制作可配置工具 |
| [用户脚本](https://shiaho777.github.io/web-to-app/zh/extensions/userscript) | `.user.js` 和 `GM_*` 接口 | 让脚本在匹配的网址上运行 |
| [Chrome MV3](https://shiaho777.github.io/web-to-app/zh/extensions/chrome-mv3) | `.crx`、`.zip` 或商店链接 | 复用兼容的扩展，安装前核对所需 API |

社区市场使用仓库里的 [modules/registry.json](../../modules/registry.json) 和 [modules/submissions.json](../../modules/submissions.json)。贡献模块时，提交模块目录和注册信息，合并后由工作流生成投稿记录。浏览器扩展使用 Chrome 网上应用店搜索，网络不可用时可以改用本地文件。

[扩展 API](https://shiaho777.github.io/web-to-app/zh/extensions/api-reference) · [发布到市场](https://shiaho777.github.io/web-to-app/zh/extensions/publish) · [投稿规则](../../modules/README.md)

<table>
  <tr>
    <td align="center" width="25%"><a href="../assets/screenshots/zh/12-agent.jpg"><img src="../assets/screenshots/zh/12-agent.jpg" width="210" alt="Agent 工作台"></a><br><sub><b>Agent 工作台</b></sub></td>
    <td align="center" width="25%"><a href="../assets/screenshots/zh/13-agent-chat.jpg"><img src="../assets/screenshots/zh/13-agent-chat.jpg" width="210" alt="Agent 对话"></a><br><sub><b>Agent 对话</b></sub></td>
    <td align="center" width="25%"><a href="../assets/screenshots/zh/14-build-environment.jpg"><img src="../assets/screenshots/zh/14-build-environment.jpg" width="210" alt="构建环境"></a><br><sub><b>构建环境</b></sub></td>
    <td align="center" width="25%"><a href="../assets/screenshots/zh/16-about.jpg"><img src="../assets/screenshots/zh/16-about.jpg" width="210" alt="关于"></a><br><sub><b>关于</b></sub></td>
  </tr>
</table>

### Agent

图中使用本地演示接口提供预设回复。Agent 实际调用了 `ListApps`，找到了之前保存的 OpenAI 项目。

在 **工具箱 → [AI 设置](https://shiaho777.github.io/web-to-app/zh/guide/more-features/ai-settings)** 配好模型，再打开 **工具箱 → [Agent](https://shiaho777.github.io/web-to-app/zh/guide/more-features/agent)**。可以先试一个具体任务。

> 帮我创建一个叫“项目文档”的网页应用，网址是 `https://shiaho777.github.io/web-to-app/zh/`。开启全屏，先让我预览。

Agent 可以查看项目、修改配置、构建 APK 和管理运行时。执行写入操作前会请求确认，请先核对目标项目。

| 任务 | 可以这样提问 |
| --- | --- |
| 检查设置 | “列出使用自定义 DNS 的应用，先不要修改。” |
| 复用模板 | “把这个项目的通用配置存成‘内部工具’，再列出我可以套用的项目。” |
| 排查本地服务 | “检查 Python 运行时和端口占用，告诉我服务为什么启动不了。” |
| 准备发布 | “检查这个项目能否导出 AAB，把需要我处理的问题列出来。” |

可以连接 Gemini、OpenAI、Anthropic 等服务，也可以使用 Ollama、LM Studio 或 vLLM。自定义端点按服务选择 API 格式，并先测试连接。

计划模式会先列出步骤，确认后再执行。需要从电脑使用这些工具时，可在「关于」开启[本地 MCP](https://shiaho777.github.io/web-to-app/zh/guide/more-features/agent)，写入操作仍需在手机上确认。

## 构建与发布

### 选择交付方式

| 我想做什么 | 选择哪一项 |
| --- | --- |
| 在电脑上运行 | 选择 **构建应用 → [桌面应用](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/export-desktop)**，分别导出 Windows x64、macOS ARM64 或 Linux x64 归档。首次导出按需下载模板、内核和运行包 |
| 发给别人直接安装 | 在[构建 APK](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/build-apk)里选 **独立 APK**，安装验证后[分享安装包](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/share-apk) |
| 只在自己的手机上用，经常改设置 | 选[轻入口 APK](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/build-apk#轻入口-apk)。保留 WebToApp 和原项目，改完项目设置后重新打开入口 |
| 准备上传 Google Play | 打开[工具箱 → Google Play](https://shiaho777.github.io/web-to-app/zh/guide/more-features/google-play) 导出 AAB。服务端项目和使用「签名绑定」加密的项目无法导出 |
| 在 Android Studio 继续开发，或迁移单个项目 | [导出源码](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/export-apk)生成 ZIP，内含基础工程和项目数据，不含完整运行时或签名密钥 |
| 换手机，继续维护已发布的应用 | 用[数据备份](https://shiaho777.github.io/web-to-app/zh/guide/more-features/data-backup)迁移项目，记得保留签名密钥。更新同一个应用要沿用原包名和签名 |

想保留轻入口 APK、批量导出的入口 ZIP 或桌面归档，点结果页的 **保存**，在系统文件选择器中选好位置。要直接发送到其他应用，点 **分享**。

改了图标或全屏设置，桌面上的应用没变？独立 APK 使用构建时的配置。请重新构建并覆盖安装。之前的安装包可以在 **工具箱 → [文件管理](https://shiaho777.github.io/web-to-app/zh/guide/more-features/file-manager)** 找到。

### 包名、签名和更新

1. **确认身份**　新项目会获得独立包名。想和原应用同时安装时，创建副本并使用不同的包名。要更新现有应用，保留原包名和签名密钥。
2. **保存密钥**　可以创建或导入 PKCS12、PFX、JKS、BKS 密钥库。按需选择 V1、V2、V3 签名方案。换机前备份密钥，源码 ZIP 不包含签名密钥。
3. **核对版本**　检查版本名称、版本号、架构和最低 Android 版本。要覆盖已有版本时，确保新包的版本号足够高。
4. **检查安装结果**　先查看构建检查结果，再安装 APK。逐项测试登录、通知、相机、下载和外部链接。文件夹授权需要在安装后的应用里重新选择。

> [!IMPORTANT]
> 提交 Google Play 时，请检查 **构建 APK → 应用功能 → 资源加密 → 密钥来源**。使用「签名绑定」时，商店重新签名可能导致资源无法解密。可选择「内置密钥（商店安全）」或关闭加密。五类服务端项目只支持 APK 分发。

### 构建历史与故障排查

| 遇到的问题 | 从哪里开始检查 |
| --- | --- |
| 预览正常，安装后仍是旧界面 | 对照构建时间和包名，确认已重新安装最新 APK，再检查独立应用自己的权限 |
| 更新后不能覆盖安装 | 比较新旧包名、签名证书和版本号。先保留原应用的数据和密钥 |
| 构建失败 | 打开构建历史中的失败记录，查看出错阶段和原始报告。上次成功的 APK 仍会保留 |
| 网页空白或资源缺失 | 在线项目先检查网址、代理和 DNS。本地项目先检查入口、资源路径和加载模式 |
| 想知道 APK 为什么变大 | 在构建摘要中查看体积分析，核对内核、架构、运行时和媒体资源 |

[更多常见问题](https://shiaho777.github.io/web-to-app/zh/guide/faq) · [文件管理](https://shiaho777.github.io/web-to-app/zh/guide/more-features/file-manager) · [Google Play 导出步骤](https://shiaho777.github.io/web-to-app/zh/guide/more-features/google-play)

### 项目管理与迁移

- 在「我的应用」按类型、分类或已开启的功能筛选，跨分类多选后移动、备份或删除。用[使用统计](https://shiaho777.github.io/web-to-app/zh/guide/more-features/usage-stats)查看使用时长、站点响应时间和健康检测记录。
- 用[配置模板](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/config-templates)复用浏览设置。套用时会替换浏览器配置，包括工具栏、网络和隐私设置。项目名称、网址、图标、入口文件、运行时依赖和 APK 导出设置保持不变。
- 用[数据备份](https://shiaho777.github.io/web-to-app/zh/guide/more-features/data-backup)迁移工作区，导入前查看重复项并选择要恢复的项目。切换安装渠道或卸载前，先把备份保存到手机以外。
- [导出源码](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/export-apk)得到可供 Android Studio 打开的基础工程。完整 ZIP 也能恢复单个项目。分享前检查明文配置中的凭据，以及 `TRUNCATED.txt` 是否列出了未导出的文件。
- 需要另设快捷方式或重新打包自己维护的应用时，可查看[应用修改器](https://shiaho777.github.io/web-to-app/zh/guide/more-features/app-modifier)的适用范围和签名限制。

## 更新 WebToApp 和已导出的应用

从原安装渠道更新 WebToApp。GitHub 版的版本号、改动和安装包见[最新发行说明](https://github.com/shiaho777/web-to-app/releases/latest)。

- **预览、快捷方式和轻入口 APK** 使用手机上的 WebToApp。更新后重新打开项目即可。
- **独立 APK** 自带运行环境。要用上新的启动、恢复或下载功能，请用原项目、原包名和原签名密钥[构建并安装更新](https://shiaho777.github.io/web-to-app/zh/guide/update-app)。
- **桌面应用** 需要按目标系统[重新导出](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/export-desktop)。将完整归档解压到新目录，确认新副本运行正常后再替换旧版。

[全部版本记录](https://github.com/shiaho777/web-to-app/releases) · [隐私政策](https://shiaho777.github.io/web-to-app/zh/privacy) · [↑ 返回顶部](#webtoapp)

## 开发者指南

[从源码构建](#从源码构建) · [构建版本与兼容性](#构建版本与兼容性) · [仓库目录](#仓库目录) · [参与贡献](#参与贡献)

### 一个项目怎样变成 APK

编辑器使用 Kotlin 和 Jetpack Compose，Koin 提供依赖，Room 保存项目。预览直接读取项目记录。独立 APK 启动时，从包内读取配置和资源。

```text
WebApp → ApkConfigMapper → ApkConfigJsonFactory → assets/app_config.json
app/   → syncShellRuntimeSources → shell/ → webview_shell.apk
```

Gradle 先构建运行时模板。用户在手机上导出时，`ApkBuilder` 把配置和资源写入模板副本，修改 AndroidManifest 和资源表，按需加入原生库，再对齐和签名。

| 构建方式 | 适用情况 |
| --- | --- |
| `FULL` | 从原始模板重建。开启资源加密后始终使用此方式 |
| `CONTENT_OVERLAY` | 仅项目内容发生变化，更新对应文件 |
| `REUSE_UNSIGNED` | 复用之前的未签名 APK，重新签名 |

修改共享运行时请编辑 `app/` 中的源文件。新增设置时，沿着模型、导出配置、JSON 字段和运行时读取路径检查。画廊与媒体还需分别验证预览界面和独立 APK 的播放器。

[架构说明](https://shiaho777.github.io/web-to-app/zh/developer/architecture) · [打包流程](https://shiaho777.github.io/web-to-app/zh/developer/export-pipeline) · [Shell 同步](https://shiaho777.github.io/web-to-app/zh/developer/shell-sync) · [配置检查](https://shiaho777.github.io/web-to-app/zh/developer/config-drift) · [编辑器规范](https://shiaho777.github.io/web-to-app/zh/developer/editor-ui)

### 从源码构建

以下步骤用于编译 WebToApp 本身。准备 JDK 17、Android SDK、NDK 和 CMake，具体版本见[贡献指南](../CONTRIBUTING.md#贡献-webtoapp中文)。

```bash
git clone https://github.com/shiaho777/web-to-app.git
cd web-to-app
./gradlew -PallowDebugSignedRelease=true :app:assembleStandardDebug
```

调试包生成在 `app/build/outputs/apk/standard/debug/app-standard-debug.apk`。测试签名仅供本地开发。

### 构建版本与兼容性

| 构建目标 | 包名或 SDK 设置 |
| --- | --- |
| GitHub 版 `standard` | `com.webtoapp`，最低 API 24，目标 API 36 |
| Google Play 版 `gplay` | `shiaho.webtoapp`，最低 API 24，目标 API 36 |
| 常规独立 APK | 默认最低 API 23，目标 API 35 |
| 服务端项目 APK | 目标 API 固定为 28，便于在设备上运行服务 |
| 导出的 AAB | 目标 API 36 |

正式签名在本地配置，具体见 [app/build.gradle.kts](../../app/build.gradle.kts)。[F-Droid 构建](https://shiaho777.github.io/web-to-app/zh/developer/fdroid)保持未签名。

```bash
./gradlew :app:assembleStandardRelease
./gradlew :app:bundleGplayRelease
./gradlew :app:assembleStandardRelease -Pfdroid=true
```

### 仓库目录

| 目录 | 内容 |
| --- | --- |
| [`app/`](../../app/) | Android 构建器，包含编辑器、预览和导出。可从[源码导航](../../app/README.md)入手。 |
| [`shell/`](../../shell/) | 生成应用使用的运行时模板 |
| [`modules/`](../../modules/) | 插件目录和投稿指南 |
| [`sample-bundles/`](../../sample-bundles/) | 按需下载的样例依赖包 |
| [`examples/`](../../examples/) | [远程激活服务示例](../../examples/remote-activation-worker/)和协议测试 |
| [`docs/`](../../docs/) | 中英文文档站源码 |
| [`scripts/`](../../scripts/) | 构建工具、本地检查和设备测试 |
| [`gradle/`](../../gradle/) | Gradle Wrapper 和依赖仓库配置 |
| [`fastlane/`](../../fastlane/) | 各语言的商店介绍和更新日志 |
| [`metadata/`](../../metadata/) | [F-Droid 构建配置](../../metadata/com.webtoapp.yml) |
| [`.github/`](../../.github/) | [贡献指南](../../.github/CONTRIBUTING.md)、[安全政策](../../.github/SECURITY.md)和[自动化工作流](../../.github/workflows/) |

## 参与贡献

- **排查问题**。提交 [Issue](https://github.com/shiaho777/web-to-app/issues) 时请附上 Android 和 WebToApp 版本、项目类型、复现步骤，并说明预览和安装后的表现。敏感问题请按[安全政策](../SECURITY.md)反馈。
- **开发客户端**。从 [app 源码导航](../../app/README.md)和[架构说明](https://shiaho777.github.io/web-to-app/zh/developer/architecture)开始。Kotlin 和 Compose 负责编辑器，Room 保存项目。共享运行时代码写在 [app/](../../app/)，Gradle 同步到 [shell/](../../shell/) 生成模板。修改配置时要核对[导出流程](https://shiaho777.github.io/web-to-app/zh/developer/export-pipeline)和[字段映射](https://shiaho777.github.io/web-to-app/zh/developer/config-drift)。
- **提交插件**。查看[扩展开发指南](https://shiaho777.github.io/web-to-app/zh/extensions/)和[社区模块投稿规则](../../modules/README.md)。
- **完善文档**。中英文页面位于 [docs/](../../docs/)，可用 `npm --prefix docs run build` 检查构建。

[贡献指南](../CONTRIBUTING.md) · [仓库开发约定](../../AGENTS.md) · [构建和测试脚本](../../scripts/README.md) · [示例项目](../../examples/)

## 联系方式

<p align="center">
  <a href="https://github.com/shiaho777/web-to-app"><img src="../assets/readme/github.svg" width="28" height="28" align="absmiddle" alt="">&nbsp;<b>GitHub</b></a> &nbsp; &nbsp;
  <a href="https://t.me/webtoapp777"><img src="../assets/readme/telegram.svg" width="28" height="28" align="absmiddle" alt="">&nbsp;<b>Telegram</b></a> &nbsp; &nbsp;
  <a href="https://x.com/shiaho777"><img src="../assets/readme/x.svg" width="28" height="28" align="absmiddle" alt="">&nbsp;<b>@shiaho777</b></a> &nbsp; &nbsp;
  <a href="https://b23.tv/8mGDo2N"><img src="../assets/readme/bilibili.svg" width="28" height="28" align="absmiddle" alt="">&nbsp;<b>哔哩哔哩</b></a>
</p>

<p align="center">开发者 <b>shiaho</b> &nbsp; · &nbsp; QQ 群 <b>1041130206</b></p>

## 贡献者

感谢每一位为 WebToApp 编写代码、修复问题和完善文档的维护者与贡献者。

<p align="center">
  <picture>
    <source media="(max-width: 580px)" srcset="https://contrib.rocks/image?repo=shiaho777/web-to-app&amp;max=1000&amp;columns=7">
    <img src="https://contrib.rocks/image?repo=shiaho777/web-to-app&amp;max=1000&amp;columns=13" width="660" alt="WebToApp 贡献者头像">
  </picture>
</p>

<p align="center">
  <a href="https://github.com/shiaho777/web-to-app/commits/main/">查看所有贡献记录 →</a>
</p>

## 开源项目致谢

感谢以下开源项目的维护者和贡献者。

- [AndroidX 与 Jetpack Compose](https://developer.android.com/jetpack)、[Material Components](https://github.com/material-components/material-components-android) 为编辑器和应用界面提供基础组件。
- [Chromium](https://www.chromium.org/)、[GeckoView](https://mozilla.github.io/geckoview/) 和 [OkHttp](https://square.github.io/okhttp/) 提供网页浏览和网络访问能力。
- 借助 [Node.js Mobile](https://github.com/nodejs-mobile/nodejs-mobile)、[PHP](https://www.php.net/)、[Python](https://www.python.org/)、[Go](https://go.dev/)、[WordPress](https://wordpress.org/)、[Godot](https://godotengine.org/) 和 [esbuild](https://esbuild.github.io/)，用户可以在 Android 上构建和运行多种项目。
- [React](https://react.dev/) 和 [Vue](https://vuejs.org/) 用于前端示例项目。
- 下载和社区链接中的品牌图标来自 [Simple Icons](https://simpleicons.org/)。

可查阅[第三方许可清单](../../app/src/main/assets/legal/third_party_licenses.json)，或在 WebToApp 中打开 **关于 → 隐私与许可 → 第三方许可**。实际包含的组件取决于构建版本和导出选项，各第三方组件沿用各自的许可证。

## 许可证

[The Unlicense](../../LICENSE)。

[↑ 返回顶部](#webtoapp)
