# Manage Plugins

Manage the plugins that run inside your generated apps. Open it from [Toolbox → Manage Plugins](/guide/main-screen/more).

## Try one plugin on one site

1. Search by name in **Toolbox → Manage Plugins**. Open the plugin to check its source, URL rules and permissions. Restore a hidden built-in from the hidden list first.
2. Return to My Apps, choose that plugin in the target [project settings](/guide/app-actions/edit-common-config/extension-modules), save and reload a matching page.
3. Follow the [plugin checklist](/extensions/) to verify it. Rebuild and reinstall an existing standalone APK.

## What you can manage

Tap **Plugin Market** to browse community packages, **Import plugin** to open a file or **New plugin** to write one.

![Find installed and built-in plugins](../../../.github/assets/screenshots/15-plugins.jpg)
![Community plugins in the Discover tab](../../../.github/assets/screenshots/22-market.jpg)

## Manage the library

- Filter by **All**, **Installed** or **Built-in**. Hold and drag an icon or use the sort arrows to reorder entries in a group.
- Tap **⋯ → Entry & panel style** beside a plugin. Choose the toolbar, floating handle or menu for its entry and a bottom sheet, floating window or fullscreen for its panel.
- Use the menu to edit script plugins. For [HCJ plugins](/extensions/js-module), place the page script in the `hcj/page` block of `plugin.html` and the panel UI in the rest of the file.
- Check linked projects before hiding a built-in or deleting an installed plugin.

**Enable plugins in the project editor.** With the switch on and no explicit selection, the project uses installed plugins and visible built-ins. To run just one, tap **Add plugins** and select only that entry. Execution also depends on URL rules and engine support.

## Hide the floating plugin button

For plugins that run automatically, open **Plugins** in the project editor and turn on **Hide floating plugin button**. This option is off by default. When the toolbar is hidden, the puzzle button disappears in the preview and the exported Android app. Plugins keep running. In a multi-site app, the setting applies to all sites.

To open a plugin panel manually, turn the option off or show the browser toolbar. Buttons that plugins add to the page are unaffected. Rebuild and reinstall any existing APK to apply the change.

## Related

- [Userscripts](/extensions/userscript) — the `GM_*` / `GM.*` API reference.
- [API Reference](/extensions/api-reference) — functional/stub status per API.
