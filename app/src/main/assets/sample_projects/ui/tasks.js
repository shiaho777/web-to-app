function taskBoard(title, service) {
  let filter = 0,
    query = '',
    tasks = [],
    pending = false
  const completed = t('已完成', 'Done', 'مكتملة'),
    active = t('待办', 'Active', 'نشطة')
  const inspector = project === 'php-slim'
  const placeholder = inspector ? t('记录复现步骤或问题', 'Log a bug or steps to reproduce', 'سجّل مشكلة أو خطوات تكرارها')
    : t('添加检查项', 'Add a check', 'أضف فحصًا')
  const draft = input(placeholder, '', { required: true, maxlength: 160 })
  const search = input(text.search, '', { type: 'search' })
  const items = list()
  const summary = div(inspector ? 'grid' : 'hero')
  const controls = div('')
  const details = el(
    'details',
    {},
    el('summary', {}, t('查看接口响应', 'Inspect API response', 'عرض استجابة الواجهة')),
    el('pre')
  )
  const history = stack()
  const requests = []
  async function request(method, path, data) {
    const before = performance.now()
    const result = await api(service + path, method, data)
    if (inspector) {
      requests.unshift([method + ' ' + service + path, Math.round(performance.now() - before), result])
      requests.length = Math.min(requests.length, 5)
      history.replaceChildren(
        ...requests.map(([name, time, body]) =>
          el(
            'details',
            {},
            el('summary', {}, name + ' · ' + time + ' ms'),
            el('pre', { dir: 'ltr' }, JSON.stringify(body, null, 2))
          )
        )
      )
    }
    return result
  }
  const form = el(
    'form',
    { class: 'row' },
    draft,
    el('button', { type: 'submit', class: 'icon', 'aria-label': text.add }, icon('plus'))
  )
  const clear = button(
    t('清除已完成', 'Clear completed', 'حذف المكتملة'),
    () => confirmRemove(completed, () => change('DELETE', '/completed/all')),
    'flat'
  )
  async function update() {
    const result = await request('GET', '')
    tasks = result.data
    details.querySelector('pre').textContent = JSON.stringify(result, null, 2)
    paint()
  }
  async function change(method, path, data) {
    if (pending) return false
    pending = true
    try {
      await request(method, path, data)
      await update()
      return true
    } finally {
      pending = false
    }
  }
  form.onsubmit = (e) => {
    e.preventDefault()
    const value = draft.value.trim()
    if (!value) return draft.focus()
    run(async () => {
      if (await change('POST', '', { text: value })) {
        if (draft.value.trim() === value) draft.value = ''
        query = search.value = ''
        filter = 0
        paint()
      }
    })
  }
  function edit(item) {
    const field = input(placeholder, item.text, { required: true, maxlength: 160 })
    const remove = button(
      text.remove,
      () =>
        confirmRemove(item.text, async () => {
          if (await change('DELETE', '/' + item.id)) box.close()
        }),
      'danger'
    )
    const box = modal(text.edit, stack(field, remove), () =>
      field.value.trim() ? change('PATCH', '/' + item.id, { text: field.value.trim() }) : false
    )
  }
  function paint() {
    const done = tasks.filter((x) => x.done).length,
      percent = tasks.length ? Math.round((done / tasks.length) * 100) : 0
    if (inspector) {
      summary.replaceChildren(stat(active, tasks.length - done), stat(completed, done))
    } else {
      const dial = svg(
        '0 0 100 100',
        `<g fill="none" stroke-width="9"><circle cx="50" cy="50" r="40" stroke="var(--track)"/><circle transform="rotate(-90 50 50)" cx="50" cy="50" r="40" pathLength="100" stroke-dasharray="${percent} 100" stroke-linecap="${percent ? 'round' : 'butt'}" stroke="var(--primary)"/></g><text x="50" y="56" fill="var(--ink)" font-size="18" font-weight="600" text-anchor="middle">${percent}%</text>`
      )
      dial.setAttribute('width', '104')
      summary.replaceChildren(
        row(
          div(
            'grow',
            sub(t('任务进度', 'Progress', 'تقدم المهام')),
            big(done + ' / ' + tasks.length),
            sub(tasks.length - done + ' ' + active)
          ),
          dial
        )
      )
    }
    const shown = tasks.filter((x) => (!filter || x.done === (filter === 2)) && find(x.text, query))
    controls.replaceChildren(
      choose([text.all, active, completed], filter, (i) => {
        filter = i
        paint()
      })
    )
    items.replaceChildren(
      ...shown.map((item) => {
        const toggleBtn = button(
          item.done ? icon('check') : '',
          () => change('PATCH', '/' + item.id + '/toggle'),
          'icon' + (item.done ? ' on' : ''),
          { 'aria-pressed': String(item.done), 'aria-label': item.text }
        )
        const name = el(item.done ? 's' : 'b', { class: item.done ? 'sub' : 'grow' }, item.text)
        return div(
          'line',
          toggleBtn,
          div('grow', name),
          iconBtn('edit', text.edit, () => edit(item))
        )
      })
    )
    if (!shown.length) items.append(empty(query ? text.noMatch : text.empty))
    clear.hidden = !done
  }
  search.oninput = () => {
    query = search.value
    paint()
  }
  start(async () => {
    await update()
    render(
      title,
      inspector ? 'PHP · REST' : 'Node.js',
      iconBtn('refresh', text.refresh, update),
      summary,
      form,
      outputTools(inspector ? 'issues.md' : 'release.md', () =>
        ['# ' + title, '', ...tasks.map(item => '- [' + (item.done ? 'x' : ' ') + '] ' + item.text)].join('\n')),
      controls,
      card(search, items, clear),
      inspector ? card(h(t('最近请求', 'Recent requests', 'أحدث الطلبات')), history) : card(details)
    )
  })
}
