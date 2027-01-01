# Node.js

在独立的设备端 Node 服务器中运行 Node.js 项目。WebView 指向本地端口。

## 跟着做一次

1. 打开[高级功能](/zh/guide/more-features/about)，选 **创建应用 → Node.js**。展开「示例项目」试用内置项目，或选择包含 `package.json` 的目录。
2. 例如启动命令是 `node server.js`，就检查所选目录下的 `server.js`。服务用 `Number(process.env.PORT)` 读取分配的端口。检查依赖列表中包含实际导入的模块。
3. 预览首页，触发一个向本地接口取数据的操作。启动超时时先查监听端口，报 `MODULE_NOT_FOUND` 时先查包名和依赖安装结果。

![选择包含 package.json 的目录](../screenshots/nodejs.jpg "mark:20,199,320,51")

## 运行时

- **版本**　Node.js 18.20.x，Android 构建带完整 ICU。`\p{ID_Start}` 这类 Unicode 属性转义（当前 `path-to-regexp` / Express 5 会用到）可以编译。精简 ICU 的构建会在启动时直接拒绝。
- **进程模型**　通过加载 `libnode.so` 的原生 `node_launcher` 包装器，在独立的 `:nodejs` 操作系统进程中运行，使 V8 生命周期与宿主隔离。设备上的 `npm` 会在 `libnode.so` 旁边放上 `libc++_shared.so` 再加载。
- **插件**　支持自定义原生 `.node` 扩展。
- **入口模块**　CommonJS 与 ESM 入口均可运行：`.mjs` 文件以及 `"type": "module"` 的 `package.json` 下的 `.js` 通过动态 `import()` 加载。入口执行前工作目录会设为项目根目录，相对路径的 `fs` 读取与 `dotenv` 默认路径都按项目解析。
- **端口**　应用必须监听 `process.env.PORT`（通过 `HOST` 绑定 `127.0.0.1`）。硬编码端口会脱离端口管理器，就绪探测将超时。
- **上游限制**　内嵌引擎为 nodejs-mobile：不支持 `child_process` 与 `cluster`，也没有 stdin。需要派生子进程或 fork worker 的应用请改用进程内逻辑或服务器运行时类型。
- 在 [本地构建环境](/zh/guide/more-features/linux-environment)和[运行时管理](/zh/guide/more-features/runtime-management)界面管理。

## 导出要求

导出的 APK 嵌入:

- `libnode_bridge.so`
- `libnode.so`(为 Android 15+ 做 16KB 对齐)
- `libc++_shared.so`

缺少任何一个都会在运行时导致 `loadNode` / `loadJniBridge` 失败。

桥接/启动器/C++ 库由 shell 模板为全部四种 ABI 内置;`libnode.so` 属于按需下载内容，会按所选 APK 架构逐 ABI 嵌入。上游 nodejs-mobile 包提供 `arm64-v8a`、`armeabi-v7a` 和 `x86_64`(不含 32 位 `x86`)。若所选 ABI 在本地运行时缓存中缺失，导出时会自动重新下载一次 Node.js 运行时并解压全部 ABI;若仍缺失，构建直接失败，避免产出在该架构上启动即报"libnode.so 未安装"的 APK(例如没有 ARM 转译的 x86_64 模拟器)。

## 核心配置

由 `NodeJsConfig` 支撑。

### 项目

- **项目**(`projectId`/`projectName`、`sourceProjectPath`)—— Node 源码。
- **框架**(`framework`)—— 识别出的框架(若有)。
- **Node 版本**(`nodeVersion`)。
- **含 node_modules**(`hasNodeModules`)—— 依赖是否被打包。

### 构建模式

- **构建模式**(`buildMode`):
  - `STATIC`　静态站点
  - `SSR`　服务端渲染
  - `API_BACKEND`　API 后端(默认)
  - `FULLSTACK`　全栈

### 服务器

- **入口文件**(`entryFile`)—— 默认 `index.js`。
- **端口**(`serverPort`)—— 通过[端口管理](/zh/guide/more-features/port-manager)分配。
- **环境变量**(`envVars`)—— 传给进程的键值对。

### 原生插件

- **自定义 Node 扩展**(`customNodeExtensions`)—— 添加 `.node` 插件，各带加载顺序。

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
