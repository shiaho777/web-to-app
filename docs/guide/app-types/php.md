# PHP

Runs a PHP project on an on-device PHP server; the WebView points at the local port.

## Import and check the document root

1. Enable [Advanced features](/guide/more-features/about), then choose **Create App → PHP**. Expand the sample list or choose a project folder.
2. For `public/index.php`, serve the `public` folder. For a top-level `index.php`, serve the project root. Check that Composer dependencies are available.
3. Preview the home page and follow an internal link. If the first page fails, check the entry and autoload paths. If only subpages return 404, inspect the routes.

![Import PHP files or open a sample project](../screenshots/php.jpg "mark:20,208,320,52|20,289,320,52")

## Runtime

- **Version** — WebToApp downloads [PHP 8.4.16 wta2 for Android arm64](https://github.com/shiaho777/web-to-app-runtimes/releases/tag/php-8.4.16-android-arm64-wta2) on first use. PHP and WordPress projects share this runtime, including the built-in HTTP server, sessions and native uploads.
- **Upgrading** — wta2 removes the optional PMMP `arraydebug` and `xxhash` extensions. Update any direct calls to these extensions before exporting your APK again. The matching source archive includes rebuild and relinking instructions in `rebuild/README.txt`.
- **Composer** — 2.10.x available for dependency management.
- **Extensions** — custom native extensions (`zend_extension`, `.so`) supported.
- Managed in the [Local Build Environment](/guide/more-features/linux-environment) and [Runtime Manager](/guide/more-features/runtime-management) screens.

## Choose the directory and dependencies

Select the project folder or import a ZIP. For a framework project, keep the parent directory containing `composer.json`, configuration and source files, then set the document root to the public directory. Importing only `public/` can leave out the autoloader.

- For a missing `vendor/autoload.php`, check Composer installation and the path used by the entry file.
- With SQLite, verify the initial database and its path. Write a test record and read it again after restarting.
- For custom libraries, match the PHP version and device architecture and distinguish PHP extensions from Zend extensions.
- If the service refuses connections, check [Port Manager](../more-features/port-manager). For WordPress, use the [dedicated importer](./wordpress).
