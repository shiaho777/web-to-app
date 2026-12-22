const title = t('应用日志分析', 'App log analyzer', 'محلل سجلات التطبيق')
const analyze = t('分析', 'Analyze', 'تحليل')
const logs = el('textarea', { class: 'code', placeholder: 'Logcat · WebView · WebToApp', 'aria-label': 'Logcat', maxlength: 1048576 })
const keyword = input(text.search, '', { type: 'search' })
const report = stack()
let selected = 0, lines = [], version = 0
const filters = [text.all, 'E / F', 'W', 'I', 'D / V']
function paint() {
  const hits = lines.filter(line => (!selected || filters[selected].includes(line.level)) && find(line.value, keyword.value))
  const count = h(hits.length + ' / ' + lines.length)
  const result = el('pre', { dir: 'ltr' }, hits.slice(0, 200).map(line => line.value).join('\n'))
  report.replaceChildren(
    choose(filters, selected, i => { selected = i; paint() }, 'tools'),
    row(count, button(exportLabel + ' TXT', () => exportText('filtered.log', hits.map(line => line.value).join('\n')), '', { disabled: !hits.length })),
    hits.length ? result : empty(text.noMatch)
  )
  if (hits.length > 200) report.append(sub(t('预览前 200 行，导出全部匹配行。', 'Previewing 200 lines. Export includes all matches.', 'تظهر أول 200 سطر ويشمل التصدير كل النتائج.')))
}
logs.oninput = () => { version++; report.replaceChildren(); lines = [] }
keyword.oninput = () => { if (lines.length) paint() }
async function inspect() {
  const token = ++version
  const source = logs.value.replace(/\r\n?/g, '\n')
  if (!source.trim()) return logs.focus()
  if (source.split('\n').length > 20000) return notify(t('最多 20000 行', 'Limit: 20,000 lines', 'الحد 20000 سطر'))
  const data = await api('/api/logs', 'POST', { log: source })
  if (token !== version) return
  lines = source.split('\n').slice(0, data.levels.length).map((value, i) => ({ value, level: data.levels[i] }))
  selected = 0
  paint()
}
render(title, 'Flask · Logcat', openFile('.log,.txt,text/plain', value => { logs.value = value; logs.oninput() }),
  logs, row(sub(t('仅在本机处理，不保存日志', 'Local processing, no log storage', 'معالجة محلية دون حفظ السجل')), button(analyze, inspect)),
  keyword, report)
