# Node.js

Runs a Node.js project in a dedicated on-device Node server; the WebView points at the local port.

## Try it step by step

1. Enable [Advanced features](/guide/more-features/about). Choose **Create App → Node.js**. Expand the sample projects or select the directory containing `package.json`.
2. For a command such as `node server.js`, locate `server.js` under that directory. Read the assigned port with `Number(process.env.PORT)` and check imported packages against the dependencies.
3. Preview the home page and trigger one local API request. For a timeout, compare ports. For `MODULE_NOT_FOUND`, check the package name and dependency installation.

![Select the folder containing package.json](../screenshots/nodejs.jpg "mark:20,199,320,51")

## Runtime

- **Version** — Node.js 18.20.x, Android build with full ICU. Unicode property escapes such as `\p{ID_Start}` (used by current `path-to-regexp` / Express 5) compile. A small-ICU build rejects them at startup.
- **Process model** — runs in a dedicated `:nodejs` OS process via a native `node_launcher` wrapper loading `libnode.so`, so the V8 lifecycle is isolated from the host. On-device `npm` loads that library with `libc++_shared.so` staged beside it.
- **Addons** — custom native `.node` extensions supported.
- **Entry modules** — CommonJS and ESM entries both work: `.mjs` files and `.js` under a `"type": "module"` `package.json` load through dynamic `import()`. The working directory is set to the project root before the entry runs, so relative `fs` reads and `dotenv` defaults resolve against the project.
- **Port** — the app must listen on `process.env.PORT` (bound to `127.0.0.1` via `HOST`). Hardcoded ports escape the Port Manager and the readiness probe will time out.
- **Upstream limits** — the embedded engine is nodejs-mobile: `child_process` and `cluster` are not supported, and there is no stdin. Apps that spawn subprocesses or fork workers need a different design (in-process logic or a server-runtime app type).
- Managed in the [Local Build Environment](/guide/more-features/linux-environment) and [Runtime Manager](/guide/more-features/runtime-management) screens.

## Export requirements

The exported APK embeds:

- `libnode_bridge.so`
- `libnode.so` (16KB-aligned for Android 15+)
- `libc++_shared.so`

Missing any of these causes `loadNode` / `loadJniBridge` failure at runtime.

The bridge/launcher/C++ libs ship inside the shell template for all four ABIs. `libnode.so`
is downloaded content and is embedded once per selected APK architecture — the upstream
nodejs-mobile zip provides `arm64-v8a`, `armeabi-v7a` and `x86_64` (no 32-bit `x86`). If a
selected ABI is missing from the local runtime cache, export re-downloads the Node.js
runtime once and extracts every ABI; a still-missing ABI fails the build rather than
shipping an APK that would report "libnode.so not installed" on that architecture (e.g.
x86_64 emulators without ARM translation).

## Core config

Backed by `NodeJsConfig`.

### Project

- **Project** (`projectId`/`projectName`, `sourceProjectPath`) — the Node source.
- **Framework** (`framework`) — detected framework, if any.
- **Node version** (`nodeVersion`).
- **Has node_modules** (`hasNodeModules`) — whether dependencies are bundled.

### Build mode

- **Build mode** (`buildMode`):
  - `STATIC` — static site
  - `SSR` — server-side rendering
  - `API_BACKEND` — API backend (default)
  - `FULLSTACK` — full-stack

### Server

- **Entry file** (`entryFile`) — defaults to `index.js`.
- **Port** (`serverPort`) — allocated through the [Port Manager](/guide/more-features/port-manager).
- **Environment variables** (`envVars`) — key/value pairs passed to the process.

### Native addons

- **Custom Node extensions** (`customNodeExtensions`) — add `.node` addons, each with load order.

## Local media

Node.js, PHP, Python, Go and WordPress servers can read the exported media types the user grants. For selected folders, enable the native bridge's Folder capability and [pick a directory](/extensions/native-bridge#local-media) in the page. Existing `fs` calls still work on paths Android allows. Grants from cloud or document providers may have no filesystem path. Replace hardcoded directory scans with the API below for those files.

The runtime receives a session URL and token at startup. Keep both server-side. Avoid logging credentials, returning them to the page or exposing a generic proxy.

```js
async function readPage(kind, after = '0') {
  const { WTA_MEDIA_URL, WTA_MEDIA_TOKEN } = process.env
  if (!WTA_MEDIA_URL) throw new Error('DISABLED')
  const url = new URL('/scan/' + kind, WTA_MEDIA_URL)
  url.searchParams.set('after', after)
  const response = await fetch(url, {
    headers: { Authorization: 'Bearer ' + WTA_MEDIA_TOKEN },
    redirect: 'error'
  })
  const page = await response.json()
  if (!page.ok) throw new Error(page.error)
  return page
}
```

Send the same authorization header on each GET or HEAD. Use `/status` for permissions and volume versions. Page through `/scan/audio`, `/scan/video` or `/scan/images` by passing `nextAfter` while `hasMore` is true. Read by kind and ID via `/file/audio/123`. Use `/scan/folder?path=...&grantId=...` and `/file/folder?path=...&grantId=...` with URL-encoded relative paths and the current grant ID. Files with known lengths support single byte ranges without copying the library.
