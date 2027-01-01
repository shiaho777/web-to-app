# 网页自动翻译

把生成应用中页面的*内容*翻译为目标语言。

**位置**　[编辑通用配置](/zh/guide/app-actions/edit-common-config/)编辑器中的 **翻译** 卡片。

![选择目标语言和翻译时机](../../screenshots/translate.jpg "mark:14,350,171,50")

## 试用与检查

用「示例网站」测试，开启自动翻译，目标语言选中文，打开加载后翻译。保存后联网打开项目，对照原文检查首段。请用公开页面试验，翻译服务会收到要翻译的文字。

## 选项

- **启用**　打开翻译叠加层(`translateEnabled`)。
- **目标语言**　提供 20 种语言。
- **引擎**　Google、MyMemory、LibreTranslate 或 Lingva,并在它们之间自动故障转移。

## 说明

- 这翻译的是生成应用的内容。与**构建器**的界面语言(从[我的应用](/zh/guide/main-screen/my-apps)顶栏的[语言按钮](/zh/guide/main-screen/language)设置)相互独立。
- 长页面会按大小分块发送，不再用一次请求装下整页。
