# Developer tools

Run these commands from the repository root with Python 3. The checks below leave the catalog and UI baseline unchanged.

| Check | Command |
| --- | --- |
| Compare exported config keys with the shell reader | `python3 scripts/check_config_field_drift.py` |
| Check Compose screens and components against the [UI baseline](ui/ui_design_allowlist.txt) | `python3 scripts/ui/audit_ui_design_system.py --enforce-baseline` |
| Validate plugin metadata and files | `python3 scripts/modules/validate_modules.py` |
| Check submissions using local Git metadata | `python3 scripts/modules/generate_submissions.py --offline --check` |

The [publish workflow](../.github/workflows/modules-publish.yml) uses Git history and GitHub to update `modules/submissions.json`. An offline run cannot resolve pull requests through GitHub. See [Module Market submissions](../modules/README.md) before editing the catalog.

## Build tools

- [Shell strings](generate_shell_strings.py) runs through `:shell:generateShellStrings`. Edit the [translations](../app/src/main/java/com/webtoapp/core/i18n/) in the builder.
- [Sample bundles](build_sample_bundles.py) packages dependencies and updates the [download manifest](../sample-bundles/README.md).
- [Godot preparation](prepare_godot_wasm.py) takes an export directory and an output directory. See the [Godot recipe](https://shiaho777.github.io/web-to-app/developer/recipes).
- [Material Symbols](ui/build_material_symbols.py) requires `fonttools` and writes the font and codepoint index to the builder’s assets. Use `--source-dir` with `rounded.ttf` and `rounded.codepoints` to supply local inputs.

## Device tests

Use a test device or emulator with `adb`. The [WebView benchmark](device/benchmark_webview_startup.py) launches and stops the specified app. The [signing migration test](device/check_signing_migration.py) installs, updates and removes temporary apps to verify that data survives an upgrade.
