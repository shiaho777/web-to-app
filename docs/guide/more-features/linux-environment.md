# Local Build Environment

Manages the on-device toolchains and dependencies used by the server-runtime app types ([Node.js](/guide/app-types/nodejs), [PHP](/guide/app-types/php), [Python](/guide/app-types/python)) and [Frontend](/guide/app-types/frontend) builds. Open it from [Toolbox → Local Build Environment](/guide/main-screen/more). The menu item is listed only while **Advanced features** is on in [About](/guide/more-features/about).

![Install frontend tools in Local Build Environment](../../../.github/assets/screenshots/14-build-environment.jpg)

## First steps

Inspect the project folder. With a ready `dist/index.html`, [import the built frontend](/guide/app-types/frontend). For a source build on the phone, install the required tools first, then return to the project. Use the log to distinguish download, dependency and compiler failures.

## Features

- **Toolchains** — install and update the build tools each runtime needs (shown as ready / not installed / installing / downloading / failed).
- **Runtimes** — install the PHP and Python runtimes directly.
- **Composer** — install Composer (requires PHP first).
- **Frontend builds** — once the packager is ready, the environment can build front-end projects.
- **Cache** — view cache size, clear cache, and reset the environment to recover from a broken state.

## Notes

- Runtime-type creation screens link here automatically when setup is needed.
- For the runtime *binaries* themselves (downloads, mirrors), see [Runtime Manager](/guide/more-features/runtime-management).
