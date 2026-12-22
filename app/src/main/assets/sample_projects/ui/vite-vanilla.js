const heading = t('JSON 工具', 'JSON tools', 'أدوات JSON')
const pretty = t('格式化', 'Format', 'تنسيق')
const compact = t('压缩', 'Minify', 'ضغط')
const draft = el('textarea', { class: 'code', rows: 12, 'aria-label': 'JSON', spellcheck: false })
const result = el('div', { role: 'status' })
const info = div('tools')
function formatSource(source, pretty) {
  const tokens = source.match(/"(?:[^"\\]|\\.)*"|[^\s"{}\[\],:]+|[{}\[\],:]/g)
  if (!pretty) return tokens.join('')
  let depth = 0
  const indent = () => '\n' + '  '.repeat(Math.min(depth, 32))
  return tokens.map((token, index) => {
    if (token === '{' || token === '[') {
      depth++
      return token + (/^[}\]]$/.test(tokens[index + 1]) ? '' : indent())
    }
    if (token === '}' || token === ']') {
      depth--
      return (/^[{\[]$/.test(tokens[index - 1]) ? '' : indent()) + token
    }
    if (token === ',') return ',' + indent()
    return token === ':' ? ': ' : token
  }).join('')
}
const apply = mode => {
  try {
    const data = JSON.parse(draft.value)
    if (mode) draft.value = formatSource(draft.value, mode === 'pretty')
    const kind = data === null ? 'null' : Array.isArray(data) ? 'Array' : typeof data
    info.replaceChildren(badge(kind), badge(new Blob([draft.value]).size + ' B'))
    if (data && typeof data === 'object') info.append(badge(Object.keys(data).length + ' ' + t('项', 'items', 'عنصر')))
    result.textContent = t('JSON 语法正确', 'Valid JSON', 'JSON صالح')
    result.setAttribute('role', 'status')
    for (const item of operations.querySelectorAll('button')) item.disabled = false
  } catch (err) {
    info.replaceChildren()
    result.setAttribute('role', 'alert')
    result.textContent = draft.value.trim() ? err.message : t('粘贴或打开 JSON', 'Paste or open JSON', 'الصق أو افتح JSON')
    for (const item of operations.querySelectorAll('button')) item.disabled = true
  }
}
const operations = stack(div('grid', button(pretty, () => apply('pretty')), button(compact, () => apply('compact'))),
  outputTools('data.json', () => draft.value))
function showSource(value) {
  draft.value = value
  apply()
}
draft.oninput = () => apply()
render(heading, 'Vite · WebToApp', openFile('.json,.txt,application/json', showSource),
  draft, row(result, action(t('清空', 'Clear', 'مسح'), () => showSource(''))), info, operations)
showSource(JSON.stringify({ name: 'WebToApp', start_url: './index.html', display: 'standalone', icons: [] }, null, 2))
