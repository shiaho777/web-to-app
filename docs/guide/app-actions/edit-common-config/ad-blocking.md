# Ad Blocking

Blocks ads in the generated app using hosts rules and cosmetic filtering.

**Where:** the **Ad blocking** card in the [Edit Common Config](/guide/app-actions/edit-common-config/) editor.

![Add filter lists or write blocking rules](../../../../.github/assets/screenshots/10-editor-more.jpg)

## Try it and check the result

Start with a page that loads correctly. Enable one rule source and reload it. If content, login or playback breaks, disable recent additions one at a time to isolate the rule.

## Options

- **Enable** — turn ad blocking on (`adBlockEnabled`).
- **Rules** — custom blocking rules (`adBlockRules`).
- **Subscriptions** — filter subscription URLs (`adBlockSubscriptions`), chosen from the built-in lists and your imported custom sources in [Hosts Blocking](/guide/more-features/hosts-adblock).

## Notes

- Manage filter lists and subscriptions globally in [Hosts Blocking](/guide/more-features/hosts-adblock) (23 built-in community lists).
- Ad blocking is wired for both preview and export: the host blocker serves preview, and the rule text ships inside the exported APK for the app to parse at launch. A large list shows **Compiling ad-block rules...** while that step runs. At launch, a downloaded list is parsed off the main thread. The window stays responsive, and the first page waits until the rules are ready.
