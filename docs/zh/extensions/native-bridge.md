# NativeBridge

网页可以通过 `window.NativeBridge` 调用 Android 功能。使用系统 WebView 时，可在预览和独立 APK 中分别测试下面的示例。

在编辑器中打开 **扩展网络 → 特殊设置 → 系统桥接 → 设备能力**。新项目默认打开 **NativeBridge 接口**（`enableNativeBridge`）。各项能力由 `nativeBridgeCapabilities` 单独控制。关闭某项能力后，对应方法会直接返回。

GeckoView 没有这个对象。那种内核只保留 CORS 绕过 / 私有网络的 `httpRequest`。剪贴板、震动、分享和文件夹都要系统 WebView。

![检查网页可用的设备能力](../guide/screenshots/bridge.jpg)

## 调用方式

```javascript
NativeBridge.showToast('已保存');
NativeBridge.vibrate(200);
const copied = NativeBridge.copyToClipboard('hello');
if (copied) NativeBridge.showToast('已复制');
NativeBridge.share('标题', '正文', 'https://example.com');
```

除了写明走 `window` 回调的方法，其余调用是同步的。

## 能力开关

| 开关 | 管到的方法 |
| --- | --- |
| 剪贴板 | `copyToClipboard`、`getClipboardText` |
| 震动 | `vibrate`、`vibratePattern` |
| Toast | `showToast` |
| 下载 | `saveImageToGallery`、`saveVideoToGallery`、`downloadVideo`、`downloadAudio`、`downloadWithHeaders`、`saveToFile` |
| 外部打开 | `openUrl`、`openApp` |
| 设备信息 | `getDeviceInfo`、`getAppInfo` |
| 安全信息 | `isDeveloperOptionsEnabled`、`isAdbEnabled`、`isDebuggable`、`getSecurityInfo` |
| 网络信息 | `isNetworkAvailable`、`getNetworkType` |
| 日志 | `log` |
| 页内查找 | `findInPage`、`findNextInPage`、`clearFindInPage` |
| 屏幕方向 | `setOrientation`、`getOrientation`、`lockOrientation`、`unlockOrientation` |
| 亮度 | `setScreenBrightness` |
| 屏幕常亮 | `setKeepScreenOn` |
| 全屏 | `enterFullscreen`、`exitFullscreen`、`isFullscreen` |
| 打印 | 走单独的打印桥 |
| 通知 | 系统通知，默认关 |
| Google 登录 | `googleSignIn`，默认关，还要填 Web client id |
| 文件夹 | `WtaDirectory`，默认关 |

## 剪贴板和震动

```javascript
NativeBridge.vibrate();          // 100 毫秒
NativeBridge.vibrate(500);
NativeBridge.vibratePattern('100,200,100,200');

const ok = NativeBridge.copyToClipboard('要复制的文字');
const text = NativeBridge.getClipboardText(); // 失败时是空字符串
```

`getClipboardText` 在系统要求时需要用户允许读取剪贴板。

## 分享和打开

```javascript
NativeBridge.share('标题', '正文', 'https://example.com');
NativeBridge.shareImage('https://example.com/image.jpg', '图片');
NativeBridge.openUrl('https://example.com');
NativeBridge.openApp('com.tencent.mm'); // 没安装这个包时返回 false
```

网页里的 `navigator.share` 是另一个开关：**网页分享**（`enableShareBridge`），默认开。`NativeBridge.share` 走的是这座桥。

## 相册和文件

```javascript
NativeBridge.saveImageToGallery('https://example.com/image.jpg', 'my_image.jpg');
NativeBridge.saveVideoToGallery('https://example.com/video.mp4', 'my_video.mp4');
NativeBridge.downloadAudio('https://example.com/audio.m4a', 'my_audio.m4a');
NativeBridge.downloadWithHeaders(
  'https://example.com/video.mp4',
  'video.mp4',
  JSON.stringify({ Referer: 'https://example.com' })
);
NativeBridge.saveToFile('笔记正文', 'note.txt', 'text/plain');
```

系统下载进相册时，图片放在 `Pictures/相册子目录`，视频和音频进对应的影片、音乐目录。子目录名在下载卡片的 **相册子目录**。留空就是 `WebToApp`。

## 屏幕、方向、查找

```javascript
NativeBridge.setOrientation('landscape'); // portrait | landscape | auto
NativeBridge.setKeepScreenOn(true);
NativeBridge.setScreenBrightness(0.8);    // -1 跟随系统
NativeBridge.enterFullscreen();

const state = JSON.parse(NativeBridge.findInPage('keyword'));
NativeBridge.findNextInPage(true);
NativeBridge.clearFindInPage();
```

## Google 登录

要在编辑器里打开，并填好 Web client id。结果不从返回值来。

```javascript
window.NativeBridgeGoogleSignInResult = function (requestId, payload) {
  if (payload.ok) {
    // 先在自己的服务器上校验 payload.idToken，再建立会话。
  }
};
NativeBridge.googleSignIn('sign-in-' + Date.now());
```

成功时 `payload` 是 `{ ok: true, idToken, displayName, profilePictureUri, googleUserId }`，失败时是 `{ ok: false, error, message }`。错误码包括 `DISABLED`、`NO_CLIENT_ID`、`NO_ACTIVITY`、`CALLER_NOT_ALLOWED`、`CANCELLED`、`CREDENTIAL_ERROR`、`UNAVAILABLE`。

## 文件夹（`WtaDirectory`）

先打开 **文件夹**。`pick()` 必须由用户点击触发。授权留在当前安装的应用里。导出的 APK 是另一个包名，要再选一次。GeckoView 没有这组方法。

```html
<button id="pick">选择文件夹</button>
<pre id="result"></pre>
<script>
const result = document.querySelector('#result')
document.querySelector('#pick').addEventListener('click', async () => {
  try {
    const grant = await WtaDirectory.pick()
    if (!grant.granted) {
      result.textContent = grant.message || "未授权"
      return
    }
    result.textContent = JSON.stringify(WtaDirectory.list(''), null, 2)
  } catch (error) {
    result.textContent = error.message
  }
})
</script>
```

点击按钮并选中目录后，检查输出中的 `ok` 和 `entries`。空文件夹的 `entries` 是空数组。这个示例只列出目录内容，不会写入文件。

| 方法 | 结果 |
| --- | --- |
| `directoryInfo()` | `{ ok, granted, name?, writable? }` |
| `pickDirectory(requestId)` | 打开系统目录选择器，结果送到 `window.NativeBridgeDirectoryResult` |
| `listDirectory(relativePath)` | `{ ok, entries, truncated }`。空路径是授权根 |
| `readDirectoryFile(relativePath, offset, length)` | 一块最多 256 KiB，`data` 是 base64 |
| `openDirectoryFileUrl(relativePath)` | 授权目录文件的只读 URL，仅当前 WebView 可用 |
| `writeDirectoryFile(relativePath, base64, append)` | 写一块。`append: false` 是新建或覆盖 |
| `deleteDirectoryEntry(relativePath)` | 删除文件或子目录，不能删授权根 |
| `releaseDirectory()` | 丢掉授权 |

`WtaDirectory.pick`、`read`、`write`、`list` 是打开这项能力后注入的简便方法。表里的名字是底层 `NativeBridge` 方法。

可以把 `WtaDirectory.openUrl(path)` 返回的 URL 传给 `<audio src>` 或 `<video src>`，边读边播。文件提供方能返回文件大小时，URL 支持单段字节范围，可用于跳播。URL 在当前页面内有效，同一文件路径会复用地址。用完可调用 `WtaDirectory.closeUrl(url)` 释放。需要完整的 `Uint8Array` 时使用 `WtaDirectory.read(path)`。

### 在 HTML 中选择备份文件夹

导出前，在项目里开启 **NativeBridge** 和**文件夹**。使用系统 WebView 时，如果浏览器缺少 `showDirectoryPicker()` 且支持可写流，WebToApp 会在安全上下文的顶层页面提供这个接口的常用功能。浏览器已有的选择器会保留。

在按钮的点击事件中直接调用下面的函数。Android 会让用户选择文件夹。用户取消时会抛出 `AbortError`，只有读取权限的文件夹无法写入备份。

```javascript
async function saveBackup(records) {
  const folder = await window.showDirectoryPicker({ mode: 'readwrite' });
  const file = await folder.getFileHandle('backup.json', { create: true });
  const writer = await file.createWritable();
  await writer.write(JSON.stringify(records));
  await writer.close();
}
```

用 `getDirectoryHandle(name, { create: true })` 创建子目录，用 `entries()` 列出目录内容，用 `getFile()` 读取文件。写入的数据会先缓存在内存中，等到 `close()` 成功后再提示备份完成。保存过程中文件提供方出错可能留下不完整的文件。

兼容接口返回的句柄无法存入 IndexedDB。页面重新加载后，如果存在 `WtaDirectory.restoreHandle`，可以调用 `await WtaDirectory.restoreHandle({ mode: 'readwrite' })` 恢复当前授权。如果授权失效，请让用户再次点击按钮选择文件夹。更换文件夹或解除授权后，旧句柄会失效。

## 本地媒体

在导出权限里按需选择读取音频、视频或图片，并开启原生桥。支持 Web 消息的系统 WebView 会给应用主页面提供 `WtaMedia`。只需要自选文件夹时，打开原生桥的「文件夹」即可，无须申请整机媒体权限。预览和安装后的授权相互独立。

在用户点击按钮时调用 `await WtaMedia.request('audio')` 可重新申请权限。系统不再弹窗时，让用户在系统的应用权限设置中恢复授权。以下代码每次只读一页，点击播放时再生成文件链接。

```js
async function loadTracks(after = '0') {
  const page = await WtaMedia.scan('audio', { after, limit: 100 })
  if (!page.ok) throw new Error(page.error)
  return page
}

async function play(track, player) {
  const file = await WtaMedia.openUrl('audio', { id: track.id })
  if (!file.ok) throw new Error(file.error)
  player.src = file.url
  player.addEventListener('ended', () => WtaMedia.closeUrl(file.url), { once: true })
  await player.play()
}
```

- `status()` 返回各类权限状态（`full`、`partial`、`denied`）、目录授权及可用的媒体库版本 `generations`。回到前台时重新检查。版本变化、选中项变化或重新授权后从头刷新，可发现修改和删除。
- `scan(kind, options)` 支持 `audio`、`video`、`images` 和 `folder`。每页最多 200 条，`hasMore` 为真时把 `nextAfter` 传给下一页的 `after`。媒体 ID 用字符串传递。只有 `ok: true` 且 `entries` 为空才表示本页无文件。
- 点击按钮调用 `await WtaDirectory.pick()` 后，用 `WtaMedia.scan('folder', {path: '', grantId})` 读取一层目录。子目录用条目的 `path` 继续列举。将同一个 `grantId` 和文件的相对 `path` 传给 `WtaMedia.openUrl('folder', {path, grantId})`。切换目录后丢弃旧链接和分页位置。
- `DISABLED` 表示没有配置该能力，`PERMISSION_DENIED` 表示未授权，`NO_GRANT` 或 `STALE_GRANT` 需要重新确认目录，`NOT_FOUND` 表示找不到该项。仅允许应用自身来源的主页面使用，跳转到其他网站后无法继续读取。
- [本地后端接入](/zh/guide/app-types/nodejs#本地媒体)

## 设备和网络

```javascript
const device = JSON.parse(NativeBridge.getDeviceInfo());
const app = JSON.parse(NativeBridge.getAppInfo());
const security = JSON.parse(NativeBridge.getSecurityInfo());
NativeBridge.isNetworkAvailable();
NativeBridge.getNetworkType(); // "wifi" | "mobile" | "none" | "unknown"
NativeBridge.log('调试一行');
```

## 网页可以接的按键

这是 DOM 事件，不是 `NativeBridge` 的方法。预览和导出的 APK 都会发。

**返回键。** 编辑器里把返回键行为设为 **执行 JS**。每次系统返回都会在 `document` 上派发可取消的 `wta:back`。`preventDefault()` 就留在页面里。网页没处理时，仍然按历史返回。历史已经空了时，再按一次返回就离开应用。

```javascript
document.addEventListener('wta:back', function (event) {
  if (closeMyPanel()) event.preventDefault();
});
```

**音量键。** 打开 **把音量键交给网页** 后会派发 `wta:volume`。`event.detail.key` 是 `VolumeUp`、`VolumeDown` 或 `VolumeMute`。再打开 **接管时不改系统音量**，系统音量就不会变。这个开关关掉时，网页仍能收到事件，系统音量照常变。

```javascript
document.addEventListener('wta:volume', function (event) {
  if (event.detail.key === 'VolumeUp') stepForward();
});
```

## 网页指定的下载文件名

`<a download="chapter.txt" href="https://...">`、用 `File` 做出来的 `blob:` 地址，以及 `window.open` 打开这个 blob，都会沿用网页给的文件名。系统浏览器本来就会这样。WebView 的下载回调只看得到网址，所以壳自己读 `download` 属性和 `File.name`。
