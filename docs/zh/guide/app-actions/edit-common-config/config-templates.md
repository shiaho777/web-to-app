# 配置模板

把工具栏、页面字号和网络选项等浏览器设置保存成模板，就能在其他项目中复用。

打开[项目编辑器](./)，点顶栏最右侧的 **配置模板** 图标。网页项目中，它位于地球图标右侧。

![点顶栏最右侧的配置模板图标](../../../../../.github/assets/screenshots/zh/23-web-form.jpg "mark:312,53,33,35")
![在菜单中选择保存为模板](../../screenshots/templates.jpg "mark:226,94,122,44")

## 在另一个项目复用设置

先在一个项目调好工具栏和网页字号，点编辑器右上角模板按钮，保存为「阅读」。用另一个测试项目试套模板，保存前核对工具栏、字号、网址和导出设置。

## 模板包含什么

模板保存整份浏览器配置（`WebViewConfig`）。套用后，浏览器行为、工具栏、网络和隐私设置会一起替换，网页项目还应核对[网页运行模式](./web-launch-mode)。应用名称、网址、图标、项目文件和 APK 包名、签名等不会随模板更换。

## 使用方法

- **保存为模板** 把编辑器当前的配置以指定名称（1–40 字符）保存。同名再次保存会覆盖旧模板。
- **套用** 在模板菜单中点模板名称，替换当前项目的浏览器设置。检查后点 **保存**。
- **导出当前配置** 把编辑器里的配置写成 `webtoapp-config-template` JSON 文件(`*.wta-config.json`)。已保存模板上的**导出**同样写出那份快照。
- **导入配置** 读取这种 JSON，或一份裸的 `WebViewConfig` 对象。无关 JSON 会被拒绝。同名会加上数字后缀。导入同时把配置套到当前编辑器。
- **管理模板** 对已保存模板重命名、导出或删除。

## 说明

- 模板保存在本地(app 存储中的 `config_templates.json`)，应用升级不会丢失。
- 应用内 Agent 也可以管理模板，支持 `ListConfigTemplates`、`SaveConfigTemplate`、`ApplyConfigTemplate`、`DeleteConfigTemplate`，只读的 `ExportConfigTemplate`，以及 `ImportConfigTemplate`。
