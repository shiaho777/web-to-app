# Fullscreen Mode

Open **Browsing → Fullscreen Mode** in [Edit Common Config](/guide/app-actions/edit-common-config/). Enable fullscreen to control the system bars and the space between the page and the edges of the screen.

![Fullscreen Mode with status and navigation bars hidden](../../../../.github/assets/screenshots/07-editor-fullscreen.jpg)

## Try it and check the result

Hide only the status bar first. Test a page with a top button and a bottom input in portrait, landscape and with the keyboard visible. Check insets and immersive settings if system bars cover controls.

## Options

- **Always show status bar** keeps the top bar visible. Enable it and expand **Customize status bar** to set colors, icons and backgrounds separately for light and dark modes. Choose theme, page color, transparent or custom color. Transparent and image backgrounds overlay the page.
- **Show Navigation Bar** keeps the bottom system bar visible.
- **Display cutout** applies to web-based apps on Android 9 and later. The default is **Extend into cutout**. If a notch covers buttons, try **Avoid cutout area** or **Use system default**.
- **Content Padding** sets one inset from 0 to 48 dp. Turn on **Set each side separately** to use four sliders. Turning it off clears individual overrides and restores the previous uniform value.
- Fullscreen and the toolbar can be enabled together. Android adds the insets around the space left by the toolbar. Desktop apps use JavaScript to add the corresponding CSS pixel padding. Changes to fullscreen and padding on the build screen are saved to the project.

## Interaction with the browser toolbar

Fullscreen and the [browser toolbar](/guide/app-actions/edit-common-config/browser-toolbar) are independent. Fullscreen hides the system status and navigation bars. The toolbar stays visible whenever its own switch is on, including in fullscreen. It is off by default, so a freshly exported app has no toolbar in or out of fullscreen. The bar is a single row: the title and the address share that line. In multi-web drawer mode the site menu joins this bar instead of adding a second one.

## Safe area insets in web content

When fullscreen content draws into the notch or punch-hole area, WebToApp publishes the measured display-cutout insets to the page as CSS custom properties:

- `--wta-safe-area-inset-top`
- `--wta-safe-area-inset-right`
- `--wta-safe-area-inset-bottom`
- `--wta-safe-area-inset-left`

They are available before the page's first paint on System WebView builds and refresh when the window insets change (rotation, system-bar visibility, fullscreen transitions). Values are CSS pixels converted from platform pixels using the display density.

```css
.app-header {
  padding-top: var(--wta-safe-area-inset-top, 0px);
}
```

With **Extend into cutout** and the status bar hidden, System WebView pages using `env(safe-area-inset-top)` can start at the top of the screen. Your configured content padding still applies. To keep a particular button clear of the camera, use the measured `--wta-safe-area-inset-top` on that control. WebToApp leaves the page's viewport and CSS intact.

If you keep the status bar visible or choose another cutout mode, the web engine handles the standard CSS safe area as usual. Side and bottom insets are preserved.

- With **Avoid cutout area** (`NEVER`) all four values are `0px`: the window is already outside the cutout region, and applying a second inset would double the offset.
- The values describe the display cutout only, not the status or navigation bars. Use the status-bar and fullscreen padding options for those.
- Non-zero values require Android 9 (API 28) or newer. Older devices and GeckoView-based pages keep the `0px` fallback.

## Notes

- If the [floating window](/guide/app-actions/edit-common-config/floating-window) is also on, the app opens as that window. Fullscreen does not replace it.
- When the status bar is visible, the splash countdown/skip chip sits below it so it is never covered.
- The bottom content padding stays on the physical screen edge. Opening the keyboard keeps only the part of that band the keyboard does not cover. Once the keyboard is taller than the band, the page sits flush on the keyboard.
- In System WebView, transparent and follow-page modes sample the page again after the first paint. The navigation bar and bottom padding follow the visible bottom edge. Navigation icons adapt to that background. When the status bar follows a solid header, automatic icons follow its legible text. Manual icon choices take priority. Theme mode follows the interface palette and custom mode keeps your color. GeckoView keeps the previous bar colors when sampling is unavailable.
- Top and bottom tab pages use the fullscreen content padding once. Cards, the drawer, and the feed already did.
- Fullscreen **video** orientation (landscape/sensor for fullscreen video playback, `fullscreenVideoOrientation`) is configured under [Special Settings](/guide/app-actions/edit-common-config/special-settings). The same card also has **hide status bar in video fullscreen** (`hideStatusBarInVideoFullscreen`, on by default), which force-hides the status bar while a web video is in HTML5 fullscreen even when "show status bar in fullscreen" is on.
- Keyboard-avoidance behavior below Android 11 uses the classic window-resize path; see [Special Settings](/guide/app-actions/edit-common-config/special-settings) for the keyboard adjust mode.
- **Avoid cutout area** keeps the whole window out of the notch region. This is the reliable fix for pages whose top buttons are obscured: CSS `env(safe-area-inset-*)` is not populated reliably by Android WebView, and the fullscreen content padding above is a fixed dp value rather than a measured cutout inset. Media and gallery player screens keep their own full-bleed behavior.
- Android 15 (API 35) and later enforce edge-to-edge, and the opt-out attribute is disabled for apps targeting Android 16. WebToApp already calls `enableEdgeToEdge()` and disables the status-bar contrast scrim, so the window layer is configured correctly. The WebView container itself still has no measured system-bar padding — the cutout mode and the CSS variables above are the two supported ways to keep web content clear of those regions.
