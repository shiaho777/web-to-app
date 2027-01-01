# Local Server Runtimes

For a project with its own backend, WebToApp starts a server on the device and opens its local address in the embedded browser. Check that the server starts before troubleshooting the page.

## Find the first failing step

![Read files, start the runtime, check the port and load the page](../diagrams/runtime.svg)

Enable **Toolbox → About → Advanced features**. If a remote server already provides the app, open its URL in [Web](/guide/app-types/web). To run locally, choose [Node.js](/guide/app-types/nodejs), [Python](/guide/app-types/python), [PHP](/guide/app-types/php), [WordPress](/guide/app-types/wordpress) or [Go](/guide/app-types/go).

| Symptom | First check |
| --- | --- |
| No runtime available | Open [Runtime Management](/guide/more-features/runtime-management) and get the required component while online. |
| Missing module | Check the selected directory and dependency file. Record the first missing package. |
| Connection refused | Compare the startup log with the assigned port in [Port Manager](/guide/more-features/port-manager). |
| Home works but assets or APIs return 404 | Compare paths with the static folder and route prefix. Check packaged files. |

## Choose the right installer

Use [Runtime Manager](../more-features/runtime-management) for runtime components and [Local Build Environment](../more-features/linux-environment) for build tools. Install dependencies separately for each project.

| Project | Check first | If startup fails |
| --- | --- | --- |
| [Node.js](../app-types/nodejs) | `package.json` and the entry file | Check dependencies and whether the server reads `process.env.PORT` |
| [PHP](../app-types/php) | Entry file and document root | Check Composer dependencies, extensions and routes |
| [Python](../app-types/python) | Startup module and framework | Check requirements and the architecture of native libraries |
| [Go](../app-types/go) | `go.mod` and the main package | Inspect compiler messages, module downloads and static paths |
| [WordPress](../app-types/wordpress) | PHP, WordPress Core and the SQLite plugin | Start with an empty site and enable themes and plugins one at a time |

![Install frontend tools in Local Build Environment](../../../.github/assets/screenshots/14-build-environment.jpg)
![Select runtime components to install](../screenshots/runtimes.jpg)

::: info Check the preview and standalone APK separately
Node.js preview uses JNI. Go supports direct builds and previews in the host. When the device blocks execution from app storage, PHP and WordPress check for a static execution bridge and Python checks for a musl bridge. If no supported launch path is available, preview reports the limitation. Record the error and check the exported server APK separately. Server APKs use `targetSdk` 28.
:::
