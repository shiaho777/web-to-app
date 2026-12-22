const title = t('会话实验室', 'Session lab', 'مختبر الجلسة')
const endpoint = '/api/session'
function display(info) {
  const entries = Object.entries(info.entries)
  const name = input(t('键', 'Key', 'المفتاح'), '', { required: true })
  const value = input(t('值', 'Value', 'القيمة'), '', { required: true })
  const form = el('form', { class: 'stack' }, name, value, el('button', { type: 'submit' }, text.save))
  form.onsubmit = (e) => {
    e.preventDefault()
    if (name.value.trim())
      run(async () => display(await api(endpoint, 'POST', { name: name.value.trim(), value: value.value })))
  }
  render(
    title,
    'PHP ' + info.version,
    iconBtn('refresh', text.refresh, refresh),
    div(
      'grid',
      stat(t('服务器时间', 'Server time', 'وقت الخادم'), info.time),
      stat(t('内存', 'Memory', 'الذاكرة'), Math.round(info.memory / 1024) + ' KB')
    ),
    outputTools('session.json', () => JSON.stringify(info.entries, null, 2)),
    card(h(t('临时键值对', 'Temporary values', 'قيم مؤقتة')), form),
    card(
      row(
        h('Session · ' + entries.length),
        entries.length
          ? button(
              text.reset,
              () =>
                confirmRemove('Session', async () => display(await api(endpoint, 'DELETE')), text.reset),
              'danger'
            )
          : null
      ),
      entries.length
        ? list(
            ...entries.map(([key, val]) =>
              div(
                'line',
                div('grow', h(key), sub(val)),
                iconBtn('edit', text.edit, () => {
                  name.value = key
                  value.value = val
                  value.focus()
                }),
                iconBtn('trash', text.remove, async () =>
                  display(await api(endpoint, 'POST', { name: key }))
                )
              )
            )
          )
        : empty()
    )
  )
}
async function refresh() {
  display(await api(endpoint))
}
start(refresh)
