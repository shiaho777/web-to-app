# Search settings

Tap the magnifying glass in the top bar. Leave the field empty to browse settings available for this project. Type a name or keyword to see matching controls and the path to each one.

## Make webpage text larger

1. Search for **Webpage Text Size**. Choose the result under **Browser → Advanced Settings → Engine & Display**.
2. The editor opens **Page layout** and highlights the control. Note the original value and choose a larger size.
3. Tap **Save & preview**. Compare the line breaks in the same paragraph. To enlarge buttons and images as well, see [page zoom](./advanced-settings).

![Webpage Text Size and its location in search results](../../screenshots/editor-search.jpg "mark:11,114,338,64")
![The highlighted Webpage Text Size control in Page layout](../../screenshots/text-size.jpg "mark:14,541,332,56")

## Other useful searches

| Task | Type | Destination |
| --- | --- | --- |
| Use an installed browser | TWA | [Web launch mode](./web-launch-mode) in the top bar |
| Choose signing schemes | V2 | App & build → Signing |
| Use a client certificate | mTLS | Runtime & permissions → Network Trust |
| Check the camera permission | android.permission.CAMERA | Runtime & permissions → Permissions |

Search reveals a control without switching the feature on. If the control is disabled, check its parent switch. If a setting is missing, check the project type and launch mode. TWA and Custom Tabs let an installed browser display the page. Switch back to Embedded to adjust webpage text size.
