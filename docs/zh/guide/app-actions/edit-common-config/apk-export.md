# APK 导出配置

在[项目编辑器](./)顶部点 **导出**，可分别展开两组设置。

- [应用与构建](./app-build) 包含应用标识、构建选项和签名。更新应用前，在这里核对包名、版本和签名密钥。
- [运行与权限](./runtime-permissions) 包含文件与日志、网络信任、性能优化和权限配置。使用 TWA 或 Custom Tabs 时，这里只显示文件与日志。

![两组导出设置同时展开](../../screenshots/apk.jpg)

## 按任务查找

| 设置 | 所在分组 |
| --- | --- |
| <span id="更新前核对应用标识"></span>[更新前核对应用标识](./app-build#更新前核对应用标识) | 应用与构建 |
| <span id="应用标识"></span>[应用标识](./app-build#应用标识) | 应用与构建 |
| <span id="说明"></span>[Google Play 目标版本](./app-build#说明) | 应用与构建 |
| <span id="签名"></span>[签名](./app-build#签名) | 应用与构建 |
| <span id="静态-saep-策略"></span>[静态 SAEP 策略](./app-build#静态-saep-策略) | 应用与构建 |
| <span id="公开原生首屏"></span>[公开原生首屏](./app-build#公开原生首屏) | 应用与构建 |
| <span id="文件提供器"></span>[文件提供器](./runtime-permissions#文件提供器) | 运行与权限 |
| <span id="网络信任"></span>[网络信任](./runtime-permissions#网络信任) | 运行与权限 |
| [性能优化](./runtime-permissions#性能优化) | 运行与权限 |
| <span id="明文流量策略"></span>[明文流量策略](./runtime-permissions#明文流量策略) | 运行与权限 |
| <span id="运行时权限"></span>[运行时权限](./runtime-permissions#运行时权限) | 运行与权限 |
| <span id="点击推送打开指定页面"></span>[点击推送打开指定页面](./smart-notifications#点击推送打开指定页面) | 功能 → 智能通知 |

## 在构建页选择功能

这些在你[构建 APK](/zh/guide/app-actions/build-apk)时选择。

- **资源加密** PBKDF2 + AES-256-GCM，可选自定义密码。加密的 HTML 站点以密文留在 APK 里，每次请求在内存中解密。
- **隔离** 按应用隔离存储/WebRTC/Canvas/Audio/WebGL/字体/头部/IP。指纹以手机身份出现，请求的 User-Agent 与客户端提示一致。已保存的桌面指纹会在下次启动时换掉。自定义 User-Agent、桌面模式和桌面内核风味保持你的设置。
- **后台运行** 保持服务存活(`backgroundRunConfig`)。
- **智能通知** 打开后自动接收网页通知，服务器地址可留空。详见[智能通知](./smart-notifications)。
- **强制完整构建** 跳过增量缓存。
