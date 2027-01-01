---
layout: home

hero:
  name: WebToApp
  text: 在手机上构建四个平台的应用
  tagline: 把网站、本地文件或服务端项目打包为 Android、Windows、macOS 和 Linux 应用。
  image:
    src: /logo.png
    alt: WebToApp
  actions:
    - theme: brand
      text: 快速开始
      link: /zh/guide/getting-started
    - theme: alt
      text: 导出桌面应用
      link: /zh/guide/app-actions/export-desktop
    - theme: alt
      text: 开发者文档
      link: /zh/developer/
    - theme: alt
      text: 在 GitHub 上查看
      link: https://github.com/shiaho777/web-to-app

features:
  - icon: <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="4" y="4" width="16" height="16" rx="2"/><path d="M9 4v16"/><path d="M4 9h5"/></svg>
    title: 选对创建入口
    details: 网址、HTML、前端工程、照片和视频分别怎么导入？按手里的内容选择。
    link: /zh/guide/app-types/
  - icon: <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M10 2v4M14 2v4M10 18v4M14 18v4M2 10h4M2 14h4M18 10h4M18 14h4"/><rect x="8" y="8" width="8" height="8" rx="1.5"/></svg>
    title: 调整应用外观
    details: 换图标、隐藏系统状态栏、调整浏览器工具栏，或为多个应用套用同一套配置。
    link: /zh/guide/app-actions/edit-common-config/
  - icon: <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M21 8l-9-5-9 5 9 5z"/><path d="M3 8v8l9 5 9-5V8"/><path d="M12 13v8"/></svg>
    title: 选择安装方式
    details: 分享给别人用独立 APK。只在本机使用、经常修改设置，可以用轻入口 APK。
    link: /zh/guide/app-actions/build-apk
---

<div class="wta-home">

## 用一个网址做出第一个应用

<div class="wta-steps">

1. **创建网页项目**

   在「我的应用」点 **创建应用 → 网页**，填写应用名称和网站地址，点 **保存**。

2. **预览网页**

   点项目卡片，检查首页和链接。需要修改时，返回首页，点卡片上的 **⋯ → 编辑**。

3. **安装独立应用**

   点卡片上的 **⋯ → [构建应用](/zh/guide/app-actions/build-apk)**，保留独立 APK。点 **构建**，完成后点 **安装**。

</div>

## 按项目找教程

<div class="wta-types">

<div class="wta-tile">

[**网页与多站点**](/zh/guide/app-types/web)

用[多站点](/zh/guide/app-types/multi-web)把多个网址放进标签页，或用单个网址打开网站。

</div>

<div class="wta-tile">

[**HTML 与离线包**](/zh/guide/app-types/html)

跟做[离线清单](/zh/guide/offline-checklist)，再[更新已安装的应用](/zh/guide/update-app)。只有网址时选[离线包](/zh/guide/app-types/offline-pack)。

</div>

<div class="wta-tile">

[**前端项目**](/zh/guide/app-types/frontend)

用 Vite 的 dist 目录了解怎样打包页面、脚本、样式和图片。

</div>

<div class="wta-tile">

[**服务端项目**](/zh/guide/config/runtimes)

在「关于」开启高级功能后，可在手机上运行 Node.js、PHP、Python、Go 和 WordPress。

</div>

<div class="wta-tile">

[**媒体画廊**](/zh/guide/app-types/gallery)

把照片和视频编成相册，或只添加一个文件，制作单项播放器。

</div>

<div class="wta-tile">

[**桌面小组件**](/zh/guide/app-types/widget)

把网页选区、HTML 或照片放到 Android 桌面，无需安装额外的 APK。

</div>

</div>

## 升级到 WebToApp 3.2.1

如果下载内核时断网，恢复网络后重试构建。WebToApp 会尝试从上次中断的位置续传，并在安装前校验文件。构建完成前请保留应用缓存。

- **预览和轻入口 APK** 会使用更新后的 WebToApp。打开原项目，重新下载附件即可。
- **独立 APK** 需要[重新构建](/zh/guide/app-actions/build-apk)才能用上下载修复。沿用原包名和签名密钥，即可覆盖安装。
- **桌面应用** 如果打开后窗口空白，请保留原来的内核选择，[重新导出](/zh/guide/app-actions/export-desktop)并解压到新目录。

## 项目做好以后

<div class="wta-types">

<div class="wta-tile">

[**分享安装包**](/zh/guide/app-actions/share-apk)

发送前先安装独立 APK，检查登录、页面跳转和文件下载。

</div>

<div class="wta-tile">

[**导出 Google Play AAB**](/zh/guide/more-features/google-play)

核对项目类型、加密方式和签名，查看哪些设置会阻止导出。

</div>

<div class="wta-tile">

[**备份和换机**](/zh/guide/more-features/data-backup)

迁移前保存项目和签名密钥。要继续开发单个项目，也可以[导出源码](/zh/guide/app-actions/export-apk)。

</div>

<div class="wta-tile">

[**使用 Agent**](/zh/guide/more-features/agent)

配置模型后，用自然语言创建项目、检查设置或构建 APK。

</div>

<div class="wta-tile">

[**安装插件**](/zh/guide/more-features/extension-modules)

浏览社区模块、导入用户脚本，或安装兼容的 Chrome 扩展。

</div>

<div class="wta-tile">

[**排查构建问题**](/zh/guide/faq)

预览和安装后的效果不同？查找构建日志，检查权限和导出设置。

</div>

</div>

<div class="wta-cta">

想从头跟着做一遍？

[安装 WebToApp 并构建第一个 APK](/zh/guide/getting-started)

</div>

</div>
