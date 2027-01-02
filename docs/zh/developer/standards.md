# 开发规范

先写清用户能观察到的行为。例如「每次询问下载位置」意味着应用在写文件前会打开系统选择器，用户取消后也不会留下文件。只看选项是否保存，无法判断这两个结果。

## 修改通用配置

1. **确定设置属于谁。** 区分构建器偏好、已保存项目、本次构建选项和目标设备用户的选择。明确适用的项目类型、系统和内核。Android 专用标识和授权留在 Android。
2. **只保存一份值。** 同步调整模型、默认值以及旧项目迁移或归一化逻辑。编辑器和构建页复用同一个值。搜索、展开分组、切换目标和手势预览都不应意外写入项目。
3. **追到实际读取处。** 按[架构说明](/zh/developer/architecture)检查预览、轻入口、独立 APK 和受影响的桌面目标。系统内核和 Gecko 行为不同的地方要分别处理。功能依赖原生服务时优先寻找对应平台 API。输入确实不兼容时，在相关控件旁或导出前解释原因。
4. **保持兼容。** 对齐字段名、可选值、单位和默认值。考虑关闭状态、缺失值、旧配置冲突、临时会话和 JavaScript 依赖。Agent 工具也提供此功能时，同步更新参数、权限和实现。
5. **选择要更新的产物。** 参照 [Android 字段检查](/zh/developer/config-drift)和[桌面重建对照表](/zh/developer/desktop-export)。已分发的独立应用保留了当时的配置，观察打包改动时要重新导出。

### 示例：下载位置

从 `WebViewConfig.downloadLocationMode` 追踪到浏览器实际采用的设置。Android 端检查下载处理代码和当前安装实例获得的目录权限。桌面端由 `DesktopProject.networkSettings()` 写入 `page.network.downloadLocation`，继续追踪 `downloads.rs` 和 `gecko.rs` 的参数传递。字段缺失时保留旧版私有下载选项的处理方式。电脑需要自行解析保存位置，手机上的目录 URI 只对提供这个 URI 的服务有意义。

## 界面与交互

参考 [Compose 组件指南](https://github.com/shiaho777/web-to-app/blob/main/app/src/main/java/com/webtoapp/ui/design/README.md)和[编辑器示例](/zh/developer/editor-ui)。弹窗、选择器、播放器、空状态、错误提示和展开后的每个控件都遵循相同的规范。

- **层次。** 使用 Material 3 Expressive。导航和内容采用同一主题下深浅相近的表面色。用留白、字级和选中态区分分组。避免渐变、装饰性细边框、重复分隔线和多层套色卡片。保留焦点、选中、校验和裁剪所需的边界。
- **导航。** 可滚动分类使用 `WtaCategoryTabs`，紧凑的模式切换使用 `WtaSelectionStrip`，突出当前选项。编辑器常驻操作参考 `CreateAppScreen` 的 `HorizontalFloatingToolbar`。给列表末项、键盘和系统栏预留空间。
- **动效。** 优先使用 Material 控件自带的反馈。额外动效使用 `MaterialTheme.motionScheme`，位移和尺寸使用空间动画，颜色和透明度使用效果动画。手势取消后恢复原值，尊重减少动态效果的偏好，避免重复响应点击或振动。
- **主题。** 表面色和前景色配套使用。保留可用的 Android 动态取色、自定义配色以及用户选择的明暗模式。桌面脚本通过 `appearance.js` 读取导出的浅色和深色配色。跟随系统时按电脑的明暗偏好选择，不会重新提取电脑壁纸颜色。
- **文案与无障碍。** 按[国际化规范](/zh/developer/i18n)覆盖十种语言。宿主辅助说明使用 `ifDescriptionsShown()` 或 `LocalShowDescriptions`。当前值、错误、必要操作和关键状态保持可见。控件要有无障碍名称、明确状态和键盘焦点，大字号与从右向左布局下也能操作。

## 检查 Google Play 正式版

先把上一个 Play 版 AAB 复制到构建目录外。执行 `./gradlew :app:bundleGplayRelease`，用相同渠道、相同 ABI 配置的两个包进行比较。

```sh
python3 scripts/check_release_optimization.py app/build/outputs/bundle/gplayRelease/app-gplay-release.aab --baseline previous.aab
```

脚本会逐个核对 DEX 校验值与包内 R8 记录。体积差值以字节表示，比例差值以百分点表示。若未开启优化型资源缩减，或三项比例中任一项低于 [Android Vitals 公布的最低值](https://developer.android.com/google/play/vitals/code-optimization)，检查会失败。启动时间和内存需要在同一设备上使用同一项目单独测量。

保留 Gson 读取的字段和构造器、原生回调及反射使用的名称。在模型包外新增序列化类型时，如果它没有 Kotlin 数据类的成员，需要单独补充保留规则。测试时覆盖安装旧版，打开已有项目，预览、导出并运行导出的 APK。标准版采用不同的混淆策略，需要单独验证。

### 检查启动速度和内存

构建器的语言读取与依赖注入并行，打开任何界面前仍要应用保存的语言。主题设置从同一份偏好更新，颜色与字体一起交给界面。首页只读项目摘要，首次进入编辑器时才创建草稿与撤销记录。修改这些路径时，请分别验证首次启动、覆盖升级、冷启动轻入口、切换语言与主题、进入编辑器后撤销和保存。

强停后重开应用时，检查启动跟踪中是否有开机广播。接收器在后台恢复自启动、闹钟和通知，任务结束后释放唤醒锁并完成广播。修改恢复逻辑时要重建独立 APK 模板，同时检查构建器和导出的 APK。

`app/src/main/baselineProfiles/startup-prof.txt` 用于安排启动类在 DEX 中的位置。调整入口后，结合启动跟踪和 `app/src/main/baseline-prof.txt` 中带 S 标记的规则检查类名，排除仅在编辑或导出时使用的代码。检查合并后的启动配置和正式包中的实际类分布。

对比同一设备、同一份工程和同一渠道的签名包，交替安装，每组先预热一次。分别记录 `speed` 和安装基准配置后的 `speed-profile` 结果。用 `am start -W` 核对进程冷启动和首帧时间，另记首页项目卡片可见时间，并在相同时间点用 `dumpsys meminfo` 记录主进程的 PSS 和 RSS。保留原始样本并报告中位数。

## 隔离 Robolectric 测试

JVM 测试默认使用 SDK 33 和普通的 `android.app.Application`。需要其他应用类时，用 `@Config(application = …)` 单独指定。测试服务时，直接创建所需的服务并传入依赖。集成测试需要宿主依赖时，可用 `withHostServices(context) { … }` 加载 Koin 模块，无需启动后台监控。释放资源前，先取消测试启动的协程并等待它们结束。

如果 `runTest` 一开始就抛出 `UncaughtExceptionsBeforeTest`，请打开 `app/build/test-results/testStandardDebugUnitTest/` 下的 Gradle XML 报告，查看 `Suppressed` 中的原始异常。前面的测试可能已经结束，但它启动的协程还在运行。例如，宿主启动时如果测试提前关闭全局 Koin，正在创建健康监控器的协程就可能取不到 Android 上下文。验证修复时，把之前的测试和报错的测试放在一起运行。

## 评审改动

实现放在负责该行为的模块中。用命名明确的小函数表达意图，解释写在 PR 或文档里。保留取消信号，在能处理错误的位置报告失败。网页桥接要校验来源与能力授权。示例和公开产物中不得出现凭据、私人文件或本机路径。

| 范围 | 验证时记录的内容 |
| --- | --- |
| 保存设置 | 新旧项目、启用与关闭、保存后重新打开、通过搜索进入 |
| Android | 相关的预览与新导出应用、真机或模拟器、系统与内核。涉及随包运行时代码时记录 Shell 重建情况 |
| 桌面 | 每个受影响目标的系统和架构、项目类型、内核、启动器版本、实际操作与结果 |
| 下载与打包 | 空缓存与已有缓存、下载失败或取消、完整性检查和重试表现 |
| 界面 | 深浅主题、自定义配色、长文案、隐藏说明、减少动态效果、最后一个控件能否触达 |

写清实际执行和未验证的部分。编译成功、归档校验通过、应用行为符合预期是三种不同的结果。提交方式见[贡献指南](/zh/developer/contributing)。
