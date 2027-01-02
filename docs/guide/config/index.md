# App configuration

Decide whether you want to change WebToApp itself, a project's content or the exported app. Check the result where you intend to use it.

| Change | Open | Check |
| --- | --- | --- |
| Builder colors or font size | [Toolbox → Appearance](/guide/main-screen/dark-light) | Look at the buttons on My Apps |
| Start URL | Web card → [Edit](/guide/app-actions/edit-common-config/url-webpage) | Reopen the project and check the first page |
| HTML files, album contents or server entry | [Edit Core Config](/guide/app-actions/edit-core-config) | Preview the new content |
| Icon, text size, toolbar or permissions | [Edit Common Config](/guide/app-actions/edit-common-config/) | Save and preview, then rebuild a standalone app |
| Package, version and signing | [App & build](/guide/app-actions/edit-common-config/app-build) | Compare the summary and Android installer |

## Try a larger page font

Open **Edit** on [Example Site](/guide/getting-started). Open [Search settings](../app-actions/edit-common-config/search-settings), type **Webpage Text Size** and tap the result to jump to **Page layout**. Note the original value, choose a larger size, save and preview. Compare the line breaks in the same paragraph. Search again to restore the old value.

![Search for the specific setting](../screenshots/editor-search.jpg "mark:11,114,338,64")
![Tap the Webpage Text Size row](../screenshots/text-size.jpg "mark:14,541,332,56")

Changing the builder font leaves the web page unchanged. If only preview shows the new size, [rebuild and update](/guide/update-app) the installed standalone APK.

## Find a setting by symptom

- For status bar overlap or hidden controls, see [Appearance](/guide/config/appearance).
- For failed connections or a backup URL, see [Network](/guide/config/network).
- For activation, isolation or encryption, see [Privacy and hardening](/guide/config/privacy).
- For a service that fails to start, see [Runtimes and ports](/guide/config/runtimes).
