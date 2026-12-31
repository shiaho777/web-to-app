# Contributing

Use the [repository contribution guide](https://github.com/shiaho777/web-to-app/blob/main/.github/CONTRIBUTING.md) for Android setup, coding conventions and the review process. Write GitHub issues, pull requests and delivery comments in English.

| Change | Where to start |
| --- | --- |
| Report a bug or suggest a feature | [GitHub Issues](https://github.com/shiaho777/web-to-app/issues). Include steps, expected behavior and actual results. Specify preview, launcher APK, standalone APK or desktop archive. Include OS, architecture, engine and launcher release for desktop issues. |
| Add or revise a screen | [Editor cards and settings search](/developer/editor-ui) and [localization](/developer/i18n) |
| Change a shared setting or interaction | [Development standards](/developer/standards) and [architecture](/developer/architecture) |
| Change desktop apps | [Desktop pipeline](/developer/desktop-export). Identify the builder assets, launchers or runtime packs to update |
| Change Android export behavior | [Config field checks](/developer/config-drift), [shell sync](/developer/shell-sync) and [verification commands](/developer/recipes#verify-commands) |
| Publish a plugin | [Plugin submission guide](https://github.com/shiaho777/web-to-app/blob/main/modules/README.md) |

## Provide a reproducible case

Include a minimal project type, setting values and steps. Give expected and observed results, distinguishing emulators, physical phones and target computers. Identify the builder and freshly exported app versions. Remove credentials, project keys, personal paths and sensitive archives before sharing.

## Update the docs

Keep corresponding pages in `docs/` and `docs/zh/` in sync. When adding a page, update both sidebar labels and the shared navigation in `docs/.vitepress/config.ts`. Keep existing URLs when renaming a menu item.

From the repository root, run the same build as the documentation workflow.

```bash
cd docs
npm ci
npm run build
npm run preview
```

Open the local URL printed by VitePress. Follow the sidebar links in both languages and verify any links to headings.

## Submit a change

External contributors use pull requests. For coding agents in the maintainer’s checkout, [AGENTS.md](https://github.com/shiaho777/web-to-app/blob/main/AGENTS.md) describes the documentation-only delivery exception. Changes that include code, build configuration or version metadata follow the regular review process unless the maintainer explicitly requests a direct push.
