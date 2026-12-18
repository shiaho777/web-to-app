const title = t('编辑台', 'Editorial desk', 'مكتب التحرير')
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
  const name = input(text.title, post.title || '', { required: true })
  const body = el(
    'textarea',
    { placeholder: text.body, maxlength: 8000, 'aria-label': text.body },
    post.body || ''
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
          h(t('写一篇新文章', 'Start a story', 'ابدأ مقالة')),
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
