# Local Build Environment

Manages the on-device toolchains and dependencies used by the server-runtime app types ([Node.js](/guide/app-types/nodejs), [PHP](/guide/app-types/php), [Python](/guide/app-types/python)) and [Frontend](/guide/app-types/frontend) builds. Open it from [Toolbox → Local Build Environment](/guide/main-screen/more). The menu item is listed only while **Advanced features** is on in [About](/guide/more-features/about).

![Install frontend tools in Local Build Environment](../../../.github/assets/screenshots/14-build-environment.jpg)

## Decide whether to build locally

Inspect the project folder. With a ready `dist/index.html`, [import the built frontend](/guide/app-types/frontend). For a source build on the phone, install the required tools first, then return to the project. Use the log to distinguish download, dependency and compiler failures.

## Choose the build tools

- **Frontend**. Install Node.js and npm first. Use the project lockfile to decide whether you need pnpm or Yarn. Add esbuild if the build needs it.
- **PHP**. Install PHP before Composer. Check `composer.json` in the project folder and install its dependencies.
- **Python**. Set up the runtime and package tools, then check `requirements.txt` in the project.

For failed downloads, check the connection, mirror and free space. If the tools are ready but the server fails, check components in [Runtime Manager](./runtime-management) and review the [startup log](../config/runtimes).
