# Runtime Manager

Downloads and manages the runtime binaries used by server-runtime apps. Open it from [Toolbox → Runtime Manager](/guide/main-screen/more). The menu item is listed only while **Advanced features** is on in [About](/guide/more-features/about).

![Select runtime components to install](../screenshots/runtimes.jpg)

## First steps

Choose the component for your project, such as PHP for WordPress. Check version and architecture, finish the download online and preview again. If a module is still missing, check [project dependencies and startup logs](/guide/config/runtimes). Installing the runtime and installing packages are separate steps.

## Runtimes managed

- **PHP runtime**
- **WordPress core**
- **Node.js runtime**
- **Python runtime**
- **Go runtime**

## Features

- **Per-runtime status** — ready / missing, with download progress.
- **Download all** — fetch everything you need in one go.
- **Pause / resume / cancel** — control individual downloads.
- **Clear** — remove a runtime or clear all (with confirmation).
- **Filters** — show all, only missing, or only ready.
- **Mirror** — automatic mirror selection, with a CN mirror option.

## Notes

- Large downloads use an extended-timeout download client.
- Runtimes are downloaded on first use and cached for reuse across apps.
- For toolchains and build dependencies, see [Local Build Environment](/guide/more-features/linux-environment).
