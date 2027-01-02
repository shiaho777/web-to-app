# App & build

Tap **Export** at the top of the [editor](./), then expand **App & build**. Before updating an installed app, check its package name, version code and signing key. For network trust and Android permissions, open [Runtime & permissions](./runtime-permissions) below it.

| Task | Where to look |
| --- | --- |
| Set the package name, version name and code | App Identity → Package |
| Choose CPU architecture or Android versions | App Identity → Devices |
| Configure links that open the app | App Identity → Deep links (Embedded) |
| Configure the static SAEP policy or import public launch content | Build Options |
| Import an existing key or check a fingerprint | Signing → Keystore |
| Choose V1, V2 and V3 | Signing → Schemes |

## Check identity before updating

For a first release, compare the package name, version name and code with the build summary. Back up your signing key. For updates, keep the package and key and increase the code. Assign a different package to a copy for side-by-side installs. Try the [update exercise](/guide/update-app).

## App Identity

- **Package name** identifies the app on Android. Keep the original name and signing key for an update.
- **Version name** is the visible label, such as `1.0.1`. **Version code** is the integer Android compares, such as `2`. Editing the label alone leaves the code unchanged.
- **Auto-bump version** is on by default. When an installed app with this package has a higher version code, the builder adjusts the code. Check it yourself if you disable this option.

![Set the package name and version](../../screenshots/identity.jpg)

### Device compatibility

Under **Devices**, choose **Universal**, **64-bit only** or **32-bit only** for the APK architecture. Keep Universal if you do not know which devices people use. Limiting the architecture can reduce the native libraries included in the APK. Devices with an incompatible architecture cannot use those libraries.

- **Override minSdk** sets the minimum Android version. The default is API 23. Choices are 23, 24, 26, 28, 31, 33, 34, 35 and 36, up to the effective target.
- **Override targetSdk** sets the Android compatibility level. Regular standalone APKs default to 35. Options include 28, 31, 33, 34, 35 and 36. Projects that execute bundled server programs use 28.

<span id="notes"></span>For [Google Play AAB exports](../../more-features/google-play), the builder sets `targetSdk` to 36.

![Check supported architectures and Android versions](../../screenshots/compatibility.jpg)

### Deep links

To handle matching links from other apps, open **App Identity → Deep links** and turn on **Deep Link**. Enter additional hostnames such as `help.example.com` one per line. Save and install a new APK, then follow a matching link from another app to check which app Android opens. This option is hidden in TWA and Custom Tabs modes.

![Enable Deep Link in App Identity](../../screenshots/deep-links.jpg)

## Build Options

![Static policy and launch content under Build Options](../../screenshots/app-options.jpg)

### Static SAEP policy

The optional **Static SAEP policy** switch is saved per app (`ApkExportConfig.saepEnabled`) under **App & build → Build Options** and on the Build APK screen. It defaults to **OFF**, including for older saved configurations: OFF omits SAEP metadata, rather than declaring a deny policy. ON declares **no additional restrictions** through static policy metadata. It does not grant Android permissions, bypass authorization, or guarantee that an agent supports SAEP.

This applies only to generated APKs, not the builder host. Export writes `com.obric.agentrobots.POLICY_JSON` as an Android resource reference, binds the policy to the final package name, and keeps it readable even with resource encryption enabled. Changing the switch forces a full rebuild. A newly built shell template is required; enabling SAEP with an older template fails explicitly instead of emitting a broken declaration. System/agent support and successful automation must still be verified on a compatible device. See the [official SAEP demo](https://github.com/bytedance/SAEP-demo).

### Public native launch content

For a Web App, open **App & build → Build Options** and select **Import public native launch content**. For a multi-site app, use the same option in the multi-site editor. The imported content is packaged with the APK. Use content you intend every recipient to be able to read. The native screen is available while the configured browser loads the full site.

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

## Signing

Check the current certificate under **Keystore**. For a first build, use the automatically generated certificate or create or import a keystore (PKCS12, PFX, JKS or BKS). For updates, check the certificate fingerprint before building. Back up the signing key and password so you can sign future updates.

![Check the current certificate under Keystore](../../screenshots/signing-keys.jpg)

Under **Schemes**, select V1, V2 and V3 individually. You can enable automatic fallback for older certificates and customize the V1 signer filename.

![Choose APK signing schemes](../../screenshots/schemes.jpg)
