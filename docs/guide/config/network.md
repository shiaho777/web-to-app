# Troubleshoot website connections

Identify the URL that fails first. Change one setting at a time and reload to check its effect.

## Diagnose an unreachable site

1. Open the full URL in the phone browser on the same network. Note whether the first page or a redirect fails.
2. If the browser works, try a [Web project](/guide/app-types/web) with default settings. If it loads, compare DNS, proxy and filters one at a time.
3. For a page missing its data, check the API host and login. For certificate errors, check device time, host and expiry while keeping certificate validation on.

## Match the symptom to a setting

| Symptom | Where to check |
| --- | --- |
| Domain lookup fails | **Extensions & Network → [Custom DNS](../app-actions/edit-common-config/custom-dns)**. Turn it off to compare the system resolver |
| Images or scripts fail through a proxy | **Advanced Settings → Network Access**. Check the address, authentication, bypass rules and Hosts entries |
| The server requires a client certificate | **[APK export settings](../app-actions/edit-common-config/apk-export) → Network Trust**. Verify the certificate and host, then rebuild |
| The site needs a backup address | **[Special Settings](../app-actions/edit-common-config/special-settings) → Site Compatibility → Failover (Backup URLs)** |
| A local server refuses connections | Check the [runtime and port](./runtimes) and compare the listening port with the page URL |

![Select a DNS provider and DoH mode](../screenshots/dns.jpg)
![Choose a fixed proxy or a PAC script](../screenshots/proxy.jpg)
![Client certificate authentication under Network Trust](../screenshots/cert.jpg)

## Compare engines

Manage installed engines under **Toolbox → [Browser Kernel](../more-features/browser-kernel)**. Choose the project engine under **Advanced Settings → Engine & Display**. Check sign-in and redirects on the same URL with each engine.
