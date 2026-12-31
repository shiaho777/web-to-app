function monitor(title, engine, endpoint, metrics) {
  const panel = div('grid')
  if (location.protocol === 'file:') {
    const cards = metrics({}).map(([label, , unit]) => stat(label, unit ? '— ' + unit : '—'))
    panel.append(...cards)
    render(
      title,
      engine,
      badge(t('预览', 'Preview', 'معاينة')),
      panel,
      card(
        h(t('等待运行', 'Ready to run', 'جاهز للتشغيل')),
        sub(t('启动应用后显示实时数据', 'Start the app to see live data', 'شغّل التطبيق لعرض البيانات المباشرة')),
        el('code', {}, 'GET ' + endpoint)
      )
    )
    return
  }
  const history = div('bars')
  const raw = el('pre')
  let paused = false,
    busy = false,
    series = [],
    selected = 0,
    latest
  const log = []
  const range = sub('')
  const state = sub('')
  const caption = h('')
  const pause = action(t('暂停', 'Pause', 'إيقاف مؤقت'), () => {
    paused = !paused
    pause.textContent = paused ? t('继续', 'Resume', 'استئناف') : t('暂停', 'Pause', 'إيقاف مؤقت')
    if (!paused) refresh()
  })
  function display() {
    const values = metrics(latest)
    panel.replaceChildren(
      ...values.map(([label, n, unit], i) =>
        button(
          [sub(label), h(n + ' ' + unit)],
          () => {
            selected = i
            display()
          },
          'panel',
          {
            'aria-pressed': String(i === selected),
            style:
              'background:' +
              (selected === i ? 'var(--wash)' : 'var(--card)') +
              ';color:var(--ink);text-align:start',
          }
        )
      )
    )
    caption.textContent = values[selected][0]
    const points = series.map((x) => x[selected][1])
    range.textContent = t('最近采样', 'Recent samples', 'العينات الأخيرة') + ' · ' + points.length +
      '   /   ' + t('峰值', 'Peak', 'الذروة') + ' ' + Math.max(...points) + ' ' + values[selected][2]
    const max = Math.max(1, ...points)
    history.replaceChildren(
      ...Array.from({ length: 18 }, (_, i) => {
        const x = points[i]
        return div(
          '',
          el('i', {
            style:
              'height:' +
              (x == null ? 0 : Math.max(3, (x / max) * 100)) +
              '%;background:' +
              (x == null ? 'var(--line)' : 'var(--primary)'),
          }),
          el('small', {}, i === points.length - 1 ? '●' : '')
        )
      })
    )
    raw.textContent = JSON.stringify(latest, null, 2)
  }
  async function refresh() {
    if (busy) return
    busy = true
    try {
      const a = performance.now()
      latest = await api(endpoint)
      latest.roundTrip = Math.round((performance.now() - a) * 10) / 10
      series = [...series, metrics(latest)].slice(-18)
      log.push([new Date().toISOString(), ...metrics(latest).map(item => item[1])])
      if (log.length > 360) log.shift()
      display()
      state.textContent = new Date().toLocaleTimeString(locale)
    } catch (err) {
      state.textContent = text.error
      console.error(err)
    } finally {
      busy = false
    }
  }
  render(
    title,
    engine,
    pause,
    panel,
    card(row(caption, iconBtn('refresh', text.refresh, refresh)), history, range, state),
    outputTools('metrics.csv', () => {
      if (!latest) throw new Error()
      const header = ['ISO', ...metrics(latest).map(([label, , unit]) => label + (unit ? ' (' + unit + ')' : ''))]
      return [header, ...log].map(line => line.join(',')).join('\n')
    }),
    card(el('details', {}, el('summary', {}, 'GET ' + endpoint), raw))
  )
  refresh()
  setInterval(() => {
    if (!paused && !document.hidden) refresh()
  }, 2500)
}
