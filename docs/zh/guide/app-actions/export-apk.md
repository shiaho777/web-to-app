# 导出源码

把应用打成可以在 Android Studio 里打开并编译的工程，并打开系统分享面板，方便保存或发送。

## 入口

- 首页应用卡片点 ⋯，再点 **导出源码**。
- 构建页在本次构建成功后，构建摘要上有 **导出源码**。

![通过系统分享面板发送项目 ZIP](../screenshots/export.jpg)

## 压缩包里有什么

用 Android Studio 打开这个文件夹即可同步并构建。

- `settings.gradle.kts`、`build.gradle.kts` 和 `app/build.gradle.kts` 是 Gradle 工程。
- `app/src/main/java/.../MainActivity.kt` 用 WebView 打开这个应用的页面或本地文件。
- `app/src/main/AndroidManifest.xml` 是包名、权限和图标。
- `app/src/main/assets/app_config.json` 是写进 WebToApp APK 的运行时配置。资源加密的安装包里这份文件是密文，这里是明文。
- `app/src/main/res/xml/network_security_config.xml` 和 `res/raw/` 是网络信任设置。
- `app/src/main/assets/www/` 和 `assets/files/` 是本地 HTML、前端、画廊、启动画面和音频。不含 `node_modules` 和 `.git`。

## 还原项目和安装应用

- 将完整的 ZIP 交给[数据备份 → 从备份恢复 → 选择 ZIP 文件](/zh/guide/more-features/data-backup)即可恢复单个项目。当前导出的压缩包包含 `apps.json` 和项目资源。要迁移整个工作区，请使用「导出数据」。
- 直接安装请用[构建 APK](/zh/guide/app-actions/build-apk)。发布到 Google Play 请使用 [AAB](/zh/guide/more-features/google-play)。源码工程提供基础 WebView 应用，不含完整的 Shell 运行时或签名密钥库。

::: warning 分享前检查
源码包里的配置为明文，可能含有激活密钥和代理凭据。若包内存在 `app/src/main/assets/TRUNCATED.txt`，说明部分文件因大小限制未能导出。
:::
