# Splash screen

Enable **Basic → Splash Screen** in [Edit Common Config](/guide/app-actions/edit-common-config/). Choose an image, video or Lottie animation to preview it in the editor. The APK includes the media and can encrypt it with your other assets.

![Preview the splash screen and set its duration](../../../../.github/assets/screenshots/09-editor-toggles.jpg "mark:22,435,313,70")

## Check the skip button and countdown

Choose a local picture, set a three-second duration and allow skipping. Check cropping and the countdown in preview. Cold-start the rebuilt APK and tap Skip to check that the home page opens.

## Use a Lottie animation

1. Select **Lottie JSON** and open a local `.json` file. Embed all images in the file and convert expressions to keyframes when exporting the animation.
2. Pause, resume or replay the preview. Choose a background color. The default is white.
3. Choose **Center** to keep the original size, **Fit screen** to show the entire animation or **Fill Screen** to cover the display and crop the edges.
4. Set the playback speed (0.25× to 3×) and play count (1 to 10). Check the total duration below the sliders. A three-second animation played twice at 1.5× lasts four seconds.
5. Save and launch the app to check the result on your device. If import fails, the editor keeps your previous media.

Android supports a single JSON file up to 8 MiB, with a source duration of up to five minutes and up to 4,194,304 pixels across all embedded images. External images, ZIP archives and .lottie packages are unsupported. For desktop builds, choose an image or video or disable the splash screen.

## Use an image or video

- For images, choose a display duration from one to five seconds.
- For videos, trim the playback range and choose whether to play audio.
- Turn on **Fill Screen** to crop the edges or leave it off to show the entire frame.

## Skipping, countdown and orientation

All three media types support landscape display. Allow skipping to let users tap the splash to enter the app early. You can hide the countdown independently. With both options off, the corner stays empty and the app opens automatically when playback finishes.
