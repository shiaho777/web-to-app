# App Icon

The icon shown for your app in the app list and, after export, on the device launcher.

**Where:** the **Basic info** card at the top of the [Edit Common Config](/guide/app-actions/edit-common-config/) editor.

## Options

- **Choose an icon** — tap the app icon to open the icon library. Choose a saved icon or tap **Upload image** to select a photo from your device. The uploaded image is saved to the library and selected as the app icon.
- **Create an icon** — open the icon library and tap **Create icon**. Search the built-in Material Symbols by name, then adjust the colors, shape, and symbol size. The editor shows the original image and a circular adaptive preview. **Randomize** picks a symbol and a matching palette. **Save and use** stores a 512 × 512 PNG in the library and sets it as the app icon. The editor works offline.
- **Default** — if you set no icon, a type-specific default icon is used.
- **Icon background** — the plate behind an adaptive icon. A transparent image defaults to white. Pick a solid color when the mark needs a dark plate, or transparent to leave the plate empty. An opaque image keeps the color of its own edges.

## Notes

- At export, the icon is written into the APK's resources (the binary resource table is patched). See [APK Export Config](/guide/app-actions/edit-common-config/apk-export).
