const query = input(text.search, '', { type: 'search' })
const contents = stack()
let mode = 0
const seen = () => load('read', [])
function show(index) {
  const [heading, body, code] = chapters[index]
  save('read', [...new Set([...seen(), index])])
  const box = modal(
    heading,
    stack(
      el('p', {}, body),
      el('pre', { dir: 'ltr' }, code),
      index + 1 < chapters.length &&
        button(t('下一篇', 'Next', 'التالي'), () => {
          box.close()
          show(index + 1)
        })
    )
  )
  paint()
}
function paint() {
  const rows = chapters.flatMap(([name, body, code], i) => {
    if (
      (mode === 1 && seen().includes(i)) ||
      (mode === 2 && !load('marks', []).includes(i)) ||
      !find(name + body + code, query.value)
    )
      return []
    return [
      div(
        'line',
        button(
          [
            div('round', seen().includes(i) ? icon('check') : String(i + 1)),
            div('grow', h(name), sub(code.split('\n')[0])),
          ],
          () => show(i),
          'line grow'
        ),
        iconBtn(
          'book',
          text.pin,
          () => {
            toggle('marks', i)
            paint()
          },
          load('marks', []).includes(i)
        )
      ),
    ]
  })
  contents.replaceChildren(
    div(
      'hero stack',
      row(h(t('阅读进度', 'Reading progress', 'تقدم القراءة')), seen().length + ' / ' + chapters.length),
      track(seen().length / chapters.length)
    ),
    choose([text.all, t('未读', 'Unread', 'غير مقروء'), text.pinned], mode, (i) => {
      mode = i
      paint()
    }),
    card(rows.length ? list(...rows) : empty(text.noMatch))
  )
}
query.oninput = paint
paint()
render(
  book,
  t('随身手册', 'Pocket guide', 'دليل الجيب'),
  button(
    text.reset,
    () => {
      save('read', [])
      paint()
    },
    'soft'
  ),
  query,
  contents
)
