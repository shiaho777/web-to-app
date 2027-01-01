# Activation Code

In the [project editor](/guide/app-actions/edit-common-config/), open **Extensions & Network → Activation Code**.

![Local activation codes and verification options](../../../../.github/assets/screenshots/06-editor-activation.jpg)

## Local activation codes

1. Select **Local activation codes**, expand **Manage Codes** and add a test code. Choose an expiration date or a launch limit. Time-limited codes can also show the remaining days on launch.
2. Edit **Custom Dialog Text** and tap **Preview** to check the prompt.
3. Save, build and install. An incorrect code should leave the prompt open. A valid one should let you in.

With **Require verification every launch**, the app silently rechecks the saved code. Users enter it again if validation fails.

## Online verification

To limit the number of devices per code, choose **Online verification**. Follow the [remote activation guide](https://github.com/shiaho777/web-to-app/blob/main/.github/docs/remote-activation.md) to configure HTTPS, signature verification and offline behavior.

- **Server certificate trust** uses system CAs by default. For a pinned certificate, supply the SHA-256 fingerprint or PEM file for the verification host. Import the replacement and rebuild if the certificate changes.
- **Device binding** lets your server track devices per code. Set `maxDevices` in the [reference worker](https://github.com/shiaho777/web-to-app/blob/main/examples/remote-activation-worker/README.md) to limit devices.

## Notes

- Device binding is impossible with local verification: the app has no shared state between devices, so any "one-time" claim on a purely local code cannot be enforced. Use remote verification with **Device binding** enabled for one-time codes.
- Preview and export use different Android signing keys, so a device-bound code claimed in the in-app preview will not match the exported app (`ANDROID_ID` is scoped to the signing key). Test device-bound codes with the exported APK, or unbind the code on the server first.
- The **usage limit** on a local usage-limited code counts app launches on the device after activation — it is not a per-code redemption limit and resets if app data is cleared.
