# Floating Window

Runs the app in a resizable floating window over other apps.

**Where:** the **Floating window** card in the [Edit Common Config](/guide/app-actions/edit-common-config/) editor.

![Set the floating window width and height](../../../../.github/assets/screenshots/08-editor-floating.jpg)

## Try it and check the result

Try a public page. Open the floating window, move it, restore and close it. If Android asks for overlay access, check which app is requesting it, WebToApp during preview or the installed standalone app.

## Options

- **Enable** — turn on floating-window mode (`floatingWindowConfig.enabled`).
- **Size** — window size percent, or separate width/height percent; lock aspect ratio with a mode (`SCREEN`, `FREE`, `RATIO_16_9`, or custom width:height). Defaults to free resize (`lockAspectRatio = false`, `FREE`), so corner-drag reshapes the window freely unless you lock it.
- **Appearance** — opacity, corner radius, and border style (`NONE`, `SUBTLE`, `GLOW`, `ACCENT`).
- **Title bar** — show title bar, auto-hide it.
- **Minimized** — start minimized, custom minimized icon and size, edge docking.
- **Behavior** — remember position, edge snapping, show resize handle, lock position.

## Notes

- Floating window requires the system overlay permission at runtime.
- When fullscreen mode is also on, the app still opens as a floating window. Fullscreen then hides the browser chrome inside that window.
