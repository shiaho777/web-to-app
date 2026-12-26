# 前端

在 **创建应用 → 前端** 中导入 React、Vue 或 Vite 等项目。以 Vite 为例，前端构建把源码生成 `dist/` 里的网页文件，随后 WebToApp 把这些文件打进 APK。

## 已经有 dist 目录

1. 打开 `dist/`，确认里面有 `index.html`，并保留脚本、样式和图片的相对路径。典型目录如下。

   ```text
   dist/
   ├── index.html
   └── assets/
       ├── index.js
       └── index.css
   ```

2. 点 **选择项目文件夹**，选择整个 `dist/`。也可以导入包含这些文件的 ZIP。选择完整项目时，WebToApp 会查找含 `index.html` 的 `dist/`、`build/`、`out/`、`.output/public/` 或 `public/`。
3. 核对识别结果和应用名称，点 **导入项目**。回到「我的应用」，点卡片预览，检查首页、图片和页面跳转。
4. 点 **卡片 ⋮ → [构建 APK](/zh/guide/app-actions/build-apk)**。如果需要离线使用，安装后断网再试一次。远程 API 和 CDN 资源仍需联网。

## 只有源码

- **本地文件夹或 ZIP**。先用项目自己的构建命令生成静态文件。例如，已安装依赖且 `package.json` 定义了 `build` 脚本的 npm 项目可以运行 `npm run build`。然后导入生成的目录。
- **从 GitHub 导入**。检测到缺少构建目录时，页面会切换到 **构建项目**。如果按钮不可用，先检查[本地构建环境](/zh/guide/more-features/linux-environment)是否就绪。构建失败时，点右上角日志图标查看错误。

如果项目启动后还需要运行 Express 等服务，请选 [Node.js](/zh/guide/app-types/nodejs)。只有独立 HTML、CSS 和 JavaScript 文件时，也可以直接用 [HTML](/zh/guide/app-types/html)。

## APK 运行引擎

普通前端项目在构建 APK 时可选择可用的浏览器内核。如果导入的 Godot Web 导出目录还包含匹配的 Android 项目包，可选择 **Godot 原生**。项目包命名和设备要求见 [Godot 原生 Android 导出配方](/zh/developer/recipes#导出-godot-原生-android-apk)。
