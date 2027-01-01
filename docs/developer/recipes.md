# Development tasks

## Change a screen or project setting

- For interface changes, follow [Editor cards and settings search](/developer/editor-ui) and [Localization](/developer/i18n). Install the updated builder on an emulator to check layout and interaction.
- For a setting that affects generated APKs, follow the [field checks](/developer/config-drift) through persistence, export and runtime use.

## Change a desktop feature

1. Follow the [standards](/developer/standards) from the saved value to the exported value and target reader. Define behavior for disabled and missing fields first.
2. Choose the artifacts to rebuild in the [desktop pipeline](/developer/desktop-export). Distinguish scripts supplied by the builder from scripts embedded in the launcher.
3. When verifying, record the actual engine, project type and launcher version per target. Cover initial download, cache reuse and cancellation for transfer changes.

### Check desktop page scripts

Run `./gradlew :app:testStandardDebugUnitTest --tests '*DesktopScriptTest'` from the repository root, then `node scripts/desktop/check-scripts.mjs` with Node 22 or newer. This parses the shipped assets, the combined script with optional features and each assembled page. A standalone asset check cannot catch errors at the boundaries between scripts.

Run `python3 scripts/desktop/verify-pages.py build/page-runtimes` on the target OS with Python 3.10+ and authenticated GitHub CLI. Use `--engine gecko --case DRAWER` for one case. The runner verifies pinned launchers and runtime packs, runs the generated pages and checks the rendered UI using a loopback server. The WordPress case tests its PHP launch path with a minimal entry. Video checks cover the player and metadata of a silent WebM clip. The probes only run in test copies. A builder update requires a fresh export.

## Change the shared runtime

1. Edit the originals in `app/` and check the include and exclude rules in `syncShellRuntimeSources`.
2. [Rebuild the template](/developer/shell-sync), install the updated builder and run a fresh export.
3. Keep host-only services out of shell dependencies. Use `SafeNotificationChannels` so a channel creation failure cannot crash a foreground service.

### Verify clipboard writes on Android

Use the same page in preview and a fresh standalone APK on both system WebView and Gecko. Test an immediate copy, a `writeText()` call about six seconds after a tap, and a `ClipboardItem` that supplies `text/plain` asynchronously. Use different multiline text each time and paste it into another app, even when the page reports success.

When the project enables the native bridge, clipboard capability and web compatibility, `ClipboardCompat` tries the browser first. If the browser denies a write or lacks the API, a visible top-level page can use Android to write text once within ten seconds of a trusted interaction. Backgrounding the page cancels that opportunity. Gecko also checks the session and project origin. This rule grants no read access. Run `./gradlew :app:testStandardDebugUnitTest --tests '*ClipboardCompatTest'` to check the settings and scripts. The script tests require Node.js.

## Add a host-only feature (editor, market, tooling)

1. Keep implementation under host-only packages (`core/apkbuilder`, host screens, sample/market, `core/host`, …).
2. Do not pull host-only deps into `shell/build.gradle.kts`.

## Touch APK export or incremental rebuild

1. Prefer `ApkBuildCache` / content hashes over timestamps.
2. Encrypted builds stay full rebuild.
3. Do not use signed outputs as templates.
4. If template bytes change, ensure cache keys invalidate correctly.

## Change notifications / engines / network hardening

1. Keep one Smart Notifications setting. Trace `unifyNotifications` and `SmartNotificationExport` into the Android receiver and desktop launcher. Distinguish foreground delivery, opt-in background tasks and process exit.
2. Do not add OEM push SDKs by default.
3. FGS channel-create paths must tolerate OEM/channel failures.

## Plugin Market and APK export

1. Follow the [submission rules](https://github.com/shiaho777/web-to-app/blob/main/modules/README.md). Add `plugin.json` and `plugin.html` under `modules/` and update `registry.json`. Run `python3 scripts/modules/validate_modules.py` from the repository root.
2. Enable plugins in a test project and select just this plugin. Test a matching URL and an excluded URL. Check an empty selection separately from switching plugins off. See [project plugin settings](/guide/app-actions/edit-common-config/extension-modules).
3. For runtime changes, trace `PluginStore.effectiveIds`, `PluginExport.kt` and `ShellModeManager.kt`. Rebuild the affected runtime and install a fresh standalone APK to compare it with preview.

## Local server runtime / download path

1. Allocate ports through `PortManager` with the configured conflict policy; implement real stop handlers.
2. Wire fork+exec processes into `LocalDnsBridgeProxy` when they need host DNS/proxy env.
3. Use `ArtifactDownload.fetch` with `NetworkModule.downloadClient` for large GET downloads. Pass a stable destination, a size limit, a SHA-256 digest and the expected size when available. For Android dependencies, keep the consent prompt, pause controls and slow-source handling in `DependencyDownloadEngine`.

### Recover interrupted downloads

- Supply ordered URLs for the same artifact. GeckoView uses Mozilla Maven and the origin published in [Mozilla’s repository configuration](https://maven.mozilla.org/config.js). When upgrading, check the size and SHA-256 of each ABI against the corresponding Maven AAR and its `.sha256` file. Update the pins with the version.
- Keep partial files outside export staging directories. A pinned SHA-256 allows reuse across hosts. Without a pin, resume only on the same URL with a strong ETag and `If-Range`. Length and format checks alone cannot establish authenticity.
- The downloader checks the start, end and total of each range, truncates on a full response and replaces the destination after verification. For web content keep cookies and request headers scoped to their origins. Preserve browser responses for POST downloads.
- Run `ArtifactDownloadTest`, `DownloadFallbackPolicyTest`, `UpdateRoutesTest`, `TemplateDownloaderTest` and `WebDownloadTransferTest`. To exercise a universal export, set `WTA_GECKO_FIXTURES` to a writable directory containing the four pinned AARs named `<abi>.aar` and run `GeckoExportTest`. It simulates an interrupted download of each archive, resumes on the other host and checks APK and AAB contents.

## Verify Android web downloads

Prefer saving the response the browser already received. Gecko supplies a stream through `onExternalResponse`. On system WebView providers supporting `DOWNLOAD_HANDLER`, the browser writes to a staging file before publication at the project destination. The shell still supports API 23, so probe the provider through the existing AndroidX WebKit integration to avoid raising the floor to API 24.

Older WebView download callbacks omit the request body. With JavaScript enabled, `FormDownloads` handles same-origin POST forms with a download indicator and temporary hidden forms removed immediately after submission. Keep cookies, duplicate fields and encoding in the browser. Leave cross-origin forms, passwords, file uploads and ordinary unmarked forms to browser navigation. Never replay a POST from a download callback or put form contents into logs or download URLs.

Install the standard debug host and its AndroidTest APK on a disposable emulator and grant notification permission. Run `python3 scripts/device/browser_downloads.py SERIAL system`, then replace `system` with `gecko`. Gecko exports require the ARM64 and x86_64 runtime packs. The test builds and installs standalone APKs and checks single-site public downloads, the multi-site system save dialog, request counts and file bytes in both preview and export. The fixture uses local port 18215.

## Node.js / Go export

1. **Node.js:** ensure `injectNodeJsNativeLibs` embeds `libnode_bridge.so` + `libnode.so` (16KB-aligned via `ElfAligner16k`) + `libc++_shared.so`. Node binary resolution prefers `nativeLibraryDir`, falls back to download cache.
2. **Go:** ensure `injectGoExecLoaderNativeLib` embeds `libgo_exec_loader.so`.
3. `NodeService` runs in a dedicated `:nodejs` OS process so V8 lifecycle is isolated from the host.

## Export a Godot web game

Prepare a test copy of a compatible single-threaded Godot Web export with PWA disabled. Use Python 3.9 or later.

```bash
python3 scripts/prepare_godot_wasm.py /path/to/godot-export /path/to/prepared-export
```

Import the prepared directory as a frontend app. The script preserves the source project, gives the WASM file a content-based name so the browser can cache that version, and passes the network response to the streaming compiler. For a custom entry name, pass `--entry` with the file name without its extension.

## Export a native Godot Android APK

Use a Godot 4.7.0 or 4.7.1 project with GDScript. Export the Web build to a directory. Then use the same project's Android export preset to write `game.android.pck` to that directory. The commands below assume presets named `Web` and `Android`.

```bash
godot --headless --path /path/to/project --export-release Web /path/to/web-export/index.html
godot --headless --path /path/to/project --export-pack Android /path/to/web-export/game.android.pck
```

Import the directory as a frontend app. Select **Native Godot** under **APK Runtime** when building the APK. The first build downloads and verifies the official Godot Android runtime. The APK embeds the Android project pack and launches the native engine. This experiment supports ARM64 devices on Android 7.0 or later, with GDScript and Godot resources in the project pack. Disable resource encryption, activation codes, and SAEP for the build.

Select **System WebView** for the same imported project to build the Web version for comparison.

## Play fullscreen native video from a packaged page

Use System WebView with JavaScript enabled, and export an unencrypted HTML or frontend app in local HTTP mode. Place `wta-native-video.json` at the project root and map video IDs to relative MP4 paths within the package.

```json
{"trailer":"media/trailer.mp4"}
```

Call `window.WebToAppNativeVideo.postMessage('trailer')` from a play button in the main document. The page can use HTML `<video>` when the bridge is unavailable. Its `onmessage` handler receives JSON events. The `playing` event marks the first rendered frame, `completed` marks the end, and `closed` marks dismissal. Playback failures emit `error`, undeclared IDs emit `unavailable`, and overlapping requests emit `busy`. The final event includes decoder name, frame count and dropped frames when reported by Android, plus the decoder's hardware acceleration flag where available on Android 10 and later.

### Play inline

On Android 7.0 and later, reserve a fixed rectangular area fully inside the viewport of the main page. Put the playback controls outside the rectangle. Send `showInline` with coordinates in CSS pixels and Android creates a native video surface in that area. Send the same coordinate fields with `resizeInline` when the layout changes.

```js
const slot = document.querySelector('#video-slot')
const { x, y, width, height } = slot.getBoundingClientRect()
window.WebToAppNativeVideo?.postMessage(JSON.stringify({
  action: 'showInline', id: 'trailer', muted: false,
  x, y, width, height, viewportWidth: innerWidth, viewportHeight: innerHeight
}))
```

Send `pauseInline`, `resumeInline`, or `closeInline` to control playback. The session closes when the page changes or the app goes into the background. An out-of-bounds rectangle returns `invalid`, and the page can continue with `<video>`.

## Render batches of thumbnails from a packaged PDF

Use System WebView with JavaScript enabled and export an unencrypted HTML or frontend app in local HTTP mode. Declare each packaged PDF in `wta-native-pdf.json` at the project root, for example `{"guide":"docs/guide.pdf"}`. The main document can send requests to `window.WebToAppNativePdf`.

```js
window.WebToAppNativePdf?.postMessage(JSON.stringify({
  id: 1, document: "guide", pages: [0, 1, 2], edge: 360
}))
```

A batch accepts up to 16 zero-based pages, a thumbnail long edge of 96 to 480 pixels, and a PDF up to 64 MiB. The message handler receives PNG bytes after an eight-byte header containing the request ID and page number as little-endian 32-bit integers. JSON events report `completed`, `invalid`, `unavailable`, `busy`, `error`, or `cancelled`. Send `{"id":1,"cancel":true}` to cancel a batch. The page can keep using PDF.js when the bridge is unavailable.

## Prerender a same-origin HTTPS route

Export a web app using System WebView. A main document on the start URL's HTTPS origin can request prerendering for one likely read-only route.

```js
const next = document.querySelector('a[href="/articles/next"]')
const bridge = window.WebToAppPrerender
let requested = false
if (bridge && next) {
  bridge.addEventListener('message', ({ data }) => {
    const { event } = JSON.parse(data)
    if (event === 'requested') requested = true
    if (['failed', 'unsupported', 'cancelled'].includes(event)) requested = false
    if (event === 'navigateNormally') location.assign(next.href)
  })
  next.addEventListener('click', (click) => {
    if (!requested || !click.isTrusted || click.defaultPrevented ||
        click.altKey || click.ctrlKey || click.metaKey || click.shiftKey) return
    click.preventDefault()
    bridge.postMessage(`navigate ${next.href}`)
  })
  bridge.postMessage(next.href)
}
```

After receiving `requested`, send `navigate <URL>` when the user taps the link. System WebView initiates the navigation and attempts to activate the candidate. On `navigateNormally`, the page can continue with a regular navigation. The bridge is unavailable when tapped links are configured to open in an external browser. Each WebView keeps one candidate at a time. Send `cancel` to cancel it. Activation depends on the device's `PRERENDER_WITH_URL` capability. Check `PerformanceNavigationTiming.activationStart` in the destination document to confirm activation.

## Verify commands

Without release credentials, add `-PallowDebugSignedRelease=true` to the standard Gradle commands below for local testing. Keep debug-signed builds local.

```bash
./gradlew :shell:assembleRelease :app:syncShellTemplateApk --no-configuration-cache
./gradlew :app:compileStandardDebugKotlin -x syncCloneHostDex --no-configuration-cache
./gradlew :app:checkConfigFieldDrift --no-configuration-cache
python3 scripts/check_config_field_drift.py
./gradlew --no-configuration-cache -PskipShellTemplateSync=true -Pfdroid=true \
  :app:compileStandardReleaseKotlin :shell:compileReleaseKotlin \
  :app:processStandardReleaseManifest :shell:processReleaseManifest
```

Use these when you change shell membership, export packaging, or config fields. Verify interface changes on an emulator as well.

Focused tests often worth running after nearby edits: `ApkBuildCacheTest`, `AdBlockerHostRuntimeTest`, `AdBlockExportWiringTest`, `PortManagerTest`, `BuildInputPreflightTest`, `GoBuildEnvironmentTest`, `RuntimePermissionSyncTest`.
