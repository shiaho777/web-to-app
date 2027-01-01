# Hosts Blocking

A hosts-rule ad blocker with cosmetic filtering. Open it from [Toolbox → Hosts Blocking](/guide/main-screen/more).

![Choose filter lists or import a source](../screenshots/hosts.jpg)

## Add and test a list

1. Tap the download button beside a filter list, or import your own source from a file or URL. Check the downloaded lists.
2. In the project, open **Extensions & Network → [Ad Blocking](../app-actions/edit-common-config/ad-blocking)**. Select the subscription, save and reload the site in System WebView.
3. Check images, login and video playback. If anything breaks, disable the new source and reload the same page. Rebuild standalone APKs after adjusting the rules.

## uBlock filter sources

Search for **uBlock** to find the Ads, Privacy, Quick Fixes, Badware Risks and Unbreak lists.

WebToApp applies the supported network, cosmetic, and scriptlet rules from these feeds in System WebView. It evaluates the feeds' mobile and Chromium branches and skips conditions for unavailable capabilities. Explicit `$doc`, `$document`, and `$all` rules can block a top-level page and show a message in its place.

## Blocking requests and hiding elements

A domain rule can stop a request. A cosmetic rule hides an element on a loaded page. If an image disappears but leaves a gap, inspect the layout and cosmetic rules.
