# Edit Common Config

On **My Apps**, tap **⋯** on a project. Choose **Edit** for a Web project or **Edit Common Config** for other types. To change project files, media or server settings, open [Edit Core Config](/guide/app-actions/edit-core-config).

Scroll through **Basic, Display, Features, Browser and Export** on one page. The top row highlights the current section. Tap a section name to jump there. Turn on a feature to reveal its options. Rows with arrows expand independently.

![Section shortcuts in the editor for an image project](../../screenshots/common-editor.jpg "mark:7,99,338,42")

## Top bar

- [Search settings](./search-settings) for a control such as Webpage Text Size or Camera. Tap the result to reveal the control without switching it on.
- [Web launch mode](./web-launch-mode) appears only for Web projects. Tap the globe between Search and Templates to compare Embedded, TWA and Custom Tabs. The settings available depend on your choice.
- [Config Templates](./config-templates) lets you save, import and export browser settings. Check which settings a template replaces before applying it.

<span id="startup-content"></span>

## Basic

Choose what appears on the home screen and what people see and hear at startup. Tap the square with a plus beside the name to upload an image. The plus turns into a pencil. Tap the square again to replace the image, or expand **App Icon** to adjust its style.

[App Icon](./app-icon) · [App Name](./app-name) · [Website URL and PWA analysis](./url-webpage) for Web projects · [Splash Screen](./splash) · [Background Music](./bgm) · [Popup Announcement](./announcement)

<span id="browsing"></span>

## Display

Clear **URL** under **Toolbar** to hide just the address. Turn off **Toolbar** to hide the entire bar. Use **Fullscreen Mode** to hide the system status or navigation bar.

[Toolbar](./browser-toolbar) · [Fullscreen Mode](./fullscreen) · [Screen Orientation](./orientation) · [Screen Always On](./keep-screen-on) · [System control accent](/guide/config/appearance#control-accent) · [Virtual controller](./virtual-controller) · [Floating Window](./floating-window) · [Long Press Menu](./long-press-menu)

<span id="extensions-network"></span>

## Features

Enable translation, plugins or notifications here. To take people to a linked page when they tap an alert, turn on **Smart notifications** and select **Open on tap**.

[Auto Translate](./translate) · [Plugins](./extension-modules) · [Ad Blocking](./ad-blocking) · [Activation Code](./activation) · [Auto Start Settings](./auto-start) · [Smart notifications](./smart-notifications)

## Browser

Expand **Advanced Settings** for text size, page zoom or a proxy. Expand **Special Settings** below it for system integration, media playback and incoming shares.

[Custom DNS](./custom-dns) · [Device Disguise](./device-disguise) · [Advanced Settings](./advanced-settings) · [Special Settings](./special-settings)

## Export

You can expand both groups at once. For an update, check the package name, version and signing key in the first group, then review permissions in the second.

| Group | Settings |
| --- | --- |
| [App & build](./app-build) | App identity, device compatibility, build options and signing |
| [Runtime & permissions](./runtime-permissions) | Files and logs, network trust, performance and permissions |

![Both export groups below the browser settings](../../screenshots/export-groups.jpg)

[Find an APK export setting](./apk-export) · [Build an APK](../build-apk) · [Export a desktop app](../export-desktop)

## Review changes and preview

Use Undo and Redo at the bottom to step through edits. When editing common settings for a non-Web project, you can also tap **Unsaved Changes** to the left of Search after making an edit and restore one group at a time.

![Review unsaved changes and restore a group](../../screenshots/review-groups.jpg)

**Save & preview** saves the current project before opening the browser or player. To keep the original, duplicate it in [My Apps](../../main-screen/my-apps) first. Launcher APKs open the saved project. For an installed standalone APK or desktop app, export again and install the update.
