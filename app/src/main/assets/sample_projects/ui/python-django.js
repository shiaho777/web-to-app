const title = t('版本更新日志', 'Release notes', 'ملاحظات الإصدار')
const draft = t('草稿', 'Draft', 'مسودة'),
  published = t('已发布', 'Published', 'منشور')
let tab = 0,
  articles = []
async function change(method, data) {
  const token = document.cookie
    .split('; ')
    .find((c) => c.startsWith('csrftoken='))
    .split('=')[1]
  const response = await fetch('/api/articles', {
    method,
    headers: { 'Content-Type': 'application/json', 'X-CSRFToken': token },
    body: JSON.stringify(data),
  })
  if (!response.ok) throw Error()
  articles = (await response.json()).articles
  tab = 0
  paint()
}
function edit(post = {}) {
  const name = input(t('版本号', 'Version', 'الإصدار'), post.title || '', { required: true })
  const body = el(
    'textarea',
    { placeholder: text.body, maxlength: 8000, 'aria-label': text.body },
    post.body ?? t('## 新功能\n- \n\n## 问题修复\n- ', '## Added\n- \n\n## Fixed\n- ', '## الإضافات\n- \n\n## الإصلاحات\n- ')
  )
  const toggle = el('input', { type: 'checkbox', checked: post.published, style: 'width:25px' })
  const box = modal(
    post.id ? text.edit : text.add,
    stack(name, body, el('label', { class: 'row' }, published, toggle)),
    async () => {
      if (!name.value.trim()) return false
      await change('POST', {
        id: post.id,
        title: name.value.trim(),
        body: body.value,
        published: toggle.checked,
      })
    }
  )
  if (post.id)
    body.after(
      button(
        text.remove,
        () =>
          confirmRemove(post.title, async () => {
            await change('DELETE', { id: post.id })
            box.close()
          }),
        'danger'
      )
    )
}
function paint() {
  const shown = articles.filter((a) => !tab || a.published === (tab === 2))
  render(
    title,
    'Django · ORM',
    button(text.add, () => edit()),
    div(
      'grid',
      stat(draft, articles.filter((a) => !a.published).length),
      stat(published, articles.filter((a) => a.published).length)
    ),
    choose([text.all, draft, published], tab, (i) => {
      tab = i
      paint()
    }),
    articles.some(a => a.published) && outputTools('CHANGELOG.md', () =>
      articles.filter(a => a.published).map(a => '# ' + a.title + '\n\n' + a.body).join('\n\n')),
    shown.length
      ? card(
          list(
            ...shown.map((a) =>
              button(
                [
                  div('grow', h(a.title), sub(a.body.slice(0, 80))),
                  badge(a.published ? published : draft),
                  icon('edit'),
                ],
                () => edit(a),
                'line'
              )
            )
          )
        )
      : div(
          'hero stack',
          h(t('记录新版本', 'Start a release', 'إصدار جديد')),
          sub(
            t(
              '先保存草稿，准备好再发布。',
              'Save a draft and publish when ready.',
              'احفظ مسودة ثم انشرها عندما تكون جاهزًا.'
            )
          ),
          button(text.add, () => edit())
        )
  )
}
start(async () => {
  articles = (await api('/api/articles')).articles
  paint()
})
