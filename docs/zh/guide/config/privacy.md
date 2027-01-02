# 隐私与加固

发布前分别检查网站内容、项目设置和最终安装包。

## 发给别人之前

1. 用测试账号打开首页，检查是否带有个人资料、内部地址或自动填入的凭据。
2. 在[运行与权限](/zh/guide/app-actions/edit-common-config/runtime-permissions)中核对权限，按实际用途保留。导出源码和备份另行保管。
3. 安装新包，检查首次打开时的权限请求和激活提示。需要商店分发时，再检查[资源加密与 AAB 兼容性](/zh/guide/more-features/google-play)。

## 按用途选择设置

| 需要解决的问题 | 操作 |
| --- | --- |
| 限制谁能进入应用 | **功能 → [激活码](../app-actions/edit-common-config/activation)**。本地验证适合离线使用，设备数量限制需要在线验证 |
| 拦截指定请求 | 在[Hosts 拦截](../more-features/hosts-adblock)下载列表，再在项目里开启[广告拦截](../app-actions/edit-common-config/ad-blocking)并选择订阅 |
| 检查不同设备上的页面布局 | 选择[设备伪装](../app-actions/edit-common-config/device-disguise)中的设备类型，核对页面宽度、菜单和输入框 |
| 每次启动都清理登录状态 | 在 **高级设置 → 离线与缓存** 检查新会话选项。启用前先确认无需保留网页数据 |
| 给导出的资源加密 | 在[构建页面](../app-actions/build-apk)打开 **独立 APK → 应用功能 → 资源加密**。计划提交商店时检查密钥来源 |

![本地激活码和验证方式](../../../../.github/assets/screenshots/zh/06-editor-activation.jpg)
![为项目选择设备类型](../screenshots/device.jpg)
