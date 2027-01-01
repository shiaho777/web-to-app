# Google Play

要把应用提交到 Google Play，请在「我的应用」打开 **[工具箱 → Google Play](/zh/guide/main-screen/more)**，导出签名的 Android App Bundle（AAB）。如果只想把应用发给别人安装，请用[构建 APK](/zh/guide/app-actions/build-apk)。

## 导出前先检查

| 项目或设置 | 处理方式 |
| --- | --- |
| 网页、多站点、HTML、离线包、前端、媒体画廊 | 可进入 AAB 导出流程，继续检查加密方式和项目配置 |
| Node.js、PHP、Python、Go、WordPress | 只能分发 APK。这些类型需要在设备上执行随包附带的服务程序 |
| 资源加密已关闭 | 无需调整密钥来源 |
| 资源加密已开启 | 在「密钥来源」中选 **内置密钥（商店安全）**。「签名绑定」会阻止导出 |

**为什么签名绑定会阻止导出？** 这种模式依赖构建时的签名证书解密资源。商店重新签名后，安装到手机上的应用可能无法读取这些资源。打开 **构建 APK → 应用功能 → 资源加密 → 密钥来源**，切换为内置密钥，或关闭资源加密，再回到 Google Play 页面检查。

多站点应用不会把其他项目的服务端运行时打进包里。如果站点引用了这类项目，导出时会使用它的网址。请确认收件人的设备能直接访问该地址。

![导出 AAB 前检查所选项目](../screenshots/play.jpg)

## 导出 AAB

1. 核对当前应用的包名、版本和签名。需要切换项目时点 **更换应用**。也可以从指定项目的「构建 APK」页面进入。
2. 查看检查结果，先解决阻止导出的问题，再逐项核对警告。发布更新时，确认使用了该应用的上传密钥。
3. 点 **导出 AAB**。WebToApp 会按需构建 APK，在本机组装并签名 AAB。导出过程中可以取消。
4. 完成后保存或分享 `.aab` 文件。要再次取用，查看此页最近的导出记录或[文件管理](/zh/guide/more-features/file-manager)。

导出成功表示文件已生成。上传到 Play Console 后，仍需完成商店的发布和审核流程。

## APK 和 AAB 的目标版本

常规 APK 默认使用 `minSdk` 23 和 `targetSdk` 35，可以在 [APK 导出配置](/zh/guide/app-actions/edit-common-config/apk-export)中提高最低版本或调整目标版本。服务端项目的 APK 固定使用 `targetSdk` 28。WebToApp 在生成 AAB 时把目标版本设为 36，无需为了导出 AAB 修改 APK 的目标版本。
