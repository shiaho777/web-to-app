# 快速开始

用一个网址制作可安装的 APK。准备一台运行 **Android 7.0（API 24）或更高版本**的设备，以及一个能在这台设备上正常打开的网址。

## 1. 安装 WebToApp

<div class="wta-install">

<LatestRelease variant="install" />

如果无法使用 Google Play，可以从 [GitHub Releases](https://github.com/shiaho777/web-to-app/releases) 下载 APK。两个版本各自保存项目，更新时请沿用原来的安装渠道。

</div>

打开 WebToApp，确认语言并选择界面外观。点**跳过**进入「我的应用」，也可以继续引导，选择要创建的项目类型。权限以后可以在[关于 → 应用权限](/zh/guide/more-features/about)里调整。

本指南的截图来自 Android 17 模拟器上的 WebToApp 3.2.1。要使用图中的配色，请在功能导览或[工具箱 → 外观](/zh/guide/main-screen/dark-light)中选择**浅色**，将主题色设为**米白**。

![首次启动时确认语言](screenshots/language.jpg)
![在功能引导中选择主题](screenshots/tour.jpg)

## 2. 保存网页项目

1. 在「我的应用」点**创建应用 → 网页**。
2. 在「应用名称」填入 `示例网站`，在「网站地址」填入 `https://example.com`。图标可以自己选，也可以保留默认值。
3. 点**保存**，回到「我的应用」就能看到新项目。

如果你手里有本地文件，可以先查看[应用类型](/zh/guide/app-types/)，选择 HTML、前端等适合的入口。

![填写应用名称和完整网址](../../../.github/assets/screenshots/zh/23-web-form.jpg)
![保存后的「示例网站」项目](screenshots/saved.jpg)

## 3. 预览和调整

点「示例网站」卡片。使用上面的网址时，页面会说明该域名用于文档示例。换成自己的网站后，试试登录、打开链接和返回上一页。要调整设置，回到「我的应用」，点卡片上的 **⋯ → 编辑**。可以试着在[编辑器](/zh/guide/app-actions/edit-common-config/)中搜索「网页字体大小」，修改后保存，再次预览。

![构建前在 WebToApp 中预览](screenshots/preview.jpg)
![在编辑器中搜索「网页字体大小」](screenshots/editor-search.jpg)

## 4. 构建并安装

1. 点 **项目卡片上的 ⋯ → 构建应用**（顶栏的工具箱用于全局设置），本例保留默认的**独立 APK**。
2. 点**构建**。如果检查未通过，根据提示修改对应设置后重试。
3. 点**安装**。如果系统要求授权，允许 WebToApp 安装应用，返回后再点一次**安装**。在系统弹窗中核对应用名称，确认安装。
4. 从桌面打开刚安装的应用，再次检查预览时打开的页面和链接。

独立应用可以脱离 WebToApp 运行。这个例子仍需要联网访问网站。要保存页面供离线阅读，请用[离线包](/zh/guide/app-types/offline-pack)。修改项目后，需要重新构建并安装 APK。要找之前生成的安装包，请打开「我的应用」顶栏的 **工具箱 → [文件管理](/zh/guide/more-features/file-manager)**。

如果只在装有 WebToApp 的设备上自用，也可以构建[轻入口 APK](/zh/guide/app-actions/build-apk#轻入口-apk)。点图标即可在 WebToApp 中打开已保存的项目。修改项目设置后，重新打开即可生效。

![在 Android 中确认安装](../../../.github/assets/screenshots/zh/19-install.jpg)
![独立安装的「示例网站」](../../../.github/assets/screenshots/zh/20-running.jpg)

## 在电脑上运行同一个项目

返回 **构建应用 → 桌面应用**，选目标系统并导出。将整个归档传到电脑上，按[桌面导出指南](/zh/guide/app-actions/export-desktop)解压运行。

![选择桌面系统和浏览器内核](../../../.github/assets/screenshots/zh/21-desktop.jpg)

## 接下来可以做什么

- 在[构建 APK](/zh/guide/app-actions/build-apk)中了解浏览器内核、签名和增量构建。
- [分享 APK](/zh/guide/app-actions/share-apk)，让其他人安装应用。
- [导出源码](/zh/guide/app-actions/export-apk)迁移单个项目，或用[数据备份](/zh/guide/more-features/data-backup)迁移整个工作区。
- 要从源码编译 WebToApp 本身，请看[贡献指南](https://github.com/shiaho777/web-to-app/blob/main/.github/CONTRIBUTING.md#贡献-webtoapp中文)。
