# App Icon

The icon shown for your app in the app list and, after export, on the device launcher.

Under **Basic** in the [project editor](./), tap the square to the left of the app name. It shows a default icon or initial until you choose an image. Once you use a detected, uploaded or library image, expand **App Icon** below the fields. Choose **Adaptive** to adjust the background or keep the original shape.

## Use the site or project icon

**Detect app icon automatically** starts on for new projects. Enter a website address or import your project, then check the preview before saving. You can keep editing while the search runs.

- For a website, the editor checks the page, its web app manifest and the site favicon. Automatic detection never uses Google’s favicon service. If you tap **Fetch Icon** or **Refresh** and the public site has no usable icon, the editor can send the site origin to that service.
- For HTML files, ZIP archives and folders, the editor reads the selected entry page and local files only. Include the referenced image and keep its relative path. An SVG embedded directly in a `<link rel="icon" href="data:image/svg+xml,…">` also works. An ordinary SVG in the page body is ignored.
- Frontend, Node.js, PHP, Python and Go projects can supply icons through local static files. Detection does not start the server.

Tap a thumbnail to choose a different result. An icon you pick yourself or already saved stays in place until you choose another. Switch detection off to remove an automatic suggestion. If no usable icon is found, you can still choose one from the library or keep the default.

![Expand App Icon after selecting an image to choose its style](../../../../.github/assets/screenshots/05-editor-basic.jpg "mark:24,286,312,53|24,475,312,48")

## Check the launcher crop

Wait for the suggested icons, choose one and save. Check the card on My Apps. Rebuild and install, then check the edges under the launcher’s round or rounded-square mask.

## Options

- **Choose an icon** — tap the app icon to open the icon library. Choose a saved icon or tap **Upload image** to select a photo from your device. The uploaded image is saved to the library and selected as the app icon.
- **Create an icon** — open the icon library and tap **Create icon**. Search the built-in Material Symbols by name, then adjust the colors, shape, and symbol size. The editor shows the original image and a circular adaptive preview. **Randomize** picks a symbol and a matching palette. **Save and use** stores a 512 × 512 PNG in the library and sets it as the app icon. The editor works offline.
- **Default** — if you set no icon, a type-specific default icon is used.
- **Icon background** — the plate behind an adaptive icon. A transparent image defaults to white. Pick a solid color when the mark needs a dark plate, or transparent to leave the plate empty. An opaque image keeps the color of its own edges.

## Notes

- At export, the icon is written into the APK's resources (the binary resource table is patched). See [APK Export Config](/guide/app-actions/edit-common-config/apk-export).
