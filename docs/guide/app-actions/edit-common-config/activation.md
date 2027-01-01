# Activation Code Verification

Gate the generated app behind activation codes, so it runs only after a valid code is entered.

**Where:** the **Activation code** card in the [Edit Common Config](/guide/app-actions/edit-common-config/) editor.

![Local activation codes and verification options](../../../../.github/assets/screenshots/06-editor-activation.jpg)

## Try it and check the result

Choose local activation on a test project and add a test code. Install and try an invalid value followed by the valid one. Reopen the app to test validation. A remembered valid code can pass silently even when checked on every launch.

## Options

- **Enable** — turn activation gating on (`activationEnabled`).
- **Activation codes** — the list of valid codes (`activationCodeList`). On a time-limited or combined code, **Show remaining days on each launch** is off unless you turn it on. When it is on, every successful launch tells the user how many days and hours are left, then continues into the announcement or splash. Permanent and usage-only codes do not offer it. Remote activation does not show this notice.
- **Require every time** — re-verify the activation on every launch instead of trusting it once (`activationRequireEveryTime`). The remembered card is re-validated silently: local codes must still be listed in the config (removing a card revokes it), remote codes are re-checked against your server. The user is only asked to re-enter a code when the remembered one fails (expired, exhausted, revoked, or rejected).
- **Dialog config** — customize the activation dialog (title, subtitle, input label, button text).
- **Remote activation** — verify against your own HTTPS endpoint signed with EC P-256, with an offline policy (`activationRemoteConfig`).
- **Server certificate trust** — `System CA` (default) validates the endpoint through Android's system trust store. `Pinned certificate` pins the server certificate's SHA-256 fingerprint (or a PEM certificate), so a self-signed activation endpoint works; the pin only applies to the verification host, and a certificate change needs a new import and a re-exported app (`activationRemoteConfig.trustMode`, `pinnedCertificate`, `pinnedCertHost`).
- **Device binding (one-time codes)** — remote-verification only (`activationRemoteConfig.deviceBound`). The verification request carries a device identifier and the server enforces per-code seats: each code is limited to 1 device by default (first device to activate claims the seat), so a code behaves as a one-time / single-device code. Other devices are rejected with the server's message. The claimed seat survives uninstall + reinstall on the same device. Requires a verification server that enforces binding — the [reference worker](https://github.com/shiaho777/web-to-app/blob/main/examples/remote-activation-worker/README.md) does this out of the box via `maxDevices`.

## Notes

- Local verification checks codes on-device; remote verification calls your server. See the [remote activation reference](https://github.com/shiaho777/web-to-app/blob/main/.github/docs/remote-activation.md).
- Device binding is impossible with local verification: the app has no shared state between devices, so any "one-time" claim on a purely local code cannot be enforced. Use remote verification with **Device binding** enabled for one-time codes.
- Preview and export use different Android signing keys, so a device-bound code claimed in the in-app preview will not match the exported app (`ANDROID_ID` is scoped to the signing key). Test device-bound codes with the exported APK, or unbind the code on the server first.
- The **usage limit** on a local usage-limited code counts app launches on the device after activation — it is not a per-code redemption limit and resets if app data is cleared.
- The app list shows an activation chip on gated apps.
