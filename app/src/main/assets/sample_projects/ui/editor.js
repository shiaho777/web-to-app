function journal(title, engine, route) {
  const faq = project === 'php-laravel'
  const question = faq ? t('问题', 'Question', 'السؤال') : text.title
  const answer = faq ? t('解答', 'Answer', 'الإجابة') : text.body
  const template = faq ? {
    title: t('离线打开后页面空白怎么办？', 'Why is the page blank offline?', 'لماذا تظهر صفحة فارغة دون اتصال؟'),
    content: t('检查入口是否为 index.html，并将 CSS、图片和脚本改为本地相对路径。', 'Check index.html and use local relative paths for CSS, images and scripts.', 'تحقق من index.html واستعمل مسارات نسبية للملفات المحلية.'),
  } : {
    title: t('构建记录', 'Build log', 'سجل البناء'),
    content: t('## 版本\n- 入口文件\n- 构建命令\n## 验证结果', '## Version\n- Entry file\n- Build command\n## Test results', '## الإصدار\n- ملف الدخول\n- أمر البناء\n## نتائج الاختبار'),
  }
  function exportAll() {
    if (!faq) return records.map(item => '# ' + item.title + '\n\n' + item.content).join('\n\n---\n\n')
    const page = el('main', {}, el('h1', {}, title), records.map(item =>
      el('details', {}, el('summary', {}, item.title), markdown(item.content))))
    return '<!doctype html><html lang="' + locale + '" dir="' + document.dir +
      '"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">' +
      el('title', {}, title).outerHTML +
      '<style>main{font:16px/1.6 system-ui;max-width:45rem;margin:auto;padding:1rem;overflow-wrap:anywhere}details{border-bottom:1px solid;padding:1rem}summary{cursor:pointer;font-weight:bold}</style>' +
      page.outerHTML + '</html>'
  }
  let records = [],
    favorites = false
  const entries = list()
  const filters = div('')
  const search = input(text.search, '', { type: 'search' })
  search.oninput = paint
  function markdown(value) {
    const paper = div('entry')
    for (let line of value.split('\n')) {
      const tag = /^#{1,3} /.test(line) ? 'h2' : line.startsWith('> ') ? 'blockquote' : 'p'
      line = line.replace(/^(#{1,3}|>) /, '').replace(/^[-*] /, '• ')
      const p = el(tag)
      for (const part of line.split(/(\*\*.+?\*\*|`.+?`)/g)) {
        if (part.startsWith('**') && part.endsWith('**')) p.append(el('strong', {}, part.slice(2, -2)))
        else if (part.startsWith('`') && part.endsWith('`')) p.append(el('code', {}, part.slice(1, -1)))
        else p.append(part)
      }
      paper.append(p)
    }
    return paper
  }
  async function update() {
    records = (await api(route)).data
    paint()
  }
  function edit(item = {}) {
    const name = input(question, item.title || '', { required: true })
    const body = el(
      'textarea',
      { 'aria-label': answer, placeholder: answer + ' · Markdown', rows: 8, maxlength: 8000 },
      item.content || ''
    )
    const preview = div('')
    const refresh = () => preview.replaceChildren(markdown(body.value))
    body.oninput = refresh
    refresh()
    const form = modal(
      item.id ? text.edit : text.add,
      stack(name, body, sub(t('实时预览', 'Live preview', 'معاينة مباشرة')), preview),
      async () => {
        if (!name.value.trim()) return false
        const response = await api(item.id ? route + '/' + item.id : route, item.id ? 'PUT' : 'POST', {
          title: name.value.trim(),
          content: body.value,
        })
        if (!response.success) throw Error()
        favorites = false
        search.value = ''
        await update()
      }
    )
    if (item.id)
      body.after(
        button(
          text.remove,
          () =>
            confirmRemove(item.title, async () => {
              await api(route + '/' + item.id, 'DELETE')
              if (load('pins', []).includes(item.id)) toggle('pins', item.id)
              form.close()
              await update()
            }),
          'danger'
        )
      )
  }
  function paint() {
    const pins = load('pins', [])
    const shown = records.filter(
      (item) =>
        (!favorites || pins.includes(item.id)) && find(item.title + ' ' + item.content, search.value)
    )
    filters.replaceChildren(
      choose([text.all + ' · ' + records.length, text.pinned + ' · ' + pins.length], +favorites, (i) => {
        favorites = !!i
        paint()
      })
    )
    entries.replaceChildren(
      ...shown.map((item) =>
        div(
          'line',
          button(
            div('grow', h(item.title), sub(item.content.replace(/[#*`>]/g, '').slice(0, 64))),
            () =>
              modal(
                item.title,
                stack(
                  markdown(item.content),
                  action(text.edit, (e) => {
                    e.target.closest('dialog').close()
                    edit(item)
                  })
                )
              ),
            'line grow'
          ),
          iconBtn(
            'star',
            text.pin,
            () => {
              toggle('pins', item.id)
              paint()
            },
            pins.includes(item.id)
          ),
          iconBtn('edit', text.edit, () => edit(item))
        )
      )
    )
    if (!records.length) {
      entries.append(
        div(
          'hero stack',
          h(template.title),
          button(t('使用模板', 'Use template', 'استخدم قالبًا'), () => edit(template))
        )
      )
    } else if (!shown.length) entries.append(empty(search.value ? text.noMatch : text.empty))
  }
  start(async () => {
    await update()
    render(
      title,
      engine,
      button(text.add, () => edit()),
      search,
      filters,
      card(entries),
      outputTools(faq ? 'help.html' : 'notes.md', exportAll)
    )
  })
}
