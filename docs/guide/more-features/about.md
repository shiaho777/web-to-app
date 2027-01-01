# About

App information and data tools. Open it from [Toolbox → About](/guide/main-screen/more).

![Check the installed version and open diagnostics](../../../.github/assets/screenshots/16-about.jpg)

## Features

- **About** — version, current language, and project links.
- **App permissions** shows the builder's notification permission and takes you to Android settings for WebToApp. On Android 12 and earlier, the section also shows the storage permissions used by the builder. The status refreshes when you return from Settings.
- **Check for updates** — view the installed version and check GitHub Releases for a newer build. Update checks, release history and APK downloads use GitHub directly. If a request fails or the APK download stays slow, WebToApp retries through `v6.gh-proxy.org`. Startup checks are on by default and can be switched off in About. Skip a version to stop reminders for that release. F-Droid handles updates through its own channel.
- **What’s new** — after the builder has recorded an installed version, the first launch after a later upgrade shows the release notes when available.
- **Feature tour** — replay the skippable introduction from About.
- **Legal disclaimer** — important notices covering permitted use and responsibilities.

## Host switches

These switches live only in the builder. Generated APKs do not read them.

- **Show descriptions** — helper text under feature titles. On by default. Titles, values, errors, and the only status on a control stay visible when it is off.
- **Show list thumbnails** is on by default. Turn it off to hide thumbnails for all projects in the home list and stop automatic screenshots. WebToApp keeps cached thumbnails for reuse when you turn it back on. Site health checks and opening projects still work.
- **Automatic site health checks** is on by default. Turn it off to stop checks at startup, on the home screen and at regular intervals. WebToApp cancels automatic requests in progress and hides status dots and labels on the home screen. You can still view history and run manual checks in [Site Health](/guide/more-features/usage-stats). Automatic screenshots have a separate setting.
- **Separate WebApp tasks** — off by default. When on, home preview opens each WebApp in its own recents entry so several can stay open. That is another recents entry, not another process, and it uses more memory. Opening the same preview again brings that card forward. Turning the switch off closes those preview tasks. Desktop shortcuts always open in their own task, and Back returns to the launcher. Turning this switch off leaves shortcut tasks alone. A shortcut pinned by a much older build can still open a new card each time; create it again.
- **Advanced features** is off by default. Enable it to add five server project types to [Create App](/guide/main-screen/create-app), plus Local Build Environment, Runtime Manager and Port Manager to the [Toolbox](/guide/main-screen/more). Existing advanced projects remain editable when disabled. Enable the switch again to preview or export them.
- **Local MCP** is off by default. Enable it to give external clients access to the builder’s base tools. Long-press the address or token to copy it. **Copy config** copies `mcp.json` and **Rotate token** invalidates the old token. See [Agent](/guide/more-features/agent#local-mcp) for connection steps.

![Turn on Advanced features in About](../screenshots/advanced.jpg "mark:10,485,338,82")

## Notes

- Use [Data Backup](/guide/more-features/data-backup) before major changes or when switching devices.
- Open **Third-party licenses** to read the dependency list (`dependencies.txt`) and notices (`NOTICE.txt`) for your build. Exported APKs include the shell’s own notices under `assets/legal/`, even when project assets are encrypted.
- WebToApp is open source under [The Unlicense](https://github.com/shiaho777/web-to-app/blob/main/LICENSE).
