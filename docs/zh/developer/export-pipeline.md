# Android 导出管线

导出管线把 `WebApp` 模型变成已签名的 APK。它位于 `app/src/main/java/com/webtoapp/core/apkbuilder/`。

Windows、macOS 和 Linux 使用单独的[桌面导出管线](/zh/developer/desktop-export)。两条管线从同一个项目读取设置，配置格式和模板各自维护。

## 关键类

| 文件 | 角色 |
| --- | --- |
| `ApkBuilder.kt` | 协调资源准备、组装、签名和产物发布。 |
| `ApkConfigMapper.kt` | 通过 `WebApp.toApkConfig(...)` 把编辑器配置映射到导出模型。 |
| `MultiWebExport.kt` / `PluginExport.kt` | 解析关联站点和插件配置。 |
| `ApkBuildInputs.kt` | 统一预检、缓存、打包和校验使用的项目目录与媒体清单。关联网页项目的源目录也参与内容指纹计算。 |
| `UnsignedApkAssembler.kt` | 执行构建计划。缓存不可用或内容覆盖失败时，从原始模板重新组装。取消操作会停止构建。 |
| `ApkConfig.kt` | 主配置 schema:`data class ApkConfig(meta, activation, adBlock, webView, proxy, dns, nodejs, phpApp, pythonApp, goApp, multiWeb, ...)`。导出 APK 能编码的一切。 |
| `ApkConfigJsonFactory.kt` | 把 `ApkConfig` 序列化为 shell 读取的 assets JSON;含 `ApkConfigValidator`。 |
| `ApkTemplate.kt` / `ShellTemplateProvider.kt` | 定位并加载 shell 模板 APK。 |
| `ApkBuildCache.kt` | 增量重建;定义 `enum class IncrementalBuildMode`(`ModifyApkMode` 只覆盖 `FULL`/`CONTENT_OVERLAY`)。 |
| `AxmlEditor` / `AxmlRebuilder` | 编辑/重建二进制 AndroidManifest(AXML)。 |
| `ArscEditor` / `ArscRebuilder` | 编辑/重建二进制资源表(resources.arsc)。 |
| `JarSigner.kt` | 直接用 `com.android.apksig` 库为 APK 签名(`ApkSigner`,V1/V2/V3 开关)。 |
| `ZipAligner` / `ZipUtils` | zip 对齐与底层 zip 操作。 |
| `ElfAligner16k.kt` | 为原生 `.so` 文件做 16KB 页 ELF 对齐。 |
| `RuntimeAssetEmbedder.kt` | 把运行时资源(Node/PHP/Python/Go)注入 APK。 |
| `NetworkSecurityConfigBuilder.kt` | 生成网络安全配置 XML。 |

相关:`core/playstore/aab/` 负责 AAB/Play 打包;`core/crypto/`(`AssetEncryptor`、`EncryptedApkBuilder`、`KeyManager`)负责资源加密。

## 流程

```text
WebApp(编辑器模型)
  → WebApp.toApkConfig()          [ApkConfigMapper.kt]
  → ApkConfig                     [类型化 schema,*Block 子对象]
  → ApkConfigJsonFactory          [序列化为 app_config.json]
  → 嵌入模板 assets
  → 修改 AXML / ARSC(身份、权限、图标)
  → 嵌入运行时资源(如果是服务端运行时)
  → 签名(V1/V2/V3)
  → 输出 APK
```

## `ApkConfig` 结构

`ApkConfig` 由一个 `MetaBlock` 加数十个功能块组成(`WebViewBlock`、`ProxyBlock`、`DnsBlock`、`NodejsBlock`、`PhpAppBlock`、`PythonAppBlock`、`GoAppBlock`、`MultiWebBlock`、`AdBlockBlock`……)。`ApkConfig` 上的便捷 getter 把它们扁平化(`appName`、`targetUrl`、`adBlockEnabled`……)。

`ApkConfigJsonFactory` 产生的 JSON 字段名**必须匹配** shell 配置类中的 `@SerializedName` 注解 —— 见[配置字段漂移](/zh/developer/config-drift)。

## 增量重建(`ApkBuildCache`)

三种模式(`enum class IncrementalBuildMode`):

| 模式 | 含义 |
| --- | --- |
| `FULL` | 从模板重建。加密构建恒用此模式。 |
| `CONTENT_OVERLAY` | 仅应用内容变化;叠加到先前构建之上。 |
| `REUSE_UNSIGNED` | 对先前构建的未签名 APK 重新签名。 |

规则:

- 缓存键是**内容稳定哈希** —— 绝不用 mtime。
- 模板 / 条目身份必须内容稳定。
- 加密构建总是强制全量重建。
- **不要**把已签名或已改名的 APK 当作模板喂回全量 `modifyApk`。

## 原生库嵌入

- **Node.js** 导出必须嵌入 `libnode_bridge.so` + `libnode.so`(经 `ElfAligner16k` 16KB 对齐)+ `libc++_shared.so`。
- **Go** 导出必须嵌入 `libgo_exec_loader.so`。

缺少任何原生库都会在运行时导致 `loadNode` / `loadJniBridge` 失败。

## Chrome 扩展资源

应用启用 Chrome 扩展时，导出会把每个解包后的扩展写入 `assets/extensions/<EXT_ID>/`。开启资源加密时写入 `.enc`，shell 通过 `AssetDecryptor` 读取。扩展目录会参与增量构建指纹，因此重装或更新扩展会触发重建，而不是复用旧资源。
