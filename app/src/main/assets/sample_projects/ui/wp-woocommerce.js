const heading = t('项目报价单', 'Project estimator', 'تقدير تكلفة المشروع')
const hours = t('工时', 'Hours', 'الساعات')
const rate = t('每小时单价', 'Hourly rate', 'سعر الساعة')
const total = t('总计', 'Total', 'المجموع')
const nameLabel = t('工作内容', 'Task', 'المهمة')
const lines = stack()
const amount = big('')
const currency = el('select', { 'aria-label': t('币种', 'Currency', 'العملة') },
  ['CNY','USD','EUR','GBP','JPY','KRW','INR','BRL','SAR','AED'].map(code => el('option', {}, code)))
currency.value = load('currency', locale === 'zh' ? 'CNY' : 'USD')
currency.onchange = () => { save('currency', currency.value); paint() }
let items = load('quote', [
  t('网页适配', 'Web layout', 'تكييف الواجهة'), t('应用打包', 'App packaging', 'تغليف التطبيق'), t('安装测试', 'Install testing', 'اختبار التثبيت')
].map(name => ({ name, hours: 0, rate: 0 })))
const cost = item => Math.round(item.hours * item.rate * 100) / 100
const sum = () => items.reduce((n, item) => n + cost(item), 0)
const money = n => n.toFixed(2) + ' ' + currency.value
function report() {
  const rows = [[nameLabel, hours, rate, currency.value], ...items.map(item => [item.name, item.hours, item.rate, cost(item).toFixed(2)]),
    [total, '', '', sum().toFixed(2)]]
  return rows.map(line => line.map(value => {
    const cell = String(value).replace(/"/g, '""')
    return '"' + (/^\s*[=+@-]/.test(cell) ? "'" : '') + cell + '"'
  }).join(',')).join('\r\n')
}
function edit(index) {
  const item = items[index] || {}
  const name = input(nameLabel, item.name || '', { required: true })
  const number = { type: 'number', min: 0, step: '0.01', required: true }
  const duration = input(hours, item.hours || '', { ...number, max: 10000 })
  const price = input(rate, item.rate || '', { ...number, max: 1000000 })
  modal(item.name ? text.edit : text.add, stack(name, field(hours, duration), field(rate + ' · ' + currency.value, price)), () => {
    if (!name.value.trim()) return false
    items[index] = { name: name.value.trim(), hours: Number(duration.value), rate: Number(price.value) }
    save('quote', items)
    paint()
  })
}
function paint() {
  amount.textContent = money(sum())
  lines.replaceChildren(...items.map((item, i) => card(
    row(div('grow', h(item.name), sub(item.hours + ' × ' + money(item.rate))), h(money(cost(item)))),
    row(action(text.edit, () => edit(i)), iconBtn('trash', text.remove, () => confirmRemove(item.name, () => {
      items.splice(i, 1)
      save('quote', items)
      paint()
    })))
  )))
}
render(heading, 'WordPress · WebToApp', button(text.add, () => edit(items.length)),
  card(row(h(total), div('', currency)), amount, outputTools('quote.csv', report)), lines)
paint()
