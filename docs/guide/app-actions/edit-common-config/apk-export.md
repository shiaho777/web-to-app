# APK Export Config

Tap **Export** at the top of the [project editor](./) to find two groups that expand independently.

- [App & build](./app-build) contains App Identity, Build Options and Signing. Check the package name, version and signing key here before updating an app.
- [Runtime & permissions](./runtime-permissions) contains Files and logs, Network Trust, Performance Optimization and Permissions. With TWA or Custom Tabs, only Files and logs is available in this group.

![Both export groups expanded](../../screenshots/apk.jpg)

## Find a setting

| Setting | Group |
| --- | --- |
| <span id="check-identity-before-updating"></span>[Check identity before updating](./app-build#check-identity-before-updating) | App & build |
| <span id="app-identity"></span>[App Identity](./app-build#app-identity) | App & build |
| <span id="notes"></span>[Google Play target SDK](./app-build#notes) | App & build |
| <span id="signing"></span>[Signing](./app-build#signing) | App & build |
| <span id="static-saep-policy"></span>[Static SAEP policy](./app-build#static-saep-policy) | App & build |
| <span id="public-native-launch-content"></span>[Public native launch content](./app-build#public-native-launch-content) | App & build |
| <span id="file-provider"></span>[File provider](./runtime-permissions#file-provider) | Runtime & permissions |
| <span id="network-trust"></span>[Network trust](./runtime-permissions#network-trust) | Runtime & permissions |
| [Performance Optimization](./runtime-permissions#performance-optimization) | Runtime & permissions |
| <span id="cleartext-traffic-policy"></span>[Cleartext traffic policy](./runtime-permissions#cleartext-traffic-policy) | Runtime & permissions |
| <span id="runtime-permissions"></span>[Runtime permissions](./runtime-permissions#runtime-permissions) | Runtime & permissions |
| <span id="open-a-page-from-a-notification"></span>[Open a page from a notification](./smart-notifications#open-a-page-from-a-notification) | Features → Smart notifications |

## Options on the build screen

Choose these options when you [build an APK](/guide/app-actions/build-apk).

- **Resource encryption** — PBKDF2 + AES-256-GCM, with an optional custom password. An encrypted HTML site stays ciphertext in the APK and is decrypted in memory for each request.
- **Isolation** — per-app isolation of storage/WebRTC/Canvas/Audio/WebGL/fonts/headers/IP. Fingerprints identify as a phone, and the request User-Agent matches the client hints. A saved desktop fingerprint is replaced on the next launch. A custom User-Agent, desktop mode, and a desktop kernel flavor stay as you set them.
- **Background run** — keep a service alive (`backgroundRunConfig`).
- **Smart notifications** — receive website notifications automatically. Server addresses are optional. See [Smart notifications](./smart-notifications).
- **Force full rebuild** — skip incremental caching.
