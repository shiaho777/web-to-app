# PHP

Runs a PHP project on an on-device PHP server; the WebView points at the local port.

## Try it step by step

1. Enable [Advanced features](/guide/more-features/about), then choose **Create App → PHP**. Expand the sample list or choose a project folder.
2. For `public/index.php`, serve the `public` folder. For a top-level `index.php`, serve the project root. Check that Composer dependencies are available.
3. Preview the home page and follow an internal link. If the first page fails, check the entry and autoload paths. If only subpages return 404, inspect the routes.

![Import PHP files or open a sample project](../screenshots/php.jpg "mark:19,214,322,48")

## Runtime

- **Version** — WebToApp downloads [PHP 8.4.16 wta2 for Android arm64](https://github.com/shiaho777/web-to-app-runtimes/releases/tag/php-8.4.16-android-arm64-wta2) on first use. PHP and WordPress projects share this runtime, including the built-in HTTP server, sessions and native uploads.
- **Upgrading** — wta2 removes the optional PMMP `arraydebug` and `xxhash` extensions. Update any direct calls to these extensions before exporting your APK again. The matching source archive includes rebuild and relinking instructions in `rebuild/README.txt`.
- **Composer** — 2.10.x available for dependency management.
- **Extensions** — custom native extensions (`zend_extension`, `.so`) supported.
- Managed in the [Local Build Environment](/guide/more-features/linux-environment) and [Runtime Manager](/guide/more-features/runtime-management) screens.

## Core config

Backed by `PhpAppConfig`.

### Project

- **Project** (`projectId`/`projectName`) — the PHP source to serve.
- **Framework** (`framework`) — detected framework, if any.
- **Document root** (`documentRoot`) — the web root directory.
- **Entry file** (`entryFile`) — defaults to `index.php`.

### Server

- **Port** (`phpPort`) — allocated through the [Port Manager](/guide/more-features/port-manager).
- **Environment variables** (`envVars`) — key/value pairs passed to the process.

### Dependencies & extensions

- **Composer** (`hasComposerJson`) — whether a `composer.json` is present (install via Composer 2.10.x).
- **PHP extensions** (`phpExtensions`) — toggle built-in extensions.
- **Custom native extensions** (`customPhpExtensions`) — add `.so` extensions, each `EXTENSION` or `ZEND_EXTENSION`, with load order.

## Notes

- WordPress runs on this same PHP runtime — see [WordPress](/guide/app-types/wordpress).
- DNS and outbound HTTP for the packed PHP binary go through the local DNS bridge.
