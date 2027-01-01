# Plugins

Attaches plugins (HCJ packages, userscripts, MV3 Chrome extensions) to the app.

**Where:** the **Plugins** card in the [Edit Common Config](/guide/app-actions/edit-common-config/) editor, and the same card in the multi-site editor.

![Choose which plugins run in this project](../../screenshots/plugins.jpg "mark:224,245,118,42")

## Try it and check the result

To test one plugin, turn on plugins in the project, tap **Add plugins** and select only that plugin. Save and reload a matching URL. Use the [heading outline example](/extensions/) to compare the result.

## Options

- **Enable** — turn plugins on for this app. In a Multi-Site app, plugin controls, commands and badges follow the active site. Switching to a site with plugins disabled hides the controls in both preview and the exported app.
- **Selected plugins** — choose which installed plugins run in this app. With nothing picked, the plugins turned on in Manage Plugins run here. A picked list runs only those.
- **Host style** — where plugin entries live (toolbar / floating handle / menu) and how panels open (bottom sheet / floating window / fullscreen).

## Notes

- Manage and create plugins in [Manage Plugins](/guide/more-features/extension-modules).
- To author plugins, see [Plugin Authoring](/extensions/).
