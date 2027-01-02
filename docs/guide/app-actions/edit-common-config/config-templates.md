# Config Templates

Save browser settings such as the toolbar, text size and network options for reuse in other projects.

In the [project editor](./), tap **Config Templates** at the far right of the top bar. In Web projects it sits to the right of the globe.

![Tap Config Templates at the end of the top bar](../../../../.github/assets/screenshots/23-web-form.jpg "mark:312,53,33,35")
![Choose Save as template from the menu](../../screenshots/templates.jpg "mark:183,94,165,44")

## Reuse settings in another project

Set the toolbar and page font on one project. Use the top-right template menu to save a template named Reading. Apply it to a second test project and inspect the changes, URL and export settings before saving.

## What a template contains

A template replaces the entire browser configuration (`WebViewConfig`), including toolbar, network and privacy options. In Web projects, check the [web launch mode](./web-launch-mode) after applying it. The name, URL, icon, project files, APK package name and signing key stay with the target project.

## Using templates

- **Save as template** — snapshots the config currently shown in the editor under a name (1–40 chars). Saving again with the same name overwrites the old snapshot.
- **Apply** — select a template from the menu to replace the current browser settings. Review the changes and tap **Save**.
- **Export current config** — writes the editor's config as a `webtoapp-config-template` JSON file (`*.wta-config.json`). **Export** on a saved template writes that snapshot the same way.
- **Import config** — reads that JSON, or a bare `WebViewConfig` object. Unrelated JSON is rejected. A name that already exists gets a numeric suffix. Import also applies the config to the open editor.
- **Manage templates** — rename, export, or delete saved templates.

## Notes

- Templates are stored locally (`config_templates.json` in app storage) and survive app updates.
- The in-app Agent supports `ListConfigTemplates`, `SaveConfigTemplate`, `ApplyConfigTemplate`, `DeleteConfigTemplate`, read-only `ExportConfigTemplate`, and `ImportConfigTemplate`.
