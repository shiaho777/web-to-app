# Node.js

Runs a Node.js project in a dedicated on-device Node server; the WebView points at the local port.

## Start a server from a project directory

1. Enable [Advanced features](/guide/more-features/about). Choose **Create App → Node.js**. Expand the sample projects or select the directory containing `package.json`.
2. For a command such as `node server.js`, locate `server.js` under that directory. Read the assigned port with `Number(process.env.PORT)` and check imported packages against the dependencies.
3. Preview the home page and trigger one local API request. For a timeout, compare ports. For `MODULE_NOT_FOUND`, check the package name and dependency installation.

![Select the folder containing package.json](../screenshots/nodejs.jpg "mark:20,229,320,52")

## Runtime

- **Version** — Node.js 18.20.x, Android build with full ICU. Unicode property escapes such as `\p{ID_Start}` (used by current `path-to-regexp` / Express 5) compile. A small-ICU build rejects them at startup.
- **Preview** loads Node.js through JNI. Check startup and dependency loading again in the installed APK.
- **Addons** — custom native `.node` extensions supported.
- **Entry modules** — CommonJS and ESM entries both work: `.mjs` files and `.js` under a `"type": "module"` `package.json` load through dynamic `import()`. The working directory is set to the project root before the entry runs, so relative `fs` reads and `dotenv` defaults resolve against the project.
- **Port** — the app must listen on `process.env.PORT` (bound to `127.0.0.1` via `HOST`). Hardcoded ports escape the Port Manager and the readiness probe will time out.
- **Upstream limits** — the embedded engine is nodejs-mobile: `child_process` and `cluster` are not supported, and there is no stdin. Apps that spawn subprocesses or fork workers need a different design (in-process logic or a server-runtime app type).
- Managed in the [Local Build Environment](/guide/more-features/linux-environment) and [Runtime Manager](/guide/more-features/runtime-management) screens.

## Install on another device

The builder packages `libnode_bridge.so`, `libnode.so` and `libc++_shared.so` with the APK. Check the target architecture. The runtime provides `arm64-v8a`, `armeabi-v7a` and `x86_64`. It lacks 32-bit `x86`. If `libnode.so` is missing, check the download in [Runtime Manager](../more-features/runtime-management) and rebuild.

## Choose a build mode

| Project | Select | Verify |
| --- | --- | --- |
| HTML, CSS and JS after compilation | **Static Frontend** | Open the built home page. You can also import an existing `dist/` through [Frontend](./frontend) |
| An HTTP server such as Express | **API Backend** | Compare the entry file with the start script and request a known endpoint |
| One project serving pages and APIs | **Fullstack App** | Load a page and perform an action that requests data |

Import suggests a mode from dependencies. Check it against the actual start command, especially with custom scripts.

## Troubleshoot startup

- **No response**. Check the entry file, environment variables and [port allocation](../more-features/port-manager). Listen on the assigned port.
- **Missing dependency**. Check `package.json` and installed packages. Native `.node` addons also need a compatible Android architecture and Node.js version.
- **404 on the home page**. An API service may have no root route. Test a defined endpoint.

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
