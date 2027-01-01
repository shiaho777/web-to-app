# 广告拦截

使用 hosts 规则和 cosmetic 过滤在生成的应用中拦截广告。

**位置**　[编辑通用配置](/zh/guide/app-actions/edit-common-config/)编辑器中的 **广告拦截** 卡片。

![添加过滤规则源或填写拦截规则](../../../../../.github/assets/screenshots/zh/10-editor-more.jpg)

## 试用与检查

先记录一个页面中能正常打开的内容，再只启用一个规则源，重载同一页。若正文、登录或播放也被拦截，逐个停用最近加入的规则，定位误拦项。

## 选项

- **启用**　打开去广告(`adBlockEnabled`)。
- **规则**　自定义拦截规则(`adBlockRules`)。
- **订阅**　过滤订阅 URL(`adBlockSubscriptions`),从[Hosts 拦截](/zh/guide/more-features/hosts-adblock)中的内置列表与导入的自定义源中选取。

## 说明

- 在 [Hosts 拦截](/zh/guide/more-features/hosts-adblock)中全局管理过滤列表和订阅(内置 23 个社区列表)。
- 去广告同时贯通预览与导出:宿主去广告器服务预览，规则文本随导出的 APK 一起发布，由应用在启动时解析。列表很大时，进度显示 **Compiling ad-block rules...**,不再停在模板重打包那一步。启动时，下载的规则在后台线程解析。窗口保持可操作，第一页会等到规则装好再打开。
