# Contributing to WebToApp

Thanks for taking the time to help. WebToApp moves fastest when contributions
stay **small and well-scoped** — pick one of the lanes below and ignore the
rest.

> **English** · [简体中文](#贡献-webtoapp中文)

This guide targets **WebToApp 3.2.3** (`versionCode 102`).

---

## Lanes

| You want to… | Go to | Effort |
| --- | --- | --- |
| Publish a JS/CSS module to the in-app **Module Market** | [`modules/README.md`](../modules/README.md) | hours |
| File a bug, request a feature, or ask a question | [GitHub Issues](https://github.com/shiaho777/web-to-app/issues) | minutes |
| Change the builder, an Android export or a desktop app | [Architecture](../docs/developer/architecture.md) · [Standards](../docs/developer/standards.md) | days |

Report vulnerabilities privately using the [security policy](SECURITY.md). For other changes, start with the [source map](../app/README.md) or [local checks](../scripts/README.md).

---

## Module Market submissions

The fastest way to ship something useful to every WebToApp user is to publish
a module. The canonical Module Market guide lives in
[`modules/README.md`](../modules/README.md). Use that file for the full
schema, field rules, reviewer checklist, and CI validation details. The short
version here is only meant to help you pick the right contribution lane:

1. Fork the repo.
2. Add `modules/<your-plugin>/plugin.json` and `plugin.html` (one HTML file —
   page script in a `<script type="hcj/page">` block, the rest is the panel UI).
3. Add an entry to `modules/registry.json`.
4. Open a PR.

The market has **no backend**. Clients read `registry.json` and
`submissions.json`, and only merged modules show up in the catalog. Module
changes are validated in CI by `scripts/modules/validate_modules.py`:

```bash
python3 scripts/modules/validate_modules.py
```

---

## Code contributions

The Android builder assembles standalone APKs, launcher APKs and desktop archives on the phone. Start with [AGENTS.md](../AGENTS.md) and the [development standards](../docs/developer/standards.md). Identify which project types and outputs the change affects before choosing a module.

### Before you write code

- Search [issues](https://github.com/shiaho777/web-to-app/issues) for prior
  discussion of the same idea.
- For non-trivial changes, open an issue first describing the problem and the
  approach you have in mind. This is much cheaper than rewriting after review.
- **Avoid adding new dependencies.** The lists in `app/build.gradle.kts` and
  `shell/build.gradle.kts` are intentionally restrained — the project signs and
  packages APKs in-process, and the shell template serves generated apps that
  fork+exec native runtimes — those types are pinned to `targetSdk = 28`, below
  the W^X boundary. New dependencies need a strong justification, and host-only
  dependencies must never leak into the shell template.

### Local setup

You'll need:

- Android Studio with support for the repository’s Android Gradle Plugin
- JDK 17
- The Gradle wrapper pins Gradle 9.4.1 — no system Gradle install required

For a local build without release credentials, use the test signing option below. Keep debug-signed builds local.

```bash
git clone https://github.com/shiaho777/web-to-app.git
cd web-to-app
./gradlew -PallowDebugSignedRelease=true :app:assembleStandardDebug
```

Write shared runtime code in `app/`. Gradle selects sources for `shell/build/generated/`.
Edit the originals when changing shared behavior. The shell manifest and the
overrides in `shell/src/main/java-overrides/` are maintained separately.

Run the checks before submitting:

```bash
./gradlew -PallowDebugSignedRelease=true :app:compileStandardDebugKotlin -x syncCloneHostDex --no-configuration-cache
./gradlew -PallowDebugSignedRelease=true :app:testStandardDebugUnitTest --no-configuration-cache -PskipShellTemplateSync=true
./gradlew -PallowDebugSignedRelease=true :app:checkConfigFieldDrift --no-configuration-cache
```

Robolectric tests use a plain Android application by default. Keep dependencies local to each test and follow the [test isolation guide](../docs/developer/standards.md#keep-robolectric-tests-independent) when testing background work.

If you touched Android shell inputs or APK packaging, also rebuild the
template you touched:

```bash
./gradlew -PallowDebugSignedRelease=true :shell:assembleRelease :app:syncShellTemplateApk --no-configuration-cache
```

> Native code (`node_launcher`, `go_exec_loader`, the APK optimizer) builds
> via CMake per-ABI and needs the Android NDK + CMake installed through the
> SDK Manager. CI installs `cmake;3.22.1` and `ndk;28.2.13676358`.

### Where things live

The [builder source map](../app/) links to the editor, runtimes, export pipeline and tests. Use the [shell guide](../shell/) for template changes and the [tools index](../scripts/) for checks.

### Follow the affected outputs

| Output | Follow the change through |
| --- | --- |
| Host preview and launcher APK | Saved project, host activity and player. The launcher APK opens the project through the installed builder |
| Standalone Android | Model → `ApkConfig` JSON → `ShellModeManager` → synced runtime and shell UI |
| Windows x64, macOS ARM64, Linux x64 | `DesktopProject` → `DesktopBuilder` → packaged scripts or Rust/Tauri launcher → system engine, Gecko or game runtime |

Use one source of truth for common settings. Keep explicit values when loading old projects. Check missing, disabled and incompatible inputs. Follow the actual runtime reader even when the UI already shows the right value.

- **Android.** Run `checkConfigFieldDrift` for configuration fields. Add new `WebViewConfig` booleans to `flipAllBooleans()` in `WebViewConfigBooleanCoverageTest`. Keep host and shell players paired in `ShellUiParityTest`. Include reasons for intentional differences.
- **Desktop.** Read the [desktop pipeline](../docs/developer/desktop-export.md) and [maintainer instructions](../scripts/desktop/README.md). Check `DesktopProjectTest` for model mapping and `TemplateDownloaderTest` for download behavior. Distinguish a builder asset update from a native launcher or runtime change.
- **Evidence.** Report project type, output, engine, OS, architecture, reproduction steps and outcome. For desktop include the launcher version. Identify emulators, physical devices and unverified paths explicitly. Record the operation inside the exported app separately from compilation and hash checks.

### Desktop development and distribution

Editing Kotlin or injected scripts uses the Android setup above. For a native launcher build, use Python 3, Rust and Tauri 2 prerequisites on the target platform. See [build-template.py](../scripts/desktop/build-template.py). The phone assembles the export from a pinned launcher. End users do not need a build machine or GitHub credentials.

Keep the [manifest](../app/src/main/assets/desktop/templates.json), Kotlin schema and Rust reader compatible. Preserve independent launcher and runtime versions, verification against pinned digests, and downloads on demand. Keep target dependencies separate from the compiler that runs on Android. Document OS libraries, signing and any unsupported native dependency in the PR.

Publish reusable files only with maintainer authorization in the [template repository](https://github.com/shiaho777/webtoapp-desktop-templates). Include matching sources, notices and checksums. Verify public downloads before updating the builder. Never include user projects, credentials, personal paths or private validation data.

### Coding conventions

WebToApp leans on the Kotlin and Jetpack Compose patterns already in the
codebase. A few rules worth calling out:

- **No comments in code.** Do not add line, block, KDoc, Javadoc, XML, or other explanatory comments to source files. Clear names and small functions carry the intent; put the reasoning in the commit message, PR description, or docs. This applies to every source language. Machine-readable directives a tool requires (a userscript metadata block, a shebang, a compiler pragma) are not explanatory comments and stay. Existing comments are legacy debt: remove them when you touch the file; do not add new ones.
- Apply Material 3 Expressive inside features, dialogs and players. Follow dynamic and custom themes, use spacing and tonal layers for hierarchy, and preserve focus and reduced motion. Avoid gradients, decorative outlines and repeated separators.
- Choose components from the [Compose guide](../app/src/main/java/com/webtoapp/ui/design/README.md). Reuse `WtaTokens` and the neighboring layout. For [editor cards](../docs/developer/editor-ui.md), register search paths, check visibility by app type and compare rendered rows on an emulator. Run `./gradlew checkUiDesignSystem` to check the existing audit baseline.
- Follow the [localization guide](../docs/developer/i18n.md). Write all ten translations in `when (Strings.lang)` without `else`. Use `Strings` for interface text. Reserve `R.string` for nonlocalized resources. Hide helper copy when **About → Show descriptions** is off. Keep values and errors visible.
- **No new top-level singletons** unless you discuss it first. The DI graph in
  `di/AppModule.kt` is the source of truth.
- **The Native Bridge is capability-gated.** Any method exposed to web content
  via `@JavascriptInterface` must be guarded by the per-capability allow-list
  (`NativeBridgeCapabilities`). Never expose a native capability to arbitrary
  pages without a gate. PRs that bypass this will be rejected.
- **Avoid catching `Exception` to silence errors.** If recovery is impossible,
  log via `AppLogger` and re-throw or return a failed `Result`.

### Security

Anything touching the WebView, file IO, APK signing, or the native bridge has
downstream impact on **every generated app**, so it gets extra scrutiny.
Specifically, PRs will be declined if they:

- store or expose credentials/secrets to web content,
- widen the native surface exposed to arbitrary pages without a capability
  gate,
- weaken APK signing, isolation, or the fingerprint-disguise defaults,
- bundle unrelated changes inside a large diff.

### Commit messages

We don't enforce Conventional Commits, but a clear subject line and a wrapped
body that explains *why* the change exists make reviews much faster. Example:

```
ModuleMarket: cache registry.json for an hour

Repeatedly hitting raw.githubusercontent.com on every screen open is wasteful
and triggers GitHub's anonymous rate limit on slow connections. Cache the
parsed registry under cache/module_market/ and treat anything fresher than
an hour as authoritative; the refresh button always bypasses the cache.
```

### Pull requests

- Target `main` and keep each PR focused on one change.
- Coding agents working in the maintainer's checkout create all local commits
  on that checkout's `main`. Push documentation-only updates directly to
  `origin/main` without opening an Issue or PR. If the update also changes code,
  build configuration, or version metadata, push to a PR head branch and target
  `main` unless the maintainer explicitly requests a direct push.
- Name branches `type/slug` (`fix/…`, `feat/…`, `refactor/…`, `docs/…`) —
  no tool/agent namespaces like `codex/…`.
- **Write Issues and PRs in English** — titles, bodies, and review threads.
- Describe the user-visible effect in the PR body, not just the code change.
- The standard loop is Issue → commit → push the PR head branch → PR
  (use `Fixes` followed by the full issue URL) → green CI → merge.
  Issues close on merge, never on PR open or red CI. Opening the PR is not
  the end of the loop: stay until `check` is green and the PR is merged.
- For packaging or native code, identify the affected artifacts and include the corresponding rebuild output. State any failures or missing target runs. An Android build alone cannot verify a desktop app.

- Upload only the signed standard APK to each WebToApp GitHub Release. Use the lowercase filename `web-to-app-<version>.apk` in both languages and in download links. Verify the uploaded APK against the SHA-256 digest in GitHub's release asset metadata.
- Credit release contributors by GitHub handle in both languages, including the maintainer (@shiaho777) when they contributed. Use the commits, co-author credits, and merged PRs since the previous tag to describe each person’s work.
- CI runs on every PR. A green CI is required before merge.
- Never commit secrets, keystores, `local.properties`, or IDE/cache junk.

### Reviewer expectations

Maintainer reviews look for:

- **Correctness.** Does the change do what the PR description says? Was it
  verified by execution (tests, build output), not just by reading?
- **Safety.** See *Security* above.
- **Scope discipline.** Drive-by refactors expand the review surface. Land
  them in a separate PR.
- **Style fit.** See *Coding conventions* above.
- **Coverage.** Which consumers of the setting changed? Does the evidence cover each claimed output and engine?

---

## Code of conduct

Feedback is required to be precise. "This code is garbage" is acceptable only
when accompanied by which code, why, and what would be less so. The maintainer
(**shiaho**) has on file a standing waiver covering criticism of himself, his
judgment, and his life choices. Praise unaccompanied by a working patch is
logged and otherwise disregarded.

---

<a id="贡献-webtoapp中文"></a>
## 贡献 WebToApp（中文）

非常感谢你愿意花时间。WebToApp 的迭代速度取决于"小而聚焦"的贡献——下面三条路
里挑一条走，其他的先忽略。

本指南对应 **WebToApp 3.2.3**（`versionCode 102`）。

### 你想做什么？

| 你想…… | 路径 | 投入 |
| --- | --- | --- |
| 给应用内的 **模块市场** 提交一个 JS/CSS 模块 | [`modules/README.md`](../modules/README.md) | 几小时 |
| 报 Bug、提 Feature、问问题 | [GitHub Issues](https://github.com/shiaho777/web-to-app/issues) | 几分钟 |
| 修改构建器、Android 导出或桌面应用 | [架构](../docs/zh/developer/architecture.md) · [开发规范](../docs/zh/developer/standards.md) | 几天 |

请按[安全政策](SECURITY.md)私下报告漏洞。其他改动可以从[源码导航](../app/README.md)或[本地检查](../scripts/README.md)入手。

### 模块市场贡献

让你的工作触达每一个用户最快的方式就是提一个模块。Schema、审核 Checklist 和
CI 校验细节的主文档是 [`modules/README.md`](../modules/README.md)。这里仅保
留一个极简入口，方便你先判断自己是不是走这条贡献路线：

1. Fork 本仓库
2. 新建 `modules/<你的插件>/plugin.json` 和 `plugin.html`（单个 HTML 文件——
   页面脚本放在 `<script type="hcj/page">` 块里，其余部分是面板界面）
3. 在 `modules/registry.json` 里加一行索引
4. 提 PR

市场**没有后端**。客户端读取 `registry.json` 和 `submissions.json`，只有已合
并的插件才会在市场出现。插件改动会经过 CI 的
`scripts/modules/validate_modules.py` 校验，提 PR 前建议先本地跑：

```bash
python3 scripts/modules/validate_modules.py
```

### 代码贡献

Android 构建器在手机上组装独立 APK、轻入口 APK 和桌面应用。先读 [AGENTS.md](../AGENTS.md) 和[开发规范](../docs/zh/developer/standards.md)，根据受影响的项目类型和产物选择要修改的模块。

**动手前**

- 在 [issues](https://github.com/shiaho777/web-to-app/issues) 里先搜一下
  类似讨论
- 较大的改动请先开 issue 说明要解决的问题和方案
- **谨慎引入新依赖**。`app/build.gradle.kts` 与 `shell/build.gradle.kts` 的依
  赖列表刻意保持精简——本项目全程在设备内签名打包 APK，shell 模板服务于需要
  `fork`、`exec` 原生运行时的生成应用(这些类型被钉在 `targetSdk` 28，低于 W^X
  边界)。新依赖需要充分理由，且宿主专用依赖绝不能漏进 shell 模板。

**本地环境**

- 支持本仓库 Android Gradle 插件版本的 Android Studio
- JDK 17
- Gradle wrapper 已锁定 Gradle 9.4.1，无需系统安装 Gradle

本地开发没有发行签名时，可使用下方的测试签名选项。请勿分发使用调试签名的构建产物。

```bash
git clone https://github.com/shiaho777/web-to-app.git
cd web-to-app
./gradlew -PallowDebugSignedRelease=true :app:assembleStandardDebug
```

共享运行时代码在 `app/` 中维护，Gradle 会把选中的源码同步到 `shell/build/generated/`。
修改共享行为时请编辑原文件。Shell 清单和 `shell/src/main/java-overrides/` 下的专用实现单独维护。

提交前请跑通：

```bash
./gradlew -PallowDebugSignedRelease=true :app:compileStandardDebugKotlin -x syncCloneHostDex --no-configuration-cache
./gradlew -PallowDebugSignedRelease=true :app:testStandardDebugUnitTest --no-configuration-cache -PskipShellTemplateSync=true
./gradlew -PallowDebugSignedRelease=true :app:checkConfigFieldDrift --no-configuration-cache
```

Robolectric 测试默认使用普通的 Android 应用类。请让每个测试自行管理依赖，涉及后台任务时参照[测试隔离指南](../docs/zh/developer/standards.md#隔离-robolectric-测试)。

动到 Android Shell 的输入或 APK 打包，还要重建你碰过的模板：

```bash
./gradlew -PallowDebugSignedRelease=true :shell:assembleRelease :app:syncShellTemplateApk --no-configuration-cache
```

> 原生代码（`node_launcher`、`go_exec_loader`、APK 优化器）按 ABI 经 CMake
> 编译，需要通过 SDK Manager 安装 Android NDK + CMake。CI 安装的是
> `cmake;3.22.1` 与 `ndk;28.2.13676358`。

**源码导航**

[构建器目录](../app/)列出了编辑器、运行时、导出和测试入口。修改模板请看 [Shell 指南](../shell/)，运行检查请看[工具索引](../scripts/)。

**追踪受影响的产物**

| 产物 | 追踪路径 |
| --- | --- |
| 宿主预览与轻入口 APK | 保存的项目、宿主 Activity 和播放器。轻入口 APK 通过已安装的构建器打开项目 |
| Android 独立应用 | 模型 → `ApkConfig` JSON → `ShellModeManager` → 同步的运行时与 Shell 界面 |
| Windows x64、macOS ARM64、Linux x64 | `DesktopProject` → `DesktopBuilder` → 随包脚本或 Rust/Tauri 启动器 → 系统内核、Gecko 或游戏运行时 |

通用设置只保存一份。加载旧项目时保留用户已选择的值。检查缺失、关闭和冲突的输入。即使界面显示了正确的值，也要继续追到实际读取它的运行时代码。

- **Android。** 配置字段执行 `checkConfigFieldDrift`。在 `WebViewConfigBooleanCoverageTest` 的 `flipAllBooleans()` 中加入新的 `WebViewConfig` 布尔字段。在 `ShellUiParityTest` 中配对宿主与 Shell 播放器，保留差异时写明原因。
- **桌面。** 阅读[桌面导出管线](../docs/zh/developer/desktop-export.md)和[维护者操作说明](../scripts/desktop/README.md)。模型映射参考 `DesktopProjectTest`，下载行为参考 `TemplateDownloaderTest`。分清这次要更新的是构建器资源、原生启动器还是运行包。
- **验证记录。** 写明项目类型、产物、内核、系统、架构、复现步骤和结果。桌面应用还要记录启动器版本。明确区分模拟器、真机和未验证范围。导出后在应用内的实际操作与编译、摘要检查分开记录。

**桌面开发与分发**

修改 Kotlin 或注入脚本时使用上面的 Android 环境。原生启动器可在目标平台准备 Python 3、Rust 和 Tauri 2 编译依赖，参考 [build-template.py](../scripts/desktop/build-template.py)。手机使用清单指定的启动器组装应用，最终用户无需准备构建机或 GitHub 凭据。

保持[内置清单](../app/src/main/assets/desktop/templates.json)、Kotlin 格式版本和 Rust 读取方兼容。启动器和运行包分别管理版本，按需下载并按清单摘要校验。区分目标平台依赖和运行在 Android 上的编译器。PR 中写明系统库、签名要求和未覆盖的原生依赖。

维护者授权后才可将通用文件发布到[独立模板仓库](https://github.com/shiaho777/webtoapp-desktop-templates)，并提供对应源码、许可声明和校验信息。先确认可以公开下载，再更新构建器。不得包含用户项目、凭据、个人路径或私有验证数据。

**代码风格**

- **代码里不写注释。** 不要给源码添加行注释、块注释、KDoc、Javadoc、XML 注释或其他解释性注释。用清晰的命名和小函数表达意图；原因写在 commit message、PR 描述或文档里。这条规则适用于所有源码语言。工具必需的机器可读指令（油猴脚本元数据块、shebang、编译器 pragma）不算解释性注释，保留。已有注释属于历史债务：修改到该文件时顺手删除，不要新增。
- 功能内部、弹窗和播放器也遵循 Material 3 Expressive。保留动态取色和自定义主题，用间距和表面色组织层次。保留焦点提示，尊重减少动态效果的偏好。避免渐变、装饰性描边和重复分隔线。
- 从 [Compose 组件指南](../app/src/main/java/com/webtoapp/ui/design/README.md) 选择组件，复用 `WtaTokens` 和相邻页面的布局。修改[编辑器卡片](../docs/zh/developer/editor-ui.md)时登记搜索路径，检查不同应用类型的可见性，在模拟器上对比相邻行的布局。运行 `./gradlew checkUiDesignSystem` 检查是否超出现有审计基线。
- 按照[国际化指南](../docs/zh/developer/i18n.md)在 `when (Strings.lang)` 中写全十种翻译，不写 `else`。界面文案统一使用 `Strings`，`R.string` 只保留给无需本地化的资源。关闭「关于 → 显示说明文字」时隐藏辅助说明，保留当前值和错误提示。
- 引入新的全局单例前请先讨论；`di/AppModule.kt` 是单一事实来源
- **原生桥是按能力门禁的**：任何通过 `@JavascriptInterface` 暴露给网页的方法，
  都必须经过逐能力白名单（`NativeBridgeCapabilities`）。绝不要在没有门禁的
  情况下把原生能力暴露给任意页面。绕过门禁的 PR 会被拒
- 不要 catch 然后吞掉异常；用 `AppLogger` 记录后重新抛出或返回失败的 `Result`

**安全**

动到 WebView、文件 IO、APK 签名或原生桥的改动会影响**每一个生成出来的
应用**，因此审核更严。出现以下情况的 PR 会被拒：

- 把凭据 / 密钥存储或暴露给网页内容
- 在没有能力门禁的情况下扩大暴露给任意页面的原生面
- 削弱 APK 签名、隔离或指纹伪装的默认强度
- 在一个大 diff 里夹带不相关的改动

**Commit 消息**

不强制 Conventional Commits，但请把"为什么"写进正文。示例见英文段。

**Pull Request**

- PR 的目标分支为 `main`，每个 PR 只解决一件事
- 在维护者工作区操作的编码助手统一在原仓库的本地 `main` 上创建提交。纯文档更新直接推送到 `origin/main`，无需开 Issue 或 PR。如果同时修改代码、构建配置或版本元数据，走以 `main` 为目标的 PR 流程，除非维护者明确要求直接推送。
- 远端分支命名为 `type/slug`，例如 `fix/…`、`feat/…`、`refactor/…` 或 `docs/…`。避免使用工具或助手名称作为前缀。
- **Issue 与 PR 请用英文写**——标题、正文、评审讨论
- PR 描述写"用户看得到的效果"，不只是代码 diff
- 标准流程是 Issue → 提交 → 推送远端 PR 分支 → PR（在 `Fixes` 后写完整 Issue 网址）→ CI 变绿 → 合并。
  Issue 只在合并时关闭，开 PR 时不关、CI 红时不关。开 PR 不是流程结束，
  要等到 `check` 变绿并且 PR 已合并
- 修改构建系统、原生代码或打包流程时，列出受影响的产物及对应重建结果。说明失败或未运行的目标。仅构建 Android 无法验证桌面应用。
- 每次发布 WebToApp GitHub Release 时，只上传已签名的标准版 APK。文件名统一为小写的 `web-to-app-<version>.apk`，中英文发行说明和下载链接均使用该文件名。上传后，核对 GitHub 返回的附件 SHA-256 摘要与本地 APK 是否一致。
- 中英文发行说明使用同一份贡献者名单。根据上个版本标签以来的提交作者、共同作者和已合并 PR，列出每个人的 GitHub 账号和贡献。维护者 @shiaho777 参与该版本时也要署名。
- CI 必须绿色才会合并
- 不要提交密钥、keystore、`local.properties` 或 IDE / 缓存垃圾

**Review 标准**

- **正确性**——是否真的做了 PR 描述里写的事；是否经过执行验证（测试、
  构建产物），而不只是"读起来对"
- **安全**——见上面《安全》小节
- **聚焦**——顺手做的重构请单独发 PR
- **风格**——参考上面那条
- **覆盖范围。** 哪些运行时读取了改动的设置？验证记录是否覆盖声明支持的产物和内核？

### 行为准则

反馈须精准。"这代码是坨屎"仅在同时说明"哪段代码、为何如此、怎样才不至于"
时方予受理。维护者(**shiaho**)已就针对其本人、其判断力及其人生选择的批评
出具长期豁免一份并存档。未附可用补丁的赞美,予以记录,余不受理。
