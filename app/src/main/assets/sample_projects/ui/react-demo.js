const { createElement: r, useState } = React
const heading = t('任务看板', 'Task board', 'لوحة المهام')
const stages = [
  t('待办', 'To do', 'للتنفيذ'),
  t('进行中', 'Doing', 'قيد التنفيذ'),
  t('已完成', 'Done', 'مكتملة'),
]
document.title = heading
root.className = 'stack'
function Board() {
  const [cards, setCards] = useState(() =>
    load('cards', [
      { id: 1, name: t('整理本周灵感', 'Organize ideas', 'تنظيم الأفكار'), stage: 0, star: true },
      { id: 2, name: t('完善首页排版', 'Refine the home screen', 'تحسين الصفحة الرئيسية'), stage: 1 },
      { id: 3, name: t('确定主题色', 'Pick a palette', 'اختيار الألوان'), stage: 2 },
    ])
  )
  const [filter, setFilter] = useState(0)
  const [query, setQuery] = useState('')
  function commit(next) {
    save('cards', next)
    setCards(next)
  }
  function edit(item) {
    const field = input(text.title, item?.name || '', { required: true })
    const select = el(
      'select',
      { 'aria-label': t('状态', 'Stage', 'المرحلة') },
      stages.map((s, i) => el('option', { value: i, selected: i === (item?.stage || 0) }, s))
    )
    const box = modal(item ? text.edit : text.add, stack(field, select), () => {
      if (!field.value.trim()) return false
      const value = { name: field.value.trim(), stage: +select.value }
      commit(
        item
          ? cards.map((c) => (c.id === item.id ? { ...c, ...value } : c))
          : [{ ...value, id: Date.now() }, ...cards]
      )
      setFilter(0)
      setQuery('')
    })
    if (item)
      select.after(
        button(
          text.remove,
          () =>
            confirmRemove(item.name, () => {
              commit(cards.filter((c) => c.id !== item.id))
              box.close()
            }),
          'danger'
        )
      )
  }
  const btn = (s, fn, attrs = {}) => r('button', { onClick: () => run(fn), ...attrs }, s)
  const shown = cards.filter((c) => (!filter || c.star) && find(c.name, query))
  const count = cards.filter((c) => c.stage === 2).length
  return [
    r(
      'header',
      { key: 'head' },
      r('div', {}, r('small', {}, 'React 18'), r('h1', {}, heading)),
      btn(text.add, () => edit())
    ),
    r(
      'div',
      { key: 'overview', className: 'hero stack' },
      r(
        'div',
        { className: 'row' },
        r('h2', {}, stages[2]),
        r('strong', { dir: 'ltr' }, count + ' / ' + cards.length)
      ),
      r(
        'div',
        { className: 'track' },
        r('i', { style: { width: (count / Math.max(cards.length, 1)) * 100 + '%' } })
      )
    ),
    r(
      'div',
      { key: 'search', className: 'row' },
      r('input', {
        type: 'search',
        placeholder: text.search,
        'aria-label': text.search,
        value: query,
        onChange: (e) => setQuery(e.target.value),
      }),
      btn(filter ? text.all : text.pinned, () => setFilter(1 - filter), { className: 'soft' })
    ),
    ...stages.map((stage, i) => {
      const items = shown.filter((c) => c.stage === i)
      return r(
        'section',
        { key: i, className: 'card stack' },
        r('div', { className: 'row' }, r('h2', {}, stage), r('span', { className: 'badge' }, items.length)),
        items.length
          ? r(
              'div',
              { className: 'list' },
              items.map((c) =>
                r(
                  'div',
                  { className: 'line', key: c.id },
                  btn(
                    c.star ? '★' : '☆',
                    () => commit(cards.map((x) => (x.id === c.id ? { ...x, star: !x.star } : x))),
                    { className: 'icon', 'aria-label': text.pin, 'aria-pressed': !!c.star }
                  ),
                  btn(c.name, () => edit(c), { className: 'flat grow', style: { textAlign: 'start' } }),
                  btn(
                    stages[(i + 1) % 3],
                    () => commit(cards.map((x) => (x.id === c.id ? { ...x, stage: (i + 1) % 3 } : x))),
                    { className: 'soft' }
                  )
                )
              )
            )
          : r('small', {}, query ? text.noMatch : text.empty)
      )
    }),
  ]
}
ReactDOM.createRoot(root).render(r(Board))
