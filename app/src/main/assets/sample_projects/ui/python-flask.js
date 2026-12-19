const heading = t('访问分析', 'Site analytics', 'تحليلات الزيارات')
const labels = [t('访问量', 'Visits', 'الزيارات'), t('订单', 'Orders', 'الطلبات')]
const ranges = [7, 14, 30]
let range = 0,
  metric = 0,
  series = [],
  version = 0
async function fetchRange(i) {
  const id = ++version
  const result = await api('/api/stats?days=' + ranges[i])
  if (id !== version) return
  series = result.series
  range = i
  display()
}
function display() {
  const points = series.map((day) => (metric ? day.orders : day.visits))
  const sum = points.reduce((a, b) => a + b, 0)
  const max = Math.max(...points)
  const bars = div(
    range === 2 ? 'bars dense' : 'bars',
    ...points.map((n, i) =>
      div(
        '',
        el('i', {
          title: String(n),
          style: 'height:' + (n / max) * 100 + '%;background:' + (n === max ? 'var(--primary)' : 'var(--mid)'),
        }),
        el('small', {}, range === 0 ? series[i].date.slice(-2) : '')
      )
    )
  )
  render(
    heading,
    'Flask',
    badge(text.sample),
    choose(
      ranges.map((n) => n + t(' 天', ' days', ' أيام')),
      range,
      fetchRange
    ),
    div(
      'hero stack',
      sub(labels[metric]),
      big(sum.toLocaleString(locale)),
      row(sub(series[0].date), sub(series[series.length - 1].date))
    ),
    card(
      choose(labels, metric, (i) => {
        metric = i
        display()
      }),
      bars,
      row(
        sub(t('日均', 'Daily average', 'المعدل اليومي') + ' ' + Math.round(sum / points.length)),
        sub(t('峰值', 'Peak', 'الذروة') + ' ' + max)
      )
    ),
    card(
      list(
        ...series
          .slice()
          .reverse()
          .map((day) => div('line', div('grow', day.date), h(metric ? day.orders : day.visits)))
      )
    )
  )
}
start(() => fetchRange(0))
