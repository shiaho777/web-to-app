# WordPress

Runs a WordPress site on-device over local PHP + SQLite — a portable CMS in an APK.

## When to use

Portable sites, theme/plugin demos, and content packages you want to ship as an app.

![Create a site or import a WordPress ZIP](../screenshots/wordpress.jpg)

## Runtime

- **Stack** — WordPress 7.x over the on-device [PHP](/guide/app-types/php) runtime, with SQLite via `sqlite-database-integration` (no MySQL server needed).
- **Upgrading to 3.1.6** — Check themes and plugins for direct calls to the optional `arraydebug` and `xxhash` extensions before exporting again. The shared [PHP 8.4.16 wta2 runtime](/guide/app-types/php) omits both.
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
