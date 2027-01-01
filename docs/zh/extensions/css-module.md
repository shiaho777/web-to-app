# 用 CSS 修改网页样式

给示例网站的一级标题加一圈绿色边框。新建 [HCJ 插件](/zh/extensions/js-module)，把下面两个文件放在同一个目录。旧插件可以保留 `main.js` 和 `style.css`，新建插件直接使用 `plugin.html`。

## plugin.json

这个插件只在示例网站运行，不需要工具栏按钮。

```json
{
  "id": "heading-outline",
  "name": "Heading Outline",
  "version": "1.0.0",
  "description": "Outline headings on example.com",
  "matches": ["https://example.com/*"],
  "runAt": "document_end",
  "permissions": [],
  "toolbar": false
}
```

## plugin.html

```html
<script type="hcj/page">
hcj.addStyle('h1 { outline: 3px solid #126b56 }')
</script>
```

## 在项目中验证

1. 在[管理插件](/zh/guide/more-features/extension-modules)里保存插件，或把两个文件放在 ZIP 根目录，将扩展名改成 `.hcj` 后导入。
2. 在网页项目里开启 **插件**，点 **添加插件**，选中 **Heading Outline**。保存并预览 `https://example.com/`。
3. 标题周围应出现绿色边框。把颜色换成 `#b45309`，保存插件并重载页面，边框应变成棕色。

同一个插件在同一页再次调用 `hcj.addStyle` 会替换之前的样式。需要保留多条规则时，把它们合在一次调用里。普通 `<style>` 标签只影响插件面板。
