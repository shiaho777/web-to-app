const title = t('站点管理器', 'Site manager', 'مدير المواقع')
const category = t('分类', 'Category', 'الفئة')
const query = input(text.search, '', { type: 'search' })
const results = stack()
let sites = []
function edit(site = {}) {
  const name = input(text.title, site.name || '', { required: true })
  const url = input('https://', site.url || '', { required: true, type: 'url', maxlength: 2048, dir: 'ltr' })
  const tag = input(category, site.category || '')
  const warning = el('div', { role: 'alert' })
  modal(site.id ? text.edit : text.add, stack(field(text.title, name), field('URL', url), field(category, tag), warning), async () => {
    const address = webLink(url.value)
    if (!name.value.trim() || !address || address.length > 2048) {
      warning.textContent = t('请填写标题和有效的 HTTP 或 HTTPS 网址', 'Enter a title and a valid HTTP or HTTPS URL', 'أدخل عنوانًا ورابط HTTP أو HTTPS صالحًا')
      return false
    }
    await api(site.id ? '/api/sites/' + site.id : '/api/sites', site.id ? 'PUT' : 'POST',
      { name: name.value, url: address, category: tag.value })
    query.value = ''
    await refresh()
  })
}
function paint() {
  const shown = sites.filter(site => find([site.name, site.url, site.category].join(' '), query.value))
  results.replaceChildren(...shown.map(site => card(
    row(webLink(site.url) ? el('a', { href: webLink(site.url) }, site.name) : h(site.name), site.category && badge(site.category)),
    sub(site.url),
    row(action(copyLabel, () => copyText(site.url)), iconBtn('edit', text.edit, () => edit(site)),
      iconBtn('trash', text.remove, () => confirmRemove(site.name, async () => {
        await api('/api/sites/' + site.id, 'DELETE')
        await refresh()
      })))
  )))
  if (shown.length) results.prepend(outputTools('sites.json', () => JSON.stringify(shown, null, 2)))
  else if (sites.length) results.append(empty(text.noMatch))
  else results.append(card(h('WebToApp'), sub('https://shiaho777.github.io/web-to-app/'),
    button(t('添加文档站', 'Add documentation site', 'إضافة موقع التوثيق'), () =>
      edit({ name: 'WebToApp', url: 'https://shiaho777.github.io/web-to-app/', category: 'Docs' }))))
}
async function refresh() {
  sites = await api('/api/sites')
  paint()
}
query.oninput = paint
start(async () => {
  await refresh()
  render(title, 'FastAPI · SQLite', button(text.add, () => edit()), query, results)
})
