# 编辑核心配置

在「我的应用」里点卡片上的 **⋯ → 编辑核心配置**，就能修改导入的内容、入口文件或启动方式。

例如，把[清单](/zh/guide/offline-checklist)中的三个文件整体换掉，请选 **编辑核心配置 → ZIP 导入**。只想换名字或图标，用 **编辑通用配置**。网页项目两个入口合并为 **编辑**。

![HTML 项目菜单中有两种编辑入口](../screenshots/pack-menu.jpg "mark:16,546,327,46")
![核心配置中可以逐个编辑文件或导入新版 ZIP](../screenshots/pack-core.jpg "mark:17,189,325,45|19,286,322,169")

[查看更新流程和版本历史](/zh/guide/update-app)。换成画廊项目时，同一个入口打开的是素材与播放设置。

![在画廊项目菜单里选择「编辑核心配置」](../screenshots/media-menu.jpg)
![设置画廊布局和播放方式](../screenshots/gallery-settings.jpg)

## 编辑什么

类型专属的创建表单，复用为编辑器。点各链接看完整的、按小类组织的字段参考:

| 应用类型 | 核心配置涵盖 |
| --- | --- |
| [网页](/zh/guide/app-types/web) | 目标与引擎、User-Agent 与显示、注入、弹窗 *(网页有合并编辑器，见下文)* |
| [多站点](/zh/guide/app-types/multi-web) | 站点(名称/URL/类型/图标/主题色/选择器)、布局与显示、刷新、共享注入 |
| [HTML](/zh/guide/app-types/html) | 来源、入口文件、加载模式与端口、能力、外观 |
| [离线包](/zh/guide/app-types/offline-pack) | 爬取范围、过滤、网络 |
| [前端](/zh/guide/app-types/frontend) | 构建输出、框架、工具链 |
| [PHP](/zh/guide/app-types/php) | 项目、服务器(端口/环境变量)、依赖与扩展 |
| [WordPress](/zh/guide/app-types/wordpress) | 站点、管理员账户、主题与插件、来源与安装、服务器 |
| [Node.js](/zh/guide/app-types/nodejs) | 项目、构建模式、服务器(入口/端口/环境变量)、原生插件 |
| [Python](/zh/guide/app-types/python) | 项目、入口与服务器、依赖与扩展 |
| [Go](/zh/guide/app-types/go) | 项目、构建(二进制/架构)、服务器(端口/静态/环境变量) |
| [媒体](/zh/guide/app-types/media) | 来源、播放、显示 |
| [画廊](/zh/guide/app-types/gallery) | 内容、播放、视图、显示 |

## 说明

- **网页应用不显示此入口**　它们有单一的 **编辑**,涵盖一切，因为网址和通用设置在同一个页面。
- 共享选项(外观、网络、隐私、导出)用[编辑通用配置](/zh/guide/app-actions/edit-common-config/)。
