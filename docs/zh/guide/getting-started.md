# 快速开始

用一个网址制作可安装的 APK。准备一台运行 **Android 7.0（API 24）或更高版本**的设备，以及一个能在这台设备上正常打开的网址。

## 1. 安装 WebToApp

<div class="wta-install">

<LatestRelease variant="install" />

如果无法使用 Google Play，可以从 [GitHub Releases](https://github.com/shiaho777/web-to-app/releases) 下载 APK。两个版本各自保存项目，更新时请沿用原来的安装渠道。

</div>

打开 WebToApp，预览并确认语言，再选择界面外观。新手导览中选择项目类型即可进入对应编辑器，也可以先进入「我的应用」。如果暂时跳过权限申请，之后可以到[关于 → 应用权限](/zh/guide/more-features/about)查看和调整。

## 2. 保存网页项目

1. 在「我的应用」点**创建应用 → 网页**。
2. 填写**应用名称**和**网站地址**，例如 `https://example.com`。图标可以自己选，也可以保留默认值。
3. 点**保存**，回到「我的应用」就能看到新项目。

如果你手里有本地文件，可以先查看[应用类型](/zh/guide/app-types/)，选择 HTML、前端等适合的入口。

## 3. 预览和调整

点项目卡片打开网页，检查页面能否加载、链接能否正常跳转。要调整设置，回到「我的应用」，点卡片上的 **⋮ → 编辑**。可以试着在[编辑器](/zh/guide/app-actions/edit-common-config/)中搜索「网页字体大小」，修改后保存，再次预览。

## 4. 构建并安装

1. 点项目卡片上的 **⋮ → 构建 APK**，本例保留默认的**独立 APK**。
2. 点**构建**。如果检查未通过，根据提示修改对应设置后重试。
3. 按钮变为**安装**后，点它并按照 Android 的提示完成安装。
4. 从桌面打开刚安装的应用，再次检查预览时打开的页面和链接。

独立应用可以脱离 WebToApp 运行。修改项目后，需要重新构建并安装 APK。要找之前生成的安装包，请打开「我的应用」顶栏的 **⋮ → [文件管理](/zh/guide/more-features/file-manager)**。

如果只在装有 WebToApp 的设备上自用，也可以构建[轻入口 APK](/zh/guide/app-actions/build-apk#轻入口-apk)。点图标即可在 WebToApp 中打开已保存的项目。修改项目设置后，重新打开即可生效。

## 接下来可以做什么

- 在[构建 APK](/zh/guide/app-actions/build-apk)中了解浏览器内核、签名和增量构建。
- [分享 APK](/zh/guide/app-actions/share-apk)，让其他人安装应用。
- [导出源码](/zh/guide/app-actions/export-apk)迁移单个项目，或用[数据备份](/zh/guide/more-features/data-backup)迁移整个工作区。
- 要从源码编译 WebToApp 本身，请看[贡献指南](https://github.com/shiaho777/web-to-app/blob/main/.github/CONTRIBUTING.md#贡献-webtoapp中文)。
