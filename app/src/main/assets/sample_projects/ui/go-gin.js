const title = t('APK 与 ZIP 分析', 'APK and ZIP inspector', 'فحص APK وZIP')
const pick = t('选择文件', 'Choose file', 'اختر ملفًا')
const limit = t('最多 64 MiB、50000 个条目', 'Limit: 64 MiB and 50,000 entries', 'حتى 64 ميبي بايت و50000 عنصر')
const picker = el('input', { type: 'file', accept: '.apk,.zip,.aab,application/zip,application/vnd.android.package-archive', hidden: true })
const select = button(pick, () => picker.click())
const panel = stack()
const size = n => n < 1024 ? n + ' B' : n < 1048576 ? (n / 1024).toFixed(1) + ' KiB' : (n / 1048576).toFixed(2) + ' MiB'
function report(name, data) {
  const query = input(text.search, '', { type: 'search' })
  const rows = list()
  const summary = sub('')
  const more = action(t('显示更多', 'Show more', 'المزيد'), () => { count += 50; paint() })
  let count = 50
  function paint() {
    const files = data.files.filter(file => find(file.name, query.value))
    summary.textContent = files.length + ' / ' + data.files.length + ' · ' +
      t('按压缩体积排序', 'By compressed size', 'حسب الحجم المضغوط')
    rows.replaceChildren(...files.slice(0, count).map(file => div('line',
      div('grow', el('bdi', {}, file.name), sub(size(file.size) + ' → ' + size(file.packed))),
      action(copyLabel, () => copyText(file.name)))))
    if (!files.length) rows.append(empty(text.noMatch))
    more.hidden = count >= files.length
  }
  query.oninput = () => { count = 50; paint() }
  paint()
  panel.replaceChildren(h(name),
    div('grid', stat(t('文件大小', 'File size', 'حجم الملف'), size(data.bytes)),
      stat(t('解压后', 'Uncompressed', 'بعد فك الضغط'), size(data.total))),
    button(exportLabel + ' JSON', () => exportText('archive.json', JSON.stringify(data, null, 2))),
    query, summary, card(rows, more))
}
picker.onchange = () => run(async () => {
  const file = picker.files[0]
  picker.value = ''
  if (!file) return
  if (file.size > 64 * 1048576) return notify(limit)
  select.disabled = true
  panel.replaceChildren(sub(file.name))
  try {
    const response = await fetch('/api/inspect', { method: 'POST', headers: { 'Content-Type': 'application/octet-stream' }, body: file })
    if (response.ok) report(file.name, await response.json())
    else panel.replaceChildren(empty(response.status === 413 ? limit : t('无效的压缩包', 'Invalid archive', 'أرشيف غير صالح')))
  } finally {
    select.disabled = false
  }
})
render(title, 'Go · Gin', null, card(h('APK / AAB / ZIP'), sub(limit),
  sub(t('仅在本机读取文件目录，不解压。', 'Reads the archive directory locally without extracting files.', 'تُقرأ الفهرسة محليًا دون استخراج الملفات.')), picker, select), panel)
