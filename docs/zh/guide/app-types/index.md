# 创建应用

打开 **[我的应用](/zh/guide/main-screen/my-apps) → 创建应用**。选择器按来源分组。如果不确定入口，可以在搜索框试试文件名，例如 `index.html`、`photo.jpg` 或 `main.py`。服务端项目需要先开启[高级功能](/zh/guide/more-features/about)。

![按网址或本地文件选择创建方式](../../../../.github/assets/screenshots/zh/02-app-types.jpg)

手里没有素材时，可以直接下载[离线清单示例](/zh/guide/offline-checklist)，或在[前端](/zh/guide/app-types/frontend)里导入内置的「JSON 工具」。

## 从网址创建

| 你希望打开应用后看到什么？ | 选择 |
| --- | --- |
| 网站当前的内容，例如订单或库存 | [网页](/zh/guide/app-types/web) |
| 一组可以切换的站点，例如文档、工单和后台 | [多站点](/zh/guide/app-types/multi-web) |
| 事先保存的内容，例如没信号时也能查阅的手册 | [离线包](/zh/guide/app-types/offline-pack) |

**网页和离线包怎么选？** 网页每次访问原站，适合登录、查询和提交表单。离线包保存能抓取到的页面和资源。先打开「离线预览」检查缺失资源，再断网试着翻几页。依赖远程接口的搜索、登录和数据刷新仍需要网络。

## 从文件或项目创建

| 你已经有了什么？ | 选择 |
| --- | --- |
| 一个 HTML 文件，或带图片、样式和脚本的目录或 ZIP | [HTML](/zh/guide/app-types/html) |
| React、Vue、Vite 等前端工程的构建产物 | [前端](/zh/guide/app-types/frontend) |
| 照片、视频或本机视频目录 | [媒体画廊](/zh/guide/app-types/gallery) |
| 准备放到桌面上的网页选区、HTML 或图片 | [桌面小组件](/zh/guide/app-types/widget) |

- **手里只有源码？** 如果项目有 `package.json` 和 `src/`，先看[前端构建步骤](/zh/guide/app-types/frontend)。如果启动后还需要 Express 等服务处理请求，请看 [Node.js](/zh/guide/app-types/nodejs)。
- **只播放一个视频？** 添加一个文件，保持画廊里没有文件夹，再选[单项播放](/zh/guide/app-types/media)。多项素材或文件夹会使用画廊模式。
- **只想放一张桌面卡片？** 小组件由 WebToApp 管理，无需构建 APK。

## 服务端项目

打开 **工具箱 → 关于 → 高级功能**，再回到「创建应用」。以下项目可以在手机上运行服务。首次使用时，按提示安装[运行时](/zh/guide/more-features/runtime-management)或准备[本地构建环境](/zh/guide/more-features/linux-environment)。

| 项目示例 | 选择 | 先核对 |
| --- | --- | --- |
| PHP 网站、Laravel | [PHP](/zh/guide/app-types/php) | 网站根目录、入口文件和 Composer 依赖 |
| 本地博客、主题演示 | [WordPress](/zh/guide/app-types/wordpress) | 站点来源、管理员账号和插件 |
| Express、Fastify、Koa | [Node.js](/zh/guide/app-types/nodejs) | 启动命令、入口文件和监听端口 |
| Flask、Django、FastAPI | [Python](/zh/guide/app-types/python) | 启动方式和依赖清单 |
| Gin、Echo、Fiber | [Go](/zh/guide/app-types/go) | Go 模块、目标架构和静态资源 |

这些项目支持导出独立 APK，无法导出 [Google Play AAB](/zh/guide/more-features/google-play)。如果后端已经部署在服务器上，手机只需访问它的网址，可以直接选「网页」。

![在「关于」里打开高级功能](../screenshots/advanced.jpg "mark:10,387,338,79")
![开启高级功能后的服务端项目列表](../screenshots/servers.jpg "mark:184,309,161,44")

## 保存后怎么改？

点项目卡片预览，点卡片上的 **⋯** 打开操作菜单。

- 网页项目点 **编辑**，可以同时改网址、图标和浏览设置。
- 其他项目点[编辑核心配置](/zh/guide/app-actions/edit-core-config)替换文件或修改启动方式，点[编辑通用配置](/zh/guide/app-actions/edit-common-config/)调整外观、权限和导出设置。

确认预览符合预期后，按[快速开始](/zh/guide/getting-started)中的步骤构建并安装第一个 APK。
