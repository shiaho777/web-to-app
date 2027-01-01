# Hosts Blocking

A hosts-rule ad blocker with cosmetic filtering. Open it from [Toolbox → Hosts Blocking](/guide/main-screen/more).

![Choose filter lists or import a source](../screenshots/hosts.jpg)

## Features

- **Active rules count** — see how many blocking rules are loaded.
- **Sources** — manage filter subscriptions: download, import from a file or URL, or delete a source. Custom imports get a display name and render as their own cards with enable/disable/delete.
- **Built-in lists** — 23 community filter lists (EasyList, uBlock Origin, AdGuard, AdAway, plus 8 language-specific lists).
- **Search** — find specific rules.
- **Clear** — remove all loaded rules (with confirmation).

## uBlock filter sources

Search for **uBlock** to find the Ads, Privacy, Quick Fixes, Badware Risks, and Unbreak feeds. Download the lists you want, then select the downloaded subscriptions in the app editor under **Privacy → Ad Blocking**. Existing Ads and Privacy selections receive the expanded official feeds on refresh.

WebToApp applies the supported network, cosmetic, and scriptlet rules from these feeds in System WebView. It evaluates the feeds' mobile and Chromium branches and skips conditions for unavailable capabilities. Explicit `$doc`, `$document`, and `$all` rules can block a top-level page and show a message in its place.

## Cosmetic filtering

Beyond host blocking, a MutationObserver-based cosmetic filter hides elements matched by cosmetic rules.

## Notes

- Ad blocking is wired for both preview and export: the host blocker serves preview, and the compiled rule set ships inside the generated APK.
- Configure ad blocking per app under [Privacy](/guide/config/privacy) — the per-app subscription selector offers the built-in lists **and your imported custom sources**.
