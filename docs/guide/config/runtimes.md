# Local Server Runtimes

WebToApp runs real server runtimes on-device and packages them into an installable APK. Depending on the runtime that means fork+exec of native binaries from app storage (like Termux), a JNI-embedded engine (Node.js), or a direct build-and-load driver (Go on locked-down hosts). The WebView in the generated app points at a local port served by the runtime.

## Find the first failing step

![Read files, start the runtime, check the port and load the page](../diagrams/runtime.svg)

Enable **Toolbox → About → Advanced features**. If a remote server already provides the app, open its URL in [Web](/guide/app-types/web). To run locally, choose [Node.js](/guide/app-types/nodejs), [Python](/guide/app-types/python), [PHP](/guide/app-types/php), [WordPress](/guide/app-types/wordpress) or [Go](/guide/app-types/go).

| Symptom | First check |
| --- | --- |
| No runtime available | Open [Runtime Management](/guide/more-features/runtime-management) and get the required component while online. |
| Missing module | Check the selected directory and dependency file. Record the first missing package. |
| Connection refused | Compare the startup log with the assigned port in [Port Manager](/guide/more-features/port-manager). |
| Home works but assets or APIs return 404 | Compare paths with the static folder and route prefix. Check packaged files. |

## Supported runtimes

| Runtime | Version | Notes |
| --- | --- | --- |
| **Node.js** | 18.20.x (full ICU) | Runs in a dedicated `:nodejs` OS process via a native `node_launcher` wrapper loading `libnode.so`. Custom native `.node` extensions supported. Full ICU is required for Unicode property escapes such as `\p{ID_Start}`. |
| **PHP** | 8.4 | Built from `pmmp/PHP-Binaries` without `pmmpthread` (built-in web server, native uploads), downloaded once on first use. Composer 2.10.x. Custom native extensions (`zend_extension`, `.so`). |
| **Python** | 3.14 | Flask, Django, FastAPI (uvicorn), Tornado, built-in HTTP server. pip deps resolve into `.pypackages`. Versioned binary names. |
| **Go** | 1.26.10 | Official Linux arm64 toolchain (USTC mirror for CN). On-device `go build` / `go mod` / `go run`, `vendor/` offline builds, static serving via `go_exec_loader`. An older extracted tree is downloaded again. |
| **WordPress** | 7.x | Over local PHP + SQLite (`sqlite-database-integration`). Theme and plugin import. |

A **Local Build Environment** screen manages toolchains and dependencies for Node, PHP, Python, and Go.

![Install frontend tools in Local Build Environment](../../../.github/assets/screenshots/14-build-environment.jpg)
![Select runtime components to install](../screenshots/runtimes.jpg)

## How runtimes are coordinated

- **Port Manager** — coordinates runtime ports across generated apps via broadcast receivers, with conflict handling: reassign, auto-kill, or alert. Runtimes allocate through the Port Manager and clean up on stop.
- **Local DNS bridge proxy** — an HTTP CONNECT proxy in the Android JVM gives runtimes working DNS resolution and outbound HTTP where the musl/packed binary can't reach the system resolver.
- **Downloads** — large runtime downloads use an extended-timeout download client, not the default short-lived one.

## Export requirements

When you export a runtime app, the required native libraries are embedded into the APK:

- **Node.js** → `libnode_bridge.so` + `libnode.so` (16KB-aligned) + `libc++_shared.so`
- **Go** → `libgo_exec_loader.so`

::: info 16KB page alignment
`libnode.so` and other large ELF natives are 16KB-aligned for Android 15+ devices. The native launcher enables 16KB app-compat before `dlopen`.
:::

::: info Host-side preview vs generated apps
Node.js preview uses JNI. Go supports direct builds and previews in the host. When the device blocks execution from app storage, PHP and WordPress check for a static execution bridge and Python checks for a musl bridge. If no supported launch path is available, preview reports the limitation. Record the error and check the exported server APK separately. Server APKs use `targetSdk` 28.

---

::: tip Per-runtime setup guides coming soon
Detailed first-run setup, dependency installation, and troubleshooting for each runtime are being written.
:::
