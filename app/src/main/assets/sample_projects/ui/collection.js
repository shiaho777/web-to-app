function directory(title, guides, editable) {
  const key = 'projects'
  const search = input(text.search, '', { type: 'search' })
  const results = stack()
  const filters = div('')
  const posts = (window.samplePosts || []).map(post => ({ ...post, id: 'wp-' + post.id }))
  let pinned = false
  function edit(entry = {}) {
    const name = input(text.title, entry.title || '', { required: true })
    const link = input('https://', entry.url || '', { type: 'url', required: true, maxlength: 2048, dir: 'ltr' })
    const tag = input(t('分类', 'Category', 'الفئة'), entry.tag || '')
    const error = el('div', { role: 'alert' })
    modal(entry.id ? text.edit : text.add, stack(name, link, tag, error), () => {
      const url = webLink(link.value)
      if (!name.value.trim() || !url) {
        error.textContent = t('请填写标题及 HTTP 或 HTTPS 链接', 'Enter a title and HTTP or HTTPS link', 'أدخل عنوانًا ورابط HTTP أو HTTPS')
        return false
      }
      const item = { id: entry.id || 'local-' + Date.now(), title: name.value.trim(), tag: tag.value.trim(), url }
      const records = load(key, [])
      save(key, entry.id ? records.map(x => x.id === entry.id ? item : x) : [item, ...records])
      search.value = ''
      pinned = false
      paint()
    })
  }
  function paint() {
    const pins = load('favorites', [])
    const local = editable ? load(key, []) : []
    const shown = [...local, ...guides, ...posts].filter(entry =>
      (!pinned || pins.includes(entry.id)) && find([entry.title, entry.tag, entry.url, entry.content].join(' '), search.value))
    filters.replaceChildren(choose([text.all, text.pinned], Number(pinned), i => { pinned = !!i; paint() }))
    results.replaceChildren(...shown.map(entry => {
      const url = entry.url && webLink(entry.url)
      const own = local.includes(entry)
      const caption = url ? el('a', { href: url }, entry.title) : h(entry.title)
      return card(
        row(div('grow', sub(entry.tag), caption),
          iconBtn('star', text.pin, () => { toggle('favorites', entry.id); paint() }, pins.includes(entry.id))),
        entry.content ? el('p', {}, entry.content) : sub(url),
        div('tools',
          action(copyLabel, () => copyText(url || entry.content)),
          own && iconBtn('edit', text.edit, () => edit(entry)),
          own && iconBtn('trash', text.remove, () => confirmRemove(entry.title, () => {
            save(key, local.filter(item => item.id !== entry.id))
            if (pins.includes(entry.id)) toggle('favorites', entry.id)
            paint()
          })))
      )
    }))
    if (!shown.length) results.append(empty(text.noMatch))
    else if (editable) results.prepend(button(exportLabel + ' JSON', () => exportText('projects.json', JSON.stringify(shown, null, 2))))
  }
  search.oninput = paint
  render(title, 'WordPress · WebToApp', editable ? button(text.add, () => edit()) : null, search, filters, results)
  paint()
}
