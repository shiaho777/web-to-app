# 长按菜单

配置长按页面内容时显示的上下文菜单。

**位置**　[编辑通用配置](/zh/guide/app-actions/edit-common-config/)编辑器中的 **长按菜单** 卡片。

![选择长按菜单样式并预览操作](../../screenshots/long.jpg)

## 试用与检查

用同时有图片、普通文字和链接的页面测试。分别长按三处，核对出现的操作。某个站点自己接管了长按时，再换一个简单页面对照。

## 选项

- **样式**(`longPressMenuStyle`):
  - `DISABLED`　无长按菜单(同时禁用)
  - `SIMPLE`
  - `FULL`
  - `IOS`
  - `FLOATING`
  - `CONTEXT`
- **空长按时不震动**(`longPressHapticOnActionOnly`):默认关闭。只在长按菜单本身打开时才显示这一行。打开后，长按弹出本菜单时，在长按判定成立的那一刻震动，不等菜单面板出现。网页自己处理的长按(选中文字、网页自己的菜单)仍然震动。两边都没有的长按保持安静。预览和导出的 APK 都作用于系统 WebView。

## 说明

- 选择 `DISABLED` 以外的任意样式都会启用长按菜单(`longPressMenuEnabled`)。
