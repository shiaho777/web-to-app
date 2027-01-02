# Appearance

Change these settings for each project in [Edit Common Config](/guide/app-actions/edit-common-config/). For the builder’s own theme and font size, open [Appearance](/guide/main-screen/dark-light).

## Layout & chrome

- [Browser Toolbar](/guide/app-actions/edit-common-config/browser-toolbar) — in-app toolbar visibility and items.
- [Fullscreen Mode](/guide/app-actions/edit-common-config/fullscreen) — immersive mode, status bar colors and navigation bar visibility.
- [Screen Orientation](/guide/app-actions/edit-common-config/orientation) — portrait/landscape/sensor modes.
- [Screen Always On](/guide/app-actions/edit-common-config/keep-screen-on) — awake mode, timeout, brightness.
- [Floating Window](/guide/app-actions/edit-common-config/floating-window) — resizable floating window.
- [Long Press Menu](/guide/app-actions/edit-common-config/long-press-menu) — context menu style.
- [Webpage Text Size and page zoom](/guide/app-actions/edit-common-config/advanced-settings) adjust the text or the whole page.

![Fullscreen Mode with status and navigation bars hidden](../../../.github/assets/screenshots/07-editor-fullscreen.jpg)
![Preview the toolbar and choose its buttons](../screenshots/toolbar.jpg "mark:21,292,316,213")

## System control accent {#control-accent}

![Set colors for system controls and selected webpage text](../screenshots/accent.jpg)

In **Edit Common Config → Display**, turn on **System control accent**. Tap **Light Mode** to choose a preset or enter a color such as `#DC195D`. To choose another color for dark mode, turn off **Use the light color in dark mode**. Long-press text in the preview to check the handles.

Android WebView uses this accent for themed controls such as selection handles and date pickers. Android 10 and earlier use the nearest preset. The accent does not change the keyboard, GeckoView controls, Custom Tabs or Trusted Web Activities.

For the highlight behind selected text, enable **Custom text selection on web pages** separately. This requires JavaScript. Use `#RRGGBB` for a solid color or `#AARRGGBB` for transparency. For example, `#40FFC107` gives a translucent amber highlight. Site styling or content restrictions can affect the result.

Both switches start off. **Restore Default** resets both. Rebuild previously exported apps to apply changes.

## Media & content

- [Splash Screen](../app-actions/edit-common-config/splash) supports images, video and Lottie animations with skip and countdown controls.
- [Background Music](/guide/app-actions/edit-common-config/bgm) — playlists, lyrics, styling.
- [Popup Announcement](/guide/app-actions/edit-common-config/announcement) — announcement templates and timing.
- [Webpage Auto Translation](/guide/app-actions/edit-common-config/translate) — in-page translation overlay.
