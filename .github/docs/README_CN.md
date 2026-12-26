<div align="center">

<img src="../../app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="80" alt="WebToApp 图标" />

# WebToApp

**在手机上把网站或本地项目做成 Android 应用。**

[下载 APK](https://github.com/shiaho777/web-to-app/releases/latest) · [Google Play](https://play.google.com/store/apps/details?id=shiaho.webtoapp) · [中文文档](https://shiaho777.github.io/web-to-app/zh/) · [English](../../README.md)

<p align="center">
  <a href="https://github.com/shiaho777/web-to-app/releases/latest">
    <img src="https://img.shields.io/github/v/release/shiaho777/web-to-app" alt="最新版本">
  </a>
  <a href="../../LICENSE">
    <img src="https://img.shields.io/badge/License-Unlicense-blue?style=flat" alt="License: Unlicense">
  </a>
  <a href="https://github.com/shiaho777/web-to-app/releases">
    <img src="https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=flat&logo=android&logoColor=white" alt="Android 7.0+">
  </a>
  <a href="https://github.com/shiaho777/web-to-app/actions/workflows/android-ci.yml">
    <img src="https://github.com/shiaho777/web-to-app/actions/workflows/android-ci.yml/badge.svg" alt="Android CI">
  </a>
</p>

</div>

WebToApp 在手机上完成预览、打包和签名，无需电脑或远程构建服务器。你可以把常用网站做成独立应用，把一本 HTML 手册做成离线应用，或者让 Flask 等项目直接在手机上运行。

## 第一次构建 APK

在 **Android 7.0（API 24）或更高版本**的设备上安装 WebToApp。从 GitHub 下载时，在最新版本的 **Assets** 中选择以 `.apk` 结尾的文件。GitHub 版和 Google Play 版分别保存项目，换渠道前请先[备份](https://shiaho777.github.io/web-to-app/zh/guide/more-features/data-backup)。

1. 打开「我的应用」，点 **创建应用 → 网页**。
2. 在「应用名称」填入 `示例网站`，在「网站地址」填入 `https://example.com`，点 **保存**。
3. 点「示例网站」卡片预览。看到 **Example Domain** 后，返回「我的应用」。
4. 点这张卡片上的 **⋮ → 构建 APK**，保留 **独立 APK**。点 **构建**，完成后点 **安装**。从桌面打开「示例网站」，确认能看到同一页面。

**两个 ⋮ 菜单怎么区分？** 卡片上的 ⋮ 管理这个项目。顶栏的 ⋮ 打开[全局工具](https://shiaho777.github.io/web-to-app/zh/guide/main-screen/more)，包括文件管理、数据备份和关于。

<table>
  <tr>
    <td align="center" width="25%"><img src="../assets/screenshots/02-app-types.jpg" width="200" alt="选择类型"><br><sub>选择类型</sub></td>
    <td align="center" width="25%"><img src="../assets/screenshots/05-editor-basic.jpg" width="200" alt="名称和网址"><br><sub>名称和网址</sub></td>
    <td align="center" width="25%"><img src="../assets/screenshots/01-home.jpg" width="200" alt="我的应用"><br><sub>我的应用</sub></td>
    <td align="center" width="25%"><img src="../assets/screenshots/03-app-actions.jpg" width="200" alt="项目菜单"><br><sub>项目菜单</sub></td>
  </tr>
</table>

<details>
<summary>展开其余 12 张截图，查看编辑器、插件、Agent 和构建环境</summary>

<table>
  <tr>
    <td align="center" width="25%"><img src="../assets/screenshots/06-editor-activation.jpg" width="200" alt="激活码"><br><sub>激活码</sub></td>
    <td align="center" width="25%"><img src="../assets/screenshots/07-editor-fullscreen.jpg" width="200" alt="全屏设置"><br><sub>全屏设置</sub></td>
    <td align="center" width="25%"><img src="../assets/screenshots/08-editor-floating.jpg" width="200" alt="悬浮窗"><br><sub>悬浮窗</sub></td>
    <td align="center" width="25%"><img src="../assets/screenshots/09-editor-toggles.jpg" width="200" alt="启动与翻译"><br><sub>启动与翻译</sub></td>
  </tr>
  <tr>
    <td align="center" width="25%"><img src="../assets/screenshots/10-editor-more.jpg" width="200" alt="插件和过滤"><br><sub>插件和过滤</sub></td>
    <td align="center" width="25%"><img src="../assets/screenshots/11-editor-advanced.jpg" width="200" alt="导出设置"><br><sub>导出设置</sub></td>
    <td align="center" width="25%"><img src="../assets/screenshots/15-plugins.jpg" width="200" alt="插件列表"><br><sub>插件列表</sub></td>
    <td align="center" width="25%"><img src="../assets/screenshots/04-toolbox.jpg" width="200" alt="全局工具"><br><sub>全局工具</sub></td>
  </tr>
  <tr>
    <td align="center" width="25%"><img src="../assets/screenshots/12-agent.jpg" width="200" alt="Agent"><br><sub>Agent</sub></td>
    <td align="center" width="25%"><img src="../assets/screenshots/13-agent-chat.jpg" width="200" alt="Agent 对话"><br><sub>Agent 对话</sub></td>
    <td align="center" width="25%"><img src="../assets/screenshots/14-build-environment.jpg" width="200" alt="构建环境"><br><sub>构建环境</sub></td>
    <td align="center" width="25%"><img src="../assets/screenshots/16-about.jpg" width="200" alt="关于"><br><sub>关于</sub></td>
  </tr>
</table>

</details>

## 我手里的项目该选哪一项？

| 手头的内容或目标 | 在「创建应用」里选 |
| --- | --- |
| 一个网址，打开时查看网站的最新内容 | [网页](https://shiaho777.github.io/web-to-app/zh/guide/app-types/web) |
| 把几个网站放进同一个应用，用标签页切换 | [多站点](https://shiaho777.github.io/web-to-app/zh/guide/app-types/multi-web) |
| 保存在线文档，没网时也能阅读 | [离线包](https://shiaho777.github.io/web-to-app/zh/guide/app-types/offline-pack)，保存前在离线预览中检查缺失资源 |
| 已有 `index.html`、样式、脚本和图片 | [HTML](https://shiaho777.github.io/web-to-app/zh/guide/app-types/html)，一起导入文件夹或 ZIP |
| React、Vue 或 Vite 项目，已有 `dist/` 等构建目录 | [前端](https://shiaho777.github.io/web-to-app/zh/guide/app-types/frontend) |
| 需要在手机上启动后端服务 | [Node.js](https://shiaho777.github.io/web-to-app/zh/guide/app-types/nodejs)、[PHP](https://shiaho777.github.io/web-to-app/zh/guide/app-types/php)、[Python](https://shiaho777.github.io/web-to-app/zh/guide/app-types/python)、[Go](https://shiaho777.github.io/web-to-app/zh/guide/app-types/go) 或 [WordPress](https://shiaho777.github.io/web-to-app/zh/guide/app-types/wordpress) |
| 用照片或视频制作作品集 | [媒体画廊](https://shiaho777.github.io/web-to-app/zh/guide/app-types/gallery)，可选单项播放或相册 |
| 只想在桌面显示网页的一部分、HTML 或照片 | [桌面小组件](https://shiaho777.github.io/web-to-app/zh/guide/app-types/widget)，由 WebToApp 管理，无需另装 APK |

找不到服务端项目时，打开 **顶栏 ⋮ → 关于 → 高级功能**。首次使用可能需要下载运行时。[查看全部创建入口](https://shiaho777.github.io/web-to-app/zh/guide/app-types/)

**独立运行和离线使用是两回事。** 独立 APK 可以在没有 WebToApp 的手机上运行。网页项目仍然要访问原网站。本地页面如果会请求远程接口，也需要联网。准备离线使用时，建议断网试一次搜索、翻页和图片加载。

## 安装、分享还是迁移项目？

| 我想做什么 | 选择哪一项 |
| --- | --- |
| 发给别人直接安装 | 在[构建 APK](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/build-apk)里选 **独立 APK**，安装验证后[分享安装包](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/share-apk) |
| 只在自己的手机上用，经常改设置 | 选[轻入口 APK](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/build-apk#轻入口-apk)。保留 WebToApp 和原项目，改完项目设置后重新打开入口 |
| 准备上传 Google Play | 打开[顶栏 ⋮ → Google Play](https://shiaho777.github.io/web-to-app/zh/guide/more-features/google-play) 导出 AAB。服务端项目和使用「签名绑定」加密的项目无法导出 |
| 在 Android Studio 继续开发，或迁移单个项目 | [导出源码](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/export-apk)生成 ZIP，内含基础工程和项目数据，不含完整运行时或签名密钥 |
| 换手机，继续维护已发布的应用 | 用[数据备份](https://shiaho777.github.io/web-to-app/zh/guide/more-features/data-backup)迁移项目，记得保留签名密钥。更新同一个应用要沿用原包名和签名 |

改了图标或全屏设置，桌面上的应用没变？独立 APK 使用构建时的配置。请重新构建并覆盖安装。之前的安装包可以在 **顶栏 ⋮ → [文件管理](https://shiaho777.github.io/web-to-app/zh/guide/more-features/file-manager)** 找到。

## 常用设置和工具

网页项目点 **卡片 ⋮ → 编辑**，可以直接搜索设置。其他项目要替换文件或调整启动参数时用[编辑核心配置](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-core-config)，改外观、权限和导出选项时用[编辑通用配置](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/)。

- **做全屏应用**。用[全屏模式](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/fullscreen)控制系统状态栏和导航栏。网页上方还有地址栏时，再检查[浏览器工具栏](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/browser-toolbar)。
- **调整网页行为**。选择[浏览器内核](https://shiaho777.github.io/web-to-app/zh/guide/more-features/browser-kernel)，为单个应用配置[代理和 DNS](https://shiaho777.github.io/web-to-app/zh/guide/config/network)、[广告拦截](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/ad-blocking)或[启动画面](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/splash)。
- **复用设置**。把常用设置存成[配置模板](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/config-templates)。套用模板会替换目标项目的整套通用配置，保存前请核对。
- **管理访问权限**。设置[激活码](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/activation)，或用[文件提供器](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/apk-export#文件提供器)授权文件管理器访问指定目录。
- **排查本地服务问题**。先在[运行时管理](https://shiaho777.github.io/web-to-app/zh/guide/more-features/runtime-management)里确认组件已安装，再用[端口管理](https://shiaho777.github.io/web-to-app/zh/guide/more-features/port-manager)检查端口占用。
- **复用浏览器登录状态**。在[网页运行模式](https://shiaho777.github.io/web-to-app/zh/guide/app-types/web)中选择 Custom Tabs。管理自有网站时，还可以配置 TWA 并验证网站关联。
- **管理多个网站**。用[使用统计](https://shiaho777.github.io/web-to-app/zh/guide/more-features/usage-stats)查看站点响应时间和检测失败原因，在[高级设置](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/advanced-settings)中调整页面缩放、导航和下载行为。
- **切换界面语言**。构建器支持[十种语言](https://shiaho777.github.io/web-to-app/zh/guide/main-screen/language)，可以独立设置生成应用的语言。

### Agent

在 **顶栏 ⋮ → [AI 设置](https://shiaho777.github.io/web-to-app/zh/guide/more-features/ai-settings)** 配好模型，再打开 **⋮ → [Agent](https://shiaho777.github.io/web-to-app/zh/guide/more-features/agent)**。可以先试一个具体任务。

> 帮我创建一个叫“项目文档”的网页应用，网址是 `https://shiaho777.github.io/web-to-app/zh/`。开启全屏，先让我预览。

Agent 可以查看项目、修改配置、构建 APK 和管理运行时。执行写入操作前会请求确认，请先核对目标项目。

### 插件市场

在 **顶栏 ⋮ → [管理插件](https://shiaho777.github.io/web-to-app/zh/guide/more-features/extension-modules)** 浏览社区模块，也可以导入[用户脚本](https://shiaho777.github.io/web-to-app/zh/extensions/userscript)。要查找兼容的 Chrome 扩展，请切到[浏览器扩展](https://shiaho777.github.io/web-to-app/zh/extensions/chrome-mv3)。安装后，在项目的[插件](https://shiaho777.github.io/web-to-app/zh/guide/app-actions/edit-common-config/extension-modules)卡片中选择要启用的插件。

[快速开始](https://shiaho777.github.io/web-to-app/zh/guide/getting-started) · [常见问题](https://shiaho777.github.io/web-to-app/zh/guide/faq) · [版本记录](https://github.com/shiaho777/web-to-app/releases) · [隐私政策](https://shiaho777.github.io/web-to-app/zh/privacy)

## 从源码构建

以下步骤用于编译 WebToApp 本身。准备 JDK 17、Android SDK、NDK 和 CMake，具体版本见[贡献指南](../CONTRIBUTING.md#贡献-webtoapp中文)。

```bash
git clone https://github.com/shiaho777/web-to-app.git
cd web-to-app
./gradlew -PallowDebugSignedRelease=true :app:assembleStandardDebug
```

调试包生成在 `app/build/outputs/apk/standard/debug/app-standard-debug.apk`。测试签名仅供本地开发。

<details>
<summary>查看构建版本、Android 兼容性和发布命令</summary>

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

</details>

## 参与贡献

- **排查问题**。提交 [Issue](https://github.com/shiaho777/web-to-app/issues) 时请附上 Android 和 WebToApp 版本、项目类型、复现步骤，并说明预览和安装后的表现。敏感问题请按[安全政策](../SECURITY.md)反馈。
- **开发客户端**。从 [app 源码导航](../../app/README.md)和[架构说明](https://shiaho777.github.io/web-to-app/zh/developer/architecture)开始。Kotlin 和 Compose 负责编辑器，Room 保存项目。共享运行时代码写在 [app/](../../app/)，Gradle 同步到 [shell/](../../shell/) 生成模板。修改配置时要核对[导出流程](https://shiaho777.github.io/web-to-app/zh/developer/export-pipeline)和[字段映射](https://shiaho777.github.io/web-to-app/zh/developer/config-drift)。
- **提交插件**。查看[扩展开发指南](https://shiaho777.github.io/web-to-app/zh/extensions/)和[社区模块投稿规则](../../modules/README.md)。
- **完善文档**。中英文页面位于 [docs/](../../docs/)，可用 `npm --prefix docs run build` 检查构建。

[贡献指南](../CONTRIBUTING.md) · [仓库开发约定](../../AGENTS.md) · [构建和测试脚本](../../scripts/README.md) · [示例项目](../../examples/)

## 联系方式

由 **shiaho** 开发。

| 平台 | 链接 |
| --- | --- |
| GitHub | [github.com/shiaho777/web-to-app](https://github.com/shiaho777/web-to-app) |
| Telegram | [t.me/webtoapp777](https://t.me/webtoapp777) |
| X (Twitter) | [@shiaho777](https://x.com/shiaho777) |
| Bilibili | [b23.tv/8mGDo2N](https://b23.tv/8mGDo2N) |
| QQ 群 | 1041130206 |

## 开源项目致谢

感谢以下开源项目的维护者和贡献者，WebToApp 的许多功能都建立在你们的工作之上。

- [AndroidX 与 Jetpack Compose](https://developer.android.com/jetpack)、[Material Components](https://github.com/material-components/material-components-android) 为编辑器和应用界面提供基础组件。
- [Chromium](https://www.chromium.org/)、[GeckoView](https://mozilla.github.io/geckoview/) 和 [OkHttp](https://square.github.io/okhttp/) 提供网页浏览和网络访问能力。
- 借助 [Node.js Mobile](https://github.com/nodejs-mobile/nodejs-mobile)、[PHP](https://www.php.net/)、[Python](https://www.python.org/)、[Go](https://go.dev/)、[WordPress](https://wordpress.org/)、[Godot](https://godotengine.org/) 和 [esbuild](https://esbuild.github.io/)，用户可以在 Android 上构建和运行多种项目。
- [React](https://react.dev/) 和 [Vue](https://vuejs.org/) 用于前端示例项目。

可查阅[第三方许可清单](../../app/src/main/assets/legal/third_party_licenses.json)，或在 WebToApp 中打开 **关于 → 隐私与许可 → 第三方许可**。实际包含的组件取决于构建版本和导出选项，各第三方组件沿用各自的许可证。

## 许可证

[The Unlicense](../../LICENSE)。

<p align="center">
  <a href="https://trendshift.io/repositories/22597?utm_source=trendshift-badge&utm_medium=badge&utm_campaign=badge-trendshift-22597" target="_blank" rel="noopener noreferrer">
    <img src="https://trendshift.io/api/badge/trendshift/repositories/22597/weekly?language=Kotlin" alt="shiaho777%2Fweb-to-app | Trendshift" width="250" height="55">
  </a>
</p>
