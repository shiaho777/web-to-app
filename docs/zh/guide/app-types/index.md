# 创建应用

在[我的应用](/zh/guide/main-screen/create-app)点**创建应用**，打开应用类型选择器。选择与你的输入相匹配的类型。

## 12 种类型

| 类型 | 输入 | 输出 | 适用场景 |
| --- | --- | --- | --- |
| [网页](/zh/guide/app-types/web) | 一个 URL | WebView APK | 落地页、工具、仪表盘、文档 |
| [多站点](/zh/guide/app-types/multi-web) | 多个 URL | 标签/卡片/信息流/抽屉 APK | 链接枢纽、门户 |
| [HTML](/zh/guide/app-types/html) | 本地 HTML / zip | 文件协议 APK(可切本地托管) | 静态构建、离线 Web 应用 |
| [离线包](/zh/guide/app-types/offline-pack) | 一个 URL(抓取) | 自包含离线 APK | 把网站归档 |
| [前端](/zh/guide/app-types/frontend) | 已构建的前端项目 | 文件协议 APK(可切本地托管) | React、Vue、Vite 构建 |
| [PHP](/zh/guide/app-types/php) | PHP 项目 | APK + 设备端 PHP | 小型 PHP 应用 |
| [WordPress](/zh/guide/app-types/wordpress) | WordPress 站点 | APK + PHP + SQLite | 便携站点 |
| [Node.js](/zh/guide/app-types/nodejs) | Node 项目 | APK + 设备端 Node | Express/Fastify/Koa、API |
| [Python](/zh/guide/app-types/python) | Python 项目 | APK + 设备端 Python | Flask、Django、FastAPI |
| [Go](/zh/guide/app-types/go) | Go 项目 | APK + 设备端 Go | Gin/Echo/Fiber |
| [媒体画廊](/zh/guide/app-types/gallery) | 单个或多个图片、视频 | 单项播放器或画廊 APK | 照片、作品集、课程 |
| [桌面小组件](/zh/guide/app-types/widget) | 网页选区、HTML、图片 | Android 桌面卡片 | 数据看板、照片拼贴 |

在[关于](/zh/guide/more-features/about)开启**高级功能**后，可以创建、预览和导出 PHP、WordPress、Node.js、Python 和 Go 项目。关闭开关后仍可编辑已保存的项目。

## 创建流程

小组件由 WebToApp 直接管理。其他项目按以下步骤创建。

1. **类型专属表单** —— 例如网页要求填 URL;Node.js 要求填项目和启动命令;画廊要求填媒体和布局。运行时类型会链接到 [本地构建环境](/zh/guide/more-features/linux-environment)做工具链安装。
2. **基本信息** —— 名称和图标。图标可以来自网站 favicon 抓取、**图标库**(AI 生成的图标,或你自己上传的图片——上传需经过裁剪步骤,支持方形/自由/圆形三种模式,类似微信头像设置),也可以直接从相册选择。
3. **保存** —— 应用被创建并出现在[我的应用](/zh/guide/main-screen/my-apps)上。

创建后,使用应用的 ⋮ 菜单:[编辑核心配置](/zh/guide/app-actions/edit-core-config)回到类型专属表单;[编辑通用配置](/zh/guide/app-actions/edit-common-config/)打开共享选项。

::: tip 先试一个示例
应用内置了示例项目(React、Vue、Vite、Node/Express、PHP/Laravel、Python/Flask、Go/Gin、WordPress 等)。先用一个看看你的技术栈的可工作配置。
:::
