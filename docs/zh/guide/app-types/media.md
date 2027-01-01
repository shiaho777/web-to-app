# 媒体

在**创建应用 → 媒体画廊**添加图片或视频。只有一个文件且未建文件夹时，可在[单项播放](/zh/guide/app-types/media)和[画廊](/zh/guide/app-types/gallery)之间切换。添加多项素材或使用目录时进入画廊模式。旧项目保留原来的播放方式。

![单项播放模式中的一张图片](../screenshots/media.jpg)

## 适用场景

单图查看器、课程媒体,或循环播放的标牌式视频。

## 变体

- **图片** —— 全屏显示一张图片。
- **视频** —— 播放视频,可配置播放选项。

## 核心配置

由 `MediaConfig` 支撑。

### 来源

- **媒体路径**(`mediaPath`)—— 打包进应用的本地媒体文件(可选加密)。

### 播放

- **自动播放**(`autoPlay`)—— 启动时开始播放。
- **循环**(`loop`)—— 重复播放。
- **启用音频**(`enableAudio`)—— 声音开/关。

### 显示

- **铺满屏幕**(`fillScreen`)—— 裁剪铺满 vs 适应。
- **方向**(`orientation`)—— 竖屏/横屏。
- **背景色**(`backgroundColor`)。
- **保持屏幕常亮**(`keepScreenOn`)。

## 说明

- 预览直接启动媒体播放器 activity(而非 WebView)。
- 媒体*集合*请用[画廊](/zh/guide/app-types/gallery)。
