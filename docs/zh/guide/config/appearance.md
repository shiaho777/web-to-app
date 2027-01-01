# 外观

在[编辑通用配置](/zh/guide/app-actions/edit-common-config/)中调整单个项目的外观。要修改构建器本身的主题和字号，请打开 [外观](/zh/guide/main-screen/dark-light)。

## 布局与边框

- [浏览器工具栏](/zh/guide/app-actions/edit-common-config/browser-toolbar) —— 应用内工具栏可见性与各项。
- [全屏模式](/zh/guide/app-actions/edit-common-config/fullscreen) —— 沉浸式、状态栏颜色和导航栏显示。
- [屏幕方向](/zh/guide/app-actions/edit-common-config/orientation) —— 竖屏/横屏/传感器模式。
- [保持屏幕常亮](/zh/guide/app-actions/edit-common-config/keep-screen-on) —— 常亮模式、超时、亮度。
- [悬浮小窗](/zh/guide/app-actions/edit-common-config/floating-window) —— 可调整大小的浮窗。
- [长按菜单](/zh/guide/app-actions/edit-common-config/long-press-menu) —— 上下文菜单样式。
- [网页字体大小与页面缩放](/zh/guide/app-actions/edit-common-config/advanced-settings)分别调整文字和整页的大小。

![隐藏状态栏和导航栏的全屏模式](../../../../.github/assets/screenshots/zh/07-editor-fullscreen.jpg)
![预览工具栏并选择按钮](../screenshots/toolbar.jpg "mark:14,277,332,134")

## 系统控件强调色 {#control-accent}

在**编辑通用配置 → 浏览显示**中开启**系统控件强调色**，点击**浅色模式**选择预设色或输入 `#DC195D` 这样的色值。需要单独指定深色时，关闭**深色模式沿用浅色模式的颜色**。在预览中长按文字即可检查选字手柄的颜色。

强调色用于系统 WebView 中跟随主题的控件，例如选字手柄和日期选择器。Android 10 及以下使用最接近的预设色。输入法、GeckoView 原生控件、Custom Tabs 和 TWA 不受影响。

要修改文字选中后的背景，单独开启**自定义网页选区背景色**。此功能需要 JavaScript。输入 `#RRGGBB` 可设置纯色，`#AARRGGBB` 可指定透明度。例如，`#40FFC107` 会显示半透明琥珀色。网站样式或内容策略可能影响实际效果。

两个开关默认关闭。点击**恢复默认**可重置两项设置。已导出的应用需要重新构建才能应用更改。

## 媒体与内容

- [启动动画](/zh/guide/app-actions/edit-common-config/splash) —— 图片/视频启动、跳过、裁剪。
- [背景音乐](/zh/guide/app-actions/edit-common-config/bgm) —— 播放列表、歌词、样式。
- [弹窗公告](/zh/guide/app-actions/edit-common-config/announcement) —— 公告模板与时机。
- [网页自动翻译](/zh/guide/app-actions/edit-common-config/translate) —— 页内翻译叠加层。
