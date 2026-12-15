# Shell 同步与模板

WebToApp 只构建一份 release 模板 `webview_shell.apk`。手机导出时会读取已安装构建器中的模板。在电脑上重新生成模板后，还需要更新手机上的构建器。

## 应该改哪个文件？

- 共享 Kotlin 源码在 `app/src/main/java/` 中维护。[shell/build.gradle.kts](https://github.com/shiaho777/web-to-app/blob/main/shell/build.gradle.kts) 中的 `syncShellRuntimeSources` 负责选取文件并复制到 `shell/build/generated/shellRuntimeSrc/`。
- Shell 专属入口（如 `WebToAppApplication.kt`）在 `shell/src/main/java-overrides/` 中维护。Shell 还有独立的清单和 R8 规则。
- 多语言文案在 `app/` 中维护。[Shell 文案生成任务](/zh/developer/i18n)会提取运行时引用的成员。不要手动编辑生成目录。

## 重建和验证

本地没有发行签名时，给下方常规 Gradle 命令加上 `-PallowDebugSignedRelease=true`。调试签名仅供本地验证，不能用于发布。

```bash
./gradlew :shell:assembleRelease :app:syncShellTemplateApk --no-configuration-cache
./gradlew :app:installStandardDebug --no-configuration-cache
```

第一条命令将 `shell/build/outputs/apk/release/shell-release.apk` 复制到 `app/src/main/assets/template/webview_shell.apk`。这是本地构建产物，无需提交。第二条命令将构建器安装到连接的设备或模拟器。用这个构建器重新导出并安装测试项目。

宿主的 `preBuild` 默认会同步模板。涉及宿主主代码、Shell、导出测试或相关构建配置的 PR 会在 CI 中构建 Release 模板、比对同步结果，并验证模板和三个示例 APK 的签名。使用 `-PskipShellTemplateSync=true` 的检查会跳过模板构建。

## 跟踪启动过程

模板启动 `ShellActivity`。`ShellModeManager.getConfig()` 从 assets 读取 `app_config.json`，按需解密，再解析并验证配置。若某个设置未生效，请[检查 JSON 键名和运行时读取位置](/zh/developer/config-drift)。

模板的最低 API 为 23，默认目标 API 为 35。`GeneratedSdkLevels` 处理项目覆盖值，并将需要执行子进程的运行时类型固定为目标 API 28。构建器专用依赖应留在宿主中。
