# Development standards

Start with one observable behavior. For example, “Ask where to save each download” means the app opens a system picker before writing the file and respects cancellation. A saved selection alone tells us little about those two outcomes.

## Change a shared setting

1. **Define its scope.** Decide whether it belongs to the builder, the saved project, this build session or the target user. Identify the applicable project types, operating systems and engines. Keep Android-only identifiers and permission grants on Android.
2. **Use one saved value.** Update the model, defaults and migration or normalization for older projects. Reuse that value in the editor and build screens. Keep search, section expansion, target switching and preview gestures free of unintended writes.
3. **Follow each reader.** Check preview, launcher APK, standalone Android and the relevant desktop targets in the [architecture map](/developer/architecture). Include both system and Gecko paths where they differ. Try the appropriate platform API when a feature depends on native services. If an input cannot work, explain the constraint at the relevant control or before export.
4. **Preserve compatibility.** Keep field names, allowed values, units and defaults aligned. Check disabled and missing values, conflicting legacy choices, private sessions and settings that require JavaScript. If an agent tool exposes the feature, keep the tool schema, permissions and implementation aligned.
5. **Choose the artifact.** Use the [Android field checks](/developer/config-drift) and [desktop rebuild table](/developer/desktop-export). Existing standalone apps contain snapshots. Export a fresh copy to observe a packaging change.

### Example: a download destination

Trace `WebViewConfig.downloadLocationMode` through the effective browser settings. On Android, follow the download handler and the destination permission granted to that installation. On desktop, `DesktopProject.networkSettings()` writes `page.network.downloadLocation`. Follow `downloads.rs` and the handoff in `gecko.rs`. Preserve the older private-download fallback for missing fields. The computer must resolve its own destination. A phone's directory URI is meaningful only to the provider that issued it.

## Interface and interaction

Use the [Compose component guide](https://github.com/shiaho777/web-to-app/blob/main/app/src/main/java/com/webtoapp/ui/design/README.md) and [editor examples](/developer/editor-ui). The same standards apply to dialogs, pickers, players, empty states, errors and the controls inside expanded sections.

- **Hierarchy.** Follow Material 3 Expressive. Use related theme surfaces for navigation and content. Let spacing, typography and selection distinguish groups. Avoid gradients, decorative borders, repeated lines and stacked tinted cards. Preserve focus, selection, validation and crop boundaries.
- **Navigation.** Use `WtaCategoryTabs` for scrollable categories and `WtaSelectionStrip` for a compact mode switch. Highlight the current choice. For persistent editor actions, follow `HorizontalFloatingToolbar` in `CreateAppScreen`. Reserve scroll space for the last item, keyboard and system bars.
- **Motion.** Prefer a Material control's built-in feedback. Use `MaterialTheme.motionScheme` for additional motion, spatial specs for geometry and effects specs for color or opacity. Make cancellation reversible. Respect reduced motion. Avoid duplicate clicks and haptics.
- **Themes.** Use paired surface and foreground roles. Preserve Android dynamic color where available, custom palettes and the selected light or dark mode. Desktop scripts read exported light and dark roles through `appearance.js`. System mode follows the computer's color scheme preference. Those exported roles do not sample the computer's wallpaper.
- **Text and accessibility.** Follow [localization](/developer/i18n) for ten languages. Gate optional host explanations with `ifDescriptionsShown()` or `LocalShowDescriptions`. Keep current values, errors, required actions and essential status visible. Provide accessible names, meaningful states, keyboard focus and usable targets with large text and RTL layouts.

## Check a minified Play release

Save the previous Play AAB outside the build directory. Run `./gradlew :app:bundleGplayRelease` and compare the two bundles with the same distribution and ABI settings.

```sh
python3 scripts/check_release_optimization.py app/build/outputs/bundle/gplayRelease/app-gplay-release.aab --baseline previous.aab
```

The script verifies the DEX checksums against the bundle’s R8 metadata. Size changes are in bytes and rate changes are in percentage points. It fails if optimized resource shrinking is off or any of the three rates falls below the [Android vitals minimum](https://developer.android.com/google/play/vitals/code-optimization). Measure startup and memory separately on the same device and project.

Keep fields and constructors used by Gson, native callbacks and names used by reflection. For a new serialized type outside the model package that lacks Kotlin data class members, add a targeted rule. Test an upgrade with existing projects, preview, export and launch the exported APK. Check the standard build separately because its obfuscation policy differs.

### Check startup and memory

The builder reads language preferences while setting up dependency injection and applies the saved language before opening any screen. Theme settings update from a single preferences snapshot. The UI receives the font and palette together. Home reads project summaries and creates the draft and undo history on first editor access. Check first launch, upgrades, cold starts from a launcher APK, language and theme changes, and editing, undoing and saving.

After a force-stop, check the launch trace for a boot broadcast. The receiver restores startup rules, alarms and notifications on a worker thread, releases the wake lock and finishes the broadcast. When changing this path, rebuild the standalone APK template and check both the builder and an exported APK.

`app/src/main/baselineProfiles/startup-prof.txt` guides startup class placement in DEX files. When changing an entry point, review startup traces and the S-marked rules in `app/src/main/baseline-prof.txt`. Exclude code used only when editing or exporting. Check the merged startup profile and verify class placement in the release artifact.

Alternate signed builds from the same channel on one device with the same project. Warm up once per group. Report `speed` and `speed-profile` with an installed baseline profile separately. Use `am start -W` to confirm a cold process and record time to first frame. Also measure when the home project card becomes visible. Sample main process PSS and RSS with `dumpsys meminfo` at the same point after launch. Keep the raw samples and report medians.

## Keep Robolectric tests independent

The JVM suite uses SDK 33 and a plain `android.app.Application` by default. A test that needs a different application can declare it with `@Config(application = …)`. For a service test, construct the service with its own dependencies. Integration tests that need host bindings can use `withHostServices(context) { … }` to load Koin modules without starting background monitoring. Cancel and join any jobs the test owns before closing the resources they use.

If `runTest` throws `UncaughtExceptionsBeforeTest`, inspect the suppressed exceptions in the Gradle XML report under `app/build/test-results/testStandardDebugUnitTest/`. The previous test may have exited while a coroutine was still running. For example, stopping global Koin during host startup can remove the Android context while the health monitor is being created. Run the preceding tests and the failing test together to check the fix.

## Review a change

Keep code in the owning module. Name small functions clearly and put explanations in the PR or docs. Preserve cancellation and report failures at the boundary that can handle them. Limit bridges to permitted origins and capabilities. Keep credentials, personal files and machine paths out of examples and public artifacts.

| Area | Evidence to record when verifying |
| --- | --- |
| Saved setting | New and existing projects, enabled and disabled states, save and reopen, entry from search |
| Android | Preview and a fresh export where relevant, device or emulator, OS and engine. Include the shell rebuild for changes to embedded runtime code |
| Desktop | Target OS and architecture, project type, engine, launcher release, actual action and result for each affected target |
| Downloads and packaging | Empty and warm cache, failed or canceled download, integrity checks and retry behavior |
| Interface | Light and dark themes, custom colors, long labels, helper text hidden, reduced motion and last control reachable |

Report what ran and what remains unverified. A compiled binary, a verified archive and an observed application behavior are three different results. Follow the [contribution guide](/developer/contributing) for submission.
