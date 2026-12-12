# Contributing to WebToApp

Thanks for taking the time to help. WebToApp moves fastest when contributions
stay **small and well-scoped** — pick one of the lanes below and ignore the
rest.

> **English** · [简体中文](#贡献-webtoapp中文)

This guide targets **WebToApp 3.0.0** (`versionCode 94`).

---

## Lanes

| You want to… | Go to | Effort |
| --- | --- | --- |
| Publish a JS/CSS module to the in-app **Module Market** | [`modules/README.md`](../modules/README.md) | hours |
| File a bug, request a feature, or ask a question | [GitHub Issues](https://github.com/shiaho777/web-to-app/issues) | minutes |
| Fix a bug or build a feature in the Android client | This guide ↓ | days |

If you're not sure which lane fits, open an issue or a discussion first. There
is no need to write code before there's agreement on the shape of the change.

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
changes are validated in CI by `.github/scripts/ci/validate_modules.py`:

```bash
python3 .github/scripts/ci/validate_modules.py
```

---

## Code contributions

> The canonical working guide for AI coding agents and deep code
> contributors is [`AGENTS.md`](../AGENTS.md) — it documents how the editor,
> export pipeline, shell template, and runtime connect, the dual preview/export
> paths, config-field drift rules, packaging constraints, and common change
> recipes. Read it before any non-trivial change to the build, shell sync,
> export packaging, or config fields.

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

```bash
git clone https://github.com/shiaho777/web-to-app.git
cd web-to-app
./gradlew assembleDebug
```

Write shared runtime code in `app/`. Gradle selects sources for `shell/build/generated/`.
Edit the originals when changing shared behavior. The shell manifest and the
overrides in `shell/src/main/java-overrides/` are maintained separately.

Run the checks before submitting:

```bash
./gradlew :app:compileStandardDebugKotlin -x syncCloneHostDex --no-configuration-cache
./gradlew :app:testStandardDebugUnitTest --no-configuration-cache -PskipShellTemplateSync=true
./gradlew :app:checkConfigFieldDrift --no-configuration-cache
```

If you touched shell-synced runtime code or export packaging, also rebuild the
template you touched:

```bash
./gradlew :shell:assembleRelease :app:syncShellTemplateApk --no-configuration-cache
```

> Native code (`node_launcher`, `go_exec_loader`, the APK optimizer) builds
> via CMake per-ABI and needs the Android NDK + CMake installed through the
> SDK Manager. CI installs `cmake;3.22.1` and `ndk;28.2.13676358`.

### Where things live

| Area | Path |
| --- | --- |
| App types & central config (`AppType`, `WebApp`) | `app/src/main/java/com/webtoapp/data/model/` |
| On-device APK builder / signer | `app/src/main/java/com/webtoapp/core/apkbuilder/` |
| Server runtimes (Node / PHP / Python / Go / WordPress) | `app/src/main/java/com/webtoapp/core/{nodejs,php,python,golang,wordpress}/` |
| WebView engine, native bridge, fingerprint disguise | `app/src/main/java/com/webtoapp/core/{webview,engine,appearance}/` |
| Shell config + generated-APK entry points | `app/src/main/java/com/webtoapp/core/shell/` |
| Preview players (`ui/gallery/`, `ui/media/`) vs packaged players (`ui/shell/`) | `app/src/main/java/com/webtoapp/ui/` |
| Extension modules, Module Market, Agent | `app/src/main/java/com/webtoapp/core/{extension,market,agent}/` |
| Compose UI screens & design system | `app/src/main/java/com/webtoapp/ui/` |
| DI graph (source of truth) | `app/src/main/java/com/webtoapp/di/AppModule.kt` |

### Verify preview and export

Preview and export share runtime code but load configuration and enter the UI differently.

| | Preview (`:app`) | Exported APK |
| --- | --- | --- |
| UI | `ui/gallery/`, `ui/media/`, `WebViewManager` live | `ui/shell/*` synced copy |
| Config | Editor / in-memory models | JSON assets via `ShellModeManager` |

A feature is done only when it works on **both** paths. Concretely, an editor
setting that must affect generated APKs has to flow through the full chain —
model → `ApkConfig` JSON → shell config → shell-synced runtime — and a
player-screen behavior has to be implemented in **both** the preview and the
shell composable. Run these checks.

- `checkConfigFieldDrift` — model/JSON/shell field names must match
  (Gson silently drops mismatches).
- `WebViewConfigBooleanCoverageTest` — every new `WebViewConfig` Boolean must
  be listed in `flipAllBooleans()` and survive the export round-trip.
- `ShellUiParityTest` — every model field read by host player UI must also be
  read by shell player UI (or carry an explicit `allow` reason). Add your new
  per-type player pair to it.

### Coding conventions

WebToApp leans on the Kotlin and Jetpack Compose patterns already in the
codebase. A few rules worth calling out:

- **No comments in code.** Do not add line, block, KDoc, Javadoc, XML, or other explanatory comments to source files. Clear names and small functions carry the intent; put the reasoning in the commit message, PR description, or docs. This applies to every source language. Machine-readable directives a tool requires (a userscript metadata block, a shebang, a compiler pragma) are not explanatory comments and stay. Existing comments are legacy debt: remove them when you touch the file; do not add new ones.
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
  (`Fixes #N`) → green CI → merge.
  Issues close on merge, never on PR open or red CI. Opening the PR is not
  the end of the loop: stay until `check` is green and the PR is merged.
- If your PR touches the build system, native code, or APK packaging, attach
  the output of the template rebuild above (or note the failure if it fails
  on your machine).
- Publish the signed GitHub Release APK as `web-to-app-<version>.apk`. Use the same lowercase filename in the English and Chinese release notes, download links, and `SHA256SUMS.txt`.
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
- **Both paths.** Preview-only features and export-only wiring are the two
  classic failure modes — see *Preview ≠ export* above.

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

本指南对应 **WebToApp 3.0.0**（`versionCode 94`）。

### 你想做什么？

| 你想…… | 路径 | 投入 |
| --- | --- | --- |
| 给应用内的 **模块市场** 提交一个 JS/CSS 模块 | [`modules/README.md`](../modules/README.md) | 几小时 |
| 报 Bug、提 Feature、问问题 | [GitHub Issues](https://github.com/shiaho777/web-to-app/issues) | 几分钟 |
| 修 Bug 或在 Android 客户端里做新功能 | 见下方代码贡献小节 | 几天 |

不确定走哪条，先开 issue 或 discussion——动手前对齐方向，比写完再返工便宜
得多。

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
`.github/scripts/ci/validate_modules.py` 校验，提 PR 前建议先本地跑：

```bash
python3 .github/scripts/ci/validate_modules.py
```

### 代码贡献

> 面向 AI 编码助手与深度代码贡献者的权威工作指南是
> [`AGENTS.md`](../AGENTS.md) —— 它讲清了编辑器、导出流水线、shell 模板与运行时
> 之间如何连接,以及双路径预览 / 导出、配置字段漂移规则、打包约束和常见改动
> 配方。对构建、shell 同步、导出打包或配置字段的任何非平凡改动,动手前请先读。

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

```bash
git clone https://github.com/shiaho777/web-to-app.git
cd web-to-app
./gradlew assembleDebug
```

共享运行时代码在 `app/` 中维护，Gradle 会把选中的源码同步到 `shell/build/generated/`。
修改共享行为时请编辑原文件。Shell 清单和 `shell/src/main/java-overrides/` 下的专用实现单独维护。

提交前请跑通：

```bash
./gradlew :app:compileStandardDebugKotlin -x syncCloneHostDex --no-configuration-cache
./gradlew :app:testStandardDebugUnitTest --no-configuration-cache -PskipShellTemplateSync=true
./gradlew :app:checkConfigFieldDrift --no-configuration-cache
```

动到 shell 同步的运行时代码或导出打包，还要重建你碰过的模板：

```bash
./gradlew :shell:assembleRelease :app:syncShellTemplateApk --no-configuration-cache
```

> 原生代码（`node_launcher`、`go_exec_loader`、APK 优化器）按 ABI 经 CMake
> 编译，需要通过 SDK Manager 安装 Android NDK + CMake。CI 安装的是
> `cmake;3.22.1` 与 `ndk;28.2.13676358`。

**代码大致位置**

| 区域 | 路径 |
| --- | --- |
| 应用类型与核心配置（`AppType`、`WebApp`） | `app/src/main/java/com/webtoapp/data/model/` |
| 设备端 APK 打包 / 签名 | `app/src/main/java/com/webtoapp/core/apkbuilder/` |
| 服务端运行时（Node / PHP / Python / Go / WordPress） | `app/src/main/java/com/webtoapp/core/{nodejs,php,python,golang,wordpress}/` |
| WebView 引擎、原生桥、指纹伪装 | `app/src/main/java/com/webtoapp/core/{webview,engine,appearance}/` |
| Shell 配置与生成 APK 入口 | `app/src/main/java/com/webtoapp/core/shell/` |
| 预览播放器（`ui/gallery/`、`ui/media/`）vs 打包播放器（`ui/shell/`） | `app/src/main/java/com/webtoapp/ui/` |
| 扩展模块、模块市场、Agent | `app/src/main/java/com/webtoapp/core/{extension,market,agent}/` |
| Compose UI 与设计系统 | `app/src/main/java/com/webtoapp/ui/` |
| DI 依赖图（单一事实来源） | `app/src/main/java/com/webtoapp/di/AppModule.kt` |

**验证预览和导出**

宿主预览和导出的 APK 共享运行时代码，但配置来源和界面入口不同。

| | 预览（`:app`） | 导出的 APK |
| --- | --- | --- |
| 界面 | `ui/gallery/`、`ui/media/`、实时 `WebViewManager` | `ui/shell/*` 的同步副本 |
| 配置 | 编辑器 / 内存模型 | 经 `ShellModeManager` 读取的 JSON 资源 |

一个功能只有两边都通才算做完。编辑器开关要影响生成 APK，必须走完整条
链——模型 → `ApkConfig` JSON → shell 配置 → shell 同步的运行时代码；而播放
器界面的行为要在预览和壳两套 composable 里各实现一遍。请运行以下检查。

- `checkConfigFieldDrift`——模型 / JSON / shell 字段名必须一致（Gson 会静默
  丢掉对不上的字段）。
- `WebViewConfigBooleanCoverageTest`——`WebViewConfig` 每新增一个 Boolean 都
  必须进 `flipAllBooleans()` 并走完导出往返。
- `ShellUiParityTest`——宿主播放器读的每个模型字段，壳播放器也必须读（或写
  明 `allow` 理由）。新增每类播放器时照样子扩展。

**代码风格**

- **代码里不写注释。** 不要给源码添加行注释、块注释、KDoc、Javadoc、XML 注释或其他解释性注释。用清晰的命名和小函数表达意图；原因写在 commit message、PR 描述或文档里。这条规则适用于所有源码语言。工具必需的机器可读指令（油猴脚本元数据块、shebang、编译器 pragma）不算解释性注释，保留。已有注释属于历史债务：修改到该文件时顺手删除，不要新增。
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
- **Issue 与 PR 请用英文写**——标题、正文、评审讨论
- PR 描述写"用户看得到的效果"，不只是代码 diff
- 标准流程是 Issue → 提交 → 推送远端 PR 分支 → PR（`Fixes #N`）→ CI 变绿 → 合并。
  Issue 只在合并时关闭，开 PR 时不关、CI 红时不关。开 PR 不是流程结束，
  要等到 `check` 变绿并且 PR 已合并
- 改动涉及构建系统、原生代码或 APK 打包时，附上上面模板重建命令的结果
- GitHub Release 的签名安装包命名为 `web-to-app-<version>.apk`，后缀统一小写。中英文发行说明、下载链接和 `SHA256SUMS.txt` 均使用同一文件名。
- 中英文发行说明使用同一份贡献者名单。根据上个版本标签以来的提交作者、共同作者和已合并 PR，列出每个人的 GitHub 账号和贡献。维护者 @shiaho777 参与该版本时也要署名。
- CI 必须绿色才会合并
- 不要提交密钥、keystore、`local.properties` 或 IDE / 缓存垃圾

**Review 标准**

- **正确性**——是否真的做了 PR 描述里写的事；是否经过执行验证（测试、
  构建产物），而不只是"读起来对"
- **安全**——见上面《安全》小节
- **聚焦**——顺手做的重构请单独发 PR
- **风格**——参考上面那条
- **两条路径**——只在预览生效的功能和只在导出接线的配置是两类经典翻车——见
  上文《预览 ≠ 导出》

### 行为准则

反馈须精准。"这代码是坨屎"仅在同时说明"哪段代码、为何如此、怎样才不至于"
时方予受理。维护者(**shiaho**)已就针对其本人、其判断力及其人生选择的批评
出具长期豁免一份并存档。未附可用补丁的赞美,予以记录,余不受理。
