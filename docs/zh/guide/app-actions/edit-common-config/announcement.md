# 弹窗公告

在生成的应用中，于可配置的时机显示公告对话框。

**位置**　[编辑通用配置](/zh/guide/app-actions/edit-common-config/)编辑器中的 **公告** 卡片。

![编辑公告内容并预览弹窗](../../screenshots/announcement.jpg "mark:21,367,318,115")

## 试用与检查

先在「内容」填写标题「新版使用说明」和一行正文，点预览检查换行。把时机设为启动时，启用只显示一次。保存后连续启动两次，确认第一次显示、第二次跳过。

## 选项

- **启用**　打开公告(`announcementEnabled`)。
- **内容**　标题和正文。正文可为纯文本或 HTML(`announcementContentIsHtml`)。
- **链接**　可选的操作链接，带自定义文本。
- **模板**　视觉样式(`MINIMAL`、`XIAOHONGSHU`、`GRADIENT`、`GLASSMORPHISM`、`NEON`、`CUTE`……)。
- **时机**　启动时、按间隔，或无网络时显示。
- **只显示一次 / 需要确认**　控制重复行为以及用户是否必须确认。

## 说明

- 公告按应用配置，并随导出的 APK 一起发布。
