# F-Droid 变体

GitHub、Play 和 F-Droid 共用同一份源码。F-Droid 构建是 Gradle 属性，不是长期存在的 git 分支。

安装 Android NDK 和 rustup，在仓库根目录执行下方命令。第一条命令进入签名库目录，检查当前工具链。该目录的 `rust-toolchain.toml` 固定了 Rust 1.98.0 和四个 Android 编译目标。F-Droid 版从源码编译 macOS 签名库，普通版继续使用现有的 ARM64 库。

```bash
(cd desktop-shell/signer && rustup show active-toolchain)
./gradlew :app:assembleStandardRelease -Pfdroid=true
```

产物：`app/build/outputs/apk/standard/release/app-standard-release-unsigned.apk`。由 F-Droid 签名。不要在同一次 Gradle 调用里把它和普通 release 混编——一次调用只有一份 shell 模板。

## 用户能看到的变化

F-Droid 版使用系统字体，仍可导入自己的字体，不包含 MiSans 字体文件。需要下载可执行组件时，应用会先征求同意。同意后才显示下载进度。缺少多个组件时，应用会逐个询问。取消后不会下载该组件，重试时会重新询问。已缓存的运行时无需再次下载。组件由应用直接下载，不经过 F-Droid 的检查。

可选的插件市场提供 Chrome 应用商店中的扩展，部分扩展属于非自由软件。打开市场时，可能会通过 gh-proxy.com、gh.zwy.one 或 gh.llkk.cc 访问 GitHub。上架元数据已声明 NonFreeAdd。

## 换设备时保留签名

在原设备上完整备份数据时，选择「连同密钥备份」，将密码与备份文件分开保存。在新设备上首次打包前恢复备份，核对签名证书后再覆盖安装旧应用。仅导出所选项目不会包含共用的签名密钥。旧备份可能只有密钥库，缺少解锁凭据。如果原设备仍可使用，请在原设备上重新创建带密码的完整备份。

## 这个开关做什么

| 部分 | `-Pfdroid=true` |
| --- | --- |
| Google 登录（Play 服务 / Credential Manager） | 不编入。`NativeBridge.googleSignIn` 返回 `UNAVAILABLE`。 |
| 浏览器引擎 | Android 系统 WebView。 |
| Cronet | 原生库随宿主打包，导出开启 HTTP/3 或 ECH 的应用时一并复制。 |
| Release 签名 | `signingConfig` 为空，APK 保持未签名。 |
| 宿主编辑器 | 隐藏 Google 登录入口。配置字段留在 schema 里，导出时空操作，不拆 JSON。 |

`:app` 和 `:shell` 的 `BuildConfig.FDROID` 都为 `true`。带 Google 类型的源码在 `app/src/google/java`；同 FQCN 的 F-Droid 空实现在 `app/src/fdroid/java`。Shell 同步只拷其中一棵树。

## CI

`check` 单独调用 Gradle 编译 F-Droid 版，并检查下载授权、下载源切换、更新渠道和版本信息。依赖 Gecko SDK 的测试放在 `app/src/testGecko/java`，由普通版完整测试套件执行。

```text
./gradlew -PskipShellTemplateSync=true -Pfdroid=true \
  :app:compileStandardReleaseKotlin \
  :shell:compileReleaseKotlin \
  :app:processStandardReleaseManifest \
  :shell:processReleaseManifest \
  :app:testStandardDebugUnitTest \
  --tests 'com.webtoapp.core.download.*' \
  --tests '*FdroidReviewTest' \
  --tests '*FdroidUpdateChannelGateTest' \
  --tests '*ReleaseVersionParityTest'
```

## 商店文案

Fastlane 文件在 `fastlane/metadata/android/<locale>/`。F-Droid 从本仓库读取。

向 [fdroiddata 提交更新](https://gitlab.com/fdroid/fdroiddata/-/merge_requests/60050)时，复制仓库里的[完整构建配方](https://github.com/shiaho777/web-to-app/blob/main/metadata/com.webtoapp.yml)。将 `commit` 中的版本标签替换为对应的完整提交哈希，只保留最新版本，运行 `fdroid rewritemeta` 和 `fdroid lint`。提交前核对指定提交是否包含修复，版本号是否与宿主一致。指向修复前的标签仍会构建旧代码。

配方会在源码扫描前移除预编译的签名库、MiSans、文档下载示例和开发样例，安装 Rust，再从源码编译四种 Android 架构的签名库。更新应用时请继续使用原安装渠道，保持 Android 签名一致。

## 不要混用模板

带 `-Pfdroid=true` 的 assemble 会重建 F-Droid 版 `webview_shell.apk`，并拷进 `app/src/main/assets/template/`。构建普通 GitHub 或 Play 版本前，需要重新生成模板。去掉 `-Pfdroid` 后运行 `:shell:assembleRelease :app:syncShellTemplateApk`。
