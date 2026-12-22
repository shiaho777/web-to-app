const root = document.getElementById('app')
const locale = document.documentElement.lang
const t = (zh, en, ar) => ({ zh, en, ar })[locale]
const project = document.body.dataset.project
const text = {
  all: t('全部', 'All', 'الكل'),
  add: t('添加', 'Add', 'إضافة'),
  edit: t('编辑', 'Edit', 'تعديل'),
  remove: t('删除', 'Delete', 'حذف'),
  save: t('保存', 'Save', 'حفظ'),
  cancel: t('取消', 'Cancel', 'إلغاء'),
  search: t('搜索', 'Search', 'بحث'),
  close: t('关闭', 'Close', 'إغلاق'),
  title: t('标题', 'Title', 'العنوان'),
  body: t('正文', 'Body', 'المحتوى'),
  empty: t('暂无内容', 'Nothing here yet', 'لا يوجد محتوى بعد'),
  noMatch: t('没有匹配的结果', 'No matches', 'لا توجد نتائج'),
  reset: t('重置', 'Reset', 'إعادة ضبط'),
  back: t('返回', 'Back', 'رجوع'),
  sample: t('示例数据', 'Sample data', 'بيانات تجريبية'),
  refresh: t('刷新', 'Refresh', 'تحديث'),
  saved: t('已保存', 'Saved', 'تم الحفظ'),
  pin: t('收藏', 'Save', 'حفظ'),
  pinned: t('已收藏', 'Saved', 'المحفوظات'),
  error: t('操作失败，请重试', 'Action failed. Try again.', 'تعذر إتمام العملية، حاول مجددًا'),
}
const el = (name, attrs = {}, ...children) => {
  const node = document.createElement(name)
  for (const [key, value] of Object.entries(attrs)) {
    if (typeof value === 'function') node.addEventListener(key, value)
    else if (value != null && value !== false) node.setAttribute(key, value)
  }
  node.append(...children.flat().filter((child) => child != null && child !== false))
  return node
}
const div = (cls, ...kids) => el('div', { class: cls }, ...kids)
const stack = (...kids) => div('stack', ...kids)
const row = (...kids) => div('row', ...kids)
const card = (...kids) => div('card stack', ...kids)
const list = (...kids) => div('list', ...kids)
const h = (label) => el('h2', {}, label)
const sub = (label) => div('sub', label)
const badge = (label) => el('span', { class: 'badge' }, label)
const empty = (s = text.empty) => div('empty', s)
const big = (s) => div('value', s)
const stat = (label, value) => div('panel', sub(label), h(value))
const track = (ratio) =>
  div('track', el('i', { style: 'width:' + Math.min(100, Math.max(0, ratio * 100)) + '%' }))
const find = (s, q) => s.toLocaleLowerCase().includes(q.trim().toLocaleLowerCase())
const input = (label, value = '', attrs = {}) =>
  el('input', { 'aria-label': label, placeholder: label, value, maxlength: 120, ...attrs })
const button = (label, action, cls = '', attrs = {}) =>
  el('button', { type: 'button', class: cls, ...attrs, click: (event) => run(() => action(event)) }, label)
const action = (name, fn) => button(name, fn, 'soft')
const choose = (labels, current, fn, cls = 'segments') =>
  div(
    cls,
    labels.map((s, i) =>
      button(s, () => fn(i), cls === 'segments' ? '' : 'chip', { 'aria-pressed': String(i === current) })
    )
  )
const paths = {
  plus: 'M12 5v14M5 12h14',
  minus: 'M5 12h14',
  check: 'm5 12 4 4L19 6',
  star: 'm12 3 3 6 6 .9-4.5 4.6 1 6.4L12 18l-5.5 2.9 1-6.4L3 10l6-.9Z',
  edit: 'm5 15 11-11 4 4-11 11-5 1Z M14 6l4 4',
  next: 'm9 6 6 6-6 6',
  trash: 'M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 10v7M14 10v7',
  refresh: 'M20 11a8 8 0 1 0-2 6M20 4v7h-7',
  close: 'm6 6 12 12M6 18 18 6',
  book: 'M5 3h14v18l-7-5-7 5Z',
  menu: 'M5 12h1m5 0h1m5 0h1',
}
function svg(viewBox, body) {
  const box = document.createElement('template')
  box.innerHTML =
    '<svg viewBox="' +
    viewBox +
    '" aria-hidden="true" xmlns="http://www.w3.org/2000/svg">' +
    body +
    '</svg>'
  return box.content.firstChild
}
function icon(name, filled = false) {
  const mark = svg(
    '0 0 24 24',
    '<path stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round" fill="' +
      (filled ? 'currentColor' : 'none') +
      '" d="' +
      paths[name] +
      '"/>'
  )
  mark.setAttribute('width', '22')
  if (name === 'next' && locale === 'ar') mark.style.transform = 'scaleX(-1)'
  return mark
}
const iconBtn = (name, label, fn, active = false) =>
  button(icon(name, active), fn, 'icon' + (active ? ' on' : ''), { 'aria-label': label, title: label })
function render(title, meta, tools, ...nodes) {
  document.title = title
  root.className = 'stack'
  root.replaceChildren(
    el('header', {}, div('grow', meta && el('small', {}, meta), el('h1', {}, title)), tools),
    ...nodes.filter(Boolean)
  )
}
let timer
function notify(msg) {
  const box = document.getElementById('notice')
  box.textContent = msg
  clearTimeout(timer)
  timer = setTimeout(() => (box.textContent = ''), 3300)
}
async function run(fn) {
  try {
    await fn()
  } catch (err) {
    console.error(err)
    notify(text.error)
  }
}
function load(key, initial) {
  const value = localStorage.getItem(project + ':' + key)
  return value === null ? initial : JSON.parse(value)
}
function save(key, value) {
  localStorage.setItem(project + ':' + key, JSON.stringify(value))
}
function toggle(key, id) {
  const ids = load(key, [])
  save(key, ids.includes(id) ? ids.filter((x) => x !== id) : [...ids, id])
}
function modal(title, content, submit, label = text.save) {
  const dialog = el('dialog', { 'aria-label': title })
  const ok = el('button', { type: 'submit' }, label)
  const close = () => dialog.close()
  const cancel = action(submit ? text.cancel : text.close, close)
  const form = el('form', { class: 'stack' }, h(title), content, div('actions', cancel, submit && ok))
  form.addEventListener('submit', async (e) => {
    e.preventDefault()
    if (!submit || ok.disabled) return
    ok.disabled = true
    try {
      if ((await submit()) !== false) close()
    } catch (err) {
      console.error(err)
      form.querySelector('[role=alert]')?.remove()
      form.append(el('p', { role: 'alert' }, text.error))
    } finally {
      ok.disabled = false
    }
  })
  dialog.append(form)
  dialog.addEventListener('close', () => dialog.remove())
  document.body.append(dialog)
  dialog.showModal()
  return dialog
}
const confirmRemove = (label, fn, verb = text.remove) => modal(verb, el('p', {}, label), fn, verb)
async function api(url, method = 'GET', data) {
  const response = await fetch(url, {
    method,
    cache: 'no-store',
    headers: method !== 'GET' ? { 'Content-Type': 'application/json' } : {},
    body: data ? JSON.stringify(data) : undefined,
  })
  if (!response.ok) throw new Error(String(response.status))
  return response.json()
}
function start(fn) {
  const show = () => {
    root.replaceChildren(empty(t('加载中…', 'Loading…', 'جار التحميل…')))
    Promise.resolve()
      .then(fn)
      .catch((err) => {
        console.error(err)
        root.replaceChildren(card(h(text.error), button(text.refresh, show)))
      })
  }
  show()
}

const copyLabel = t('复制', 'Copy', 'نسخ')
const fileLabel = t('打开文件', 'Open file', 'فتح ملف')
const exportLabel = t('导出', 'Export', 'تصدير')
const field = (name, control) => el('label', { class: 'field' }, name, control)
function downloadFile(name, blob) {
  const link = el('a', { download: name, href: URL.createObjectURL(blob) })
  document.body.append(link)
  link.click()
  link.remove()
  setTimeout(() => URL.revokeObjectURL(link.href), 60000)
}
function exportText(name, value) {
  downloadFile(name, new Blob([value], { type: 'text/plain;charset=utf-8' }))
}
async function copyText(value) {
  try {
    await navigator.clipboard.writeText(value)
  } catch {
    const area = el('textarea', { readonly: true, class: 'clipboard' }, value)
    const parent = document.querySelector('dialog[open]') || document.body
    parent.append(area)
    area.select()
    const copied = document.execCommand('copy')
    area.remove()
    if (!copied) return modal(copyLabel, el('textarea', { readonly: true, rows: 6 }, value))
  }
  notify(t('已复制', 'Copied', 'تم النسخ'))
}
function outputTools(name, read) {
  return div('tools', action(copyLabel, () => copyText(read())), button(exportLabel + ' · ' + name.split('.').pop(), () => exportText(name, read())))
}
function readTextFile(file, use, limit = 1048576) {
  if (!file) return
  if (file.size > limit) return notify(t('文件过大', 'File too large', 'الملف كبير جدًا'))
  const reader = new FileReader()
  reader.onerror = () => notify(text.error)
  reader.onload = () => run(() => use(reader.result))
  reader.readAsText(file)
}
function openFile(accept, use) {
  const picker = el('input', { type: 'file', accept })
  picker.onchange = () => readTextFile(picker.files[0], use)
  return action(fileLabel, () => picker.click())
}
function webLink(value) {
  try {
    const url = new URL(value)
    if (['http:', 'https:'].includes(url.protocol) && !url.username && !url.password) return url.href
  } catch {
    return null
  }
  return null
}
