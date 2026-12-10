(() => {
  const nativeApp = "wta_tapped_links";
  const localHost = new Set(["localhost", "127.0.0.1", "[::1]"]);
  const isLocal = url => url.protocol === "file:" || localHost.has(url.hostname);

  async function setup() {
    const config = JSON.parse(await browser.runtime.sendNativeMessage(nativeApp, "config"));
    if (config.scriptTabSchemes.length && typeof exportFunction === "function") {
      const page = window.wrappedJSObject;
      const openTab = tappedTabOpen(page.open, (url, fallback) => {
        if (!config.scriptTabSchemes.includes(new URL(url).protocol.slice(0, -1))) return fallback();
        browser.runtime.sendNativeMessage(nativeApp, url).then(opened => {
          if (!opened) fallback();
        }, fallback);
        return null;
      }, config.oauthHosts);
      exportFunction(openTab, page, { defineAs: "open", allowCrossOriginArguments: true });
    }

    window.addEventListener("click", event => {
      if (!event.isTrusted || event.defaultPrevented || event.button !== 0 ||
          event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;

      const link = event.composedPath().find(node =>
        node instanceof Element && node.matches("a[href], area[href]")
      );
      if (!link || link.hasAttribute("download")) return;

      const target = (link.getAttribute("target") ||
        document.querySelector("base[target]")?.getAttribute("target") || "_self").toLowerCase();
      if (target === "_blank" ? !config.newWindow : !["_self", "_top", "_parent"].includes(target)) return;

      const current = new URL(location.href);
      let destination;
      try {
        destination = new URL(link.getAttribute("href"), document.baseURI);
      } catch {
        return;
      }
      if (destination.protocol !== "https:" && destination.protocol !== "http:") return;
      if (isLocal(current) && isLocal(destination)) return;
      if (config.oauthHosts.some(host => destination.hostname === host ||
          destination.hostname.endsWith("." + host))) return;
      if (current.href.split("#")[0] === destination.href.split("#")[0]) return;

      event.preventDefault();
      browser.runtime.sendNativeMessage(nativeApp, destination.href).then(
        opened => { if (!opened) link.click(); },
        () => link.click()
      );
    });
  }

  setup().catch(() => {});
})();
