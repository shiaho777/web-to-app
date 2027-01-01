# NativeBridge

`window.NativeBridge` is the page-side bridge to Android. It is not a hidden private API. Turn it on per app, then call the methods below from the page. The same bridge is available in preview and in the exported APK when the app uses the system WebView.

In the editor, open **Extensions & Network → Special Settings → System Bridge → Device**. New projects enable **NativeBridge Interface** (`enableNativeBridge`) by default. Each capability has a separate switch under `nativeBridgeCapabilities`. A disabled method returns without performing the action.

GeckoView does not host this object. On that engine only the CORS-bypass / private-network `httpRequest` entry point is available. Clipboard, vibration, sharing, and the directory helper need the system WebView.

![Review the device capabilities exposed to the page](../guide/screenshots/bridge.jpg)

## Call pattern

```javascript
NativeBridge.showToast('Saved');
NativeBridge.vibrate(200);
const copied = NativeBridge.copyToClipboard('hello');
if (copied) NativeBridge.showToast('Copied');
NativeBridge.share('Title', 'Body', 'https://example.com');
```

Methods are synchronous unless the section says the result comes back through a `window` callback.

## Capabilities

| Switch | Methods it gates |
| --- | --- |
| Clipboard | `copyToClipboard`, `getClipboardText` |
| Vibration | `vibrate`, `vibratePattern` |
| Toast | `showToast` |
| Download | `saveImageToGallery`, `saveVideoToGallery`, `downloadVideo`, `downloadAudio`, `downloadWithHeaders`, `saveToFile` |
| Open external | `openUrl`, `openApp` |
| Device info | `getDeviceInfo`, `getAppInfo` |
| Security info | `isDeveloperOptionsEnabled`, `isAdbEnabled`, `isDebuggable`, `getSecurityInfo` |
| Network info | `isNetworkAvailable`, `getNetworkType` |
| Logging | `log` |
| Find in page | `findInPage`, `findNextInPage`, `clearFindInPage` |
| Orientation | `setOrientation`, `getOrientation`, `lockOrientation`, `unlockOrientation` |
| Brightness | `setScreenBrightness` |
| Screen wake | `setKeepScreenOn` |
| Fullscreen | `enterFullscreen`, `exitFullscreen`, `isFullscreen` |
| Print | covered by the separate print bridge |
| Notification | system notifications. Off by default |
| Google sign-in | `googleSignIn`. Off by default. Needs a Web client id |
| Folder | `WtaDirectory`. Off by default |

## Clipboard and vibration

```javascript
NativeBridge.vibrate();          // 100ms
NativeBridge.vibrate(500);
NativeBridge.vibratePattern('100,200,100,200');

const ok = NativeBridge.copyToClipboard('text to copy');
const text = NativeBridge.getClipboardText(); // empty string on failure
```

`getClipboardText` needs the user to grant clipboard access when the platform asks.

## Share and open

```javascript
NativeBridge.share('Title', 'Body text', 'https://example.com');
NativeBridge.shareImage('https://example.com/image.jpg', 'Photo');
NativeBridge.openUrl('https://example.com');
NativeBridge.openApp('com.tencent.mm'); // returns false when the package is missing
```

Page-level `navigator.share` is a different switch: **Share from the page** (`enableShareBridge`), on by default. `NativeBridge.share` is this bridge.

## Gallery and files

```javascript
NativeBridge.saveImageToGallery('https://example.com/image.jpg', 'my_image.jpg');
NativeBridge.saveVideoToGallery('https://example.com/video.mp4', 'my_video.mp4');
NativeBridge.downloadAudio('https://example.com/audio.m4a', 'my_audio.m4a');
NativeBridge.downloadWithHeaders(
  'https://example.com/video.mp4',
  'video.mp4',
  JSON.stringify({ Referer: 'https://example.com' })
);
NativeBridge.saveToFile('note body', 'note.txt', 'text/plain');
```

System-download media goes into `Pictures/<gallery folder>` (and the matching movie or music folder). The folder name is **Gallery folder** on the download card. Blank stays `WebToApp`.

## Screen, orientation, find

```javascript
NativeBridge.setOrientation('landscape'); // portrait | landscape | auto
NativeBridge.setKeepScreenOn(true);
NativeBridge.setScreenBrightness(0.8);    // -1 follows the system
NativeBridge.enterFullscreen();

const state = JSON.parse(NativeBridge.findInPage('keyword'));
NativeBridge.findNextInPage(true);
NativeBridge.clearFindInPage();
```

## Google sign-in

Off until the editor enables it and a Web client id is set. The result is not the return value.

```javascript
window.NativeBridgeGoogleSignInResult = function (requestId, payload) {
  if (payload.ok) {
    // Verify payload.idToken on your server before creating a session.
  }
};
NativeBridge.googleSignIn('sign-in-' + Date.now());
```

`payload` is `{ ok: true, idToken, displayName, profilePictureUri, googleUserId }` or `{ ok: false, error, message }`. Error codes include `DISABLED`, `NO_CLIENT_ID`, `NO_ACTIVITY`, `CALLER_NOT_ALLOWED`, `CANCELLED`, `CREDENTIAL_ERROR`, and `UNAVAILABLE`.

## Folder (`WtaDirectory`)

Off until **Folder** is enabled. The page must call `pick()` from a user gesture. The grant stays on that installed app. An exported APK is a different package and asks again. GeckoView does not include this helper.

```html
<button id="pick">Choose a folder</button>
<pre id="result"></pre>
<script>
const result = document.querySelector('#result')
document.querySelector('#pick').addEventListener('click', async () => {
  try {
    const grant = await WtaDirectory.pick()
    if (!grant.granted) {
      result.textContent = grant.message || "No folder access"
      return
    }
    result.textContent = JSON.stringify(WtaDirectory.list(''), null, 2)
  } catch (error) {
    result.textContent = error.message
  }
})
</script>
```

Click the button, select a folder and check `ok` and `entries` in the result. An empty folder returns an empty entries array. This example lists files without writing to them.

| Method | Result |
| --- | --- |
| `directoryInfo()` | `{ ok, granted, name?, writable? }` |
| `pickDirectory(requestId)` | Opens the system picker. The result arrives at `window.NativeBridgeDirectoryResult` |
| `listDirectory(relativePath)` | `{ ok, entries, truncated }`. An empty path is the granted root |
| `readDirectoryFile(relativePath, offset, length)` | One chunk, at most 256 KiB, base64 in `data` |
| `openDirectoryFileUrl(relativePath)` | Read-only, WebView-scoped URL for a file in the granted folder |
| `writeDirectoryFile(relativePath, base64, append)` | Writes one chunk. `append: false` creates or replaces |
| `deleteDirectoryEntry(relativePath)` | Deletes a file or a child directory, never the granted root |
| `releaseDirectory()` | Drops the grant |

`WtaDirectory.pick`, `read`, `write`, and `list` are the helpers injected with the capability. The object names above are the underlying `NativeBridge` methods.

`WtaDirectory.openUrl(path)` returns a URL you can assign to `<audio src>` or `<video src>` to play a granted file while it is being read. The URL supports single byte ranges when the document provider reports the file's size. It is valid for the current page, and subsequent calls for the same path reuse it. When finished, call `WtaDirectory.closeUrl(url)` to release it. Call `WtaDirectory.read(path)` when you need the complete file as a `Uint8Array`.

### Selecting a backup folder from HTML

Enable **NativeBridge** and **Folder** in the project before exporting. On a secure top-level page in System WebView, WebToApp supplies a subset of `showDirectoryPicker()` when the browser lacks it and supports writable streams. The browser's own picker takes precedence.

Call this function directly from a button click. Android asks the user to choose a folder. Cancelling rejects with `AbortError`. A read-only grant cannot be used for a backup.

```javascript
async function saveBackup(records) {
  const folder = await window.showDirectoryPicker({ mode: 'readwrite' });
  const file = await folder.getFileHandle('backup.json', { create: true });
  const writer = await file.createWritable();
  await writer.write(JSON.stringify(records));
  await writer.close();
}
```

Use `getDirectoryHandle(name, { create: true })` for subfolders, `entries()` to list files, and `getFile()` to read a file. Writes are buffered until `close()`. Check that it succeeds before reporting success. A provider error during the save can leave a partial file.

The compatibility handles cannot be saved in IndexedDB. After a reload, if `WtaDirectory.restoreHandle` is available, call `await WtaDirectory.restoreHandle({ mode: 'readwrite' })` to reuse the current grant. If permission is missing, offer the picker again on a tap. Changing or releasing the folder invalidates old handles.

## Local media

Enable the native bridge and select the audio, video or image read permissions needed for export. System WebViews supporting web messages expose `WtaMedia` to the app's main page. To use a folder alone, enable the Folder capability and skip device-wide media permissions. Preview and installed apps have separate grants.

Call `await WtaMedia.request('audio')` from a button to request access again. If Android suppresses the prompt, the user can restore access in system app settings. Fetch one page at a time and open a file URL only when needed.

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

- `status()` reports per-kind access (`full`, `partial`, `denied`), folder grants and available media volume versions in `generations`. Check again on resume. Refresh from the start after changes to versions, selected items or permissions to catch edits and deletions.
- `scan(kind, options)` accepts `audio`, `video`, `images` and `folder`. Pages hold up to 200 items. While `hasMore` is true, pass `nextAfter` as the next `after`. Keep media IDs as strings. Only an empty `entries` with `ok: true` means an empty page.
- After a button calls `await WtaDirectory.pick()`, use `WtaMedia.scan('folder', {path: '', grantId})` for one level. Pass a child directory's `path` to enumerate it. Call `WtaMedia.openUrl('folder', {path, grantId})` with a file's relative path and the same grant. Discard old links and cursors after changing folders.
- `DISABLED` means the capability was omitted, `PERMISSION_DENIED` means access was denied, `NO_GRANT` and `STALE_GRANT` require a folder grant check, and `NOT_FOUND` means the item is missing. Only the app's own top-level origin can use the bridge.
- [Local backend integration](/guide/app-types/nodejs#local-media)

## Device and network

```javascript
const device = JSON.parse(NativeBridge.getDeviceInfo());
const app = JSON.parse(NativeBridge.getAppInfo());
const security = JSON.parse(NativeBridge.getSecurityInfo());
NativeBridge.isNetworkAvailable();
NativeBridge.getNetworkType(); // "wifi" | "mobile" | "none" | "unknown"
NativeBridge.log('debug line');
```

## Keys the page can handle

These are DOM events, not `NativeBridge` methods. They exist in preview and in the exported APK.

**Back.** Editor → back behavior → **Run JavaScript**. Each system Back press dispatches a cancelable `wta:back` on `document`. `preventDefault()` keeps the app on the page. If the page does not handle the event, Back still walks history. When that history is empty, one Back leaves the app.

```javascript
document.addEventListener('wta:back', function (event) {
  if (closeMyPanel()) event.preventDefault();
});
```

**Volume.** **Send volume keys to the page** dispatches `wta:volume`. `event.detail.key` is `VolumeUp`, `VolumeDown`, or `VolumeMute`. **Do not change the system volume** swallows the key. Leave that switch off and the page still hears the event while the system volume changes.

```javascript
document.addEventListener('wta:volume', function (event) {
  if (event.detail.key === 'VolumeUp') stepForward();
});
```

## Downloads named by the page

An `<a download="chapter.txt" href="https://...">` link, a `blob:` URL created from a `File`, and `window.open` of that blob keep the page's file name. The system browser already did this. The WebView download listener only sees the URL, so the shell reads the `download` attribute and `File.name` itself.
