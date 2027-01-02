# Editor cards and settings search

A setting needs to work in two ways. A user can open the card by hand or jump straight to a nested control from **Search settings**. Both routes must preserve the saved values until the user changes them.

The examples below live in [CreateAppWebViewCards.kt](https://github.com/shiaho777/web-to-app/blob/main/app/src/main/java/com/webtoapp/ui/screens/CreateAppWebViewCards.kt). See the [component guide](https://github.com/shiaho777/web-to-app/blob/main/app/src/main/java/com/webtoapp/ui/design/README.md) for other screens.

## Arrange navigation and actions

Keep the title and categories on one themed surface with an adjacent tone for content. Use `WtaCategoryTabs` for long categories and emphasize the selected item. Follow `WtaSelectionStrip` for short build modes and desktop targets. Use the floating toolbar in `CreateAppScreen` for save and preview, with room to scroll the last item clear of the toolbar and no extra full-width background.

Common settings use one continuous list ordered by Basic, Display, Features, Browser and Export. Highlight the current section as the list scrolls. Tapping a section scrolls to its first item. Hide empty sections. In web projects, the launch mode action sits between Search and Save template and opens the same detail view as its search result. Show only the icon, title and switch for features such as the toolbar and smart notifications. Expand their options below the switch.

Lead expanded groups with the current value and essential actions. Group infrequent options by task without wrapping each level in another card. Follow the [development standards](/developer/standards) for fields, dialogs, selection and motion.

## Choose the header

- **Toggle a feature** as in `FullscreenModeCard`. Bind `checked` on `WtaToggleRow` to the feature. Its callback updates the model.
- **Reveal a short group** with `rememberWtaSettingExpansion(title)`. Pass the local state to `isExpanded` on `WtaChoiceRow`.
- **Advanced Settings, Special Settings, App & build and Runtime & permissions** expand inline with `EditorDisclosureCard`. Keep the first pair under Browser and the second under Export. Each card has its own expansion state and uses `WtaPersistentExpandedContent` to retain loaded controls. Match search paths and change history to the owning card.

Use a title and icon in the header. Put explanations beside the controls that need them. Use `AnimatedVisibility` with `CardExpandTransition` and `CardCollapseTransition` for dependent controls.

This simplified `FullscreenModeCard` uses `wtaSettingChildrenVisible` to reveal search results temporarily. Each system bar option in `WtaOptionGrid` has its own value and callback. Both remain disabled while the parent switch is off.

```kotlin
WtaSettingCard {
    WtaToggleRow(
        icon = Icons.Outlined.Fullscreen,
        title = Strings.fullscreenMode,
        checked = enabled,
        onCheckedChange = onEnabledChange
    )
    AnimatedVisibility(
        visible = wtaSettingChildrenVisible(Strings.fullscreenMode, enabled),
        enter = CardExpandTransition,
        exit = CardCollapseTransition
    ) {
        WtaOptionGrid(
            listOf(
                WtaOption(Strings.showStatusBar, showStatusBar, Icons.Outlined.SignalCellularAlt,
                    Strings.editorStatusBar, enabled, onShowStatusBarChange),
                WtaOption(Strings.showNavigationBar, showNavigationBar, Icons.Outlined.HorizontalRule,
                    Strings.editorNavBar, enabled, onShowNavigationBarChange)
            ), 2
        )
    }
}
```

## Align the contents

- Put full-width rows directly in `WtaSettingCard`. Each row already has `WtaSpacing.RowHorizontal` on both sides. Group related rows with spacing. In tonal controls `WtaSectionDivider()` provides a small gap. Avoid adding another line.
- Use `WtaTextField` for text and slot-based inputs. Use `WtaButton` with the appropriate variant for editor actions. Material handles pressed shapes. A `WtaToggleRow` exposes one switch for the whole row, so avoid a second click handler or haptic.
- Wrap inputs, labels, buttons and option groups in a `Column` with horizontal `RowHorizontal` and vertical `ContentGap` padding. Use `ContentGap` between controls and `SectionGap` between sections. Rows nested in a padded group keep their own inset.
- Use `labelMedium` in the primary color for an option group. Pick `WtaSegmentedRow` for two to four short choices and `WtaSelectableRow` for long or dynamic lists. Keep a selected option’s explanation in `bodySmall`.
- Gate helper text with `ifDescriptionsShown()` or `LocalShowDescriptions`. Keep current values, validation errors, essential status and confirmation actions visible. This preference belongs to the builder.

## Make the setting searchable

1. In `ui/screens/EditorSettingsCatalog.kt`, register the row under its real card and groups. Reuse the same [localized titles](/developer/i18n) as the UI. Use aliases for alternative search terms.
2. Register cards in display order in `EditorConfigCard` in `EditorSettingsSearch.kt`. Specify the section and visibility rules. Search and the section bar share the order from `editorCards`. Count only visible cards and any additional error row when calculating scroll indices. Include each section heading in its first item and handle the launch mode action separately.
3. `WtaSettingRow` already registers its title with [WtaSettingReveal](https://github.com/shiaho777/web-to-app/blob/main/app/src/main/java/com/webtoapp/ui/design/WtaSettingReveal.kt). For custom content, attach `Modifier.wtaSettingAnchor(title)` to the target. Use `rememberWtaSettingExpansion` for collapsible ancestors and `wtaSettingChildrenVisible` for controls behind a switch.
4. Extend `EditorSettingsSearchTest`. Assert the full path for a nested result and check an app type that hides the setting. For a runtime feature, also follow the [export checklist](/developer/config-drift).

![Find Webpage Text Size in the editor](../guide/screenshots/editor-search.jpg)
![Adjust Webpage Text Size under Page layout](../guide/screenshots/text-size.jpg)

## Verify the change

Run the focused test from the repository root.

```bash
./gradlew :app:testStandardDebugUnitTest --tests '*EditorSettingsSearchTest' --no-configuration-cache
```

Install the updated builder on an emulator. Open the card manually, then find a nested setting with its parent switched off. Check the highlight and confirm the switch stays off after saving and reopening. Compare row bounds with adjacent cards using `adb shell uiautomator dump` and inspect a screenshot for spacing and clipping. Repeat with descriptions hidden, a larger font and Arabic layout. For exported behavior, rebuild the [shell template](/developer/shell-sync) and test a newly exported APK.

For desktop features, follow the [desktop pipeline](/developer/desktop-export) to confirm that the runtime UI consumes the same choices.
