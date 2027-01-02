# PHP

在设备端 PHP 服务器上运行 PHP 项目。WebView 指向本地端口。

## 导入并检查网站根目录

1. 开启[高级功能](/zh/guide/more-features/about)，选 **创建应用 → PHP**。可以先展开「示例项目」，或选择项目目录。
2. 如果入口在 `public/index.php`，把网站根目录对准 `public`。若 `index.php` 就在项目根目录，保留对应的根目录。使用 Composer 时确认依赖可用。
3. 预览首页，再点一个站内链接。首页就报错时核对入口与依赖加载路径，只有子页 404 时检查路由规则。

![导入 PHP 文件或选择示例项目](../screenshots/php.jpg "mark:20,191,320,52|20,269,320,52")

## 运行时

- **版本** 首次使用时下载 [PHP 8.4.16 wta2（Android arm64）](https://github.com/shiaho777/web-to-app-runtimes/releases/tag/php-8.4.16-android-arm64-wta2)。PHP 与 WordPress 项目使用同一运行时，支持内置 HTTP 服务器、会话和文件上传。
- **升级** wta2 移除了 PMMP 的 `arraydebug` 和 `xxhash` 两个可选扩展。若项目直接调用这两个扩展，请先调整代码，再重新导出 APK。配套源码包内的 `rebuild/README.txt` 提供重建和重新链接说明。
- **Composer** 提供 2.10.x 用于依赖管理。
- **扩展** 支持自定义原生扩展(`zend_extension`、`.so`)。
- 在 [本地构建环境](/zh/guide/more-features/linux-environment)和[运行时管理](/zh/guide/more-features/runtime-management)界面管理。

## 选对目录和依赖

用 **选择项目文件夹** 或 **导入 ZIP 压缩包** 导入源码。框架项目要保留 `composer.json`、配置文件和源码所在的上级目录，再把网站根目录指向公开目录。只导入 `public/` 可能丢失自动加载文件。

- 提示找不到 `vendor/autoload.php` 时，检查 Composer 依赖是否安装，以及入口文件中的引用路径。
- 使用 SQLite 时，检查数据库路径和初始文件。写一条测试记录，重新启动应用后再读取。
- 自定义扩展要与 PHP 版本、设备架构匹配，并区分普通扩展与 Zend 扩展。
- 服务无法连接时，打开[端口管理](../more-features/port-manager)核对监听端口。要运行 WordPress，请使用[专用入口](./wordpress)。
