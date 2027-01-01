# Screen Orientation

Locks or constrains the app's screen orientation.

**Where:** the **Screen orientation** card in the [Edit Common Config](/guide/app-actions/edit-common-config/) editor.

![Choose a fixed orientation or follow the sensor](../../screenshots/orientation.jpg "mark:12,356,334,198")

## Try it and check the result

Select Landscape, save and preview. Turn the phone upright and check whether the page stays horizontal. If controls are clipped, check the responsive layout before switching to Auto-rotate.

## Options

- **Landscape mode** — quick toggle to force landscape (`landscapeMode`).
- **Orientation mode** — fine-grained control (`orientationMode`):
  - `PORTRAIT`
  - `LANDSCAPE`
  - `REVERSE_PORTRAIT`
  - `REVERSE_LANDSCAPE`
  - `SENSOR_PORTRAIT`
  - `SENSOR_LANDSCAPE`
  - `AUTO` — follow the system rotation setting.

## Notes

- Selecting a landscape mode sets `landscapeMode` accordingly; sensor modes follow the device within a constraint.
- Splash and media have their own orientation settings (see [Splash Animation](/guide/app-actions/edit-common-config/splash)).
