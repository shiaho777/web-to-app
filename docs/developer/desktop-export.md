# Desktop export pipeline

The Android builder assembles Windows, macOS and Linux archives on the phone. Users need no repository, cloud build job or Rust installation. Maintainers compile the reusable launcher separately. To change a feature, first identify which part of the archive implements it.

## Trace an export

Kotlin filenames below are in [core/desktopbuilder](https://github.com/shiaho777/web-to-app/tree/main/app/src/main/java/com/webtoapp/core/desktopbuilder) unless stated otherwise.

| Step | Where to look | What to preserve |
| --- | --- | --- |
| Eligibility | `AppType.supportsDesktop`, `WebAppSummary.supportsDesktop`, `WebApp.supportsDesktop`, `DesktopProject.problem()` | Distinguish a supported type, a configured project and a valid input. Keep a useful error when a required file or setting is missing |
| Build screen | `ui/screens/DesktopBuildScreen.kt`, `DesktopOptions.kt` | Separate saved project settings from session inputs such as target dependencies. Check the signer ABI and required packs before export |
| Resolve settings | `DesktopProject.kt` | Normalize existing projects and compute effective values once. Trace `config()`, `pageSettings()` and network settings to the receiving code |
| Acquire components | `DesktopExporter.kt`, `DesktopTemplates.kt`, `TemplateDownloader.kt` | Resolve the target, optional server or game engine and optional browser independently. Show progress and propagate cancellation |
| Assemble | `DesktopBuilder.writeProject`, `DesktopContent`, `DesktopWebAssets`, `DesktopFeatures` | Include the entry, local assets, feature scripts and applicable packs. Route protected content through `DesktopProtection` |
| Finalize | `DesktopBuilder.export`, `MacOsSigner`, `WindowsIcon` | Finish writing the bundle before signing or archiving. Atomically promote the completed archive. `DesktopExporter` imports it into the managed file library and removes temporary files |
| Launch | [desktop-shell/src/main.rs](https://github.com/shiaho777/web-to-app/blob/main/desktop-shell/src/main.rs) | Read via `access::read`, deserialize `Project`, validate the schema and identity, then follow the selected runtime and platform code |

For an ordinary export, inspect `runtime/config.json` inside the extracted folder. On macOS start at `Contents/Resources/runtime/` inside the app. Use a disposable project with no secrets. For protected exports, follow the access flow and keep protected data out of diagnostics.

## Separate three kinds of build state

- **Project settings** flow through `editDraft`. Other editing surfaces should read the same saved value.
- **Export session** state in `DesktopBuildSession` includes the selected target, a dependency archive per target and current inputs. Invalidate stale results on changes so the share action uses the correct archive.
- **Local project preferences** have their own lifetime. For example, the builder remembers a saved project's Google client ID in per-project preferences. The client secret stays in the current inputs on the builder but goes into the exported configuration for sign-in. Assume recipients can read client data and keep server credentials out.

![Review settings shared by all platforms](../guide/screenshots/desktop-project.jpg)
![Check the target and engine before export](../guide/screenshots/desktop-details.jpg)

## Match the project to a runtime

- **Web, HTML and frontend** projects supply a URL or a local entry. Image, video, gallery and multi-site projects generate desktop content. Follow `DesktopContent.kt` and the [packaged scripts](https://github.com/shiaho777/web-to-app/tree/main/app/src/main/assets/desktop). Desktop splash media accepts images and video. Lottie requires a different selection.
- **Server projects** use `DesktopServer`, `DesktopDependencies` and `server.rs`. Node.js, Python, PHP and Go use platform packs. WordPress uses PHP. Resolve target packages before distribution. Prefer compatible binaries, then supported source recipes in `DesktopNativeExtensions` and `DesktopCompiler`. Check OS, architecture and runtime ABI. An arbitrary build script or Android native library cannot be assumed portable.
- **Godot** is a frontend project with a separate engine path. Follow `DesktopGodot` and `game.rs` for the compatible PCK and engine. Browser scripts do not implement game controls.
- **Browser choice** is separate from the server. Gecko can travel with a server pack. For a system-engine export, `macNetworkRuntime()` may also request the compatibility browser for macOS 11–13 when a feature needs project proxy routing. Check `bundlesBrowser()`, `web_transport::public_proxy()` and `mac_network.rs` together.

| Target | Format and default web engine | Platform-specific checks |
| --- | --- | --- |
| Windows x64 | ZIP, WebView2 | Extract the whole folder. Keep the EXE, runtime and any loader DLLs together. The EXE has no Authenticode signature |
| macOS ARM64 | ZIP containing an Apple silicon app, WKWebView | Export on an arm64-v8a Android device. The phone applies an ad hoc signature after assembly. Developer ID signing and notarization are separate distribution steps |
| Linux x64 | tar.gz, WebKitGTK | Preserve the executable bit. Check compatible glibc, GTK 3 and WebKitGTK 4.1 on the destination |

## Decide what to rebuild

| Change | Artifact to update |
| --- | --- |
| Host UI, Kotlin mapping, files under `app/src/main/assets/desktop/` including `gecko/` | Update the builder and export again. Check whether the current launcher understands the data |
| Behavior compiled into `desktop-shell/src/`, including embedded JS, HTML and platform helpers | Rebuild the affected native launcher. A launcher release needs a complete three-target manifest and matching archives |
| Android macOS signing library under `desktop-shell/signer/` | Follow the Android signer build for the relevant distribution, including the [F-Droid source build](/developer/fdroid). Re-export on ARM64 |
| Packaged language runtimes, Gecko binaries, SDKs or LLVM | Regenerate the affected pack and related metadata, preserve licenses and bind SDKs to matching runtime versions |
| Shared Android runtime or APK template | Follow [shell sync](/developer/shell-sync). Review desktop behavior separately if the feature is shared |

For example, changing the exported palette involves `DesktopProject.pageSettings()`, `DesktopFeatures.install()` and `appearance.js`. Changing the native file chooser involves `downloads.rs`. An updated builder cannot replace Rust code inside an already distributed archive.

## Keep old builders working

The [bundled manifest](https://github.com/shiaho777/web-to-app/blob/main/app/src/main/assets/desktop/templates.json) determines what a particular builder downloads. Use its three independent fields.

- `schema` must agree with `DesktopProject.SCHEMA` and the reader in `main.rs`. Preserve old defaults for optional fields. Coordinate incompatible changes across producer, consumer and manifest.
- `release` identifies launcher archives. `runtimeRelease` selects runtime and toolchain assets and defaults to `release` when absent. A launcher-only publication can reuse the previous runtime collection.
- Check per-target sizes, compressed and expanded hashes where provided, and engine metadata. The same content checks apply on direct and mirror routes. Preserve cancellation, partial-file cleanup and cache validation.

For an authorized publication, follow the [maintainer recipes](https://github.com/shiaho777/web-to-app/blob/main/scripts/desktop/README.md). Publish reusable artifacts, matching sources, notices and checksums to the [public template repository](https://github.com/shiaho777/webtoapp-desktop-templates). Keep project files, credentials and signed user applications private. Verify downloads without credentials before updating the builder manifest. Give changed bytes a new release tag so older builders can still fetch their pinned files.

## Locate a failure

| Symptom | First comparison |
| --- | --- |
| Desktop tab missing | Type eligibility versus saved project configuration |
| Unexpected download size | Target, server, browser fallback and already verified cache entries |
| Setting saved but ignored | Effective Kotlin value, serialized field, injected script or Rust reader, then engine and OS |
| Works on one computer | Architecture, full extraction, system libraries and native integration |
| Fix absent after upgrade | Installed builder, pinned launcher and whether the project was exported again |

`DesktopProjectTest` and `TemplateDownloaderTest` cover parts of the Kotlin path. Record actual target execution separately, including OS, architecture, engine, project type and launcher release. See [development standards](/developer/standards).
