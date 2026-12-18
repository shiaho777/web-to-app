const { createApp, h: node, ref, computed } = Vue
const heading = t('每日计数', 'Daily counter', 'العدّاد اليومي')
document.title = heading
root.className = 'stack'
createApp({
  setup() {
    const history = ref(load('history', {}))
    const goal = ref(load('goal', 8))
    const key = (d) => [d.getFullYear(), d.getMonth() + 1, d.getDate()].join('-')
    const today = ref(key(new Date()))
    const record = computed(() => history.value[today.value] || { count: 0, note: '' })
    const count = computed(() => record.value.count)
    const percent = computed(() => Math.round((count.value / goal.value) * 100))
    function write(fields) {
      const next = { ...history.value, [today.value]: { ...record.value, ...fields } }
      save('history', next)
      history.value = next
    }
    function configure() {
      const label = t('每日目标', 'Daily target', 'الهدف اليومي')
      const field = input(label, goal.value, { type: 'number', min: 1, max: 9999, required: true })
      modal(label, field, () => {
        save('goal', Number(field.value))
        goal.value = Number(field.value)
      })
    }
    function note() {
      const field = el('textarea', { 'aria-label': text.body, maxlength: 500 }, record.value.note)
      modal(t('今日笔记', 'Daily note', 'ملاحظة اليوم'), field, () => write({ note: field.value.trim() }))
    }
    const days = computed(() => {
      const now = new Date()
      return Array.from({ length: 7 }, (_, i) => {
        const d = new Date(now.getFullYear(), now.getMonth(), now.getDate() - 6 + i)
        const entry = history.value[key(d)] || { count: 0 }
        return { ...entry, day: d.toLocaleDateString(locale, { weekday: 'short' }) }
      })
    })
    setInterval(() => (today.value = key(new Date())), 30000)
    const btn = (label, fn, cls = 'soft', disabled = false) =>
      node('button', { class: cls, disabled, onClick: () => run(fn) }, label)
    return () => [
      node('header', [
        node('div', [node('small', 'Vue 3'), node('h1', heading)]),
        btn(t('目标', 'Target', 'الهدف'), configure),
      ]),
      node('section', { class: 'hero stack' }, [
        node('div', { class: 'row' }, [
          node('span', new Date().toLocaleDateString(locale, { day: 'numeric', month: 'long' })),
          node('strong', percent.value + '%'),
        ]),
        node('div', { class: 'value', dir: 'ltr' }, count.value + ' / ' + goal.value),
        node(
          'div',
          { class: 'track' },
          node('i', { style: { width: Math.min(100, percent.value) + '%' } })
        ),
        node('div', { class: 'row' }, [
          btn('−1', () => write({ count: count.value - 1 }), 'soft', !count.value),
          btn('+1', () => write({ count: count.value + 1 }), 'grow'),
          btn(
            text.reset,
            () => confirmRemove(String(count.value), () => write({ count: 0 }), text.reset),
            'flat',
            !count.value
          ),
        ]),
      ]),
      node('section', { class: 'card stack' }, [
        node('h2', t('过去七天', 'Last seven days', 'آخر سبعة أيام')),
        node(
          'div',
          { class: 'bars' },
          days.value.map((d) =>
            node('div', { title: String(d.count) }, [
              node('i', { style: { height: Math.min(100, (d.count / goal.value) * 100) + '%' } }),
              node('small', d.day),
            ])
          )
        ),
      ]),
      node('section', { class: 'card stack' }, [
        node('div', { class: 'row' }, [
          node('h2', t('每日笔记', 'Daily notes', 'ملاحظات يومية')),
          btn(text.edit, note),
        ]),
        ...days.value
          .filter((d) => d.note)
          .reverse()
          .map((d) => node('div', [node('small', d.day + ' · ' + d.count), node('p', d.note)])),
        !days.value.some((d) => d.note) && node('small', text.empty),
      ]),
    ]
  },
}).mount(root)
