# Compose UI in WebToApp

Start with the screen closest to the change. The links below open the implementation, including parameter defaults and overloads. For a searchable editor example, see the [editor guide](../../../../../../../../docs/developer/editor-ui.md) or [中文版](../../../../../../../../docs/zh/developer/editor-ui.md).

## Choose a layout

| Task | Start here | What to reuse |
| --- | --- | --- |
| Add a screen with a title and actions | [SettingsScreen](../screens/SettingsScreen.kt) · [WtaScaffold](WtaScaffold.kt) | `WtaScreen` applies scaffold insets and its own `contentPadding`. Add page margins once. Use `onBack` for the toolbar. The host navigation dispatcher owns system and legacy edge gestures. Enable a local `BackHandler` only while a screen must consume back before navigation. |
| Show a long list | [HomeScreen](../screens/HomeScreen.kt) · [AboutScreen](../screens/AboutScreen.kt) | Use lazy items with stable keys for mutable lists. Load page data outside items that might stay offscreen. |
| Add an editor setting | [CreateAppWebViewCards](../screens/CreateAppWebViewCards.kt) · [WtaSettings](WtaSettings.kt) | Copy `FullscreenModeCard` for a switch or `BrowserAdvancedConfigCard` for a disclosure. Register the search path. |
| Group related rows | [WtaSettings](WtaSettings.kt) | `WtaSection` groups cards. `WtaSettingCard` leaves horizontal padding to its rows. `WtaSectionDivider` supplies its own inset. |
| Build a custom body with a header | [WtaFeatureCard](WtaFeatureCard.kt) · [WtaCard](WtaCard.kt) | `WtaFeatureCard` pads all sides. Check that inset before putting padded rows inside. |
| Confirm an action or manage a list | [WtaAlertDialog](WtaDialog.kt) · [subscription selector](../screens/CreateAppWebViewCards.kt) | Use the alert for a short decision. For a list with its own toolbar and fields, follow `AdBlockSubscriptionSelectorDialog`. |

## Choose controls by interaction

| Interaction | Component |
| --- | --- |
| Toggle a setting | `WtaToggleRow` owns the switch role, click action and haptics. Its passive thumb shares the row’s interaction source. |
| Pick a value or expand a panel | `WtaChoiceRow` shows the current `value`. Pass `isExpanded` for a disclosure. |
| Pick one of 2–4 short, fixed options | [`WtaSegmentedRow`](WtaSelectionStrip.kt) supports tapping and dragging. Use the optional preview slot for an illustration above the label, as in [Appearance](../appearance/AppearanceChoices.kt). |
| Set a value beside its label | [`WtaLabeledChoices`](WtaSelectionStrip.kt) puts longer labels above the options and keeps the title searchable. |
| Pick from long labels or a changing list | [`WtaSelectableRow`](WtaControls.kt) shows a single choice by default. Pass `multiple = true` for independent checkboxes. The entire row is one target. |
| Enter text | [`WtaTextField`](WtaControls.kt) delegates to Material `OutlinedTextField`. Use strings for simple fields and the slot overload for formatted labels, prefixes and suffixes. |
| Act on an item | [`WtaButton` or `WtaIconButton`](WtaButton.kt), [menu items](WtaMenu.kt) for secondary actions. Give icon-only actions a localized description. |
| Filter items | [`WtaChip`](WtaControls.kt) uses Material `FilterChip`. Reserve the combined click and long-press path for the category menu. |
| Change tabs | [`WtaTabRow`](WtaTabRow.kt) with the same `PagerState` as `HorizontalPager`. Use `settledPage` for page actions. In a swipeable drawer use the selected index and a crossfade to keep the close gesture available. |
| Communicate progress or failure | [`WtaLoadingIndicator`, `WtaLoadingState`, `WtaErrorState`](WtaDisplay.kt). Offer retry when the operation can be repeated. |
| Explain an empty result | [`WtaEmptyState`](WtaSettings.kt) inside a card, [`WtaFullEmptyState`](WtaDisplay.kt) for a page. Give the user a way to proceed. |

## Interaction and surfaces

[`WtaSegmentedRow`](WtaSelectionStrip.kt) and [`WtaTabRow`](WtaTabRow.kt) share a framed track and a moving indicator. Short groups show a check. Tabs, dense groups and enlarged text use an underline to preserve label space. Keep the selected index in the caller. A drag previews each option and commits the final value on release. Canceling the gesture leaves the saved value untouched. Use the pager overload for swipeable content so the indicator follows the page position.

Use [`wtaControlIndication()`](WtaFeedback.kt) on custom clickable, toggleable and selectable rows. The same interaction source drives the press, mouse hover and keyboard focus feedback. Use `leadingMark = false` for a narrow horizontal choice. Material buttons and chips keep their own indications. Each action should have one click target and one source of haptic feedback.

Use `background` for the page, `surface` for ordinary cards and `surfaceContainerLow` for inset controls. The host keeps pages white or charcoal as users change the accent or card tint. Use `primaryContainer` for selection and `WtaButton` for primary actions. Standalone actions such as Select all should have a visible boundary. Use `WtaDefaults.outlinedTextFieldColors()` for fields that need the full Material API. Use `WtaCard` for panels, `WtaDefaults.switchColors()` for switches embedded in rows, and `WtaDefaults.floatingContainer` for overlays. Use the matching foreground color for each container. Let the user’s theme supply the palette and rounded corners.

## Keep the screen consistent

- **Spacing.** Use [WtaTokens](WtaTokens.kt). `ScreenHorizontal` belongs to the page, `SectionGap` separates groups, `CardGap` separates cards, and `ContentGap` separates controls inside a group. Use `start` and `end` so Arabic layouts mirror correctly.
- **Color and type.** Read `MaterialTheme.colorScheme` and [`MaterialTheme.typography`](../theme/Typography.kt). Use [`WtaColors.semantic`](WtaSemanticColors.kt) for status. Check contrast with light, dark and dynamic colors. The [host theme](../theme/Theme.kt) also applies the user’s font preferences.
- **Icons.** Use the built-in plate on a setting row or [`WtaIconPlate`](WtaDisplay.kt). Set `showIconPlate = false` when custom artwork already includes its background. [AppTypeIcons](../icons/AppTypeIcons.kt) includes a separate offline-pack icon. Reserve [shapes](WtaShapes.kt) and [illustrations](WtaIllustrations.kt) for a focal element.
- **Menus.** Use [WtaDropdownMenu](WtaMenu.kt) for a single scrollable group. For mutually exclusive choices, follow the sort menu in [HomeScreen](../screens/HomeScreen.kt). Material 3 handles the selected state, shape and focus. Keep unrelated actions in a separate group.
- **Modal surfaces.** [WtaAlertDialog](WtaDialog.kt) and [HostModalSheet](../screens/HostModalSheet.kt) retain their native scrim on all devices. On supported devices debug and benchmark builds use system window blur. Dialogs use `LocalDialogBackdrop` and sheets tie the radius to their visible height. Power saving, low memory devices, disabled motion and system blur restrictions keep the native scrim alone. Keep the window effect in the host. The Shell compiles shared dialogs without the host animation package. Run sheet actions through the supplied callback so the sheet can finish hiding before the next surface opens. Keep actions that update the open sheet, such as resetting a filter, local.
- **Task progress.** [BuildProgress and RuntimeTaskProgress](../screens/TaskProgress.kt) use the same Material 3 indicator. Report the current measurement to accessibility services even while the bar is moving. Use an indeterminate indicator for unknown totals, verification and extraction. Pause freezes the bar and removes the speed. Announce phase changes separately from byte counts. Replace progress immediately when a result arrives.
- **Project navigation.** Wrap a destination that shares a project with [ProjectPage](../animation/ProjectTransition.kt) inside the existing navigation transition. Apply `projectCardBounds` to the stable outer card and `projectIconBounds` only to the corresponding saved image. Use the same project ID and icon path at both ends. When a project is missing, a replacement image is pending, or the source has scrolled away, let the page transition run without forcing a scroll. Keep the editor text at its destination size.
- **Reordering.** Use [ReorderMotion](../animation/ReorderMotion.kt) for a bounded list of measured rows. Give each row a stable key, use the same key order for the handle, and persist the new order on drop. For the scrolling home list, keep the lazy layout in charge of placement and reuse `reorderLift` for the held row.
- **Motion.** Use `MaterialTheme.motionScheme` for new animations. Use spatial specs for movement and effects specs for opacity and colors. [WtaMotion](WtaMotion.kt) adapts the same preferences for existing callers. Use [shared transitions](WtaTransitions.kt) for settings. Keep actions usable with animations and haptics disabled. Avoid adding a second click handler or haptic to a control that already handles the gesture.
- **Text.** Use `Strings` in all ten languages. Gate host helper text with `ifDescriptionsShown()` or `LocalShowDescriptions`. Keep values, errors and essential status visible.
- **Shared code.** The shell also compiles `ui/design`. Keep editor imports and host services in the caller. Pass data, slots and callbacks into shared components.

## Review a change

Run `./gradlew checkUiDesignSystem` from the repository root to compare screens and components with the existing audit baseline. Material cards, surfaces and buttons are supported. The audit tracks hardcoded colors and radii in screens and components, and rejects retired component names throughout the UI. Run `python3 -m unittest scripts.ui.test_audit_ui_design_system` when changing these rules. Verify spacing, touch targets and behavior on a device or emulator. For an editor change, follow the [search and layout checks](../../../../../../../../docs/developer/editor-ui.md#verify-the-change).
