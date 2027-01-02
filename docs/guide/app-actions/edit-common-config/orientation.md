# Screen Orientation

In the [project editor](/guide/app-actions/edit-common-config/), open **Display → Screen Orientation**.

![Choose a fixed orientation or follow the sensor](../../screenshots/orientation.jpg "mark:22,196,315,210")

Turn the switch on and choose how the page should rotate.

- For a video or game, choose **Landscape**. Choose **Reverse Landscape** to put the other edge on top.
- **Auto-rotate** respects the system rotation lock. Enable rotation in Android settings to follow the device. **Sensor Portrait** and **Sensor Landscape** allow rotation only between the two positions of the selected orientation.
- Use **Reverse Portrait** for an upside-down phone. With the switch off, regular web pages default to portrait. Media and gallery projects use their own orientation settings.

Tap **Save & preview**, rotate 90°, then another 180°. If only the opening screen differs, check the landscape option under [Splash Screen](./splash).

With separate WebApp tasks enabled, tap **Save & preview** after changing orientation to continue on the same page. On tablets and foldables, Android may show a landscape window on a portrait display. Rebuild and install a standalone APK to apply the new settings.
