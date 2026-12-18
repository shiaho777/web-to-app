# 全屏模式

打开[编辑通用配置](/zh/guide/app-actions/edit-common-config/)中的「浏览显示 → 全屏模式」。启用后可以分别设置顶部状态栏、底部导航栏，以及网页与屏幕边缘之间的距离。

## 选项

- **状态栏常驻**让顶部状态栏保持可见。开启后展开**状态栏自定义**，分别设置浅色和深色模式下的颜色、图标和背景。可以跟随主题或网页顶部颜色，也可以使用透明或自定义颜色。透明和图片背景会覆盖网页内容。
- **显示导航栏**保留底部系统导航栏。
- **刘海 / 挖孔区域**适用于 Android 9 及以上的网页类应用。默认「延伸到刘海区」。如果顶部按钮被遮挡，可选「避开刘海区」，或选择「跟随系统默认」。
- **内容内边距**按 dp 调整网页与边缘的距离。可统一设置，也可以单独调整上、下、左、右四边。

## 与浏览器工具栏的关系

全屏和[浏览器工具栏](/zh/guide/app-actions/edit-common-config/browser-toolbar)互不取消。全屏隐藏的是系统状态栏和导航栏。工具栏自己的开关开着，全屏时它也留在屏幕上。工具栏默认关闭，所以新导出的应用无论是否全屏都没有工具栏。工具栏是一行：标题和地址排在同一行。多网页的抽屉模式把站点菜单并进这一行，不再另占一条栏。

## 网页可用的安全区变量

全屏内容延伸到刘海或挖孔区域时,WebToApp 会把实测的挖孔 inset 以 CSS 自定义属性提供给页面:

- `--wta-safe-area-inset-top`
- `--wta-safe-area-inset-right`
- `--wta-safe-area-inset-bottom`
- `--wta-safe-area-inset-left`

在系统 WebView 上,这些变量在页面首帧前就可用,并会在窗口 inset 变化(旋转、系统栏显隐、进出全屏)时刷新。数值是按屏幕密度换算后的 CSS 像素。

```css
.app-header {
  padding-top: var(--wta-safe-area-inset-top, 0px);
}
```

它们**不是** `env(safe-area-inset-*)`。Android WebView 并不保证为后者提供非零值,较新的 Chromium 即便提供,描述的也是浏览器自身的手势条而非屏幕挖孔。WebToApp 既不注入 `viewport-fit=cover`,也不改写页面的 viewport meta,因此现有 CSS 行为不变。

- 选择**避开刘海区**(`NEVER`)时四个值都是 `0px`:窗口已经退出挖孔区域,再叠加一次 inset 会造成双重偏移。
- 这些值只描述屏幕挖孔,不含状态栏和导航栏;后者请用状态栏与全屏内边距选项处理。
- 需要 Android 9(API 28)及以上才有非零值。更早的设备以及 GeckoView 页面保持 `0px` 回退。

## 说明

- 如果同时开启了[悬浮小窗](/zh/guide/app-actions/edit-common-config/floating-window),应用以小窗打开。全屏不会把它换成全屏页面。
- 当状态栏可见时,启动倒计时/跳过胶囊会落在其下方,绝不被遮挡。
- 底部内容内边距留在物理屏幕边缘。键盘打开时,只保留键盘没有盖住的那一段。键盘比这段更高时,页面贴着键盘。
- 使用系统 WebView 时，透明和跟随页面模式会在首屏绘制后重新取色。导航栏和底部留白跟随页面底边，导航栏图标根据底部背景调整。若状态栏跟随纯色页眉，自动图标模式会参考清晰可读的页眉文字。手动选择的图标颜色优先。主题模式跟随界面配色，自定义模式保留指定颜色。GeckoView 无法采样时沿用之前的栏颜色。
- 顶部和底部标签页只应用一次全屏内容内边距。卡片、抽屉和信息流本来就是这样。
- 全屏**视频**方向(全屏视频播放的横屏/传感器方向,`fullscreenVideoOrientation`)在[特殊设置](/zh/guide/app-actions/edit-common-config/special-settings)中配置。同一卡片还有"视频全屏时隐藏状态栏"(`hideStatusBarInVideoFullscreen`,默认开启):网页视频进入 HTML5 全屏时,即使"全屏显示状态栏"开启也会强制隐藏状态栏。
- Android 10 及以下的键盘避让走经典窗口缩放路径;键盘调整模式见[特殊设置](/zh/guide/app-actions/edit-common-config/special-settings)。
- **避开刘海区**让整个窗口退出挖孔区域,是网页顶部按钮被遮挡时可靠的解法:Android WebView 并不保证为 CSS `env(safe-area-inset-*)` 提供非零值,而上面的全屏内容内边距是固定 dp,不是实测的挖孔尺寸。媒体与画廊播放器仍保持各自的全出血行为。
- Android 15(API 35)起强制边到边显示,而以 Android 16 为目标的应用连退出选项也已停用。WebToApp 已调用 `enableEdgeToEdge()` 并关闭状态栏对比度蒙层,窗口层配置是到位的;WebView 容器本身仍没有实测的系统栏内边距 —— 上面的刘海模式与安全区变量是目前支持的两种避让手段。
