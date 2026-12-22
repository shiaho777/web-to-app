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
      action(copyLabel, () => copyText(code)),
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
const site = input(text.title, load('siteName', 'WebToApp'))
const baseUrl = input('URL', load('baseUrl', 'https://example.com/docs/'), { type: 'url', dir: 'ltr' })
const source = el('pre', { dir: 'ltr' })
const tools = outputTools(configName, () => source.textContent)
function generate() {
  const url = webLink(baseUrl.value)
  tools.hidden = !url || !site.value.trim()
  if (tools.hidden) {
    source.textContent = t('请输入站点标题和有效网址', 'Enter a site title and URL', 'أدخل عنوان الموقع ورابطه')
    return
  }
  const location = new URL(url)
  location.search = location.hash = ''
  if (!location.pathname.endsWith('/')) location.pathname += '/'
  source.textContent = configure(site.value.trim(), location.href)
  save('siteName', site.value)
  save('baseUrl', baseUrl.value)
}
site.oninput = baseUrl.oninput = generate
generate()
query.oninput = paint
paint()
render(
  book,
  'WebToApp · ' + configName,
  button(
    text.reset,
    () => {
      save('read', [])
      paint()
    },
    'soft'
  ),
  card(field(text.title, site), field('URL', baseUrl), source, tools),
  query,
  contents
)
