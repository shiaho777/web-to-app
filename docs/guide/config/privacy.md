# Privacy & Hardening

Review the site, project settings and installed build before distribution.

## Before sharing

1. Use a test account to check the home page for personal data, internal addresses and prefilled credentials.
2. Review permissions in [Runtime & permissions](/guide/app-actions/edit-common-config/runtime-permissions). Keep only what you need and store sources and backups separately.
3. Install the build and check initial permissions and activation prompts. For Play, check [encryption compatibility with AAB export](/guide/more-features/google-play).

## Choose a setting by task

| Goal | Action |
| --- | --- |
| Control access | Open **Features → [Activation Code](../app-actions/edit-common-config/activation)**. Local verification works offline. Device limits need online verification |
| Block specific requests | Download a list in [Hosts Blocking](../more-features/hosts-adblock), then enable [Ad Blocking](../app-actions/edit-common-config/ad-blocking) and select the subscription |
| Check device-specific layouts | Choose a profile in [Device Disguise](../app-actions/edit-common-config/device-disguise) and check width, menus and inputs |
| Clear login state on startup | Review fresh sessions under **Advanced Settings → Offline & Cache**. Check whether you need to keep site data first |
| Encrypt bundled resources | Open **Standalone APK → App features → Resource encryption** on the [build screen](../app-actions/build-apk). Check the key source before store distribution |

![Local activation codes and verification options](../../../.github/assets/screenshots/06-editor-activation.jpg)
![Select a device profile for the project](../screenshots/device.jpg)
