# APK Export Config

Packaging and identity settings for the generated APK. This is the export drawer in the editor.

**Where:** the **APK export config** drawer in the [Edit Common Config](/guide/app-actions/edit-common-config/) editor (backed by `ApkExportConfig`).

![Expand the APK export settings](../../screenshots/apk.jpg)

## First steps

For a first release, compare the package name, version name and code with the build summary. Back up your signing key. For updates, keep the package and key and increase the code. Assign a different package to a copy for side-by-side installs. Try the [update exercise](/guide/update-app).

## Identity

- **Custom package name** — the APK's application id (validated against a package-name pattern).
- **Version code / version name** — the APK version.
- **Auto-bump version** — when this package is already installed with a higher versionCode, the builder raises the version so the update can install. On by default; turn it off to always keep the version set above (a downgrade install may then fail).
- **Engine type** — System WebView or GeckoView for the exported app.
- **Override minSdk** — raise `minSdkVersion` above the shell template's 23 (choices 23/24/26/28/31/33/34/35/36, never above the current targetSdk). Off keeps 23. The packed runtime is compiled for API 23, so the floor cannot go lower.
- **Override targetSdk** — pin a different `targetSdkVersion` for the generated APK (choices 28/31/33/34/35/36); off keeps the shell template's 35. Server-runtime types stay pinned at 28. For Play distribution the AAB export still forces the Play-required level.

![Set the package name and version](../../screenshots/identity.jpg)

## Signing

- **Keystore** — create/import/manage the signing key (PKCS12/PFX/JKS/BKS).
- **Signature schemes** — V1/V2/V3 independently, with legacy auto-fallback and a custom V1 signer filename.

![Choose APK signing schemes](../../screenshots/schemes.jpg)

## Runtime permissions

This list is the official set a **third-party app can declare and request**, from API 23 through Android 17. Each row is one manifest permission, marked with the API that added it. Deprecated rows stay marked, and are not requested past that API. Signature, internal, role-only, and OEM-private permissions are not listed.

- Older saved switches still export as the same bundle. Camera still declares `CAMERA` and `FOREGROUND_SERVICE_CAMERA`. Turning one row off in this list affects only that permission.
- Features still auto-check the permissions they need (`RuntimePermissionSync`). Export prunes template permissions the app does not use.
- **Foreground service types** follow the services that remain. `DATA_SYNC` is host-only. A generated app declares `specialUse` only for the services it keeps, and `mediaPlayback` only when media session is on.
- **Local network** (`ACCESS_LOCAL_NETWORK`) is declared when the app needs the network, so Android 16/17 LAN loads do not fail. You can turn that row off. File HTML with no network omits `INTERNET`, `ACCESS_NETWORK_STATE`, and this permission.
- **Installed app list** (`QUERY_ALL_PACKAGES`) is off by default. It is written into the generated APK only when checked, and Play may reject it. The GitHub host flavor already declares it for the builder; that does not apply to generated APKs.
- SMS, call log, outgoing-call processing, all-files access, usage access, unknown-app install, and exact alarms are each their own row and marked Play-restricted. Turning one on writes it into the manifest. Dangerous permissions prompt on first launch. Page JS has no matching API.
- Bluetooth no longer pulls in nearby Wi-Fi devices. Reading images no longer pulls in user-selected photos and videos. Those are separate rows. Background location is its own row; turning it on also turns on approximate and precise location.

![Review enabled Android permissions](../../screenshots/permissions.jpg)

## File provider

Let file managers such as MT Manager access selected app folders without root. In the editor, open **APK Export Config → File provider**. You can also enable it under **Build APK → App features → File provider**.

The file provider is off by default. When first enabled, it provides read-only access to Shared files. The storage name defaults to the app name. This feature applies to standalone APKs. Preview, launcher APKs and native Godot exports do not expose these folders.

1. Choose folders, build the APK and install it. If activation is required, complete it in the current app process first.
2. In a file manager that supports the Android Storage Access Framework (SAF), add local storage. For example, open the system folder picker from MT Manager and find the storage name and folder in the sidebar. Each folder appears separately. Grant only the access you need. Some pickers require writable folders for tree grants. The system file picker also supports opening individual files.
3. **Read and write** allows authorized apps to create, edit, rename and delete files. Rebuild and install an update to change the configuration. Re-enabling the provider, changing folders or switching access modes requires a new grant. To withdraw access immediately, choose **Revoke file access** under **Build APK → App features → File provider** and confirm in the installed app. The files remain in place and future access requires a new grant.

| Folder | Contents |
| --- | --- |
| Shared files | A dedicated, initially empty `files/shared` directory. When enabled, local servers can exchange files through `WTA_SHARED_DIR`. |
| App-specific downloads | The app’s external `Download` directory. Public downloads and separately chosen folders are excluded. |
| Runtime data | `WTA_DATA_DIR` for Node.js, PHP, Python and Go. Common database and journal suffixes are filtered. |
| Logs | Internal `logs/run_*.log` files, always read-only. Enable app logging to record new entries. |

Keep secrets and session data outside shared folders. Filename filters cannot identify sensitive contents. Review runtime data and logs before granting access. Hidden paths and symbolic links are blocked. The app sandbox, source tree, WebView storage and preferences are outside the shared folders.

## Static SAEP policy

The optional **Static SAEP policy** switch is saved per app (`ApkExportConfig.saepEnabled`) in the export drawer and Build APK screen. It defaults to **OFF**, including for older saved configurations: OFF omits SAEP metadata, rather than declaring a deny policy. ON declares **no additional restrictions** through static policy metadata. It does not grant Android permissions, bypass authorization, or guarantee that an agent supports SAEP.

This applies only to generated APKs, not the builder host. Export writes `com.obric.agentrobots.POLICY_JSON` as an Android resource reference, binds the policy to the final package name, and keeps it readable even with resource encryption enabled. Changing the switch forces a full rebuild. A newly built shell template is required; enabling SAEP with an older template fails explicitly instead of emitting a broken declaration. System/agent support and successful automation must still be verified on a compatible device. See the [official SAEP demo](https://github.com/bytedance/SAEP-demo).

## Network trust

- Enable **Trust User-installed CA** to preview HTTPS sites signed by a CA installed in Android. System WebView keeps separate cookies and browsing data for each trust policy. Reopening a project with the same policy retains its login. Anti-capture takes precedence over user CA trust. Older devices may need an Android System WebView update.

- **Client Certificate Authentication (mTLS)** — when a server requests a client certificate, the generated app opens Android's system certificate picker and uses the selected device-installed identity. This is separate from trusting a server CA. The selected identity is reused for later connections to the same server.

![Client certificate authentication under Network Trust](../../screenshots/cert.jpg)

### Cleartext traffic policy

Open **APK Export Config → Network Trust → Cleartext traffic policy** to choose which hosts may use HTTP. Rebuild and reinstall the app after changing this setting.

| Policy | When to use it |
| --- | --- |
| Automatic (recommended) | The default for new projects. HTTPS sites need no HTTP exceptions. HTTP sites allow their entry host. Multi-site apps combine the requirements of enabled sites. Local servers get loopback access when needed. |
| Block all | Blocks HTTP, including local servers. Use it when all resources use HTTPS. |
| Only listed domains or IPs | Enter one exact host per line, such as `intranet.example.org`. Omit schemes, ports, paths and wildcards. List each subdomain separately. |
| Allow all | Any host can use HTTP. Data may be exposed in transit. Prefer HTTPS wherever possible. |

If the project runs a local HTTP server, include `localhost` and `127.0.0.1` in a custom list. Check the hosts used for redirects, APIs and static resources. Mixed content settings also affect HTTP resources embedded in HTTPS pages.

For older projects with a saved **Allow Cleartext Traffic** switch, on maps to **Allow all** and off retains only the two loopback exceptions. Review the required hosts before switching to **Automatic**. Android 6 lacks per-domain system policy support. Runtimes with their own network stacks may handle connections independently.

## Build-time options (in the Build dialog)

These are chosen when you [Build APK](/guide/app-actions/build-apk):

- **Resource encryption** — PBKDF2 + AES-256-GCM, with an optional custom password. An encrypted HTML site stays ciphertext in the APK and is decrypted in memory for each request.
- **Isolation** — per-app isolation of storage/WebRTC/Canvas/Audio/WebGL/fonts/headers/IP. Fingerprints identify as a phone, and the request User-Agent matches the client hints. A saved desktop fingerprint is replaced on the next launch. A custom User-Agent, desktop mode, and a desktop kernel flavor stay as you set them.
- **Background run** — keep a service alive (`backgroundRunConfig`).
- **Smart notifications** — receive website notifications automatically. Server addresses are optional. See [Smart notifications](./special-settings#smart-notifications).
- **Force full rebuild** — skip incremental caching.

## Open a page from a notification

For WebSocket or polling, put `openUrl` in the message data, for example `{"data":{"openUrl":"/orders/123"}}`. WebSocket and polling messages also accept `openUrl` directly on the message object. Existing `url`, `clickUrl` and `link` fields still work. Send one destination field per message.

Paths starting with `/` resolve from the site root. Absolute HTTP and HTTPS URLs must match the app's host restrictions. A notification tap takes priority over the last reading page. Ordinary launches still follow the configured session settings. Rebuild and install an update for APKs created with older templates.

## Notes

- For Play Store distribution, export an AAB from [Google Play](/guide/more-features/google-play), which rewrites `targetSdk` to the Play-required level.

## Public native launch content

For a Web App, open APK export settings and select **Import public native launch content**. For a multi-site app, use the same option in the multi-site editor. The imported content is packaged with the APK. Use content you intend every recipient to be able to read. The native screen is available while the configured browser loads the full site.

```json
{
  "version": 1,
  "scenes": [
    {
      "entry": "https://example.com/",
      "blocks": [
        { "type": "heading", "text": "Welcome" },
        { "type": "text", "text": "Read the latest project updates." },
        { "type": "link", "text": "Project updates", "value": "/updates" }
      ]
    }
  ]
}
```

For multi-site apps, use **Import public native launch content** in the multi-site editor. The entry must match the site's configured address. Add the exported site's `siteId` when multiple enabled sites have the same address. Links must stay on that entry's origin. An `image` block uses `text` as its accessible description and `value` as base64-encoded PNG or JPEG data. Up to 16 scenes and 48 blocks per scene are supported. The total JSON file limit is 1.5 MB.
