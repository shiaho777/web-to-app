# 隐私与加固

隐私、伪装和加固能力的主题索引。每一项都在[编辑通用配置](/zh/guide/app-actions/edit-common-config/)的某张卡片中配置 —— 点链接看详解。

## 发给别人之前

1. 用测试账号打开首页，检查是否带有个人资料、内部地址或自动填入的凭据。
2. 在[导出配置](/zh/guide/app-actions/edit-common-config/apk-export)中核对权限，按实际用途保留。导出源码和备份另行保管。
3. 安装新包，检查首次打开时的权限请求和激活提示。需要商店分发时，再检查[资源加密与 AAB 兼容性](/zh/guide/more-features/google-play)。

## 访问门控

- [激活码验证](/zh/guide/app-actions/edit-common-config/activation) —— 本地或远程激活码。

![本地激活码和验证方式](../../../../.github/assets/screenshots/zh/06-editor-activation.jpg)

## 去广告

- [广告拦截](/zh/guide/app-actions/edit-common-config/ad-blocking) —— hosts 规则和订阅(在 [Hosts 拦截](/zh/guide/more-features/hosts-adblock)中管理列表)。

## 伪装

- [设备伪装](/zh/guide/app-actions/edit-common-config/device-disguise) —— 设备级属性伪造。
- **浏览器指纹伪装**(50+ 维)和 **内核伪装** —— 在[高级设置](/zh/guide/app-actions/edit-common-config/advanced-settings)中。

![为项目选择设备类型](../screenshots/device.jpg)

## 加密与加固

- **资源加密** 与 **运行时加固**(反调试、反 Frida、DEX 篡改)—— 构建时选择;见 [APK导出配置](/zh/guide/app-actions/edit-common-config/apk-export)和[构建 APK](/zh/guide/app-actions/build-apk)。
