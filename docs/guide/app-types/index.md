# Create App

Tap [Create App](/guide/main-screen/create-app) on My Apps to open the app-type picker. Choose the type that matches your input.

## The 12 types

| Type | Input | Output | Good for |
| --- | --- | --- | --- |
| [Web](/guide/app-types/web) | A URL | WebView APK | Landing pages, tools, dashboards, docs |
| [Multi-Site](/guide/app-types/multi-web) | Several URLs | Tab/card/feed/drawer APK | Link hubs, portals |
| [HTML](/guide/app-types/html) | Local HTML / zip | File-protocol APK (localhost optional) | Static builds, offline web apps |
| [Offline Pack](/guide/app-types/offline-pack) | A URL (scraped) | Self-contained offline APK | Archiving a site |
| [Frontend](/guide/app-types/frontend) | Built front-end project | File-protocol APK (localhost optional) | React, Vue, Vite builds |
| [PHP](/guide/app-types/php) | PHP project | APK + on-device PHP | Small PHP apps |
| [WordPress](/guide/app-types/wordpress) | WordPress site | APK + PHP + SQLite | Portable sites |
| [Node.js](/guide/app-types/nodejs) | Node project | APK + on-device Node | Express/Fastify/Koa, APIs |
| [Python](/guide/app-types/python) | Python project | APK + on-device Python | Flask, Django, FastAPI |
| [Go](/guide/app-types/go) | Go project | APK + on-device Go | Gin/Echo/Fiber |
| [Media Gallery](/guide/app-types/gallery) | One or more images or videos | Single player or gallery APK | Photos, portfolios, lessons |
| [Home screen widget](/guide/app-types/widget) | Website region, HTML, pictures | Android home screen card | Dashboards and photo collages |

Enable **Advanced features** in [About](/guide/more-features/about) to create, preview and export PHP, WordPress, Node.js, Python and Go projects. You can still edit saved projects with this switch off.

## The creation flow

WebToApp manages widgets directly. Follow these steps for the other project types.

1. **Type-specific form** — e.g. Web asks for a URL; Node.js asks for the project and start command; Gallery asks for media and layout. Runtime types link to the [Local Build Environment](/guide/more-features/linux-environment) for toolchain setup.
2. **Basic info** — name and icon. The icon can be fetched from the website's favicon, picked from the **Icon Library** (AI-generated or your own uploaded images — uploads go through a crop step with square / free / circle modes, WeChat-avatar style), or selected directly from the gallery.
3. **Save** — the app is created and appears on [My Apps](/guide/main-screen/my-apps).

After creation, use the app's ⋮ menu: [Edit Core Config](/guide/app-actions/edit-core-config) returns to the type-specific form; [Edit Common Config](/guide/app-actions/edit-common-config/) opens the shared options.

::: tip Try a sample first
The app bundles sample projects (React, Vue, Vite, Node/Express, PHP/Laravel, Python/Flask, Go/Gin, WordPress, and more). Use one to see a working configuration for your stack.
:::
