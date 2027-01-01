# Custom DNS

In the [project editor](/guide/app-actions/edit-common-config/), open **Extensions & Network → Custom DNS**.

![Select a DNS provider and DoH mode](../../screenshots/dns.jpg)

1. Check the original URL with Custom DNS off. Turn it on and tap the provider row to choose a resolver or enter a DNS over HTTPS (DoH) endpoint.
2. Under **DoH Mode**, choose **Automatic** to allow fallback or **Strict** to require encrypted resolution. A failed lookup in strict mode can prevent loading.
3. Save and revisit the same URL. Check the endpoint and network before changing **Bypass System DNS** or **Encrypted Client Hello (ECH)** individually. ECH also requires site support.

To point a particular domain to an IP address, use Hosts in [Advanced Settings](./advanced-settings). To change engines, see [Browser Kernel](/guide/more-features/browser-kernel).
