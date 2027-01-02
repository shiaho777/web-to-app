# App Icon

The same image appears on the project card and the exported app’s launcher icon. The launcher may crop the edges.

## Upload your own image

1. In **Create App**, tap the square with a plus to the left of **App Name**. For an existing project, look under **Basic** in the [project editor](./).
2. In **Icon Library**, tap **Upload Image** and choose a picture from your gallery. The editor adds it to the library and selects it for this app. You can also tap a saved image to reuse it.
3. Check the preview beside the name and save the project.

![Tap the square with a plus beside the name](../../../../.github/assets/screenshots/23-web-form.jpg "mark:23,162,60,61")
![Choose Upload Image in the icon library](../../screenshots/icon-library.jpg "mark:49,308,262,67")

## Replace the icon or adjust its style

Once you have an image, the plus turns into a pencil. Tap the square to pick a replacement without removing the current icon first. You can also search for **upload icon** in the editor’s top bar and tap **Icon Library**.

Once you select an image, **App Icon** appears below the name or URL. Expand it to use **Change Icon** or just adjust the style. Choose **Adaptive** to set a background or **Original** to keep the image shape and transparent edges.

![Web projects show Change Icon beside Fetch Icon](../../../../.github/assets/screenshots/05-editor-basic.jpg "mark:23,162,60,61|18,403,102,39")
![Image projects show Change Icon beside Icon style](../../screenshots/common-icon.jpg "mark:23,191,60,61|227,305,104,39")

## Use the site or project icon

**Detect app icon automatically** starts on for new projects. Enter a website address or import your project, then check the preview before saving. You can keep editing while the search runs.

- For a website, the editor checks the page, its web app manifest and the site favicon. Automatic detection never uses Google’s favicon service. If you tap **Fetch Icon** or **Refresh** and the public site has no usable icon, the editor can send the site origin to that service.
- For HTML files, ZIP archives and folders, the editor reads the selected entry page and local files only. Include the referenced image and keep its relative path. An SVG embedded directly in a `<link rel="icon" href="data:image/svg+xml,…">` also works. An ordinary SVG in the page body is ignored.
- Frontend, Node.js, PHP, Python and Go projects can supply icons through local static files. Detection does not start the server.

Tap a thumbnail to choose a different result. An icon you pick yourself or already saved stays in place until you choose another. Switch detection off to remove an automatic suggestion.

If the website has no usable icon, tap the square with a plus to upload your own. To try the website again, tap the palette at the top of the library, then **Fetch Icon**. Tap **Select Icon** to return to the library.

![Choose an image or retry when no site icon is found](../../screenshots/icon-options.jpg "mark:65,382,170,39")

## Check the launcher crop

Save the project and check its card on My Apps. Rebuild and install, then check the edges under the launcher’s round or rounded-square mask.

## Options

- **Create icon** opens the icon editor in the library. Search the built-in Material Symbols by name, then adjust the colors, shape, and symbol size. The editor shows the original image and a circular adaptive preview. **Randomize** picks a symbol and a matching palette. **Save and use** stores a 512 × 512 PNG in the library and sets it as the app icon. The editor works offline.
- **Default** — if you set no icon, a type-specific default icon is used.
- **Icon background** — the plate behind an adaptive icon. A transparent image defaults to white. Pick a solid color when the mark needs a dark plate, or transparent to leave the plate empty. An opaque image keeps the color of its own edges.

## Notes

- At export, the icon is written into the APK's resources (the binary resource table is patched). See [APK Export Config](/guide/app-actions/edit-common-config/apk-export).
