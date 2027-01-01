# 分享 APK

构建 APK,然后打开系统分享面板发送。点击应用卡片上的 ⋯,再点 **分享 APK**。

## 工作方式

1. WebToApp 构建 APK(显示"构建中"提示)。
2. 成功后，报告所用的增量构建模式。
3. 系统分享面板打开，附带 APK,可发送到任意应用。

![通过系统分享面板发送 APK](../screenshots/share.jpg)

## 如果失败

会显示一份诊断报告，含:

- 失败阶段和原因,
- 项目详情,
- 构建日志尾部,
- 最近日志。

你可以复制报告用于排查。

## 说明

- 只构建不分享，用[构建 APK](/zh/guide/app-actions/build-apk)。
- 要源码而不是 APK，用[导出源码](/zh/guide/app-actions/export-apk)。

## 发送前核对版本

要分享已测试过的那一份，打开构建页右上角的历史记录。按版本号查找，点该条记录的分享按钮。给没有 WebToApp 的人发送独立 APK。接收者需要编辑项目时，改用[导出源码](/zh/guide/app-actions/export-apk)，分享前检查敏感配置。

![按版本找到已验证的文件，再点分享](../screenshots/pack-builds.jpg "mark:258,643,45,44")
