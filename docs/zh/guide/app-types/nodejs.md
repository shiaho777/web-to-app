# Node.js

在独立的设备端 Node 服务器中运行 Node.js 项目。WebView 指向本地端口。

## 从项目目录启动服务

1. 打开[高级功能](/zh/guide/more-features/about)，选 **创建应用 → Node.js**。展开「示例项目」试用内置项目，或选择包含 `package.json` 的目录。
2. 例如启动命令是 `node server.js`，就检查所选目录下的 `server.js`。服务用 `Number(process.env.PORT)` 读取分配的端口。检查依赖列表中包含实际导入的模块。
3. 预览首页，触发一个向本地接口取数据的操作。启动超时时先查监听端口，报 `MODULE_NOT_FOUND` 时先查包名和依赖安装结果。

![选择包含 package.json 的目录](../screenshots/nodejs.jpg "mark:20,213,320,52")

## 运行时

- **版本** Node.js 18.20.x，Android 构建带完整 ICU。`\p{ID_Start}` 这类 Unicode 属性转义（当前 `path-to-regexp` / Express 5 会用到）可以编译。精简 ICU 的构建会在启动时直接拒绝。
- **预览** 通过 JNI 加载 Node.js。请在实际安装的 APK 中再检查一次启动和依赖加载。
- **插件** 支持自定义原生 `.node` 扩展。
- **入口模块** CommonJS 与 ESM 入口均可运行：`.mjs` 文件以及 `"type": "module"` 的 `package.json` 下的 `.js` 通过动态 `import()` 加载。入口执行前工作目录会设为项目根目录，相对路径的 `fs` 读取与 `dotenv` 默认路径都按项目解析。
- **端口** 应用必须监听 `process.env.PORT`（通过 `HOST` 绑定 `127.0.0.1`）。硬编码端口会脱离端口管理器，就绪探测将超时。
- **上游限制** 内嵌引擎为 nodejs-mobile：不支持 `child_process` 与 `cluster`，也没有 stdin。需要派生子进程或 fork worker 的应用请改用进程内逻辑或服务器运行时类型。
- 在 [本地构建环境](/zh/guide/more-features/linux-environment)和[运行时管理](/zh/guide/more-features/runtime-management)界面管理。

## 在另一台设备安装

构建器会把 `libnode_bridge.so`、`libnode.so` 和 `libc++_shared.so` 打进 APK。构建前检查目标设备的处理器架构。当前运行包提供 `arm64-v8a`、`armeabi-v7a` 和 `x86_64`，不含 32 位 `x86`。如果提示缺少 `libnode.so`，请在[运行时管理](../more-features/runtime-management)检查下载，再重新构建。

## 选择构建模式

| 你的项目 | 选哪一项 | 怎么验证 |
| --- | --- | --- |
| 生成后只有 HTML、CSS 和 JS | **静态前端** | 打开构建输出目录里的首页。如果已有 `dist/`，也可直接用[前端](./frontend) |
| Express 等 HTTP 服务 | **API 后端** | 对照启动脚本检查入口文件。用项目实际提供的路径请求一次数据 |
| 同一个项目同时提供页面和接口 | **全栈应用** | 先打开页面，再执行一次会请求接口的操作 |

导入时会根据依赖推断模式。请按项目的实际启动方式核对，尤其是使用自定义启动脚本的项目。

## 排查启动失败

- **服务没有响应**。检查入口文件、环境变量和[端口分配](../more-features/port-manager)。服务器需要监听分配的端口。
- **依赖缺失**。先检查 `package.json`，再确认依赖已安装。若使用原生 `.node` 扩展，还需核对 Android 架构与 Node.js 版本。
- **首页返回 404**。只提供 API 的服务可能没有根路由，先访问一个已经定义的接口。

## 本地媒体

Node.js、PHP、Python、Go 和 WordPress 服务可读取导出时选择并经用户授权的媒体。自选目录需打开原生桥的文件夹能力，再从页面[选择目录](/zh/extensions/native-bridge#本地媒体)。原有 `fs` 调用仍可读取系统允许的路径。Android 授予的目录可能来自云端或文档提供方，没有可直接遍历的磁盘路径。此时要将写死路径的扫描逻辑改用下方接口。

本地服务启动时会获得只在本次运行有效的地址和令牌。只在后端使用，勿写入日志、传给网页或暴露通用转发接口。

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

每次 GET 或 HEAD 请求都要带相同的授权头。`/status` 查询授权和媒体库版本。`/scan/audio`、`/scan/video`、`/scan/images` 按 ID 分页，`hasMore` 为真时继续传入 `nextAfter`。`/file/audio/123` 按类别和 ID 读取文件。目录接口为 `/scan/folder?path=...&grantId=...`、`/file/folder?path=...&grantId=...`，使用 URL 编码的相对路径和当前目录授权 ID。已知长度的文件支持单段 Range 请求，无须复制整库。
