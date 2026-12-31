# AGENTS.md

Instructions for coding agents working in this repository. Use `gh` for GitHub operations. The Android host builds for Android, Windows, macOS and Linux. Keep the two language versions of developer guidance in sync.

[Architecture](docs/developer/architecture.md) · [Standards](docs/developer/standards.md) · [Desktop export](docs/developer/desktop-export.md) · [Contributing](.github/CONTRIBUTING.md)

中文开发入口：[四平台架构](docs/zh/developer/architecture.md) · [开发规范](docs/zh/developer/standards.md) · [桌面导出](docs/zh/developer/desktop-export.md) · [贡献流程](.github/CONTRIBUTING.md#贡献-webtoapp中文)

## Start with the affected outputs / 先确定受影响的产物

- Trace shared features from the saved project to each applicable consumer. Include preview, launcher APK, standalone APK, Windows x64, macOS ARM64 and Linux x64. Check system engines and Gecko separately where the implementation differs. Keep host-only preferences in the builder.
- 通用功能从项目保存值追到实际使用处。逐项判断预览、轻入口 APK、独立 APK、Windows x64、macOS ARM64 和 Linux x64 是否受影响。系统内核和 Gecko 有独立实现时分别处理。宿主偏好留在构建器。
- Preserve the user's request about testing and delivery. When validation is paused, document what remains unverified. Keep evidence for compilation, archive integrity, emulator use, physical devices and target OS execution separate.
- 遵守用户对测试和交付范围的要求。暂停测试时说明尚未验证的部分。分别记录编译、归档完整性、模拟器、真机和目标系统运行结果。
- Keep implementation in the owning module. Avoid explanatory source comments. Record design decisions in documentation or the PR. Update paired developer pages, navigation and relevant contribution instructions together.
- 在负责该行为的模块中实现功能。源码不写解释性注释，设计决策写进文档或 PR。同步维护中英文开发页面、导航及相关贡献说明。

## Facing a problem / 解决问题

先研究能直接解决问题的机制。平台现有 API 无法直接满足需求时，检查底层行为和可行的实现，再根据证据判断成本与效果。定位到根因，避免用吞掉异常、隐藏控件或未经证实的回退掩盖问题。

Do not start by looking for a way around the problem. Start by looking for the best direct solution.

Treat it as a frontal problem when technical work can meet it head-on. If a real technique, or a real breakthrough, can produce the correct behavior, try that and verify it. A failure written on the door is not a reason to stop before the mechanism has been checked.

Then judge, from the evidence, whether the problem is worth solving and worth the effort. Do not invent a fantasy fix, and do not spend that effort on something that is not actually broken or not ours to fix. Trying hard and declining the work are both decisions. Make the one the evidence supports.

## Code style

- Do what you believe is right. Make the change complete and correct, not the smallest possible diff. If a fix calls for refactoring, renaming, or touching multiple files, do it.
- Fix root causes, not symptoms. Do not paper over a defect with catch-and-swallow, degraded fallbacks, or UI workarounds that leave the underlying behavior broken. Trace the failure to where it originates and repair it there — even when that is harder.
- Match the patterns and conventions already in the surrounding code.
- **No comments in code.** Do not add line, block, KDoc, Javadoc, XML, or other explanatory comments to source files. Clear names and small functions carry the intent; put the reasoning in the commit message, PR description, or documentation. This applies to every source language. Machine-readable directives that a tool requires (a userscript metadata block, a shebang, a compiler pragma) are not explanatory comments and stay. Existing comments are legacy debt: remove them when you touch the file; do not add new ones.
- Do not add copyright or license headers unless asked.

## Project layout

| Path | Role |
|------|------|
| `app/` | Full builder host: editor UI, export pipeline, runtimes, preview. |
| `app/src/main/java/com/webtoapp/core/desktopbuilder/` | Android-side desktop configuration, dependencies, template cache, archive assembly and signing. |
| `app/src/main/assets/desktop/` | Pinned manifest, injected page scripts, Gecko integration and dependency helpers. |
| `desktop-shell/src/` | Rust/Tauri launcher, native OS integration and embedded resources. |
| `desktop-shell/signer/` | Android native library used to sign macOS bundles on the phone. |
| `scripts/desktop/` | [Maintainer guide](scripts/desktop/README.md), launchers, runtime and compiler packs, target-specific verification tools. |
| `shell/` | Android runtime template. Built to `app/src/main/assets/template/webview_shell.apk` via `:shell:assembleRelease` + `:app:syncShellTemplateApk`. |
| `app/clone-host/` | Host-side APK clone / identity reshape support library. Its DEX asset generation (`syncCloneHostDex`) is deliberately disabled (`enabled = false`, AV false-positive mitigation, e0d2d4d6) — `AppCloner` runs fail-soft without the asset. |
| `modules/` | Module Market catalog (`registry.json` + per-module folders). |
| `sample-bundles/` | Heavy sample dependency packs (`python-*-shared.zip` + sha256-pinned `manifest.json`) fetched on demand by `SampleSharedPackManager` — deliberately NOT in `app/assets` (saves ~30MB raw / ~7MB compressed from the host APK). Regenerate via `scripts/build_sample_bundles.py`. |
| `docs/` | VitePress documentation site (guide / developer / extensions, EN + ZH), published to https://shiaho777.github.io/web-to-app/ by `.github/workflows/docs-deploy.yml`. Site URL paths map 1:1 to files under `docs/` (`/zh/...` → `docs/zh/...`). |
| `scripts/` | [Build tools](scripts/README.md), UI audits (`ui/`), Module Market checks (`modules/`) and device tests (`device/`). |

Runtime Kotlin is authored under `app/` and synced into `shell` by `syncShellRuntimeSources`. Edit the `app/` source once; do not permanently fork copies under shell.

User-facing product docs: `README.md`, `.github/docs/README_CN.md`, `.github/CONTRIBUTING.md`, `modules/README.md`. The published documentation site is https://shiaho777.github.io/web-to-app/ (source: `docs/`, deployed by `.github/workflows/docs-deploy.yml`).

## How the main pieces connect / 项目与产物

```text
Compose → WebAppRepository ↔ Room → saved WebApp
  ├─ Preview → host activities
  ├─ EntryBuilder → launcher APK → installed WebToApp
  ├─ ApkBuilder → ApkConfigJsonFactory → webview_shell.apk → ShellModeManager
  └─ DesktopProject → DesktopExporter → DesktopTemplates → DesktopBuilder
       → archive with project data + target launcher + optional runtime packs
       → desktop-shell/src/main.rs → system webview, Gecko or Godot
```

The launcher APK opens the saved project through the installed host. Standalone Android and desktop apps carry a snapshot. A new builder or template release does not update an existing export.

轻入口 APK 调用已安装的宿主打开保存的项目。独立 APK 和电脑端应用使用构建时的副本。构建器或模板升级后，已有独立应用需要重新导出。

### Desktop change rules / 桌面开发约定

1. **Eligibility.** Follow `HomeProjectCard` → `BuildApkScreen` → `BuildModeRow` → `DesktopBuildScreen`. Keep `AppType.supportsDesktop`, `WebAppSummary.supportsDesktop`, `WebApp.supportsDesktop`, `DesktopProject.problem()` and the actual packaging path aligned. A visible tab alone does not establish support.
   **入口。** 项目类型决定菜单名称，项目配置决定是否提供桌面选项，构建前还要检查输入和目标能力。新增类型时同步处理列表摘要、完整项目、入口、校验、打包与目标运行时。
2. **Mapping.** Check saved values, old defaults, disabled states and temporary build inputs. Follow `DesktopProject.config()` and `pageSettings()` through `DesktopBuilder.writeProject` to scripts, Rust and Gecko consumers. Never pass a phone file grant as a desktop directory. Keep bridge origins and capability checks intact.
   **映射。** 区分项目保存值和单次构建输入，保留旧值与关闭状态。沿桌面配置、内容组装追到脚本、Rust 和 Gecko 的具体读取方。手机目录授权不能带到电脑。保留网页来源和能力校验。
3. **Build boundary.** Changes to injected assets require a new builder and export. Changes compiled into the launcher require rebuilding the affected targets. Changes to the Android macOS signer follow the Android library build. Rebuild the Android shell for shared Android runtime changes. Check both paths for a shared setting.
   **重建范围。** 改注入脚本要更新构建器并重新导出。改启动器内嵌代码要重建对应目标。改手机端 macOS 签名库走 Android 原生库构建。改 Android 共享运行时重建 Shell。通用设置同时追踪两条导出路径。
4. **Runtime packs.** Resolve server or game runtime, browser and native dependencies separately. Reuse compatible binaries before local compilation. Keep SDK ABI, target OS and phone compiler architecture distinct. Preserve cancellation and integrity checks across cache and mirror paths.
   **运行包。** 分开解析服务端或游戏运行包、浏览器和原生依赖。优先匹配预编译文件，再在手机上编译支持的依赖。区分目标系统、SDK ABI 和手机编译器架构。缓存和镜像路径都要支持取消与完整性校验。
5. **Compatibility.** Read [templates.json](app/src/main/assets/desktop/templates.json). Align `schema` with `DesktopProject.SCHEMA` and the Rust reader. Resolve launchers via `release`, engines and toolchains via `runtimeRelease` with the documented fallback. Preserve previous tags and existing builders. Never embed the full pack collection in the APK.
   **兼容性。** 以构建器内置清单为准，格式版本必须与 Kotlin 和 Rust 一致。启动器读 `release`，运行包与工具链读 `runtimeRelease`，缺省时沿用前者。保留旧标签和旧版下载能力，按需获取组件。
6. **Publication.** Only publish with authorization. Use the [template repository](https://github.com/shiaho777/webtoapp-desktop-templates) for generic launchers, corresponding sources, notices, checksums and reusable packs. Verify public downloads and the tagged mirror before changing builder pins. Keep credentials, user projects, private validation artifacts and local paths out. The single standard APK release rule applies to the main repository.
   **发布。** 仅在获得授权后发布。通用模板、配套源码、许可声明、校验信息和通用运行包放到独立模板仓库。先核对公开下载和标签镜像，再更新构建器清单。不得包含凭据、用户项目、私有验证产物或本机路径。主仓库发行版仍然只上传签名标准版 APK。

## i18n / 国际化

宿主界面文案统一使用 `core/i18n/` 下的 `Strings` 和分拆对象，覆盖中、英、阿、葡、西、法、德、俄、日、韩十种语言。`when (Strings.lang)` 不写 `else`，不用 Android 字符串资源承载本地化文案。Shell 的精简文案按引用生成，勿直接编辑生成文件。注入桌面页面的文案沿配置传递，确认启动器实际使用了该值。

- Host UI strings live under `app/src/main/java/com/webtoapp/core/i18n/` (facade `object Strings` in `Strings.kt`, delegating to `StringsA` … `StringsE`, one file per split object).
- **All** user-visible strings must be inline `when (Strings.lang)` blocks covering all 10 languages: Chinese, English, Arabic, Portuguese, Spanish, French, German, Russian, Japanese, Korean. `when(lang)` blocks may never use `else ->` — `AppStringsResourceConsistencyTest` and `StringsKtTranslationParityTest` enforce this.
- **Never** load user-visible text via `context.getString(R.string.*)` / `stringResource(R.string.*)`. `res/values/strings.xml` holds only `translatable="false"` resources (e.g. `app_name`) and no locale `values-*/` directories exist, so a localized resource string could never cover the 10 languages and would silently fall back to the default `values/` (Chinese). Use `Strings.xxx` (or `Strings.funName(arg)` for parameterised strings — see `linuxEnvInstalledToast(name)` for the pattern). Tests gate this: `kotlin source never references R string for user-visible text`, plus `values strings xml only holds non-localised resources` and `no locale values dirs or grouped app strings files exist` which block resurrecting resource-based strings.
- `R.string` is reserved for `translatable="false"` non-localised resources only (e.g. `app_name`).
- Prefer adding properties on the existing split objects (`StringsA` … `StringsE`, one object per file); match surrounding style.
- **Shell gets generated string subsets, not the synced files.** `syncShellRuntimeSources` excludes `core/i18n/Strings*.kt`; `generateShellStrings` (→ `scripts/generate_shell_strings.py`) scans the synced runtime sources for `Strings.x` / `StringsX.y` references (aliases `val S = Strings` handled) and emits reduced `Strings.kt` / `StringsA-E.kt` under `shell/build/generated/shellStrings` carrying only referenced members plus the facade infrastructure — editor-only strings never reach the shell template or generated APKs (~0.75 MB compressed saved per APK). Missing references fail the shell compile loudly; nothing fails silently. Author strings in `app/` exactly as before — no extra step needed.

## Android and packaging constraints / Android 打包约束

宿主、轻入口和独立 APK 具有不同职责。宿主与独立 APK 分别维护最低和目标 API。共享运行时在 `app/` 修改，由 Shell 选取源文件。保留签名、R8、JNI、原生库对齐和权限策略。不要把宿主工具、下载的桌面运行包或第二个 APK 模板放入 Shell。Android 产物的详细限制见下文及[导出管线](docs/zh/developer/export-pipeline.md)。

- Generated apps ship `minSdk` 23 / `targetSdk` 35 (the shell template). `ApkExportConfig.targetSdk` can pin another target (whitelist chips; process-exec types stay 28) and the AAB path forces `DEFAULT_PLAY_TARGET_SDK` (36). `ApkExportConfig.minSdk` can raise the floor only (`23..effectiveTargetSdk`); lowering below 23 is rejected because the packed DEX requires API 23. The shell runtime is already adapted to 35 (POST_NOTIFICATIONS gating, FGS types, exact-alarm fallback, `enableEdgeToEdge`) — keep those paths working if the value moves again.
- The host app targets SDK 36 (antivirus reputation) and floors at `minSdk` 24 — Play rejects a bundle below 24, and both the `standard` and `gplay` flavors share that floor, so the sideloaded APK needs Android 7.0 too. The host floor and the generated-app floor (23) are independent: do not let a generated-app `minSdk` change move the host, or vice versa. If the host floor moves, update the builder requirement in `README.md`, `.github/docs/README_CN.md`, and `docs/{,zh/}guide/{getting-started,faq}.md` in the same change — raising 23 → 24 in #1385 (v81) left all of them stale at "Android 6.0 (API 23)". Host-side exec of app-data binaries is SELinux W^X-blocked, so downloaded toolchains (esbuild, via `NativeNodeEngine`) must launch through `HostProcessLauncher` (`core/linux`) — it picks ProcessBuilder where exec is allowed or the memfd static exec bridge (`StaticExecProcess`/`RuntimeExecPolicy`) on W^X hosts, and returns a clear error when neither is available. A raw `Runtime.exec`/`ProcessBuilder` on a downloaded binary fails on the host (#795). The exec bridge is host-only — generated APKs exec nothing, and the bridge classes are excluded from the shell sync.
- Avoid new third-party dependencies unless strongly justified (`app/build.gradle.kts` / `shell/build.gradle.kts`). Prefer platform APIs and existing modules.
- Keep Smart Notifications as one project feature. Resolve sources and background capabilities per platform. Keep FCM out of this path and avoid OEM SDKs by default.
- Foreground services and notification helpers must use `SafeNotificationChannels` (or equivalent fail-soft create). Channel creation failures must not crash FGS startup.
- **One shell template:** `webview_shell.apk` from `:shell` release. Do not introduce a second template APK.
- **Feature stacks (optional deps, #1115):** the grafting machinery remains but no stacks ship today — the AdMob stack was removed (#1605) and the `feature-stacks/` directory no longer exists. `FeatureStacks.enabledFor(config)` gates inclusion (currently returns nothing), `FeatureStackGrafter` appends `classesN.dex` + namespaced `res/` + merges the manifest fragment (`AxmlRebuilder.mergeManifestFragment`) + grafts the stack's `resources.arsc` package (`ArscPackageGrafter`, package-id ≥ 0x80). Stack bundles are read from host assets `stacks/<id>.zip`; disabled stacks cost zero bytes. Rules for new stacks:
  - The runtime contract (interface + gates) is authored under `app/` so it syncs into the shell; the stack implements it and is reached via `Class.forName` + fail-soft fallback.
  - Contract types must be name-pinned in `shell/proguard-rules.pro` (a `-keep` rule on the contract's api package) — shell R8 renames `com.webtoapp.**`, and a renamed interface resolves to the stack's own copy, silently breaking casts.
  - Contract signatures must carry **only framework types or contract-owned types**. Kotlin function types (`() -> Unit` → `kotlin.Function0`) compile to library classes that shell R8 renames — the interface method then desugars to a renamed parameter type and the stack impl hits `AbstractMethodError`. Use a `fun interface` inside the kept api package instead.
  - Stacks must be **self-contained**: `stackEmbedGroups` must cover every non-framework dependency the stack's code touches (gms, ump, `org.jetbrains.kotlin`). The template's kotlin-stdlib is an R8-processed subset with renamed classes AND inlined helpers — a stack referencing `kotlin/jvm/internal/Intrinsics` gets NCDFE/NoSuchMethodError at runtime. Do NOT "fix" it with `-keepnames` in shell (names-only doesn't restore inlined methods, and a kept-name partial copy shadows the stack's complete one).
  - `mergeManifestFragment` writes attributes sorted by attribute **resource id** — PackageParser's TypedArray lookup requires ascending ids and rejects install (`INSTALL_PARSE_FAILED_MANIFEST_MALFORMED: <activity> does not specify android:name`) even though aapt2 parses the disorder fine.
  - Stack ids/registry live in `FeatureStacks`; bundle sha256 feeds the incremental `manifestFingerprint`.
- Export incremental rebuild lives in `app/.../apkbuilder` (`ApkBuildCache` + `ApkBuilder`):
  - Modes: `FULL` / `CONTENT_OVERLAY` / `REUSE_UNSIGNED`.
  - Template / entry identities must be **content-stable** (no mtime-based keys).
  - Encrypted builds always force a full rebuild.
  - Do not feed signed or renamed APKs back into full `modifyApk` as templates.
- Port coordination: `PortManager` + `PortConflictMode` (`REASSIGN` / `AUTO_KILL` / `ALERT`) with real stop handlers. Local server runtimes must allocate through PortManager and clean up on stop.
- Local server / Linux env DNS: fork+exec runtimes (Node / PHP / Python / Go / WordPress / Linux env) should wire through `LocalDnsBridgeProxy` when they need host DNS/proxy bridging.
- Large runtime downloads use `NetworkModule.downloadClient` (extended timeouts), not the default short-lived client.
- HTML / FRONTEND packaged shells need file-scheme access via `ShellWebViewConfig` (`allowFileAccess` / local-file detection). Do not regress pure file-based HTML loads.
- Node.js export must embed `libnode_bridge.so`, `libnode.so` (16KB-aligned), and `libc++_shared.so` as native libs. Go export must embed `libgo_exec_loader.so`.
- **C++ STL asymmetry (deliberate):** shell builds `c++_static` so the template drops `libc++_shared.so` entirely (all shell natives self-contained); the host keeps `c++_shared` because `injectNodeJsNativeLibs` copies `libc++_shared.so` from the host `nativeLibraryDir` into NODEJS_APP exports. Do not "unify" the two without rerouting that injection source.
- **Shell keeps `com.google.android.material`:** removing the material widgets library from the shell template regressed generated-app launcher icons on Android 16 (rounded source icons rendered as an inner tile over a solid frame; bisected to `7c8bdc2f`, E-good/F-bad/G-good). The shared `app/src/main/res/values/themes.xml` references `Theme.Material3.*` parents and M3 color attrs, which must resolve from the real library at template build time. Do not remove the dep or reintroduce a local compat shim without device-testing generated icons on Android 16.
- **Shell release is obfuscated** (`shell/proguard-rules.pro`): `com.webtoapp.**` members are kept from shrinking but renamed; field names are pinned (`<fields>` keepclassmembers) so un-annotated Gson model fields keep working. JNI-callback classes and manifest components keep explicit name-preserving rules. Template carries no v1 signature (re-signed at export anyway); `apksigner verify` on the raw template fails on that basis alone — verify with `--min-sdk-version 24`.
- **Host release APKs need v1 as well as v2.** `minSdk` 24 makes AGP skip JAR signing, so a release built without `enableV1Signing` carries only the v2 block and no `META-INF/*.SF` or `*.RSA` entry. Android 7+ installs it fine, but installers that read the certificate out of `META-INF` — QQ's, several vendor stores — refuse the package ("该安装包未包含任何证书", `安装失败(-103)`). `app/build.gradle.kts` sets `enableV1Signing = true` on the release config: keep it, and before publishing an asset run `apksigner verify -v --min-sdk-version 21 <apk>` — v1 must report `true`. This is the host APK only; the shell template stays unsigned and generated APKs are signed at export.
- Gradle custom tasks (`syncCloneHostDex`, etc.) must be configuration-cache safe: capture `File`/`Provider` values at configuration time, do not reference `Project`/`android.sdkDirectory` inside task closures.

## Workflow / 工作流程

只在用户要求提交或交付时操作 Git。当前工作区只在本地 `main` 创建提交。纯文档交付按下文直接推送，外部贡献者仍走 PR。代码、构建配置或版本元数据按常规 PR 流程处理。GitHub 操作用 `gh`，Issue、PR 和评审留言用英文，引用时使用完整网址。标准交付在 `check` 通过后压缩合并，核对关联 Issue 已关闭、远端临时分支已清理。尊重用户对本次交付的明确要求，不把单次例外变成默认流程。

- Do not commit secrets, `local.properties`, keystores, or IDE/cache junk.
- Create commits only when the user asks to commit or deliver the work. Create every commit in this repository on the local `main` branch. Do not commit in temporary repositories, separate worktrees, or other local branches. If you cannot commit on `main` here, report the blocker and leave the changes in the original working tree.
- Push, open PRs, or file Issues only when the user asks for delivery or the specific action.
- Use the rebuild rules above for export changes. Rebuild the Android template when its inputs change.
- When changing config fields, run `checkConfigFieldDrift` to catch model ↔ shell config name drift.

### Delivery (Issue + PR + CI)

Deliver to [shiaho777/web-to-app](https://github.com/shiaho777/web-to-app). A PR targets GitHub's `main` branch and uses a remote head branch for review. Publish the intended local `main` commit to that head branch while keeping all local commits on `main`. For documentation-only deliveries, commit on local `main` and push directly to `origin/main`, skipping the Issue and PR. Changes that also include code, build configuration, or version metadata follow the PR process unless the user explicitly requests a direct push. Keep [CONTRIBUTING.md](.github/CONTRIBUTING.md) in sync when this process changes.

**Language (required):** GitHub **Issues and PRs must be written in English** — titles, bodies, labels text you author, and delivery comments on the Issue/PR. Local chat with the user may be Chinese or any language; do not copy that language into Issue/PR text.

**Links the user can open (required):** When you point at an Issue or PR — in chat, in a commit message, or in an Issue/PR body — give the full URL and nothing else glued to it:

- `https://github.com/shiaho777/web-to-app/issues/N`
- `https://github.com/shiaho777/web-to-app/pull/N`

Do not write `1367（已关闭）`, `1367 (closed)`, `#1367 closed`, or `author:1367`. A number plus a status word is not a link. Pasted into the GitHub Issues search box it becomes a qualifier such as `author:1367 (已关闭)`. `author:` must be a username, so GitHub rejects the filter (`Invalid value … for author`) and the issues list fails to load. Put status in its own sentence: the link, then "Closed." or "Merged."

Do not tell the user to find a finished delivery with `is:issue state:open`. That filter hides closed Issues and merged PRs. To look one up, use the URL above, or a search of the number alone (`1376`) with no `author:` and no `state:open`.

For PR delivery, run the Issue → local `main` commit → remote head branch → PR → CI → merge loop end-to-end:

1. Watch the required `check` job in "Android CI Build" until it finishes. `package-apks` skips on PRs; do not wait on it.
2. If `check` fails, commit the fix on local `main` and push it to the existing PR head branch.
3. Squash-merge only after `check` is green. Then confirm the Issue is closed by the merge and the head branch is deleted.
4. Do not tell the user the delivery is done while the PR is still open, CI is still running or red, or the Issue is still open.

Do not close the Issue yourself before the PR is merged and CI is green.

Name remote PR head branches `type/slug`, using a prefix such as `fix/`, `feat/`, `refactor/`, `docs/`, `perf/`, or `chore/`. Avoid tool or agent namespaces such as `codex/` and `devin/`.

### Reviewing contributor PRs

1. **Judge the proposal on its product value.** Read the PR, its linked issue, and the code on current upstream `main`. Verify what problem still exists, who it affects, whether WebToApp already addresses it, and whether the benefit justifies the ongoing cost and risk. For stale forks, identify the contributor's actual changes before judging the diff.
2. **Take ownership of worthwhile changes.** Work from the latest upstream `main`, resolve conflicts, and fix the root cause. Refactor or reimplement the proposal from scratch if needed. Implementation quality determines how much work remains. If a PR bundles independent proposals, keep the worthwhile work in the original PR and update its description and issue links to match what will ship. Use a closing link only for an issue the final change fully resolves.
3. **Verify the result and preserve credit.** Exercise the behavior affected by the final diff, follow the delivery rules above, and squash-merge through the original PR after `Android CI Build` → `check` passes on its final head. Verify that GitHub credits the original contributor on the squash commit, even if their implementation was fully replaced. Add a `Co-authored-by` trailer at merge when needed.
4. **Discuss proposals that are out of scope, redundant, or too costly for their benefit.** Explain the concrete product reason to the maintainer and leave the PR open pending their decision. If they authorize closing it, leave a short, respectful English comment explaining why.

---

## Android shell template and runtime sync / Android 模板与运行时同步

预览从宿主读取模型，独立 APK 从资源读取配置。通用设置沿模型、映射、JSON、Shell 读取方和实际运行界面逐层检查。新增布尔字段时同步覆盖 `flipAllBooleans()`。画廊和媒体播放器需要分别核对宿主、Shell 与桌面脚本。详见[字段检查](docs/zh/developer/config-drift.md)、[模板同步](docs/zh/developer/shell-sync.md)和[常见开发任务](docs/zh/developer/recipes.md)。

### Android preview and standalone export

| | Host `:app` | Generated APK |
|--|-------------|---------------|
| DEX | All `app/src` classes | Shell sync include−exclude (full runtime set) |
| Config | Editor / in-memory models | Assets JSON via `ShellModeManager` |
| Template | Not used | `app/src/main/assets/template/webview_shell.apk` |

**Preview ≠ export** unless both paths stay valid:

1. Host still has the real implementation.
2. Shell-synced code reads the config field from assets JSON at runtime.
3. The field name in `ApkConfig` JSON matches the `@SerializedName` in `ShellModeManager` (Gson silently drops mismatches).

Most common failure: preview works; exported APK silently skips the feature because a config field name drifted between the export factory and the shell config class.

### Where each concern is edited

| Concern | Path |
|---------|------|
| What enters shell | `shell/build.gradle.kts` → `syncShellRuntimeSources` include/exclude |
| Shell string subset | `:shell:generateShellStrings` → `scripts/generate_shell_strings.py` |
| Shell template build | `:shell:assembleRelease` + `:app:syncShellTemplateApk` |
| Template output | `app/src/main/assets/template/webview_shell.apk` |
| Config → shell JSON | `app/.../apkbuilder/ApkConfigJsonFactory.kt` |
| Shell config types | `app/.../core/shell/ShellModeManager.kt` |
| Runtime WebView config | `app/.../ui/shell/ShellWebViewConfig.kt` |
| Config drift gate | `scripts/check_config_field_drift.py` → `:app:checkConfigFieldDrift` |
| Shell minify policy | `shell/proguard-rules.pro` |

---

## Common change recipes

These are the default approaches for everyday work. Follow the chain end-to-end; stopping at UI or host-only code is how preview and export diverge.

### 1. Add or change a host UI string

1. Add the property in the correct `Strings*` split with all 10 languages.
2. Reference it from Compose/UI the same way neighbors do.

### 2. Add an editor setting that must affect the generated APK

Trace and update **all** of:

1. Model (`WebApp` / nested config) and editor UI binding
2. Export mapping (`ApkBuilder` / `ApkConfig` / `ApkConfigJsonFactory`)
3. Shell config types (`ShellModeManager` / shell config data classes) if runtime reads them
4. Runtime use site in shell-synced code
5. Unit tests for export wiring when flags change
6. **Coverage test update (REQUIRED).** When adding a new Boolean field to
   `WebViewConfig`, you MUST add it to `flipAllBooleans()` in
   `WebViewConfigBooleanCoverageTest.kt`. The test
   `flipAllBooleans covers every declared Boolean field` uses reflection to
   verify that every declared Boolean field is listed — if you forget, CI
   fails with a message naming the missing field. For non-Boolean fields, add
   a spot-check to `key non-Boolean WebViewConfig fields survive the export
   round-trip`. This is the safety net that catches "preview works, export
   broken" before it ships.
7. **Shell UI parity (REQUIRED for per-type player screens).** Gallery / media /
   splash-style app types render through DIFFERENT composables in preview
   (`ui/gallery/`, `ui/media/`) vs generated APKs (`ui/shell/`). A flag that flows
   end-to-end still does nothing if the shell screen never reads it (gallery
   thumbnail bar shipped config + assets correctly and still rendered nothing,
   #781). `ShellUiParityTest.kt` enforces this: every model field read by host
   runtime UI must also be read by shell runtime UI. If you add a field and read
   it in a host player, the test fails naming the field until you port the
   behavior to shell or add an explicit `allow` entry with a reason. When adding
   a new per-type player pair, extend its `pairs` list the same way.

Missing any step usually yields: editor shows the switch, export ignores it, or export embeds config the runtime never reads.

### 3. Change shell runtime behavior used by every generated app

1. Edit the source under `app/` (shared runtime).
2. Confirm the file is included by `syncShellRuntimeSources`.
3. Rebuild shell template if you need to validate packaging.
4. Keep changes surgical; shell ships a thin dependency set and a curated source sync.
5. If you touch FGS / notification channel creation, fail soft via `SafeNotificationChannels`.

### 4. Add a host-only feature (editor, market, tooling)

1. Keep implementation under host-only packages (`core/apkbuilder`, host screens, sample/market, `core/host`, …).
2. Do not pull host-only deps into `shell/build.gradle.kts`.

### 5. Touch APK export or incremental rebuild

1. Prefer `ApkBuildCache` / content hashes over timestamps.
2. Encrypted builds stay full rebuild.
3. Do not use signed outputs as templates.
4. If template bytes change, ensure cache keys invalidate correctly.

### 6. Change notifications / engines / network hardening

1. 智能通知共用一份项目设置。区分前台、用户同意的后台任务与进程退出，保留 Android 通知渠道创建失败时的容错。
   Trace the unified project setting through `unifyNotifications`, `SmartNotificationExport`, Android receivers and the desktop launcher. Keep transport selection internal. Distinguish foreground delivery, opt-in background tasks and delivery after process exit.
2. Do not add OEM push SDKs by default.
3. FGS channel create paths must tolerate OEM/channel failures.

### 7. Module Market / `modules/`

1. Follow `modules/README.md` catalog layout (`registry.json` + module folders).
2. Runtime consumption still goes through the extension/shell paths if it ships inside generated APKs.

### 8. Fix "works in preview, broken after export"

Checklist in order:

1. Did shell config JSON actually contain the field at runtime?
2. Does the field name in `ApkConfig` JSON match the `@SerializedName` in shell config? Run `checkConfigFieldDrift`.
3. Is the runtime use site shell-synced (not host-only)?
4. For adblock: confirm `adBlockEnabled` mapping, host filter rebuild from cached subscriptions, and export rule compile without wiping host state.
5. Rebuild template after sync changes (stale template is a frequent miss).

### 9. Local server runtime / download path

1. Allocate ports through `PortManager` with the configured conflict policy; implement real stop handlers.
2. Wire fork+exec processes into `LocalDnsBridgeProxy` when they need host DNS/proxy env.
3. Use `NetworkModule.downloadClient` for large dependency / engine / runtime downloads.
4. Launch processes through `HostProcessLauncher` (`core/linux`) so W^X hosts (targetSdk ≥ 29) degrade to the user-mode static exec loader instead of crashing.

### 10. Node.js / Go export

1. Node.js: ensure `injectNodeJsNativeLibs` embeds `libnode_bridge.so` + `libnode.so` (16KB-aligned via `ElfAligner16k`) + `libc++_shared.so`. Node binary resolution prefers `nativeLibraryDir`, falls back to download cache.
2. Go: ensure `injectGoExecLoaderNativeLib` embeds `libgo_exec_loader.so`.
3. Go host-side builds never run the multi-process `go build` driver: `GoDirectBuilder` replays `compile`/`asm`/`link` as single-shot processes through `HostProcessLauncher` (user-mode static exec loader on W^X hosts), with a content-keyed persistent package archive cache (#796).
4. `NodeService` runs in a dedicated `:nodejs` OS process so V8 lifecycle is isolated from the host.

### 11. Change a feature that has an Agent tool

The in-app Agent exposes up to 60 tools — 55 base + 2 plan-mode + 3 imagery (imagery only load with an image-capable model; see `ToolRegistryFactory.build()`) — that wrap host service classes. When you change a feature, trace the tool chain:

```text
LLM response (tool_calls)
  → AgentEngine.executeToolCall()
  → PermissionPrompter (write tools ask user; read-only run silently)
  → Tool.execute(args, ctx)
  → Service class (ApkBuilder, AppExporter, PortManager, EngineManager, AdBlocker, …)
  → ToolResult → back to LLM
```

Checklist when touching a feature that an Agent tool wraps:

1. **API signature drift.** If the service class constructor, method signature, or return type changes, update the tool's `execute()` in `app/.../agent/tool/builtin/`. A stale call compiles only if the old overload still exists; otherwise it's a build break.
2. **`parametersSchema` ↔ `execute()` alignment.** The JSON schema advertised to the LLM must match what `execute()` actually reads from `args`. Adding a parameter to the service call without exposing it in the schema means the LLM can never pass it.
3. **`description` accuracy.** The LLM decides *when* and *how* to call a tool solely from `description` + `parametersSchema`. If the feature's behavior changed, update the description text — a misleading description causes silent misuse.
4. **`isReadOnly()` correctness.** `true` → runs without user confirmation; `false` → triggers `PermissionPrompter` dialog. If a tool gains write side-effects, flip it to `false`.
5. **Registration.** New tools must be added to `ToolRegistryFactory.baseTools()` (grouped by domain). Forgotten registration = tool invisible to the LLM.
6. **Removed features.** If a feature is deleted, remove or disable its tool. A tool that calls a dead class crashes at runtime inside the agent loop.
7. **Host-only.** Agent tools live under `core/agent/` and are never shell-synced. Do not add them to `syncShellRuntimeSources`.

Key paths:

| Concern | Path |
|---------|------|
| Tool interface | `app/.../agent/tool/Tool.kt` |
| Tool registry | `app/.../agent/tool/ToolRegistryFactory.kt` |
| Tool context (services access) | `app/.../agent/tool/ToolContext.kt` |
| Built-in tools (by domain) | `app/.../agent/tool/builtin/*.kt` |
| Agent loop / execution | `app/.../agent/engine/AgentEngine.kt` |
| Permission prompt (Channel-based) | `app/.../agent/permission/PermissionPrompter.kt` |
| LLM provider (SSE streaming) | `app/.../agent/llm/OpenAiCompatProvider.kt` |

### 12. Change UI and interaction / 界面与交互

Use Material 3 Expressive across screens, dialogs, nested controls and runtime UI. Follow the hierarchy of [Mochi](https://github.com/feice11/mochi-compose) with existing project components. Prefer native behavior, tonal surfaces, typography and spacing. Avoid gradients, decorative strokes and repeated separators. Keep focus, selection and error indicators visible. Use `WtaCategoryTabs` for categories, `WtaSelectionStrip` for compact modes and `HorizontalFloatingToolbar` for persistent editor actions. Keep the last item reachable. Use `MaterialTheme.motionScheme`, respect reduced motion and avoid duplicate gesture feedback.

全局页面、弹窗、展开后的控件和用户实际看到的运行界面都要考虑。参考 Mochi 的层次处理，优先复用项目组件与 Material 3 Expressive 原生交互。统一表面色，用字级、间距和选中态组织内容。避免渐变、装饰性描边和多余分隔线。保留焦点、选择和错误反馈。分类导航、模式切换和悬浮工具栏使用上面的对应组件，确保末项可操作。动效遵循主题，支持减少动态效果，避免重复触感反馈。

Preserve dynamic and custom Android themes. Desktop scripts receive exported light/dark roles and a mode through `DesktopProject` and `appearance.js`. Check both standalone launcher HTML and injected controls when changing the user-facing palette.

保留 Android 动态取色和自定义主题。桌面脚本读取导出的明暗配色及模式，跟随系统时使用电脑的明暗偏好。调整配色时也要覆盖启动器独立 HTML 页面和注入网页的控件。

#### Editor cards

Use the [component guide](app/src/main/java/com/webtoapp/ui/design/README.md) and [editor walkthrough](docs/developer/editor-ui.md) ([中文](docs/zh/developer/editor-ui.md)). Open the matching implementation in `CreateAppWebViewCards.kt` before changing a card.

| Interaction | Reference | State |
| --- | --- | --- |
| Enable a feature | `FullscreenModeCard` | `WtaSettingCard` → `WtaToggleRow` → `AnimatedVisibility`. Bind the switch to the feature. Use `wtaSettingChildrenVisible(title, enabled)` to reveal searchable children. |
| Expand a panel | `BrowserAdvancedConfigCard` | `WtaSettingCard` → `Column` → `WtaChoiceRow` → `AnimatedVisibility`. Use `rememberWtaSettingExpansion(title)` independently of the feature. |
| Choose an option | PWA offline strategy, `ActivationCodeCard` offline policy | `WtaSegmentedRow` for 2–4 short static options, `WtaSelectableRow` for long or dynamic lists. No `RadioButton`. |
| Show dependent inputs | Proxy MANUAL/PAC controls | `WtaTextField` and `AnimatedVisibility` with `CardExpandTransition` and `CardCollapseTransition`. |
| Manage a list | `AdBlockSubscriptionSelectorDialog` | `Dialog` + `WtaCard` + embedded `TopAppBar`. |

1. **Layout.** Keep the header to icon, title and control. Use full-width rows with group spacing. In tonal layouts `WtaSectionDivider()` supplies spacing. Do not add a line between every row. Rows own their insets. Put other content in a `Column` with horizontal `WtaSpacing.RowHorizontal` and vertical `WtaSpacing.ContentGap` padding. Space controls by `ContentGap` and sections by `SectionGap`. Nested rows retain their own padding.
2. **Groups.** Use primary `labelMedium` for option labels and `bodySmall` for the selected description. Reserve `WtaSection` for sections. Apply the host description rule below to all new helper copy.
3. **Search.** Update `EditorSettingsCatalog.kt` with matching localized titles and paths. Keep `EditorConfigCard` order and visibility aligned with `CreateAppScreen.kt`. Cover nested results in `EditorSettingsSearchTest`. Search and disclosure must never enable a feature or overwrite a value.
4. **Verification.** Build and install on an emulator. Compare row heights and content edges with adjacent cards using `uiautomator dump` and screenshots. Exercise manual expansion and search with the parent switched off. Check hidden descriptions and RTL.

### Host UI descriptions (About → 显示说明文字)

宿主中的辅助文案遵循「显示说明文字」。使用 `ifDescriptionsShown()` 或 `LocalShowDescriptions`，保留标题、当前值、错误、确认操作和必要状态。导出应用不读取宿主的说明文字开关。

The About screen switch `Strings.showDescriptions` stores `ThemeManager.showDescriptions` and is read in Compose as `LocalShowDescriptions`. It hides helper copy. The default is on, so a missed gate still looks fine until the user turns descriptions off.

After every host UI change — editor cards, dialogs, About, home, not only config cards — look at the new prose and decide:

- **Gate it** when it is secondary explanation: a row subtitle, a "what this does" paragraph, a hint under a title. Row subtitles use `subtitle = Strings.xxx.ifDescriptionsShown()`. A block of explanatory text uses `AnimatedVisibility(visible = LocalShowDescriptions.current)` or `if (LocalShowDescriptions.current)`, the same way neighbouring screens already do.
- **Do not gate** titles, the control's current value, errors, confirmation buttons, or status that is the only feedback the user has. `ifDescriptionsShown` exists so important status stays visible.
- **Shell / generated-APK UI does not read this preference.** It is a host display setting. Do not thread it into shell-synced screens.

### 13. Bump the release version / 版本与发行

主项目发布时同步宿主、Shell、F-Droid 元数据、贡献指南两种语言的版本行和 Fastlane 更新记录。中英文发行说明覆盖上个版本以来的改动和同一份贡献者名单。主仓库仅上传签名标准版 APK，核对文件名和远端 SHA-256。桌面启动器与运行包在独立仓库维护，版本独立管理。

A release bump is never a one-line edit. `versionCode` / `versionName` are duplicated across several files, but successive releases updated only `app/build.gradle.kts`: the shell template stayed at `71 / 2.6.9` while the host reached `86 / 2.8.7`, and both CONTRIBUTING language sections stayed on 2.6.9 too. Nothing breaks at runtime — `ApkBuilder` rewrites `versionCode` / `versionName` from `ApkConfig` when it patches the exported manifest — which is exactly why the drift survives unnoticed. Treat it as release metadata that must agree.

Update **all** of these in the same commit:

| File | What changes |
| --- | --- |
| `app/build.gradle.kts` | `versionCode`, `versionName` — the source of truth |
| `shell/build.gradle.kts` | `versionCode`, `versionName` — template metadata |
| `metadata/com.webtoapp.yml` | `Builds[0].versionName`, `versionCode`, `commit`, `CurrentVersion`, `CurrentVersionCode` |
| `.github/CONTRIBUTING.md` | the "This guide targets WebToApp X.Y.Z (`versionCode N`)" line in **both** the English and Chinese sections |
| `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` | new release-notes file |

`ReleaseVersionParityTest` (`app/src/test/java/com/webtoapp/ReleaseVersionParityTest.kt`) checks every entry in the table against `app/build.gradle.kts`. CI's `check` job runs `:app:testStandardDebugUnitTest`, so a partial bump fails before merge; locally run `./gradlew :app:testStandardDebugUnitTest --tests 'com.webtoapp.ReleaseVersionParityTest' --no-configuration-cache`. Those files and the changelog directory are declared as unit-test inputs at the bottom of `app/build.gradle.kts` — without that, an incremental local build reports the test `UP-TO-DATE` after a version-only edit and gives a false green. Never weaken the test, remove those inputs, or add an allowlist entry to get a release commit through.

**Each WebToApp GitHub Release must have exactly one uploaded asset, the signed standard APK.** Do not upload separate checksum files or any other attachments.

Name the APK `web-to-app-<version>.apk` with a lowercase `.apk` extension, for example `web-to-app-3.1.6.apk`. Use that exact filename in both language sections of the release notes and in download links. Verify the uploaded APK against the SHA-256 digest in GitHub's release asset metadata.

Include the same contributor list in the English and Chinese release notes. Check commit authors, `Co-authored-by` trailers, and merged PRs since the previous release tag. Credit each person by GitHub handle and briefly describe their work, including maintainer @shiaho777 when they contributed to the release.

After the bump, rebuild the shell template: `./gradlew :shell:assembleRelease :app:syncShellTemplateApk --no-configuration-cache`. `app/src/main/assets/template/webview_shell.apk` is an untracked local build artifact (do not commit it), but a stale local copy still reports the old version until rebuilt. That rebuild changes the template bytes, so `ApkBuildCache.shellTemplateId` changes and incremental entries invalidate once — expected, not a regression.

---

## Easy-to-miss points

- **First-frame cost counts as a defect.** Whatever a screen constructs during composition is paid before its first frame. `ApkBuilder(context)` opens the keystore and prepares build directories (that is why `BuildApkScreen` constructs it inside `Dispatchers.IO`), `PackageManager.getPackageInfo` is a binder round-trip, and `SharedPreferences` + JSON parsing touch disk. About, Home and File Manager used to build an `ApkBuilder` only to call `installApk` — use `ApkInstaller` for that. Version metadata comes from `AppVersionInfo` (process cache warmed at startup); long host pages belong on `LazyColumn` so off-screen sections never compose; and data a screen needs on entry must load from a page-level `LaunchedEffect`, not from the lazy item that happens to display it.
- **Release version parity.** Bumping only `app/build.gradle.kts` leaves the shell template and CONTRIBUTING pinned to an older `versionCode` / `versionName`; exported APKs still get the right version from `ApkConfig`, so nothing looks broken. Follow recipe 13 — `ReleaseVersionParityTest` fails the build on drift.
- **Keyboard avoidance below API 30 requires the classic window path.** Android 10 and lower have no native IME-inset dispatch: an edge-to-edge window (`decorFitsSystemWindows = false`) is never resized for the keyboard and reports zero IME insets, so no `softInputMode` value helps there. `WindowHelper.applyImmersiveFullscreen` therefore keeps the decor fitting system windows on the RESIZE keyboard path below API 30 (system `SOFT_INPUT_ADJUST_RESIZE` works) and degrades TRANSPARENT/IMAGE status-bar styles to solid colors on that path. Do not re-enable edge-to-edge unconditionally for those devices (#613; #634 flipped only the softInputMode bits and fixed nothing — its Robolectric test passed because it never asserted the layout flags).
- **Shared sources are authored in `app/`.** Editing only a file under `shell/src` is usually wrong; it will be overwritten on sync or diverge from host.
- **Config field names drift.** Editor model, `ApkConfig`, JSON factory, and shell config must stay aligned; Gson silently drops unknown/missing fields. Run `checkConfigFieldDrift`.
- **Shell `targetSdk` 35 is now the baseline** — behavior differences (runtime perms, FGS types, BAL, exact alarms) are already handled in synced code; keep the audit items green when touching shell startup/notifications.
- **Incremental export cache** keys must be content-based; mtime and resigned APKs create false hits/misses.
- **HTML/FRONTEND file access.** Packaged local-file shells must have `allowFileAccess = true` (forced in `buildWebViewBlock` and `ShellWebViewConfig`); do not regress pure file-based HTML loads.
- **Node native libs.** Exported NODEJS_APP needs `libnode_bridge.so` + `libnode.so` + `libc++_shared.so`; missing any causes `loadNode` / `loadJniBridge` failure at runtime.
- **16KB page alignment.** `libnode.so` and other large ELF natives must be 16KB-aligned (`ElfAligner16k`) for Android 15+ devices; `node_bridge.cpp` / `node_launcher.c` enable 16KB app-compat before `dlopen`.
- **Node JNI output bridge.** `NodeJniOutputBridge` is a stable class referenced by native code; keep its `-keep` proguard rule so R8 does not rename `onOutput`.
- **Crashing FGS when notification channel creation fails.** Always use `SafeNotificationChannels` for channel creation.
- **Adblock is wired for preview + export.** Do not wipe host filter state during export; the host AdBlocker serves preview and the compiled rule set ships in the APK.
- **Runtime permissions are feature-driven.** `RuntimePermissionSync` derives the permission list from enabled features; do not revert to a static template.
- **Splash preview media path.** Preview reads splash media from the host filesystem (`splashMediaPath`); export packages it into assets. Do not hardcode `assets/splash_media.*` as the only source.
- **Host player UI ≠ shell player UI.** Preview players (`ui/gallery/`, `ui/media/`) and generated-APK players (`ui/shell/`) are separate composables sharing only the config. Port every visible behavior across (thumbnail bar, background, keep-screen-on, orientation) and let `ShellUiParityTest` verify the flags; config flowing end-to-end is necessary but not sufficient.
- **Port conflict policy.** Local server runtimes must allocate through `PortManager` and clean up on stop; do not bind ports directly.
- **Agent tool ↔ service drift.** When a service class API changes, the corresponding Agent tool in `core/agent/tool/builtin/` must be updated in the same PR. A stale tool either fails to compile or silently passes wrong arguments at runtime. Check `ToolRegistryFactory.baseTools()` for the full tool list.
- **Editor card UI grammar.** Config-screen cards share one layout grammar (recipe 12): rows are full-bleed, non-row content sits in 16dp-padded zones, expansion never toggles the feature, and card UI is verified on the emulator — not just compiled.
- **About "显示说明文字".** Helper copy on host UI is gated by the About switch (`Strings.showDescriptions` → `ThemeManager.showDescriptions` → `LocalShowDescriptions`). After every host UI change, decide whether new prose is that kind of helper text and gate it if it is. See "Host UI descriptions" under the card-UI recipe.

---

## Forbidden / high-risk mistakes

- Second shell template APK
- Excluding a shell-synced class but leaving imports/constructors in shell-synced sources
- Changing shell R8 shrinking, obfuscation or keep rules without checking exported apps
- Putting host-only tools back into shell sync for convenience
- OEM push SDKs or unjustified heavy dependencies in shell
- Feeding signed/renamed APKs into template/modify paths
- Crashing FGS when notification channel creation fails
- Committing secrets, keystores, or local machine config
- Regressing HTML/FRONTEND file access in packaged shells
- Shipping a host player-screen feature without its shell counterpart (preview-only UI)
- Shipping NODEJS_APP without `libnode_bridge.so` / `libnode.so` / `libc++_shared.so`
- Skipping 16KB alignment for large ELF natives
- Inventing editor card layout/spacing/animations instead of copying the neighbouring cards' patterns, or shipping card UI verified only by compilation

---

## Verification scope / 验证范围

`checkConfigFieldDrift` and `ShellUiParityTest` cover Android. For desktop settings, inspect `DesktopProjectTest` and `TemplateDownloaderTest`, then follow [the target-specific workflow](scripts/desktop/README.md) when testing is requested. Record OS, architecture, engine, project type and launcher version. A successful archive check alone cannot establish runtime behavior.

Android 字段检查和播放器一致性检查不覆盖桌面。桌面配置与下载逻辑有独立的 Kotlin 检查。实际运行记录要包含系统、架构、内核、项目类型和启动器版本。归档正确不代表所有运行行为都已验证。

## Verify commands

```bash
./gradlew :shell:assembleRelease :app:syncShellTemplateApk --no-configuration-cache
./gradlew :app:compileStandardDebugKotlin -x syncCloneHostDex --no-configuration-cache
./gradlew :app:checkConfigFieldDrift --no-configuration-cache
python3 scripts/check_config_field_drift.py
./gradlew --no-configuration-cache -PskipShellTemplateSync=true -Pfdroid=true \
  :app:compileStandardReleaseKotlin :shell:compileReleaseKotlin \
  :app:processStandardReleaseManifest :shell:processReleaseManifest
```

Use these when you change shell membership, export packaging, or config fields. For host-only UI/string work, targeted compile on `:app` is usually enough.

The PR `check` job builds the release shell and verifies the synced template and signed demo APKs for changes to host main sources, the shell, export tests and selected build files. Other checks can use `-PskipShellTemplateSync=true`. After touching `shell/proguard-rules.pro` or shell packaging, run the first command locally before pushing.

Related focused tests often worth running after nearby edits: `ApkBuildCacheTest`, `AdBlockerHostRuntimeTest`, `AdBlockExportWiringTest`, `PortManagerTest`, `BuildInputPreflightTest`, `GoBuildEnvironmentTest`, `RuntimePermissionSyncTest`.

---

## Android implementation notes

Landed:

- Single shell template (`webview_shell.apk`) from `:shell` release, full runtime synced from `app/`
- Incremental `ApkBuildCache` (`FULL` / `CONTENT_OVERLAY` / `REUSE_UNSIGNED`); encrypted builds always full
- Smart Notifications share project configuration across Android and desktop exports
- `SafeNotificationChannels` fail-soft path for FGS
- `PortManager` conflict policies + real stop handlers across Node/PHP/Python/Go/WordPress
- `LocalDnsBridgeProxy` wiring for local server runtimes (including Node.js)
- Runtime downloads via `NetworkModule.downloadClient`
- Adblock preview + export wiring restored
- HTML/FRONTEND file-access for packaged local shells
- Node.js export: `libnode_bridge.so` + 16KB-aligned `libnode.so` + `libc++_shared.so`; 16KB app-compat before dlopen; stable `NodeJniOutputBridge` JNI callback
- Go export: `libgo_exec_loader.so` embedded; in-app build ENOSPC handling + GOTMPDIR relocation
- Go host-side builds on W^X hosts: `GoDirectBuilder` replays `compile`/`asm`/`link` as single-shot processes through `HostProcessLauncher` (user-mode static exec loader), with a content-keyed persistent package archive cache (#796)
- Multi-web: gallery/media site sources embedded into the APK and resolved at runtime; nested site sources degrade to a URL instead of aborting the build (#798, #792)
- Gallery playback: shuffleOnLoop, rememberPosition, overview grid, thumbnail bar, pinch-to-zoom viewer, with host/shell parity enforced by `ShellUiParityTest` (#781, #786, #801)
- Untrusted bitmap decodes bounded (oversized-image crash fix) (#788)
- Backup/restore coverage aligned with the current storage layout; restarts only when local files change, with throttled progress callbacks (#790, #794)
- NativeBridge enabled by default for newly created apps (#805)
- Runtime permission sync (feature-driven)
- Splash preview media path fallback
- Config field drift detection (`checkConfigFieldDrift`)
- Module Market: Chrome Web Store live search + GreasyFork browse
- Code editor find-and-replace
- Security hardening sweep: TLS-fingerprint bridge validates upstream certs (system + custom CAs + hostname) and its local CA is signature-verified with no error-type fallback; JS bridges are caller/origin/scheme-gated (NativeBridge CORS bypass, GM bridge, MV3 `ChromeHostPermissions`); MITM proxy host-allowlisted and CA key wrapped at rest; zip extraction routed through `util/SafeZip`; concurrent exports serialized per package with per-package work dirs; multi-web server-runtime site sources degrade to URL; PHP/Python/WP embed failures fail the build; error pages and `TranslateBridge` callbacks JSON-escaped; keystore password sidecars excluded from backups
- Agent tool system: up to 60 tools — 55 base + 2 plan-mode + 3 imagery (image-capable models only) — covering app lifecycle, config templates, ports/engine, hosts/runtime, stats/modifier/import, build env/Play, modules, files, and imagery, with Channel-based permission prompting, per-section SSE parse resilience, and plan mode; runtime/build-env tools surface `localExecAllowed` so the LLM knows targetSdk>=29 hosts cannot exec app-storage binaries
