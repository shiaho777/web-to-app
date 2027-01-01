# WordPress

在手机上使用 PHP 和 SQLite 运行 WordPress，适合演示博客、主题和插件。

## 跟着做一次

1. 开启[高级功能](/zh/guide/more-features/about)，选 **创建应用 → WordPress**。第一次可先创建空站点，待 PHP 运行时就绪后再导入自己的主题。
2. 设置站点名称和专用管理员账号。发布一篇仅含测试文字的文章，回到首页打开它。重新启动项目后确认文章仍在。
3. 每次启用一个插件，复查首页和后台。分享前检查归档内的文章、用户和附件，演示站只放可公开的数据。

![新建站点或导入 WordPress 压缩包](../screenshots/wordpress.jpg "mark:19,214,322,48")

## 运行时

- **技术栈**　WordPress 7.x,基于设备端 [PHP](/zh/guide/app-types/php) 运行时，用 `sqlite-database-integration` 的 SQLite(无需 MySQL 服务器)。
- **升级到 3.1.6** 后，重新导出前请检查主题和插件是否直接调用了 `arraydebug` 或 `xxhash`。共用的 [PHP 8.4.16 wta2 运行时](/zh/guide/app-types/php)已移除这两个可选扩展。
- **导入**　支持主题和插件导入。
- 在 [本地构建环境](/zh/guide/more-features/linux-environment)和[运行时管理](/zh/guide/more-features/runtime-management)界面管理。

## 核心配置

由 `WordPressConfig` 支撑。

### 站点

- **站点标题**(`siteTitle`)。
- **站点语言**(`siteLanguage`)—— 例如 `zh_CN`。
- **固定链接结构**(`permalinkStructure`)—— 例如 `/%postname%/`。

### 管理员账户

- **管理员用户 / 邮箱 / 密码**(`adminUser`、`adminEmail`、`adminPassword`)。

### 主题与插件

- **主题**(`themeName`)—— 当前主题。
- **插件**(`plugins`、`activePlugins`)—— 已安装和已启用的插件。

### 来源与安装

- **来源类型**(`sourceType`)—— `BLANK` 或导入的项目(`sourceProjectId`)。
- **自动安装**(`autoInstall`)—— 首次运行时自动安装 WordPress。

### 服务器

- **端口**(`phpPort`)—— 通过[端口管理](/zh/guide/more-features/port-manager)分配。
- **自定义 PHP 扩展**(`customPhpExtensions`)—— 添加 `.so` / zend 扩展。

## 说明

- 因为使用 SQLite,WordPress 无需单独的数据库服务器即可运行。
- WebView 加载本地提供服务的 WordPress 实例。
