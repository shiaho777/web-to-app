# Device Disguise

Spoofs device-level identifiers and properties reported to websites.

**Where:** the **Device disguise** card in the [Edit Common Config](/guide/app-actions/edit-common-config/) editor (backed by `DeviceDisguiseConfig`).

![Select a device profile for the project](../../screenshots/device.jpg)

## Try it and check the result

Record the default layout on a test page. Enable one setting and reopen the same page. If you get a desktop layout, check desktop mode and any custom User-Agent before changing another option.

## Options

Configure the device properties the generated app presents to web content (for example model/manufacturer and related identifiers), so the app reports a different device profile.

## Notes

- Device disguise complements the browser-level fingerprint disguise (50+ vectors) configured under [Advanced Settings](/guide/app-actions/edit-common-config/advanced-settings).
