# Long-press Menu

Configures the context menu shown when long-pressing page content.

**Where:** the **Long-press menu** card in the [Edit Common Config](/guide/app-actions/edit-common-config/) editor.

![Choose a long-press menu and preview its actions](../../screenshots/long.jpg)

## Try it and check the result

Use a page with an image, plain text and a link. Long-press each and compare the actions. If the site handles long presses itself, try a simple page for comparison.

## Options

- **Style** (`longPressMenuStyle`):
  - `DISABLED` — no long-press menu (also disables it)
  - `SIMPLE`
  - `FULL`
  - `IOS`
  - `FLOATING`
  - `CONTEXT`
- **No haptic on an empty long-press** (`longPressHapticOnActionOnly`): off by default. It only appears while the long-press menu itself is on. When it is on, a long-press that opens this menu vibrates on the press itself, before the sheet appears. A long-press the page handles, such as selecting text or opening the page's own menu, still vibrates. A long-press that does neither stays quiet. The option applies to the system WebView in preview and in the built APK.

## Notes

- Choosing any style other than `DISABLED` enables the long-press menu (`longPressMenuEnabled`).
