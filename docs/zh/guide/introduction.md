# 简介

输入网址或导入本地文件、服务端项目，在安卓手机上预览并打包。可以生成签名 APK，也可以直接导出电脑上运行的应用。 查看[桌面导出指南](/zh/guide/app-actions/export-desktop)。

::: tip 第一次使用？
打开[快速开始](/zh/guide/getting-started)，用一个能在手机上访问的网址，跟着步骤做出第一个应用。安装 WebToApp 需要 Android 7.0 或更高版本。
:::

## 选一条路线跟着做

| 你的起点 | 跟着操作 | 完成时应该看到 |
| --- | --- | --- |
| 有能打开的网址 | [把网址做成 APK](/zh/guide/getting-started) | 从手机桌面打开同一网页 |
| 没有网站，想试试打包 | [下载清单，离线运行](/zh/guide/offline-checklist) | 断网也能勾选物品 |
| 已经装好了第一版 | [更新原应用](/zh/guide/update-app) | 清单多一项，桌面仍是一个图标 |
| 想把项目交给别人 | [选择导出方式](/zh/guide/app-actions/build-apk) | 确定要交付 APK、AAB、桌面归档还是项目文件 |

## 先认清首页的两个入口

点卡片右侧 **⋯** 处理这个项目。右上角公文包打开全局工具箱，备份和文件管理都在这里。

![我的应用中的网页项目](../../../.github/assets/screenshots/zh/01-home.jpg "mark:316,51,40,40|302,161,43,42")
![工具箱里的文件管理和数据备份](screenshots/pack-tools.jpg "mark:17,678,325,45")

## 手头的项目适合哪种类型？

- **已有网站** · 单个网址选[网页](/zh/guide/app-types/web)。要把多个网站放进标签页或信息流，选[多站点](/zh/guide/app-types/multi-web)。
- **本地文件** · 单个网页或 ZIP 压缩包选 [HTML](/zh/guide/app-types/html)。已构建好的 React、Vue 或 Vite 项目选[前端](/zh/guide/app-types/frontend)。
- **需要离线浏览** · 用[离线包](/zh/guide/app-types/offline-pack)保存网站。记得断网测试，尤其要检查依赖远程接口的内容。
- **服务端项目** · 在手机上运行 [Node.js](/zh/guide/app-types/nodejs)、[Python](/zh/guide/app-types/python)、[PHP](/zh/guide/app-types/php)、[Go](/zh/guide/app-types/go) 或 [WordPress](/zh/guide/app-types/wordpress)。
- **图片和视频** · 打开[媒体画廊](/zh/guide/app-types/gallery)，选择单项播放或相册。
- **桌面卡片** · 在[桌面小组件](/zh/guide/app-types/widget)里框选网页、HTML 或图片。

在[关于](/zh/guide/more-features/about)里打开**高级功能**，就能在「创建应用」里找到服务端项目。也可以[对比全部 12 种类型](/zh/guide/app-types/)。

## 常用操作在哪里？

| 我想做什么 | 从哪里进入 |
| --- | --- |
| 新建项目、整理分类 | [我的应用](/zh/guide/main-screen/my-apps) |
| 修改网页项目的网址或图标 | 卡片 ⋯ → **编辑** |
| 替换本地文件、调整服务启动方式 | 卡片 ⋯ → [编辑核心配置](/zh/guide/app-actions/edit-core-config) |
| 调整其他类型项目的图标、工具栏或权限 | 卡片 ⋯ → [编辑通用配置](/zh/guide/app-actions/edit-common-config/) |
| 安装或分享应用 | 卡片 ⋯ → [构建应用](./app-actions/build-apk)。只提供 APK 时显示 **构建 APK** |
| 把项目迁移到另一部手机 | [导出源码](/zh/guide/app-actions/export-apk)或[备份工作区](/zh/guide/more-features/data-backup) |

主界面的[语言选择](/zh/guide/main-screen/language)控制 WebToApp 的界面语言。生成的应用可以分别设置语言。

## 预览和安装有什么区别？

点击已保存的项目，看到的是 WebToApp 里的预览。安装后的独立 APK 可以脱离 WebToApp 运行，使用构建时打包进去的配置。修改配置后，重新构建并安装更新，再从桌面打开应用，确认效果后再分享。若选择[轻入口 APK](/zh/guide/app-actions/build-apk#轻入口-apk)，则需保留 WebToApp 和原项目。

## 继续探索

- [常见问题](/zh/guide/faq)包括签名、更新和故障排查。
- [插件指南](/zh/extensions/)介绍脚本、样式和 Chrome MV3 扩展。
- [开发者文档](/zh/developer/)介绍[项目架构](/zh/developer/architecture)、[导出流程](/zh/developer/export-pipeline)和[预览与导出的配置差异](/zh/developer/config-drift)。
