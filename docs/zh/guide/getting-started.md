# 快速开始

用一个网址制作可安装的 APK。准备一台运行 **Android 7.0（API 24）或更高版本**的设备，以及一个能在这台设备上正常打开的网址。

## 1. 安装 WebToApp

<div class="wta-install">

<LatestRelease variant="install" />

</div>

- 打开 **Google Play**，确认开发者是 shiaho，然后点「安装」。
- 打开 **GitHub Releases**，在最新版本的 **Assets** 下下载 `.apk` 文件。
- 如果 GitHub 下载较慢，点 **加速下载 APK**，通过镜像下载同一个安装包。

GitHub 版和 Google Play 版分别保存项目。更新时请沿用原渠道，切换前先[备份项目](/zh/guide/more-features/data-backup)。

首次打开 WebToApp，选择你习惯的语言。进入功能导览后，可以挑选喜欢的主题和配色，也可以保留默认设置。以后随时能在[工具箱 → 外观](/zh/guide/main-screen/dark-light)里更换。

![选择界面语言，点底部按钮继续](screenshots/language.jpg "mark:12,722,336,50")
![按喜好选择明暗模式和主题色](screenshots/tour.jpg)

点右上角 **跳过**，直接进入「我的应用」。想先了解各类项目，可以点 **下一步** 继续导览。需要调整通知权限时，打开[关于 → 应用权限](/zh/guide/more-features/about)。

![通知可以稍后再设置](screenshots/pack-home.jpg "mark:122,491,83,41")

通知权限用于显示构建或下载进度。要先试做网页，可以点 **稍后再说**。点任意带框的截图可以放大，放大后可隐藏标注。

## 2. 保存网页项目

1. 在「我的应用」点**创建应用 → 网页**。
2. 在「应用名称」填入 `示例网站`，在「网站地址」填入 `https://example.com`。图标可以自己选，也可以保留默认值。
3. 点**保存**，回到「我的应用」就能看到新项目。

![在网址分组选网页，本地 ZIP 选下方的 HTML](screenshots/pack-choose.jpg "mark:18,385,321,49")

看到「创建应用」后先看分组。这个例子选择最上面的「网页」。如果想跟着本地文件练习，可改做[离线清单](/zh/guide/offline-checklist)。

![填写应用名称和完整网址](../../../.github/assets/screenshots/zh/23-web-form.jpg "mark:84,163,250,55|25,225,310,55|248,714,94,48")
![点卡片预览，点右侧菜单编辑或构建](screenshots/saved.jpg "mark:299,162,49,43")

## 3. 预览和调整

点「示例网站」卡片。使用上面的网址时，页面会说明该域名用于文档示例。换成自己的网站后，试试登录、打开链接和返回上一页。要调整设置，回到「我的应用」，点卡片上的 **⋯ → 编辑**。可以试着在[编辑器](./app-actions/edit-common-config/search-settings)中搜索「网页字体大小」，修改后保存，再次预览。

![构建前在 WebToApp 中预览](screenshots/preview.jpg)
![在编辑器中搜索「网页字体大小」](screenshots/editor-search.jpg "mark:11,114,338,64")

## 4. 构建并安装

1. 点 **项目卡片上的 ⋯ → 构建应用**（顶栏的工具箱用于全局设置），本例保留默认的**独立 APK**。
2. 点**构建**。如果检查未通过，根据提示修改对应设置后重试。
3. 点**安装**。如果系统要求授权，允许 WebToApp 安装应用，返回后再点一次**安装**。在系统弹窗中核对应用名称，确认安装。
4. 从桌面打开刚安装的应用，再次检查预览时打开的页面和链接。

![保留独立 APK，点底部构建](../../../.github/assets/screenshots/zh/17-build.jpg "mark:11,102,115,39|96,728,251,42")
![看到构建成功后点安装](../../../.github/assets/screenshots/zh/18-success.jpg "mark:96,728,251,42")

**怎么判断安装成功？** 返回安卓桌面，从应用列表找「示例网站」。如果只在 WebToApp 里看得到卡片，请回到构建页检查是否已完成系统安装确认。

独立应用可以脱离 WebToApp 运行。这个例子仍需要联网访问网站。要保存页面供离线阅读，请用[离线包](/zh/guide/app-types/offline-pack)。修改项目后，需要重新构建并安装 APK。要找之前生成的安装包，请打开「我的应用」顶栏的 **工具箱 → [文件管理](/zh/guide/more-features/file-manager)**。

如果只在装有 WebToApp 的设备上自用，也可以构建[轻入口 APK](/zh/guide/app-actions/build-apk#轻入口-apk)。点图标即可在 WebToApp 中打开已保存的项目。修改项目设置后，重新打开即可生效。

![在 Android 中确认安装](../../../.github/assets/screenshots/zh/19-install.jpg "mark:279,448,64,46")
![独立安装的「示例网站」](../../../.github/assets/screenshots/zh/20-running.jpg)

## 在电脑上运行同一个项目

返回 **构建应用 → 桌面应用**，选目标系统并导出。将整个归档传到电脑上，按[桌面导出指南](/zh/guide/app-actions/export-desktop)解压运行。

![选择桌面系统和浏览器内核](../../../.github/assets/screenshots/zh/21-desktop.jpg "mark:232,102,117,39|11,217,336,63")

## 接下来可以做什么

- 在[构建 APK](/zh/guide/app-actions/build-apk)中了解浏览器内核、签名和增量构建。
- [分享 APK](/zh/guide/app-actions/share-apk)，让其他人安装应用。
- [导出源码](/zh/guide/app-actions/export-apk)迁移单个项目，或用[数据备份](/zh/guide/more-features/data-backup)迁移整个工作区。
- 要从源码编译 WebToApp 本身，请看[贡献指南](https://github.com/shiaho777/web-to-app/blob/main/.github/CONTRIBUTING.md#贡献-webtoapp中文)。
