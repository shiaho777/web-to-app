# Network & Anti-Censorship

A thematic index of the networking capabilities. Each is configured by a card in [Edit Common Config](/guide/app-actions/edit-common-config/) — follow the links for full detail.

## Diagnose an unreachable site

1. Open the full URL in the phone browser on the same network. Note whether the first page or a redirect fails.
2. If the browser works, try a [Web project](/guide/app-types/web) with default settings. If it loads, compare DNS, proxy and filters one at a time.
3. For a page missing its data, check the API host and login. For certificate errors, check device time, host and expiry while keeping certificate validation on.

## DNS

- [Custom DNS](/guide/app-actions/edit-common-config/custom-dns) — DNS mode, DoH providers, custom endpoints.

![Select a DNS provider and DoH mode](../screenshots/dns.jpg)

## Proxies, TLS & CORS

These live under [Advanced Settings](/guide/app-actions/edit-common-config/advanced-settings):

- **Proxy** — static HTTP/HTTPS/SOCKS5 or PAC, with auth and bypass rules. On devices whose system WebView predates proxy override support, subresource traffic automatically falls back to an in-app fetch bridge honoring the same settings (HTTPS upstreams that cannot be proxied fail closed).
- **TLS fingerprint** — impersonate a browser JA3 profile (e.g. `CHROME_131`).
- **CORS bypass** — for cross-origin SPAs.
- **Mixed content** and **private network bridge**.
- **Hosts mappings** — host → IP overrides.

If a page opens but images, scripts or styles from another domain are missing, update WebToApp and retry the page in preview. With custom DNS, Hosts mappings or SOCKS5, System WebView tracks resource hosts for each active tab. For standalone apps, rebuild and reinstall the APK to apply the fix.

![Choose a fixed proxy or a PAC script](../screenshots/proxy.jpg)
![Client certificate authentication under Network Trust](../screenshots/cert.jpg)

## Failover

- **Failover mirrors** — automatic fallback URLs, under [Advanced Settings](/guide/app-actions/edit-common-config/advanced-settings).

## Browser engine

- The engine (System WebView / GeckoView) is chosen in [Custom DNS](/guide/app-actions/edit-common-config/custom-dns) or [APK Export Config](/guide/app-actions/edit-common-config/apk-export); manage engines in [Browser Kernel](/guide/more-features/browser-kernel).

## Runtimes

- Server-runtime DNS/proxy bridging is covered in [Local Server Runtimes](/guide/config/runtimes).
