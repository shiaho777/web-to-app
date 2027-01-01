# Change a page with CSS

Give the example site's main heading a green outline. Create an [HCJ plugin](/extensions/js-module) with the two files below in the same directory. Older packages can keep `main.js` and `style.css`. Use `plugin.html` for new work.

## plugin.json

This example runs automatically on one site with no toolbar button.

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

## Check the result

1. Save the plugin in [Manage Plugins](/guide/more-features/extension-modules), or put both files at the root of a ZIP archive, rename it with the `.hcj` extension and import it.
2. Enable **Plugins** in a website project, tap **Add plugins** and select **Heading Outline**. Save and preview `https://example.com/`.
3. Look for a green outline around the heading. Change the color to `#b45309`, save the plugin and reload. The outline should turn brown.

Calling `hcj.addStyle` again in the same plugin and document replaces its previous CSS. Combine rules in one call to keep them all. A regular `<style>` element styles the plugin panel only.
