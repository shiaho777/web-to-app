# Compose UI in WebToApp

Start with the screen closest to the change. The links below open the implementation, including parameter defaults and overloads. For a searchable editor example, see the [editor guide](../../../../../../../../docs/developer/editor-ui.md) or [中文版](../../../../../../../../docs/zh/developer/editor-ui.md).

## Design across surfaces / 跨界面设计

[Development standards](../../../../../../../../docs/developer/standards.md) · [开发规范](../../../../../../../../docs/zh/developer/standards.md)

Apply Material 3 Expressive to the full interaction, including expanded controls, dialogs, loading and error states. Keep the header and categories on one surface. Prefer a neighboring tone for content, one active choice and a floating action area that clears the final row. Use [WtaCategoryTabs](WtaCategoryTabs.kt) for scrolling categories and [WtaSelectionStrip](WtaSelectionStrip.kt) for compact build modes.

Material 3 Expressive 覆盖完整交互，包括展开后的控件、弹窗、加载与错误状态。标题和分类共用背景，正文使用相邻表面色。仅突出当前选中项，悬浮操作区避开末行。长分类用 `WtaCategoryTabs`，紧凑构建模式用 `WtaSelectionStrip`。跟随主题，避免渐变、装饰性描边和多余分隔线。

Android Compose components stay on Android. For a control also rendered in a desktop export, trace the exported theme roles and behavior through [DesktopFeatures](../../core/desktopbuilder/DesktopFeatures.kt) and the [desktop runtime](../../../../../../../../docs/developer/desktop-export.md).

Android Compose 控件仅在 Android 上运行。桌面应用中的对应控件应沿 `DesktopFeatures` 和[桌面运行时](../../../../../../../../docs/zh/developer/desktop-export.md)检查导出的主题角色和交互行为。

## Choose a layout

| Task | Start here | What to reuse |
| --- | --- | --- |
| Add a screen with a title and actions | [SettingsScreen](../screens/SettingsScreen.kt) · [WtaScaffold](WtaScaffold.kt) | `WtaScreen` applies scaffold insets and its own `contentPadding`. Add page margins once. Use `onBack` for the toolbar. The host navigation dispatcher owns system and legacy edge gestures. Enable a local `BackHandler` only while a screen must consume back before navigation. |
| Show a long list | [HomeScreen](../screens/HomeScreen.kt) · [AboutScreen](../screens/AboutScreen.kt) | Use lazy items with stable keys for mutable lists. Load page data outside items that might stay offscreen. |
| Add an editor setting | [CreateAppWebViewCards](../screens/CreateAppWebViewCards.kt) · [WtaSettings](WtaSettings.kt) | Copy `FullscreenModeCard` for a switch or `BrowserAdvancedConfigCard` for a disclosure. Register the search path. |
| Group related rows | [WtaSettings](WtaSettings.kt) | `WtaSection` groups cards. `WtaSettingCard` leaves horizontal padding to its rows. Use grouping and spacing first. `WtaSectionDivider` becomes a small gap in tonal layouts. |
| Build a custom body with a header | [WtaFeatureCard](WtaFeatureCard.kt) · [WtaCard](WtaCard.kt) | `WtaFeatureCard` pads all sides. Check that inset before putting padded rows inside. |
| Confirm an action or manage a list | [WtaAlertDialog](WtaDialog.kt) · [subscription selector](../screens/CreateAppWebViewCards.kt) | Use the alert for a short decision. For a list with its own toolbar and fields, follow `AdBlockSubscriptionSelectorDialog`. |

## Choose controls by interaction

| Interaction | Component |
| --- | --- |
| Toggle a setting | `WtaToggleRow` owns the switch role, click action and haptics. Its passive thumb shares the row’s interaction source. |
| Pick a value or expand a panel | `WtaChoiceRow` shows the current `value`. Pass `isExpanded` for a disclosure. |
| Pick one of 2–4 short, fixed options | [`WtaSegmentedRow`](WtaSelectionStrip.kt) supports tapping and dragging. Use the optional preview slot for an illustration above the label, as in [Appearance](../appearance/AppearanceChoices.kt). |
| Choose several options | [`WtaOptionGrid`](WtaOptionGrid.kt) uses tonal toggle buttons and reflows as labels grow. Set `singleChoice` for mutually exclusive values. |
| Set a value beside its label | [`WtaLabeledChoices`](WtaSelectionStrip.kt) puts longer labels above the options and keeps the title searchable. |
| Pick from long labels or a changing list | [`WtaSelectableRow`](WtaControls.kt) shows a single choice by default. Pass `multiple = true` for independent checkboxes. The entire row is one target. |
| Enter text | [`WtaTextField`](WtaControls.kt) delegates to the filled Material `TextField`. Use strings for simple fields and the slot overload for formatted labels, prefixes and suffixes. |
| Act on an item | [`WtaButton` or `WtaIconButton`](WtaButton.kt), [menu items](WtaMenu.kt) for secondary actions. Give icon-only actions a localized description. |
| Filter items | [`WtaChip`](WtaControls.kt) uses Material `FilterChip`. Reserve the combined click and long-press path for the category menu. |
| Change project sections | [`ProjectTabs`](../screens/ProjectScreen.kt) chooses a fixed or scrollable primary tab row based on measured label widths. |
| Change tabs in a compact pager | [`WtaTabRow`](WtaTabRow.kt) with the same `PagerState` as `HorizontalPager`. Use `settledPage` for page actions. In a swipeable drawer use the selected index and a crossfade to keep the close gesture available. |
| Communicate progress or failure | [`WtaLoadingIndicator`, `WtaLoadingState`, `WtaErrorState`](WtaDisplay.kt). Offer retry when the operation can be repeated. |
| Explain an empty result | [`WtaEmptyState`](WtaSettings.kt) inside a card, [`WtaFullEmptyState`](WtaDisplay.kt) for a page. Give the user a way to proceed. |

## Interaction and surfaces

[`WtaSegmentedRow`](WtaSelectionStrip.kt) and [`WtaTabRow`](WtaTabRow.kt) use connected Material toggle buttons. The shapes come from `ButtonGroupDefaults`. Keep the selected index in the caller. A drag previews each option and commits on release. Canceling leaves the saved value untouched. Use the pager overload to follow a swipe.

Use [`wtaControlIndication()`](WtaFeedback.kt) for a Material ripple on custom interactive rows. Leave feedback and shape changes to Material controls. Each action should have one click target and one source of haptic feedback.

Use theme surface colors, grouped shapes and spacing for hierarchy. Avoid decorative strokes, gradients and extra press animations. Retain functional cues such as focus, cropping bounds and color selection. Pair containers with their matching foreground roles so system and custom themes work in both light and dark mode.

For persistent editing actions, see the `HorizontalFloatingToolbar` in [CreateAppScreen](../screens/CreateAppScreen.kt). Keep the primary save action distinct from preview and reserve space for navigation insets.

## Keep the screen consistent

- **Spacing.** Use [WtaTokens](WtaTokens.kt). `ScreenHorizontal` belongs to the page, `SectionGap` separates groups, `CardGap` separates cards, and `ContentGap` separates controls inside a group. Use `start` and `end` so Arabic layouts mirror correctly.
- **Color and type.** Read `MaterialTheme.colorScheme` and [`MaterialTheme.typography`](../theme/Typography.kt). Use [`WtaColors.semantic`](WtaSemanticColors.kt) for status. Check contrast with light, dark and dynamic colors. The [host theme](../theme/Theme.kt) also applies the user’s font preferences.
- **Icons.** Use the leading icon slot of the Material list item for switch rows. Use [`WtaIconPlate`](WtaDisplay.kt) for standalone artwork. Set `showIconPlate = false` when custom artwork already includes its background. [AppTypeIcons](../icons/AppTypeIcons.kt) includes a separate offline-pack icon. Reserve [shapes](WtaShapes.kt) and [illustrations](WtaIllustrations.kt) for a focal element.
- **Menus.** Use [WtaDropdownMenu](WtaMenu.kt) for a single scrollable group. For mutually exclusive choices, follow the sort menu in [HomeScreen](../screens/HomeScreen.kt). Material 3 handles the selected state, shape and focus. Keep unrelated actions in a separate group.
- **Modal surfaces.** [WtaAlertDialog](WtaDialog.kt) and [HostModalSheet](../screens/HostModalSheet.kt) retain their native scrim on all devices. On supported devices debug and benchmark builds use system window blur. Dialogs use `LocalDialogBackdrop` and sheets tie the radius to their visible height. Power saving, low memory devices, disabled motion and system blur restrictions keep the native scrim alone. Keep the window effect in the host. The Shell compiles shared dialogs without the host animation package. Run sheet actions through the supplied callback so the sheet can finish hiding before the next surface opens. Keep actions that update the open sheet, such as resetting a filter, local.
- **Task progress.** [BuildProgress and RuntimeTaskProgress](../screens/TaskProgress.kt) share `TaskProgressBar`, which uses the Material wavy indicator and respects reduced motion. Report the current measurement to accessibility services even while the bar is moving. Use an indeterminate indicator for unknown totals, verification and extraction. Pause freezes the bar and removes the speed. Announce phase changes separately from byte counts. Replace progress immediately when a result arrives.
- **Project navigation.** Wrap a destination that shares a project with [ProjectPage](../animation/ProjectTransition.kt) inside the existing navigation transition. Apply `projectCardBounds` to the stable outer card and `projectIconBounds` only to the corresponding saved image. Use the same project ID and icon path at both ends. When a project is missing, a replacement image is pending, or the source has scrolled away, let the page transition run without forcing a scroll. Keep the editor text at its destination size.
- **Reordering.** Use [ReorderMotion](../animation/ReorderMotion.kt) for a bounded list of measured rows. Give each row a stable key, use the same key order for the handle, and persist the new order on drop. For the scrolling home list, keep the lazy layout in charge of placement and reuse `reorderLift` for the held row.
- **Motion.** Use `MaterialTheme.motionScheme` for new animations. Use spatial specs for movement and effects specs for opacity and colors. [WtaMotion](WtaMotion.kt) adapts the same preferences for existing callers. Use [shared transitions](WtaTransitions.kt) for settings. Keep actions usable with animations and haptics disabled. Avoid adding a second click handler or haptic to a control that already handles the gesture.
- **Text.** Use `Strings` in all ten languages. Gate host helper text with `ifDescriptionsShown()` or `LocalShowDescriptions`. Keep values, errors and essential status visible.
- **Shared code.** The shell also compiles `ui/design`. Keep editor imports and host services in the caller. Pass data, slots and callbacks into shared components.

## Review a change

Run `./gradlew checkUiDesignSystem` from the repository root to compare screens and components with the existing audit baseline. Material cards, surfaces and buttons are supported. The audit tracks hardcoded colors and radii in screens and components, and rejects retired component names throughout the UI. Run `python3 -m unittest scripts.ui.test_audit_ui_design_system` when changing these rules. Verify spacing, touch targets and behavior on a device or emulator. For an editor change, follow the [search and layout checks](../../../../../../../../docs/developer/editor-ui.md#verify-the-change).
