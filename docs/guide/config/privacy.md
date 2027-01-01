# Privacy & Hardening

A thematic index of the privacy, disguise, and hardening capabilities. Each is configured by a card in [Edit Common Config](/guide/app-actions/edit-common-config/) — follow the links for full detail.

## Access gating

- [Activation Code Verification](/guide/app-actions/edit-common-config/activation) — local or remote activation codes.

![Local activation codes and verification options](../../../.github/assets/screenshots/06-editor-activation.jpg)

## Ad blocking

- [Ad Blocking](/guide/app-actions/edit-common-config/ad-blocking) — hosts rules and subscriptions (manage lists in [Hosts Blocking](/guide/more-features/hosts-adblock)).

## Disguise

- [Device Disguise](/guide/app-actions/edit-common-config/device-disguise) — device-level property spoofing.
- **Browser fingerprint disguise** (50+ vectors) and **kernel disguise** — under [Advanced Settings](/guide/app-actions/edit-common-config/advanced-settings).

![Select a device profile for the project](../screenshots/device.jpg)

## Encryption & hardening

- **Resource encryption** and **runtime hardening** (anti-debug, anti-Frida, DEX-tamper) — chosen at build time; see [APK Export Config](/guide/app-actions/edit-common-config/apk-export) and [Build APK](/guide/app-actions/build-apk).
