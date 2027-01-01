# Edit Core Config

On My Apps, tap **⋯ → Edit Core Config** on the card to change files, the entry point or startup settings.

For the [checklist](/guide/offline-checklist), choose **Edit Core Config → ZIP Import** to replace all three files. Use **Edit Common Config** for the name or icon. Web projects combine both in **Edit**.

![Two editing choices on the HTML project card](../screenshots/pack-menu.jpg "mark:16,546,327,46")
![Edit individual files or import a replacement ZIP](../screenshots/pack-core.jpg "mark:17,189,325,45|19,286,322,169")

See the [update and version history walkthrough](/guide/update-app). For Gallery, the same menu opens media and playback options.

![Choose Edit Core Config on a gallery project](../screenshots/media-menu.jpg)
![Configure gallery layout and playback](../screenshots/gallery-settings.jpg)

## What it edits

The type-specific creation form, reused as an editor. Follow each link to the full, sub-categorized field reference:

| App type | Core config covers |
| --- | --- |
| [Web](/guide/app-types/web) | Target & engine, user agent & display, injection, popups *(Web has a single combined editor — see note)* |
| [Multi-Web](/guide/app-types/multi-web) | Sites (name/URL/type/icon/theme/selectors), layout & display, refresh, shared injection |
| [HTML](/guide/app-types/html) | Source, entry file, load mode & port, capabilities, appearance |
| [Offline Pack](/guide/app-types/offline-pack) | Crawl scope, filtering, network |
| [Frontend](/guide/app-types/frontend) | Build output, framework, toolchain |
| [PHP](/guide/app-types/php) | Project, server (port/env), dependencies & extensions |
| [WordPress](/guide/app-types/wordpress) | Site, admin account, theme & plugins, source & install, server |
| [Node.js](/guide/app-types/nodejs) | Project, build mode, server (entry/port/env), native addons |
| [Python](/guide/app-types/python) | Project, entry & server, dependencies & extensions |
| [Go](/guide/app-types/go) | Project, build (binary/arch), server (port/static/env) |
| [Media](/guide/app-types/media) | Source, playback, display |
| [Gallery](/guide/app-types/gallery) | Content, playback, view, display |

## Notes

- **Web apps don't show this entry** — they have a single **Edit** that covers everything, since web config isn't split.
- For the shared options (appearance, networking, privacy, export), use [Edit Common Config](/guide/app-actions/edit-common-config/).
