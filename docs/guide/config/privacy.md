# Privacy & Hardening

A thematic index of the privacy, disguise, and hardening capabilities. Each is configured by a card in [Edit Common Config](/guide/app-actions/edit-common-config/) — follow the links for full detail.

## Before sharing

1. Use a test account to check the home page for personal data, internal addresses and prefilled credentials.
2. Review permissions in [export settings](/guide/app-actions/edit-common-config/apk-export). Keep only what you need and store sources and backups separately.
3. Install the build and check initial permissions and activation prompts. For Play, check [encryption compatibility with AAB export](/guide/more-features/google-play).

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
