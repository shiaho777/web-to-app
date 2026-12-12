# Compose UI in WebToApp

Start with the screen closest to the change. The links below open the implementation, including parameter defaults and overloads. For a searchable editor example, see the [editor guide](../../../../../../../../docs/developer/editor-ui.md) or [中文版](../../../../../../../../docs/zh/developer/editor-ui.md).

## Choose a layout

| Task | Start here | What to reuse |
| --- | --- | --- |
| Add a screen with a title and actions | [SettingsScreen](../screens/SettingsScreen.kt) · [WtaScaffold](WtaScaffold.kt) | `WtaScreen` applies scaffold insets and its own `contentPadding`. Add page margins once. Providing `onBack` also installs the swipe-back container. |
| Show a long list | [HomeScreen](../screens/HomeScreen.kt) · [AboutScreen](../screens/AboutScreen.kt) | Use lazy items with stable keys for mutable lists. Load page data outside items that might stay offscreen. |
| Add an editor setting | [CreateAppWebViewCards](../screens/CreateAppWebViewCards.kt) · [WtaSettings](WtaSettings.kt) | Copy `FullscreenModeCard` for a switch or `BrowserAdvancedConfigCard` for a disclosure. Register the search path. |
| Group related rows | [WtaSettings](WtaSettings.kt) | `WtaSection` groups cards. `WtaSettingCard` leaves horizontal padding to its rows. `WtaSectionDivider` supplies its own inset. |
| Build a custom body with a header | [WtaFeatureCard](WtaFeatureCard.kt) · [WtaCard](WtaCard.kt) | `WtaFeatureCard` pads all sides. Check that inset before putting padded rows inside. |
| Confirm an action or manage a list | [WtaAlertDialog](WtaDialog.kt) · [subscription selector](../screens/CreateAppWebViewCards.kt) | Use the alert for a short decision. For a list with its own toolbar and fields, follow `AdBlockSubscriptionSelectorDialog`. |

## Choose controls by interaction

| Interaction | Component |
| --- | --- |
| Toggle a setting | `WtaToggleRow` handles taps on the row and the switch. Bind both to one value. |
| Pick a value or expand a panel | `WtaChoiceRow` shows the current `value`. Pass `isExpanded` for a disclosure. |
| Pick one of 2–4 short, fixed options | [`WtaSegmentedRow`](WtaControls.kt) |
| Pick from long labels or a changing list | [`WtaSelectableRow`](WtaControls.kt) with a check on the selected item |
| Enter text | [`PremiumTextField`](../components/PremiumComponents.kt) in editor cards, [`WtaTextField`](WtaControls.kt) for standalone fields |
| Act on an item | [`WtaButton` or `WtaIconButton`](WtaButton.kt), [menu items](WtaMenu.kt) for secondary actions. Give icon-only actions a localized description. |
| Change tabs | [`WtaTabRow`](WtaTabRow.kt) and the matching [tab transitions](WtaTransitions.kt) |
| Communicate progress or failure | [`WtaLoadingIndicator`, `WtaLoadingState`, `WtaErrorState`](WtaDisplay.kt). Offer retry when the operation can be repeated. |
| Explain an empty result | [`WtaEmptyState`](WtaSettings.kt) inside a card, [`WtaFullEmptyState`](WtaDisplay.kt) for a page. Give the user a way to proceed. |

## Keep the screen consistent

- **Spacing.** Use [WtaTokens](WtaTokens.kt). `ScreenHorizontal` belongs to the page, `SectionGap` separates groups, `CardGap` separates cards, and `ContentGap` separates controls inside a group. Use `start` and `end` so Arabic layouts mirror correctly.
- **Color and type.** Read `MaterialTheme.colorScheme` and [`MaterialTheme.typography`](../theme/Typography.kt). Use [`WtaColors.semantic`](WtaSemanticColors.kt) for status. Check contrast with light, dark and dynamic colors. The [host theme](../theme/Theme.kt) also applies the user’s font preferences.
- **Icons.** Use the built-in plate on a setting row or [`WtaIconPlate`](WtaDisplay.kt). Set `showIconPlate = false` when custom artwork already includes its background. [AppTypeIcons](../icons/AppTypeIcons.kt) includes a separate offline-pack icon. Reserve [shapes](WtaShapes.kt) and [illustrations](WtaIllustrations.kt) for a focal element.
- **Motion.** Use [WtaMotion](WtaMotion.kt) and [shared transitions](WtaTransitions.kt). Keep actions usable with animations and haptics disabled. Avoid adding a second click handler or haptic to a control that already handles the gesture.
- **Text.** Use `Strings` in all ten languages. Gate host helper text with `ifDescriptionsShown()` or `LocalShowDescriptions`. Keep values, errors and essential status visible.
- **Shared code.** The shell also compiles `ui/design`. Keep editor imports and host services in the caller. Pass data, slots and callbacks into shared components.

## Review a change

Run `./gradlew checkUiDesignSystem` from the repository root to compare screens and components with the existing audit baseline. The audit checks selected source patterns. Verify spacing, touch targets and behavior on a device or emulator. For an editor change, follow the [search and layout checks](../../../../../../../../docs/developer/editor-ui.md#verify-the-change).
