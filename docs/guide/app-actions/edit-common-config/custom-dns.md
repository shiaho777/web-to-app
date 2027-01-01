# Custom DNS

Overrides DNS resolution for the app, including DNS-over-HTTPS.

**Where:** the **Custom DNS** card in the [Edit Common Config](/guide/app-actions/edit-common-config/) editor.

![Select a DNS provider and DoH mode](../../screenshots/dns.jpg)

## Try it and check the result

Load the site with defaults first. Change only DNS, save and reopen the same address. If the change introduces failures, check resolver reachability and compare with the default restored.

## Options

- **DNS mode** (`dnsMode`) — `SYSTEM` (default) or a DoH provider / custom endpoint.
- **DoH providers** — Cloudflare, Google, AdGuard, NextDNS, CleanBrowsing, Quad9, Mullvad, or a custom endpoint.
- **DNS config** — provider-specific settings (`dnsConfig`).
- **Engine type** — the browser engine can also be chosen here (`engineType`; System WebView or GeckoView).

## Notes

- DoH in strict mode routes all DNS over HTTPS; automatic mode falls back as needed.
- Hosts mappings (host → IP overrides) are configured under [Advanced Settings](/guide/app-actions/edit-common-config/advanced-settings).
