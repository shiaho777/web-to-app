# WordPress

Runs a WordPress site on-device over local PHP + SQLite — a portable CMS in an APK.

## Publish a test post on a new site

1. Enable [Advanced features](/guide/more-features/about) and choose **Create App → WordPress**. Start with a fresh site. Wait for PHP to be ready before adding a custom theme.
2. Set a site name and a dedicated administrator account. Publish a test post, open it from the home page and verify it survives a restart.
3. Enable one plugin at a time and recheck the site and dashboard. Before sharing, review bundled posts, users and uploads. Keep the demo free of private data.

![Create a site or import a WordPress ZIP](../screenshots/wordpress.jpg "mark:19,214,322,48")

## Prepare the site

1. Choose **WordPress kit** in [Runtime Manager](../more-features/runtime-management). Check PHP, WordPress Core and the SQLite plugin. The site uses SQLite and needs no separate MySQL server.
2. Create a new site or import a ZIP. Back up the original files before import and confirm the site title, language and permalink structure.
3. For a new site, enter the administrator name, email and password. Open the dashboard and check the theme, plugins and homepage. Check whether installed plugins are active.

## Troubleshoot themes and plugins

Start with the default theme. Activate one plugin and open an article link. Plugins that depend on specific database syntax or PHP extensions may be incompatible. The [PHP runtime](./php) omits the `arraydebug` and `xxhash` extensions.
