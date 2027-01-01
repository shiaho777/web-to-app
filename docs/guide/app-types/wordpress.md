# WordPress

Runs a WordPress site on-device over local PHP + SQLite — a portable CMS in an APK.

## Try it step by step

1. Enable [Advanced features](/guide/more-features/about) and choose **Create App → WordPress**. Start with a fresh site. Wait for PHP to be ready before adding a custom theme.
2. Set a site name and a dedicated administrator account. Publish a test post, open it from the home page and verify it survives a restart.
3. Enable one plugin at a time and recheck the site and dashboard. Before sharing, review bundled posts, users and uploads. Keep the demo free of private data.

![Create a site or import a WordPress ZIP](../screenshots/wordpress.jpg "mark:19,214,322,48")

## Runtime

- **Stack** — WordPress 7.x over the on-device [PHP](/guide/app-types/php) runtime, with SQLite via `sqlite-database-integration` (no MySQL server needed).
- **Theme and plugin compatibility** — Check themes and plugins for direct calls to the optional `arraydebug` and `xxhash` extensions before exporting again. The shared [PHP 8.4.16 wta2 runtime](/guide/app-types/php) omits both.
- **Import** — theme and plugin import supported.
- Managed in the [Local Build Environment](/guide/more-features/linux-environment) and [Runtime Manager](/guide/more-features/runtime-management) screens.

## Core config

Backed by `WordPressConfig`.

### Site

- **Site title** (`siteTitle`).
- **Site language** (`siteLanguage`) — e.g. `zh_CN`.
- **Permalink structure** (`permalinkStructure`) — e.g. `/%postname%/`.

### Admin account

- **Admin user / email / password** (`adminUser`, `adminEmail`, `adminPassword`).

### Theme & plugins

- **Theme** (`themeName`) — the active theme.
- **Plugins** (`plugins`, `activePlugins`) — installed and activated plugins.

### Source & install

- **Source type** (`sourceType`) — `BLANK` or an imported project (`sourceProjectId`).
- **Auto install** (`autoInstall`) — set up WordPress automatically on first run.

### Server

- **Port** (`phpPort`) — allocated through the [Port Manager](/guide/more-features/port-manager).
- **Custom PHP extensions** (`customPhpExtensions`) — add `.so` / zend extensions.

## Notes

- Because it uses SQLite, WordPress runs without a separate database server.
- The WebView loads the locally-served WordPress instance.
