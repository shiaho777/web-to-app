# 编辑器卡片与设置搜索

用户可以逐层展开卡片，也可以通过「搜索设置」直接跳到子项。两种操作都应保留原有配置。比如搜索「状态栏常驻」时，即使全屏模式处于关闭状态，用户也应能看到目标控件，且全屏开关仍然关闭。

下面的示例来自 [CreateAppWebViewCards.kt](https://github.com/shiaho777/web-to-app/blob/main/app/src/main/java/com/webtoapp/ui/screens/CreateAppWebViewCards.kt)。其他页面的组件选型见 [UI 组件指南](https://github.com/shiaho777/web-to-app/blob/main/app/src/main/java/com/webtoapp/ui/design/README.md)。

## 先安排页面与操作

标题和分类共用一层主题背景，正文用相邻的表面色。长分类使用 `WtaCategoryTabs`，只突出当前项。构建模式、桌面目标等短选项参考 `WtaSelectionStrip`。保存与预览参考 `CreateAppScreen` 的悬浮工具栏，避免额外的整宽底色，给末项留出滚动空间。

通用配置在同一条列表中依次展示基本、显示、功能、浏览器和导出。顶部分类跟随滚动高亮，点击分类可平滑滚动到该组。隐藏没有可用设置的分类。网页项目的运行模式入口位于搜索与保存模板之间，和搜索结果共用一个详情页。工具栏和智能通知等开关行只显示图标、标题和开关，子选项在行下方展开。

展开后优先显示当前值和必要操作。将低频选项按用途分组，避免每一层都加卡片。输入框、弹窗、选中态和动画遵循[开发规范](/zh/developer/standards)。

## 先确定点击卡头的行为

- **启用或关闭功能**时，参考 `FullscreenModeCard`。将 `WtaToggleRow` 的 `checked` 绑定到功能开关，由回调更新模型。
- **展开少量选项**时，用 `rememberWtaSettingExpansion(title)` 保存展开状态，传给 `WtaChoiceRow` 的 `isExpanded`。
- **高级设置、特殊设置、应用与构建、运行与权限**都用 `EditorDisclosureCard` 在原处展开。前两项在浏览器组，后两项在导出组。每项独立保存展开状态，使用 `WtaPersistentExpandedContent` 保留已加载的内容。搜索路径和更改记录要指向对应的卡片。

卡头只放图标、标题和对应的操作控件。把说明放到需要解释的子项旁。条件内容使用 `AnimatedVisibility`，配合 `CardExpandTransition` 和 `CardCollapseTransition`。

下面简化了 `FullscreenModeCard` 的布局。`wtaSettingChildrenVisible` 允许搜索临时显示子项。`WtaOptionGrid` 中的状态栏和导航栏选项分别绑定自己的值和回调，父开关关闭时仍保持禁用。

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

## 对齐卡片内容

- 设置行直接放进 `WtaSettingCard`。行组件已包含两侧的 `WtaSpacing.RowHorizontal`。用间距组织同组内容。启用色调控件时 `WtaSectionDivider()` 会留出小段间距，无需再画线。
- 普通输入和带自定义标签、前后缀的输入都用 `WtaTextField`。编辑操作选用相应的 `WtaButton` 样式，按压形变交给 Material 处理。`WtaToggleRow` 将整行作为一个开关，不要再给子控件绑定点击事件或震动。
- 输入框、标签、按钮和选项组放进 `Column`，水平内边距用 `RowHorizontal`，垂直内边距用 `ContentGap`。控件之间用 `ContentGap`，分区之间用 `SectionGap`。嵌在分组里的子开关保留行组件自己的缩进。
- 选项组标题用主色和 `labelMedium`。两到四个固定短选项用 `WtaSegmentedRow`，长标签或动态列表用 `WtaSelectableRow`。当前选项的说明用 `bodySmall`。
- 辅助说明用 `ifDescriptionsShown()` 或 `LocalShowDescriptions` 控制。当前值、错误、唯一的状态提示和确认按钮始终可见。「显示说明文字」只影响构建器。

## 让搜索定位到控件

1. 在 `ui/screens/EditorSettingsCatalog.kt` 里按实际层级登记卡片、分组和设置行。复用界面中的[多语言标题](/zh/developer/i18n)，其他常用叫法可以加为搜索别名。
2. 在 `EditorSettingsSearch.kt` 的 `EditorConfigCard` 中按显示顺序登记卡片，指定所属分类和可见条件。搜索和顶部分类共用 `editorCards` 的顺序。定位时只计算可见卡片和额外的错误提示行。分类标题包含在组内第一项中，顶部运行模式入口单独定位。
3. `WtaSettingRow` 会自动向 [WtaSettingReveal](https://github.com/shiaho777/web-to-app/blob/main/app/src/main/java/com/webtoapp/ui/design/WtaSettingReveal.kt) 登记标题。自定义控件用 `Modifier.wtaSettingAnchor(title)` 标记目标。上层折叠项用 `rememberWtaSettingExpansion`，受开关控制的子项用 `wtaSettingChildrenVisible`。
4. 在 `EditorSettingsSearchTest` 中验证嵌套结果的完整路径，并检查会隐藏该设置的应用类型。影响导出应用的功能还要完成[导出检查](/zh/developer/config-drift)。

![在编辑器中搜索「网页字体大小」](../guide/screenshots/editor-search.jpg)
![在网页布局里调整网页字体大小](../guide/screenshots/text-size.jpg)

## 验证改动

在仓库根目录运行搜索测试。

```bash
./gradlew :app:testStandardDebugUnitTest --tests '*EditorSettingsSearchTest' --no-configuration-cache
```

将更新后的构建器安装到模拟器。先手动展开卡片，再关闭父开关并搜索子项。检查高亮位置，保存并重新打开，确认父开关仍然关闭。用 `adb shell uiautomator dump` 对比相邻卡片的内容起点和行高，再用截图检查间距和文字截断。关闭说明文字、增大字号、切换到阿拉伯语后分别复查。若改动影响导出行为，还要重建 [Shell 模板](/zh/developer/shell-sync)，导出新 APK 验证。

涉及桌面功能时，参照[桌面导出管线](/zh/developer/desktop-export)确认实际运行界面也读取了这些设置。
